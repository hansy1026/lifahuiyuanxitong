package com.zhifang.salon.voice

import com.zhifang.salon.data.db.CardTemplateEntity
import com.zhifang.salon.data.db.GiftRecordEntity
import com.zhifang.salon.data.db.MemberEntity
import com.zhifang.salon.data.db.MemberPassEntity
import com.zhifang.salon.data.db.RechargeRuleEntity
import com.zhifang.salon.data.repo.SalonRepository

sealed class VoiceActionPayload {
    data class QueryMember(val memberId: Long, val spokenSummary: String) : VoiceActionPayload()
    data class Recharge(val memberId: Long, val amountCents: Long) : VoiceActionPayload()
    data class Deduct(val memberId: Long, val amountCents: Long, val note: String) : VoiceActionPayload()
    data class UsePass(val memberId: Long, val templateId: Long, val count: Int) : VoiceActionPayload()
    data class BuyPass(val memberId: Long, val templateId: Long, val payWithBalance: Boolean) : VoiceActionPayload()
    data class ClaimGift(val giftId: Long) : VoiceActionPayload()
}

data class ParsedVoiceCommand(
    val memberId: Long,
    val memberHeader: String,
    val actionTitle: String,
    val leftLabel: String = "",
    val equationLeft: String? = null,
    val operator: String = "",
    val midLabel: String = "",
    val equationMid: String? = null,
    val rightLabel: String = "",
    val equationRight: String? = null,
    val detailBanner: String = "",
    val highlightBanner: Boolean = false,
    val isReadOnlyQuery: Boolean = false,
    val payload: VoiceActionPayload
)

/**
 * 本地毫秒级中文口语指令解析引擎（支持手机尾号、姓名汉字及拼音同音字容错、中文数字转阿拉伯数字）
 */
object CommandParser {

    fun parse(
        rawSpeech: String,
        wakeWord: String,
        activeMember: MemberEntity?,
        allMembers: List<MemberEntity>,
        templates: List<CardTemplateEntity>,
        rechargeRules: List<RechargeRuleEntity>,
        passesByMember: Map<Long, List<MemberPassEntity>>,
        pendingGiftsByMember: Map<Long, List<GiftRecordEntity>>
    ): ParsedVoiceCommand? {
        val cleaned = normalizeSpeech(rawSpeech, wakeWord)
        if (cleaned.isBlank()) return null

        // 若提问属于全店活动、价目套餐、今日统计、待领名单、消费历史等开放式检索问题，交给本地 RAG 引擎查库回答
        val explicitMember = findExplicitMember(cleaned, allMembers)
        val isStoreWideRagQuestion = isStoreWideQuestion(cleaned)
        if (isStoreWideRagQuestion && explicitMember == null) return null

        val targetMember = explicitMember ?: activeMember ?: return null
        val passes = passesByMember[targetMember.id].orEmpty()
        val gifts = pendingGiftsByMember[targetMember.id].orEmpty()
        val displayName = SalonRepository.displayName(targetMember)
        val memberHeader = "匹配会员：$displayName · ${SalonRepository.maskPhone(targetMember.phone)}"

        // 1. 核销赠品（洗发水）
        if ((cleaned.contains("领") || cleaned.contains("拿")) && cleaned.contains("洗发水") && !cleaned.contains("充")) {
            val g = gifts.firstOrNull() ?: return null
            return ParsedVoiceCommand(
                memberId = targetMember.id,
                memberHeader = memberHeader,
                actionTitle = "赠品核销领取",
                detailBanner = "确认将「${g.giftName} ×${g.count}」标记为已领取",
                highlightBanner = true,
                payload = VoiceActionPayload.ClaimGift(g.id)
            )
        }

        // 2. 办理次卡
        if (cleaned.contains("办") || cleaned.contains("开卡") || cleaned.contains("买")) {
            val matchedTpl = matchCardTemplate(cleaned, templates)
            if (matchedTpl != null) {
                val useBal = cleaned.contains("余额") || cleaned.contains("储值")
                val curRemain = passes.firstOrNull { it.templateId == matchedTpl.id }?.remainCount ?: 0
                return ParsedVoiceCommand(
                    memberId = targetMember.id,
                    memberHeader = memberHeader,
                    actionTitle = "办理永久次卡 · ${matchedTpl.name}",
                    leftLabel = "原余次", equationLeft = "${curRemain}次",
                    operator = "+",
                    midLabel = "新办", equationMid = "${matchedTpl.totalCount}次",
                    rightLabel = "办后结余", equationRight = "${curRemain + matchedTpl.totalCount}次",
                    detailBanner = if (useBal) "从储值余额扣款 ${SalonRepository.formatYuan(matchedTpl.priceCents)}"
                    else "线下收款 ${SalonRepository.formatYuan(matchedTpl.priceCents)} 开卡",
                    highlightBanner = false,
                    payload = VoiceActionPayload.BuyPass(targetMember.id, matchedTpl.id, useBal)
                )
            }
        }

        // 3. 储值充值
        if (cleaned.contains("充") || cleaned.contains("储值")) {
            val amtYuan = extractAmountYuan(cleaned, targetMember.phoneTail4)
            if (amtYuan != null && amtYuan > 0) {
                val amtCents = amtYuan * 100L
                val matchedGift = rechargeRules
                    .filter { it.enabled && amtCents >= it.minAmountCents }
                    .maxByOrNull { it.minAmountCents }
                return ParsedVoiceCommand(
                    memberId = targetMember.id,
                    memberHeader = memberHeader,
                    actionTitle = if (matchedGift != null) "会员储值充值（满充赠礼）" else "会员储值充值",
                    leftLabel = "原储值余额", equationLeft = SalonRepository.formatYuan(targetMember.balanceCents),
                    operator = "+",
                    midLabel = "本次充值", equationMid = "¥$amtYuan",
                    rightLabel = "充值后结余", equationRight = SalonRepository.formatYuan(targetMember.balanceCents + amtCents),
                    detailBanner = if (matchedGift != null) "☑ 自动登记待领赠品：${matchedGift.giftName} × 1" else "储值余额全店产品服务通用",
                    highlightBanner = matchedGift != null,
                    payload = VoiceActionPayload.Recharge(targetMember.id, amtCents)
                )
            }
        }

        // 4. 次卡核销扣次
        val matchedTplForUse = matchCardTemplate(cleaned, templates)
        if (matchedTplForUse != null && (cleaned.contains("扣") || cleaned.contains("核销") || cleaned.contains("划") || cleaned.contains("次"))) {
            val count = extractPassCount(cleaned)
            val pass = passes.firstOrNull { it.templateId == matchedTplForUse.id }
            val before = pass?.remainCount ?: 0
            if (before >= count) {
                return ParsedVoiceCommand(
                    memberId = targetMember.id,
                    memberHeader = memberHeader,
                    actionTitle = "永久次卡核销 · ${matchedTplForUse.name}",
                    leftLabel = "原剩余", equationLeft = "${before}次",
                    operator = "−",
                    midLabel = "本次核销", equationMid = "${count}次",
                    rightLabel = "核销结余", equationRight = "${before - count}次",
                    detailBanner = "固定次卡项目 · 储值余额 ${SalonRepository.formatYuanFixed(targetMember.balanceCents)} 不变",
                    payload = VoiceActionPayload.UsePass(targetMember.id, matchedTplForUse.id, count)
                )
            }
        }

        // 5. 储值自定义扣费
        if (cleaned.contains("扣") || cleaned.contains("消费") || cleaned.contains("付")) {
            val amtYuan = extractAmountYuan(cleaned, targetMember.phoneTail4)
            if (amtYuan != null && amtYuan > 0) {
                val amtCents = amtYuan * 100L
                val note = when {
                    cleaned.contains("烫") -> "烫发"
                    cleaned.contains("染") -> "染发"
                    cleaned.contains("洗剪吹") -> "洗剪吹"
                    cleaned.contains("洗") -> "洗发"
                    cleaned.contains("剪") -> "剪发"
                    else -> "语音扣费"
                }
                return ParsedVoiceCommand(
                    memberId = targetMember.id,
                    memberHeader = memberHeader,
                    actionTitle = "储值余额扣费（备注：$note）",
                    leftLabel = "原储值余额", equationLeft = SalonRepository.formatYuan(targetMember.balanceCents),
                    operator = "−",
                    midLabel = "本次扣费", equationMid = "¥$amtYuan",
                    rightLabel = "扣后结余", equationRight = SalonRepository.formatYuan((targetMember.balanceCents - amtCents).coerceAtLeast(0L)),
                    detailBanner = if (amtCents > targetMember.balanceCents) "⚠️ 当前余额不足，请先充值" else "自动识别备注：$note",
                    highlightBanner = amtCents > targetMember.balanceCents,
                    payload = VoiceActionPayload.Deduct(targetMember.id, amtCents, note)
                )
            }
        }

        // 6. 查询余额/次卡/会员信息
        if (cleaned.contains("查") || cleaned.contains("余额") || cleaned.contains("多少") || cleaned.contains("剩") || cleaned.contains("看看")) {
            val passSummary = passes.filter { it.remainCount > 0 }.joinToString("，") { "${it.cardName}剩${it.remainCount}次" }
            val giftSummary = if (gifts.isNotEmpty()) "，还有${gifts.joinToString("和") { "${it.count}瓶${it.giftName}" }}待领取" else ""
            val tailPart = if (targetMember.phoneTail4.isNotBlank()) "，尾号${targetMember.phoneTail4}" else ""
            val spoken = "${displayName}${tailPart}，当前储值余额${SalonRepository.formatYuan(targetMember.balanceCents)}" +
                (if (passSummary.isNotBlank()) "，$passSummary" else "") + giftSummary + "。"
            return ParsedVoiceCommand(
                memberId = targetMember.id,
                memberHeader = memberHeader,
                actionTitle = "会员信息语音播报",
                detailBanner = "🔊 $spoken",
                isReadOnlyQuery = true,
                payload = VoiceActionPayload.QueryMember(targetMember.id, spoken)
            )
        }

        return null
    }

    internal fun normalizeSpeech(raw: String, wakeWord: String): String {
        var s = raw.trim()
            .replace("，", "")
            .replace("。", "")
            .replace("？", "")
            .replace("！", "")
            .replace(" ", "")
        if (wakeWord.isNotBlank() && s.startsWith(wakeWord)) {
            s = s.removePrefix(wakeWord)
        }
        return convertChineseNumbers(s)
    }

    /** 将常见中文口语金额/数字转阿拉伯数字（如“五百”->“500”，“四十五”->“45”，“一次”->“1次”） */
    internal fun convertChineseNumbers(text: String): String {
        var s = text
            .replace("两百", "200")
            .replace("二百", "200")
            .replace("三百", "300")
            .replace("四百", "400")
            .replace("五百", "500")
            .replace("六百", "600")
            .replace("八百", "800")
            .replace("一千", "1000")
            .replace("一百", "100")
            .replace("两次", "2次")
            .replace("一次", "1次")
            .replace("三次", "3次")

        val tensRegex = Regex("([一二三四五六七八九])十([一二三四五六七八九])?")
        s = tensRegex.replace(s) { m ->
            val t = cnDigit(m.groupValues[1][0])
            val u = m.groupValues[2].firstOrNull()?.let { cnDigit(it) } ?: 0
            (t * 10 + u).toString()
        }
        val tenPrefixRegex = Regex("十([一二三四五六七八九])")
        s = tenPrefixRegex.replace(s) { m ->
            (10 + cnDigit(m.groupValues[1][0])).toString()
        }
        return s
    }

    private fun cnDigit(c: Char): Int = when (c) {
        '一' -> 1; '二', '两' -> 2; '三' -> 3; '四' -> 4; '五' -> 5
        '六' -> 6; '七' -> 7; '八' -> 8; '九' -> 9; else -> 0
    }

    private fun isStoreWideQuestion(text: String): Boolean {
        val ragTriggers = listOf(
            "活动", "优惠", "公告", "展板", "促销",
            "价目", "价格", "套餐", "怎么卖", "多少钱一张", "送什么", "赠什么",
            "今天", "今日", "本月", "一共", "总共", "全店", "所有会员", "几个会员", "多少会员", "多少位会员", "营收", "营业额", "流水",
            "谁有", "谁还", "哪些人", "哪几位", "待领"
        )
        return ragTriggers.any { text.contains(it) }
    }

    private fun findExplicitMember(text: String, allMembers: List<MemberEntity>): MemberEntity? {
        // 1. 优先精确匹配 4 位手机尾号（跳过未留手机号的会员）
        val tailMatch = Regex("\\d{4}").findAll(text).map { it.value }.toList()
        for (digits in tailMatch) {
            allMembers.firstOrNull {
                (it.phoneTail4.isNotBlank() && it.phoneTail4 == digits) ||
                    (it.phone.isNotBlank() && it.phone.endsWith(digits))
            }?.let { return it }
        }
        // 2. 精确汉字姓名匹配（跳过空姓名会员，防止 contains("") 误命中）
        allMembers.firstOrNull { it.name.isNotBlank() && text.contains(it.name) }?.let { return it }
        // 3. 拼音同音字容错匹配（如语音识别成“张威”命中“张伟”）
        val speechPinyin = PinyinPhonemeHelper.toPlainPinyin(text)
        if (speechPinyin.length >= 4) {
            allMembers.firstOrNull { m ->
                if (m.name.isBlank()) return@firstOrNull false
                val mp = PinyinPhonemeHelper.toPlainPinyin(m.name)
                mp.length >= 4 && speechPinyin.contains(mp)
            }?.let { return it }
        }
        return null
    }

    private fun matchCardTemplate(text: String, templates: List<CardTemplateEntity>): CardTemplateEntity? {
        templates.firstOrNull { text.contains(it.name) }?.let { return it }
        return when {
            text.contains("染") -> templates.firstOrNull { it.name.contains("染") }
            text.contains("洗发") || text.contains("洗头") -> templates.firstOrNull { it.name.contains("洗发") }
            text.contains("男发") || text.contains("剪发卡") || text.contains("理发卡") -> templates.firstOrNull { it.name.contains("男发") }
            else -> null
        }
    }

    private fun extractAmountYuan(text: String, memberTail4: String): Long? {
        val cleaned = if (memberTail4.isNotBlank()) text.replace(memberTail4, "") else text
        val regex = Regex("(\\d{1,5})(?:元|块|块钱)?")
        val nums = regex.findAll(cleaned).mapNotNull { it.groupValues[1].toLongOrNull() }.toList()
        return nums.lastOrNull { it in 1L..50000L }
    }

    private fun extractPassCount(text: String): Int {
        val m = Regex("(\\d+)次").find(text)
        return m?.groupValues?.get(1)?.toIntOrNull()?.coerceIn(1, 20) ?: 1
    }
}
