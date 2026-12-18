package com.zhifang.salon.voice

import com.zhifang.salon.data.db.AnnouncementEntity
import com.zhifang.salon.data.db.CardTemplateEntity
import com.zhifang.salon.data.db.GiftRecordEntity
import com.zhifang.salon.data.db.MemberEntity
import com.zhifang.salon.data.db.MemberPassEntity
import com.zhifang.salon.data.db.RechargeRuleEntity
import com.zhifang.salon.data.db.TransactionEntity
import com.zhifang.salon.data.repo.SalonRepository
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** 每次提问时从本地 Room SQLite 实时拉取的全库快照（零旧缓存，增删会员/上下架活动下一秒即生效） */
data class SalonRagSnapshot(
    val members: List<MemberEntity>,
    val passesByMember: Map<Long, List<MemberPassEntity>>,
    val pendingGiftsByMember: Map<Long, List<GiftRecordEntity>>,
    val templates: List<CardTemplateEntity>,
    val rechargeRules: List<RechargeRuleEntity>,
    val announcements: List<AnnouncementEntity>,
    val allTransactions: List<TransactionEntity>,
    val nowMillis: Long = System.currentTimeMillis()
)

enum class RagDocCategory(val label: String) {
    STORE_STATS("门店实时统计"),
    ACTIVITY("门店上架活动"),
    PRICING("次卡与充送价目"),
    PENDING_GIFTS("待领赠品名单"),
    MEMBER("会员实时档案")
}

data class RagDocument(
    val id: String,
    val category: RagDocCategory,
    val title: String,
    val content: String,
    val searchText: String,
    val pinyinName: String = "",
    val phone: String = "",
    val phoneTail4: String = ""
)

data class RagRetrievalResult(
    val matchedDocs: List<RagDocument>,
    val contextForLlm: String,
    val sourceSummary: String,
    val fallbackDirectAnswer: String
)

/**
 * 平板端纯离线轻量 RAG（检索增强生成）检索引擎：
 * 1. 实时索引 Room SQLite 全部 5 类数据（全量会员、上架活动、次卡价目、满充赠礼、实时营收与流水）
 * 2. 混合检索（手机号/尾号精确匹配 + 姓名汉字/拼音同音容错 + 领域意图路由 + 中文双字 N-gram 相关性排序）
 * 3. 输出精炼 Top-K 证据上下文喂给本地 Qwen2.5-1.5B 生成口语回复，同时提供无大模型时的结构化兜底直答
 */
object LocalSalonRagEngine {

    fun retrieve(
        rawQuery: String,
        wakeWord: String,
        snapshot: SalonRagSnapshot,
        topK: Int = 6
    ): RagRetrievalResult {
        val query = CommandParser.normalizeSpeech(rawQuery, wakeWord)
        val queryPinyin = PinyinPhonemeHelper.toPlainPinyin(query)
        val queryDigits = Regex("\\d{4,11}").findAll(query).map { it.value }.toList()
        val queryBigrams = extractBigrams(query)

        val docs = buildRealtimeDocuments(snapshot)

        val wantsActivity = containsAny(query, listOf("活动", "优惠", "公告", "促销", "展板", "福利"))
        val wantsPricing = containsAny(query, listOf("价目", "价格", "多少钱", "套餐", "次卡", "男发卡", "染发", "洗发卡", "充送", "满充", "洗发水", "送什么", "赠什么"))
        val wantsStats = containsAny(query, listOf("今天", "今日", "统计", "一共", "总共", "多少人", "几个会员", "多少会员", "多少位", "全店", "总余额", "营收", "营业额", "收了多少", "流水"))
        val wantsGifts = containsAny(query, listOf("待领", "没领", "未领", "谁有洗发水", "赠品", "洗发水"))

        val scored = docs.map { doc ->
            var score = 0.0

            // 1. 精准号码/尾号命中（最高优先级，忽略空手机号）
            if (doc.category == RagDocCategory.MEMBER && queryDigits.isNotEmpty() && doc.phone.isNotBlank()) {
                for (d in queryDigits) {
                    if (doc.phone == d || (d.length == 4 && doc.phoneTail4 == d) || doc.phone.endsWith(d)) {
                        score += 120.0
                    } else if (doc.phone.contains(d)) {
                        score += 70.0
                    }
                }
            }

            // 2. 会员姓名精确/拼音同音命中（跳过空姓名）
            if (doc.category == RagDocCategory.MEMBER && doc.title.isNotBlank()) {
                if (query.contains(doc.title)) {
                    score += 100.0
                } else if (doc.pinyinName.length >= 4 && queryPinyin.contains(doc.pinyinName)) {
                    score += 75.0
                }
            }

            // 3. 领域意图路由加权
            when (doc.category) {
                RagDocCategory.ACTIVITY -> if (wantsActivity) score += 55.0
                RagDocCategory.PRICING -> if (wantsPricing) score += 50.0
                RagDocCategory.STORE_STATS -> if (wantsStats) score += 55.0
                RagDocCategory.PENDING_GIFTS -> if (wantsGifts) score += 52.0
                RagDocCategory.MEMBER -> {
                    if (containsAny(query, listOf("所有会员", "全部会员", "有哪些会员", "会员名单"))) {
                        score += 20.0
                    }
                }
            }

            // 4. 中文双字 N-gram 词项重叠打分（轻量 BM25/TF 近似）
            if (queryBigrams.isNotEmpty()) {
                var hits = 0
                for (bg in queryBigrams) {
                    if (doc.searchText.contains(bg)) hits++
                }
                score += (hits.toDouble() / queryBigrams.size.coerceAtLeast(1)) * 35.0
            }

            doc to score
        }

        val selected = scored
            .filter { it.second >= 12.0 }
            .sortedByDescending { it.second }
            .take(topK)
            .map { it.first }
            .ifEmpty {
                // 没命中特定实体时，默认返回门店统计 + 当前活动 + 价目，让模型基于真实底账回答
                docs.filter {
                    it.category == RagDocCategory.STORE_STATS ||
                        it.category == RagDocCategory.ACTIVITY ||
                        it.category == RagDocCategory.PRICING
                }.take(4)
            }

        val categoriesLabel = selected.map { it.category.label }.distinct().joinToString(" / ")
        val sourceSummary = "本地数据库 RAG 已检索 · 命中 ${selected.size} 条实时记录（$categoriesLabel）"

        val contextForLlm = buildString {
            var usedChars = 0
            selected.forEachIndexed { idx, doc ->
                val line = "[证据${idx + 1}·${doc.category.label}] ${doc.content}"
                if (usedChars + line.length <= 750 || idx == 0) {
                    appendLine(line.take(360))
                    usedChars += line.length
                }
            }
        }.trim()

        val fallbackDirectAnswer = buildFallbackAnswer(
            selected = selected,
            wantsActivity = wantsActivity,
            wantsPricing = wantsPricing,
            wantsStats = wantsStats,
            wantsGifts = wantsGifts
        )

        return RagRetrievalResult(
            matchedDocs = selected,
            contextForLlm = contextForLlm,
            sourceSummary = sourceSummary,
            fallbackDirectAnswer = fallbackDirectAnswer
        )
    }

    private fun buildRealtimeDocuments(snapshot: SalonRagSnapshot): List<RagDocument> {
        val docs = mutableListOf<RagDocument>()
        val timeFmt = SimpleDateFormat("MM-dd HH:mm", Locale.CHINA)

        // 1. 门店实时统计切片（含今日营收、会员总数、总储值、待发赠品）
        val todayStart = Calendar.getInstance().apply {
            timeInMillis = snapshot.nowMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val todayTxs = snapshot.allTransactions.filter { it.createdAt >= todayStart && !it.reversed }
        val todayRechargeCents = todayTxs.filter { it.type == "RECHARGE" }.sumOf { it.amountCents }
        val todayOfflineCardCents = todayTxs.filter { it.type == "BUY_CARD_OFFLINE" }.sumOf { it.amountCents }
        val todayDeductCents = todayTxs.filter { it.type == "DEDUCT" || it.type == "BUY_CARD_BAL" }.sumOf { -it.amountCents }
        val todayPassUseCount = todayTxs.filter { it.type == "PASS_USE" }.sumOf { -it.passDelta }
        val totalBalanceCents = snapshot.members.sumOf { it.balanceCents }
        val totalPendingGifts = snapshot.pendingGiftsByMember.values.flatten().sumOf { it.count }

        val statsContent = "全店当前共有 ${snapshot.members.size} 位会员，" +
            "总未消费储值余额 ${SalonRepository.formatYuanFixed(totalBalanceCents)}，" +
            "待领取洗发水赠品共 $totalPendingGifts 瓶；" +
            "今日实收（储值充值 + 线下办卡）共 ${SalonRepository.formatYuanFixed(todayRechargeCents + todayOfflineCardCents)}" +
            "（其中储值充值 ${SalonRepository.formatYuan(todayRechargeCents)}，线下办卡 ${SalonRepository.formatYuan(todayOfflineCardCents)}），" +
            "今日储值扣费 ${SalonRepository.formatYuan(todayDeductCents)}，今日次卡核销共 $todayPassUseCount 次。"
        docs += RagDocument(
            id = "stats_overview",
            category = RagDocCategory.STORE_STATS,
            title = "门店实时经营统计",
            content = statsContent,
            searchText = "门店实时经营统计今日今天营收营业额实收总余额会员总数多少人一共总共流水$statsContent"
        )

        // 2. 当前上架门店活动切片（仅检索 enabled == true，下架或删除的活动立刻不可见）
        val enabledAnns = snapshot.announcements.filter { it.enabled }
        if (enabledAnns.isEmpty()) {
            docs += RagDocument(
                id = "activity_empty",
                category = RagDocCategory.ACTIVITY,
                title = "当前门店活动",
                content = "目前店里暂无上架展示的活动公告。",
                searchText = "门店活动优惠公告促销展板暂无上架"
            )
        } else {
            enabledAnns.forEach { ann ->
                val fullTitle = "${ann.title}${ann.highlightTitle}".trim()
                val bulletLine = ann.bulletPoints.lines().filter { it.isNotBlank() }.joinToString("；")
                val content = "活动「$fullTitle」（${ann.badge}）：${ann.description}" +
                    if (bulletLine.isNotBlank()) " 要点：$bulletLine" else ""
                docs += RagDocument(
                    id = "ann_${ann.id}",
                    category = RagDocCategory.ACTIVITY,
                    title = fullTitle,
                    content = content,
                    searchText = "门店活动优惠公告促销展板福利$content"
                )
            }
        }

        // 3. 次卡价目与满充赠礼切片
        val cardDesc = snapshot.templates.filter { it.enabled }.joinToString("；") { tpl ->
            "${tpl.name} ${SalonRepository.formatYuan(tpl.priceCents)} 共 ${tpl.totalCount} 次（永久有效）"
        }
        val ruleDesc = snapshot.rechargeRules.filter { it.enabled }.joinToString("；") { r ->
            "一次性充值 ${SalonRepository.formatYuan(r.minAmountCents)} 赠 ${r.giftName} 1 瓶"
        }
        val pricingContent = "永久次卡价目：${cardDesc.ifBlank { "暂无启用的次卡" }}。" +
            "储值满充赠礼：${ruleDesc.ifBlank { "暂无满充活动" }}。储值余额全店所有产品和服务通用，可直接买次卡。"
        docs += RagDocument(
            id = "pricing_rules",
            category = RagDocCategory.PRICING,
            title = "次卡价目与充送规则",
            content = pricingContent,
            searchText = "价目价格多少钱次卡套餐永久有效满充充值赠礼送洗发水$pricingContent"
        )

        // 4. 待领赠品汇总名单切片
        val memberById = snapshot.members.associateBy { it.id }
        val giftLines = snapshot.pendingGiftsByMember.entries.mapNotNull { (mid, list) ->
            val m = memberById[mid] ?: return@mapNotNull null
            val desc = list.joinToString("、") { "${it.giftName}×${it.count}" }
            "${m.name}(尾号${m.phoneTail4})待领$desc"
        }
        val giftSummaryContent = if (giftLines.isEmpty()) {
            "目前没有会员有待领取的洗发水赠品。"
        } else {
            "当前共有 ${giftLines.size} 位会员有待领取洗发水赠品：${giftLines.joinToString("；")}。"
        }
        docs += RagDocument(
            id = "pending_gifts_list",
            category = RagDocCategory.PENDING_GIFTS,
            title = "待领洗发水赠品名单",
            content = giftSummaryContent,
            searchText = "待领未领没领赠品洗发水谁有谁还名单$giftSummaryContent"
        )

        // 5. 全量会员实时档案切片（含完整电话、余额、次卡、待领赠品、最近 3 笔消费/充值记录）
        val txByMember = snapshot.allTransactions.groupBy { it.memberId }
        snapshot.members.forEach { m ->
            val passes = snapshot.passesByMember[m.id].orEmpty().filter { it.remainCount > 0 }
            val passStr = if (passes.isEmpty()) "暂无剩余次卡"
            else passes.joinToString("、") { "${it.cardName}剩${it.remainCount}/${it.totalCount}次" }

            val gifts = snapshot.pendingGiftsByMember[m.id].orEmpty()
            val giftStr = if (gifts.isEmpty()) "无待领赠品"
            else "待领" + gifts.joinToString("、") { "${it.giftName}×${it.count}" }

            val recent3 = txByMember[m.id].orEmpty().take(3).joinToString("；") { tx ->
                val amtPart = when {
                    tx.type == "PASS_USE" -> "扣${-tx.passDelta}次"
                    tx.type == "BUY_CARD_OFFLINE" -> "+${tx.passDelta}次"
                    tx.amountCents > 0 -> "+${SalonRepository.formatYuan(tx.amountCents)}"
                    tx.amountCents < 0 -> SalonRepository.formatYuan(tx.amountCents)
                    else -> tx.note
                }
                "${timeFmt.format(Date(tx.createdAt))}${tx.typeLabel}($amtPart)"
            }

            val mName = SalonRepository.displayName(m)
            val mPhone = SalonRepository.displayPhone(m.phone)
            val tailNote = if (m.phoneTail4.isNotBlank()) "（尾号 ${m.phoneTail4}）" else ""
            val content = "会员「$mName」，手机号 $mPhone$tailNote，" +
                "储值余额 ${SalonRepository.formatYuanFixed(m.balanceCents)}，" +
                "次卡：$passStr，$giftStr" +
                if (recent3.isNotBlank()) "，近期记录：$recent3。" else "，暂无消费记录。"

            docs += RagDocument(
                id = "member_${m.id}",
                category = RagDocCategory.MEMBER,
                title = m.name,
                content = content,
                searchText = "$mName $mPhone ${m.phoneTail4} $content",
                pinyinName = if (m.name.isNotBlank()) PinyinPhonemeHelper.toPlainPinyin(m.name) else "",
                phone = m.phone,
                phoneTail4 = m.phoneTail4
            )
        }

        return docs
    }

    private fun buildFallbackAnswer(
        selected: List<RagDocument>,
        wantsActivity: Boolean,
        wantsPricing: Boolean,
        wantsStats: Boolean,
        wantsGifts: Boolean
    ): String {
        if (selected.isEmpty()) {
            return "本地数据库中暂未查到相关记录，请换一种说法或先在页面添加会员与活动。"
        }
        val primary = when {
            selected.first().category == RagDocCategory.MEMBER -> selected.take(2)
            wantsActivity -> selected.filter { it.category == RagDocCategory.ACTIVITY }.ifEmpty { selected.take(2) }
            wantsPricing -> selected.filter { it.category == RagDocCategory.PRICING }.ifEmpty { selected.take(2) }
            wantsGifts -> selected.filter { it.category == RagDocCategory.PENDING_GIFTS }.ifEmpty { selected.take(2) }
            wantsStats -> selected.filter { it.category == RagDocCategory.STORE_STATS }.ifEmpty { selected.take(2) }
            else -> selected.take(2)
        }
        return primary.joinToString("\n") { it.content }
    }

    private fun containsAny(text: String, keywords: List<String>): Boolean =
        keywords.any { text.contains(it) }

    private fun extractBigrams(text: String): Set<String> {
        val clean = text.replace(Regex("[^\\u4e00-\\u9fa5a-zA-Z0-9]"), "")
        if (clean.length <= 1) return if (clean.isEmpty()) emptySet() else setOf(clean)
        val set = LinkedHashSet<String>()
        for (i in 0 until clean.length - 1) {
            set.add(clean.substring(i, i + 2))
        }
        return set
    }
}
