package com.zhifang.salon

import com.zhifang.salon.data.db.*
import com.zhifang.salon.voice.CommandParser
import com.zhifang.salon.voice.LocalSalonRagEngine
import com.zhifang.salon.voice.PinyinPhonemeHelper
import com.zhifang.salon.voice.RagDocCategory
import com.zhifang.salon.voice.SalonRagSnapshot
import com.zhifang.salon.voice.VoiceActionPayload
import org.junit.Assert.*
import org.junit.Test

class CommandParserTest {

    private val members = listOf(
        MemberEntity(id = 1, name = "王强", phone = "13812348832", phoneTail4 = "8832", balanceCents = 42000L),
        MemberEntity(id = 2, name = "张伟", phone = "13912345219", phoneTail4 = "5219", balanceCents = 15000L),
        MemberEntity(id = 3, name = "李明", phone = "13712343046", phoneTail4 = "3046", balanceCents = 68000L)
    )

    private val templates = listOf(
        CardTemplateEntity(id = 10, code = "male_cut", name = "男发卡", priceCents = 10000L, totalCount = 8),
        CardTemplateEntity(id = 11, code = "dye_cut", name = "男士染发+剪发卡", priceCents = 30000L, totalCount = 11),
        CardTemplateEntity(id = 12, code = "wash", name = "洗发卡", priceCents = 10000L, totalCount = 12)
    )

    private val rules = listOf(
        RechargeRuleEntity(id = 1, minAmountCents = 30000L, giftName = "58元洗发水", giftValueYuan = 58, shortLabel = "充300送58洗发水"),
        RechargeRuleEntity(id = 2, minAmountCents = 50000L, giftName = "128元洗发水", giftValueYuan = 128, shortLabel = "充500送128洗发水")
    )

    private val passes = mapOf(
        1L to listOf(MemberPassEntity(id = 100, memberId = 1, templateId = 10, cardName = "男发卡", remainCount = 5, totalCount = 8))
    )

    private val gifts = mapOf(
        2L to listOf(GiftRecordEntity(id = 200, memberId = 2, giftName = "58元洗发水", count = 1, claimed = false))
    )

    @Test
    fun kwsPhonemeGenerationMatchesWenetSpeechFormat() {
        val line = PinyinPhonemeHelper.toKwsKeywordLine("小芳小芳")
        assertTrue(line.endsWith("@小芳小芳"))
        assertTrue(line.contains("x iǎo"))
        assertTrue(line.contains("f āng"))
    }

    @Test
    fun parseRechargeWithChineseNumberAndAutoGift() {
        val cmd = CommandParser.parse(
            rawSpeech = "小芳小芳，帮王强充五百块",
            wakeWord = "小芳小芳",
            activeMember = members[0],
            allMembers = members,
            templates = templates,
            rechargeRules = rules,
            passesByMember = passes,
            pendingGiftsByMember = gifts
        )
        assertNotNull(cmd)
        val payload = cmd!!.payload as VoiceActionPayload.Recharge
        assertEquals(1L, payload.memberId)
        assertEquals(50000L, payload.amountCents)
        assertTrue(cmd.detailBanner.contains("128元洗发水"))
    }

    @Test
    fun parseQueryByTailNumberAndHomophoneFallback() {
        val byTail = CommandParser.parse(
            rawSpeech = "查一下尾号5219的余额",
            wakeWord = "小芳小芳",
            activeMember = members[0],
            allMembers = members,
            templates = templates,
            rechargeRules = rules,
            passesByMember = passes,
            pendingGiftsByMember = gifts
        )
        assertNotNull(byTail)
        assertEquals(2L, byTail!!.memberId)
        assertTrue(byTail.isReadOnlyQuery)

        val byHomophone = CommandParser.parse(
            rawSpeech = "给张威剪发扣四十块",
            wakeWord = "小芳小芳",
            activeMember = null,
            allMembers = members,
            templates = templates,
            rechargeRules = rules,
            passesByMember = passes,
            pendingGiftsByMember = gifts
        )
        assertNotNull(byHomophone)
        val deduct = byHomophone!!.payload as VoiceActionPayload.Deduct
        assertEquals(2L, deduct.memberId)
        assertEquals(4000L, deduct.amountCents)
    }

    @Test
    fun parsePassUseForFixedCard() {
        val cmd = CommandParser.parse(
            rawSpeech = "给王强男发卡扣一次",
            wakeWord = "小芳小芳",
            activeMember = members[0],
            allMembers = members,
            templates = templates,
            rechargeRules = rules,
            passesByMember = passes,
            pendingGiftsByMember = gifts
        )
        assertNotNull(cmd)
        val use = cmd!!.payload as VoiceActionPayload.UsePass
        assertEquals(1L, use.memberId)
        assertEquals(10L, use.templateId)
        assertEquals(1, use.count)
        assertEquals("4次", cmd.equationRight)
    }

    @Test
    fun storeWideQuestionsRouteToRagAndRespectEnabledActivities() {
        // 问活动时不应被 CommandParser 误判为当前选中会员查询
        val shouldRouteToRag = CommandParser.parse(
            rawSpeech = "现在店里有什么活动",
            wakeWord = "小芳小芳",
            activeMember = members[0],
            allMembers = members,
            templates = templates,
            rechargeRules = rules,
            passesByMember = passes,
            pendingGiftsByMember = gifts
        )
        assertNull(shouldRouteToRag)

        val anns = listOf(
            AnnouncementEntity(
                id = 1,
                badge = "限时活动",
                title = "春节烫染",
                highlightTitle = "八折特惠",
                description = "全场烫染满200减40",
                bulletPoints = "烫发立减\n染发立减",
                enabled = true
            ),
            AnnouncementEntity(
                id = 2,
                badge = "已结束",
                title = "双十一活动",
                highlightTitle = "已下架",
                description = "旧活动不应对外回答",
                bulletPoints = "",
                enabled = false
            )
        )
        val snapshot = SalonRagSnapshot(
            members = members,
            passesByMember = passes,
            pendingGiftsByMember = gifts,
            templates = templates,
            rechargeRules = rules,
            announcements = anns,
            allTransactions = emptyList()
        )
        val res = LocalSalonRagEngine.retrieve("店里现在有什么活动", "小芳小芳", snapshot)
        assertTrue(res.contextForLlm.contains("春节烫染八折特惠"))
        assertFalse(res.contextForLlm.contains("双十一活动"))
        assertTrue(res.fallbackDirectAnswer.contains("春节烫染八折特惠"))
    }

    @Test
    fun ragRetrievesMembersBeyond15AndStats() {
        val manyMembers = (1..25).map { idx ->
            MemberEntity(
                id = idx.toLong(),
                name = if (idx == 22) "赵敏" else "顾客$idx",
                phone = "1380000${(1000 + idx)}",
                phoneTail4 = (1000 + idx).toString(),
                balanceCents = idx * 10000L
            )
        }
        val snapshot = SalonRagSnapshot(
            members = manyMembers,
            passesByMember = emptyMap(),
            pendingGiftsByMember = emptyMap(),
            templates = templates,
            rechargeRules = rules,
            announcements = emptyList(),
            allTransactions = emptyList()
        )
        val res = LocalSalonRagEngine.retrieve("查一下赵敏最近情况", "小芳小芳", snapshot)
        assertTrue(res.matchedDocs.any { it.category == RagDocCategory.MEMBER && it.title == "赵敏" })
        assertTrue(res.contextForLlm.contains("13800001022"))
        assertTrue(res.contextForLlm.contains("¥2200.00"))
    }

    @Test
    fun partialMemberWithoutNameOrPhoneDoesNotFalseMatch() {
        val partialMembers = listOf(
            MemberEntity(id = 101, name = "", phone = "13688889999", phoneTail4 = "9999", balanceCents = 30000L),
            MemberEntity(id = 102, name = "刘大叔", phone = "", phoneTail4 = "", balanceCents = 12000L)
        )
        // 查“刘大叔”不能因为第1个会员 name="" 而误命中 id=101
        val byName = CommandParser.parse(
            rawSpeech = "查一下刘大叔的余额",
            wakeWord = "小芳小芳",
            activeMember = null,
            allMembers = partialMembers,
            templates = templates,
            rechargeRules = rules,
            passesByMember = emptyMap(),
            pendingGiftsByMember = emptyMap()
        )
        assertNotNull(byName)
        assertEquals(102L, byName!!.memberId)

        // 查尾号 9999 能准确命中仅有手机号的会员 id=101
        val byTail = CommandParser.parse(
            rawSpeech = "查一下尾号9999的余额",
            wakeWord = "小芳小芳",
            activeMember = null,
            allMembers = partialMembers,
            templates = templates,
            rechargeRules = rules,
            passesByMember = emptyMap(),
            pendingGiftsByMember = emptyMap()
        )
        assertNotNull(byTail)
        assertEquals(101L, byTail!!.memberId)
    }
}
