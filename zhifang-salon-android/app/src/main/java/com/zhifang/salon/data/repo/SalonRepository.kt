package com.zhifang.salon.data.repo

import androidx.room.withTransaction
import com.zhifang.salon.data.db.*
import kotlinx.coroutines.flow.Flow

/** 供「给顾客看」确认屏使用的最近一笔变动摘要 */
data class CustomerReceiptSummary(
    val memberId: Long,
    val memberName: String,
    val memberPhone: String,
    val subject: String,
    val leftLabel: String,
    val leftVal: String,
    val operator: String,
    val midLabel: String,
    val midVal: String,
    val rightLabel: String,
    val rightVal: String,
    val timestampMillis: Long = System.currentTimeMillis()
)

class SalonRepository(private val db: SalonDatabase) {
    private val dao = db.salonDao()

    fun observeAllMembers(): Flow<List<MemberEntity>> = dao.observeAllMembers()
    fun observeMemberById(id: Long): Flow<MemberEntity?> = dao.observeMemberById(id)
    fun observeMemberPasses(memberId: Long): Flow<List<MemberPassEntity>> = dao.observeMemberPasses(memberId)
    fun observeAllMemberPasses(): Flow<List<MemberPassEntity>> = dao.observeAllMemberPasses()
    fun observeMemberGifts(memberId: Long): Flow<List<GiftRecordEntity>> = dao.observeMemberGifts(memberId)
    fun observeAllPendingGifts(): Flow<List<GiftRecordEntity>> = dao.observeAllPendingGifts()
    fun observeMemberTransactions(memberId: Long): Flow<List<TransactionEntity>> = dao.observeMemberTransactions(memberId)
    fun observeRecentTransactions(): Flow<List<TransactionEntity>> = dao.observeRecentTransactions()
    fun observeTransactionsSince(sinceMillis: Long): Flow<List<TransactionEntity>> = dao.observeTransactionsSince(sinceMillis)
    fun observeCardTemplates(): Flow<List<CardTemplateEntity>> = dao.observeCardTemplates()
    fun observeRechargeRules(): Flow<List<RechargeRuleEntity>> = dao.observeRechargeRules()
    fun observeEnabledAnnouncements(): Flow<List<AnnouncementEntity>> = dao.observeEnabledAnnouncements()
    fun observeAllAnnouncements(): Flow<List<AnnouncementEntity>> = dao.observeAllAnnouncements()

    suspend fun searchMembers(keyword: String): List<MemberEntity> {
        val kw = keyword.trim()
        if (kw.isEmpty()) return emptyList()
        return dao.searchMembers(kw)
    }

    suspend fun getAllMembersOnce(): List<MemberEntity> = dao.getAllMembersOnce()
    suspend fun getMemberPassesOnce(memberId: Long): List<MemberPassEntity> = dao.getMemberPassesOnce(memberId)
    suspend fun getAllMemberPassesOnce(): List<MemberPassEntity> = dao.getAllMemberPassesOnce()
    suspend fun getAllPendingGiftsOnce(): List<GiftRecordEntity> = dao.getAllGiftsOnce().filter { !it.claimed }
    suspend fun getMemberById(memberId: Long): MemberEntity? = dao.getMemberById(memberId)
    suspend fun getAllCardTemplatesOnce(): List<CardTemplateEntity> = dao.getAllCardTemplatesOnce()
    suspend fun getAllRechargeRulesOnce(): List<RechargeRuleEntity> = dao.getAllRechargeRulesOnce()
    suspend fun getAllAnnouncementsOnce(): List<AnnouncementEntity> = dao.getAllAnnouncementsOnce()
    suspend fun getAllTransactionsOnce(): List<TransactionEntity> = dao.getAllTransactionsOnce()

    /** 首次启动预置：3 种永久次卡 + 2 档满充送洗发水 + 3 条门店展板公告（均使用固定 syncUuid 与极小时间戳，多设备首次同步不重复不覆盖） */
    suspend fun ensureSeedDefaults() {
        db.withTransaction {
            if (dao.getAllCardTemplatesOnce().isEmpty()) {
                dao.insertCardTemplate(
                    CardTemplateEntity(
                        code = "male_cut",
                        name = "男发卡",
                        priceCents = 10000L,
                        totalCount = 8,
                        subtitle = "折合仅 12.5 元 / 次 · 日常精剪首选",
                        sortOrder = 1,
                        syncUuid = "tpl_male_cut",
                        updatedAt = 1L
                    )
                )
                dao.insertCardTemplate(
                    CardTemplateEntity(
                        code = "dye_cut",
                        name = "男士染发+剪发卡",
                        priceCents = 30000L,
                        totalCount = 11,
                        subtitle = "折合仅 27.3 元 / 次 · 染剪全包更省心",
                        sortOrder = 2,
                        syncUuid = "tpl_dye_cut",
                        updatedAt = 1L
                    )
                )
                dao.insertCardTemplate(
                    CardTemplateEntity(
                        code = "wash",
                        name = "洗发卡",
                        priceCents = 10000L,
                        totalCount = 12,
                        subtitle = "折合仅 8.3 元 / 次 · 随时享受舒缓洗护",
                        sortOrder = 3,
                        syncUuid = "tpl_wash",
                        updatedAt = 1L
                    )
                )
            }

            if (dao.getAllRechargeRulesOnce().isEmpty()) {
                dao.insertRechargeRule(
                    RechargeRuleEntity(
                        minAmountCents = 30000L,
                        giftName = "58元洗发水",
                        giftValueYuan = 58,
                        shortLabel = "充300送58洗发水",
                        sortOrder = 1,
                        syncUuid = "rule_30000",
                        updatedAt = 1L
                    )
                )
                dao.insertRechargeRule(
                    RechargeRuleEntity(
                        minAmountCents = 50000L,
                        giftName = "128元洗发水",
                        giftValueYuan = 128,
                        shortLabel = "充500送128洗发水",
                        sortOrder = 2,
                        syncUuid = "rule_50000",
                        updatedAt = 1L
                    )
                )
            }

            if (dao.getAllAnnouncementsOnce().isEmpty()) {
                dao.insertAnnouncement(
                    AnnouncementEntity(
                        badge = "冬日限时 · 门店主推活动",
                        title = "储值满充",
                        highlightTitle = "立赠精选洗发水",
                        description = "一次性充值 300 元赠价值 58 元洗发水 1 瓶，一次性充值 500 元赠价值 128 元洗发水 1 瓶。储值余额本金全额到账，全店所有项目及办次卡均可通用。",
                        bulletPoints = "充 300 元 → 实到 ¥300 + 赠 58 元洗发水\n充 500 元 → 实到 ¥500 + 赠 128 元洗发水\n储值余额可直接抵扣办理店内全部永久次卡",
                        sortOrder = 1,
                        syncUuid = "ann_seed_1",
                        updatedAt = 1L
                    )
                )
                dao.insertAnnouncement(
                    AnnouncementEntity(
                        badge = "超值次卡 · 永不过期承诺",
                        title = "三种常用次卡",
                        highlightTitle = "永久有效更划算",
                        description = "专为老顾客打造的三大高频次卡：男发卡 100 元 8 次、男士染发+剪发卡 300 元 11 次、洗发卡 100 元 12 次，不限使用期限，每次核销清晰留档。",
                        bulletPoints = "男发卡：100 元 / 8 次（约 12.5 元/次）\n男士染发+剪发卡：300 元 / 11 次（约 27.3 元/次）\n洗发卡：100 元 / 12 次（约 8.3 元/次）",
                        sortOrder = 2,
                        syncUuid = "ann_seed_2",
                        updatedAt = 1L
                    )
                )
                dao.insertAnnouncement(
                    AnnouncementEntity(
                        badge = "门店公告 · 志芳发艺",
                        title = "营业时间与",
                        highlightTitle = "预约温馨提示",
                        description = "每日营业时间 09:00 — 21:00，周末及节假日正常营业。老会员到店报手机尾号 4 位即可快速核销次卡或查询储值余额，欢迎光临！",
                        bulletPoints = "报手机后 4 位秒查余额与次卡余次\n每次消费可现场确认大字账单凭条\n赠品洗发水可当场领取或留存到店随时领",
                        sortOrder = 3,
                        syncUuid = "ann_seed_3",
                        updatedAt = 1L
                    )
                )
            }
        }
    }

    /** 新建会员（支持仅填姓名或仅填手机号建档，同时支持录入初始储值余额与各永久次卡初始余次） */
    suspend fun createMember(
        name: String,
        phone: String,
        initialBalanceCents: Long = 0L,
        initialPasses: Map<Long, Int> = emptyMap()
    ): Result<MemberEntity> {
        val cleanName = name.trim()
        val cleanPhone = phone.trim().replace(" ", "")
        if (cleanName.isEmpty() && cleanPhone.isEmpty()) {
            return Result.failure(IllegalArgumentException("顾客姓名和手机号请至少填写一项"))
        }
        if (cleanPhone.isNotEmpty() && cleanPhone.length < 4) {
            return Result.failure(IllegalArgumentException("若填写手机号，请至少输入 4 位数字"))
        }

        return runCatching {
            db.withTransaction {
                if (cleanPhone.isNotEmpty()) {
                    val existing = dao.getMemberByPhone(cleanPhone)
                    if (existing != null) {
                        throw IllegalStateException("手机号 $cleanPhone 已存在会员：${displayName(existing)}")
                    }
                }
                val now = System.currentTimeMillis()
                val tail4 = if (cleanPhone.isNotEmpty()) cleanPhone.takeLast(4) else ""
                val displayNameSnapshot = cleanName.ifEmpty { "尾号$tail4" }
                val newId = dao.insertMember(
                    MemberEntity(
                        name = cleanName,
                        phone = cleanPhone,
                        phoneTail4 = tail4,
                        balanceCents = initialBalanceCents.coerceAtLeast(0L),
                        createdAt = now,
                        updatedAt = now
                    )
                )
                if (initialBalanceCents > 0L) {
                    dao.insertTransaction(
                        TransactionEntity(
                            memberId = newId,
                            memberNameSnapshot = displayNameSnapshot,
                            memberTailSnapshot = tail4,
                            type = "RECHARGE",
                            typeLabel = "建档初始储值",
                            amountCents = initialBalanceCents,
                            balanceBeforeCents = 0L,
                            balanceAfterCents = initialBalanceCents,
                            note = "新会员建档初始余额",
                            createdAt = now
                        )
                    )
                }
                // 写入初始各永久次卡余次（建档老会员录入，不计入当日现金实收）
                initialPasses.forEach { (templateId, count) ->
                    if (count > 0) {
                        val tpl = dao.getCardTemplateById(templateId) ?: return@forEach
                        val total = maxOf(count, tpl.totalCount)
                        val passId = dao.insertMemberPass(
                            MemberPassEntity(
                                memberId = newId,
                                templateId = tpl.id,
                                cardName = tpl.name,
                                remainCount = count,
                                totalCount = total,
                                updatedAt = now
                            )
                        )
                        dao.insertTransaction(
                            TransactionEntity(
                                memberId = newId,
                                memberNameSnapshot = displayNameSnapshot,
                                memberTailSnapshot = tail4,
                                type = "BUY_CARD_OFFLINE",
                                typeLabel = "建档初始次卡",
                                amountCents = 0L,
                                passDelta = count,
                                passId = passId,
                                balanceBeforeCents = initialBalanceCents.coerceAtLeast(0L),
                                balanceAfterCents = initialBalanceCents.coerceAtLeast(0L),
                                note = "建档录入 ${tpl.name} 初始余次 $count 次",
                                createdAt = now
                            )
                        )
                    }
                }
                dao.getMemberById(newId)!!
            }
        }
    }

    /** 修改会员姓名与手机号（至少保留一项，非空手机号防重号，同步更新尾号并保持列表顺序稳定） */
    suspend fun updateMemberProfile(
        memberId: Long,
        name: String,
        phone: String
    ): Result<MemberEntity> {
        val cleanName = name.trim()
        val cleanPhone = phone.trim().replace(" ", "")
        if (cleanName.isEmpty() && cleanPhone.isEmpty()) {
            return Result.failure(IllegalArgumentException("顾客姓名和手机号请至少填写一项"))
        }
        if (cleanPhone.isNotEmpty() && cleanPhone.length < 4) {
            return Result.failure(IllegalArgumentException("若填写手机号，请至少输入 4 位数字"))
        }

        return runCatching {
            db.withTransaction {
                val member = dao.getMemberById(memberId) ?: throw IllegalStateException("会员不存在")
                if (cleanPhone.isNotEmpty()) {
                    val existing = dao.getMemberByPhone(cleanPhone)
                    if (existing != null && existing.id != memberId) {
                        throw IllegalStateException("手机号 $cleanPhone 已被会员「${displayName(existing)}」使用")
                    }
                }
                val updated = member.copy(
                    name = cleanName,
                    phone = cleanPhone,
                    phoneTail4 = if (cleanPhone.isNotEmpty()) cleanPhone.takeLast(4) else "",
                    updatedAt = System.currentTimeMillis()
                )
                dao.updateMember(updated)
                updated
            }
        }
    }

    /** 彻底从本地 SQLite 数据库删除会员及其全部关联次卡、赠品与交易流水，并写入同步墓碑防止多设备复活 */
    suspend fun deleteMemberCascade(memberId: Long): Result<String> {
        return runCatching {
            db.withTransaction {
                val member = dao.getMemberById(memberId) ?: throw IllegalStateException("会员不存在或已被删除")
                val now = System.currentTimeMillis()
                if (member.syncUuid.isNotBlank()) {
                    dao.insertTombstone(SyncTombstoneEntity("members", member.syncUuid, now))
                }
                dao.deleteTransactionsByMember(memberId)
                dao.deleteGiftsByMember(memberId)
                dao.deletePassesByMember(memberId)
                dao.deleteMemberById(memberId)
                "已从本地数据库彻底删除会员「${displayName(member)}」"
            }
        }
    }

    /** 永久次卡核销扣次（固定项目，无需手填备注） */
    suspend fun usePass(memberId: Long, templateId: Long, count: Int): Result<CustomerReceiptSummary> {
        if (count <= 0) return Result.failure(IllegalArgumentException("核销次数必须大于 0"))
        return runCatching {
            db.withTransaction {
                val member = dao.getMemberById(memberId) ?: throw IllegalStateException("会员不存在")
                val pass = dao.getMemberPassByTemplate(memberId, templateId)
                    ?: throw IllegalStateException("该会员尚未办理此次卡")
                if (pass.remainCount < count) {
                    throw IllegalStateException("${pass.cardName} 剩余仅 ${pass.remainCount} 次，不足扣减")
                }
                val now = System.currentTimeMillis()
                val before = pass.remainCount
                val after = before - count
                dao.updatePassAndMember(pass.copy(remainCount = after, updatedAt = now), member.copy(updatedAt = now))
                dao.insertTransaction(
                    TransactionEntity(
                        memberId = member.id,
                        memberNameSnapshot = member.name,
                        memberTailSnapshot = member.phoneTail4,
                        type = "PASS_USE",
                        typeLabel = "${pass.cardName}核销",
                        passDelta = -count,
                        passId = pass.id,
                        balanceBeforeCents = member.balanceCents,
                        balanceAfterCents = member.balanceCents,
                        note = "固定次卡项目",
                        createdAt = now
                    )
                )
                CustomerReceiptSummary(
                    memberId = member.id,
                    memberName = member.name,
                    memberPhone = maskPhone(member.phone),
                    subject = "${pass.cardName} · 核销扣次",
                    leftLabel = "原剩余",
                    leftVal = "$before 次",
                    operator = "−",
                    midLabel = "本次",
                    midVal = "$count 次",
                    rightLabel = "核销后结余",
                    rightVal = "$after 次",
                    timestampMillis = now
                )
            }
        }
    }

    /** 会员储值充值（支持固定充300/500档位与自定义金额，达到满充门槛自动登记待领洗发水） */
    suspend fun rechargeBalance(
        memberId: Long,
        amountCents: Long,
        autoMatchGift: Boolean = true,
        customNote: String = ""
    ): Result<CustomerReceiptSummary> {
        if (amountCents <= 0L) return Result.failure(IllegalArgumentException("储值金额必须大于 0"))
        return runCatching {
            db.withTransaction {
                val member = dao.getMemberById(memberId) ?: throw IllegalStateException("会员不存在")
                val now = System.currentTimeMillis()
                val before = member.balanceCents
                val after = before + amountCents
                dao.updateMember(member.copy(balanceCents = after, updatedAt = now))

                val matchedGift = if (autoMatchGift) {
                    dao.getAllRechargeRulesOnce()
                        .filter { it.enabled && amountCents >= it.minAmountCents }
                        .maxByOrNull { it.minAmountCents }
                } else null

                val noteText = buildString {
                    if (customNote.isNotBlank()) append(customNote)
                    else append("微信收款储值")
                    if (matchedGift != null) append(" · 赠${matchedGift.giftName}")
                }

                val txId = dao.insertTransaction(
                    TransactionEntity(
                        memberId = member.id,
                        memberNameSnapshot = member.name,
                        memberTailSnapshot = member.phoneTail4,
                        type = "RECHARGE",
                        typeLabel = "储值充值",
                        amountCents = amountCents,
                        balanceBeforeCents = before,
                        balanceAfterCents = after,
                        note = noteText,
                        createdAt = now
                    )
                )

                if (matchedGift != null) {
                    dao.insertGift(
                        GiftRecordEntity(
                            memberId = member.id,
                            txId = txId,
                            giftName = matchedGift.giftName,
                            count = 1,
                            claimed = false,
                            createdAt = now
                        )
                    )
                }

                CustomerReceiptSummary(
                    memberId = member.id,
                    memberName = member.name,
                    memberPhone = maskPhone(member.phone),
                    subject = if (matchedGift != null) "会员储值充值（赠 ${matchedGift.giftName} ×1）" else "会员储值充值",
                    leftLabel = "原余额",
                    leftVal = formatYuan(before),
                    operator = "+",
                    midLabel = "本次充值",
                    midVal = formatYuan(amountCents),
                    rightLabel = "充值后结余",
                    rightVal = formatYuan(after),
                    timestampMillis = now
                )
            }
        }
    }

    /** 储值余额自定义扣费 */
    suspend fun deductBalance(memberId: Long, amountCents: Long, note: String): Result<CustomerReceiptSummary> {
        if (amountCents <= 0L) return Result.failure(IllegalArgumentException("扣费金额必须大于 0"))
        return runCatching {
            db.withTransaction {
                val member = dao.getMemberById(memberId) ?: throw IllegalStateException("会员不存在")
                if (member.balanceCents < amountCents) {
                    throw IllegalStateException("当前储值余额不足（仅剩 ${formatYuan(member.balanceCents)}）")
                }
                val now = System.currentTimeMillis()
                val before = member.balanceCents
                val after = before - amountCents
                dao.updateMember(member.copy(balanceCents = after, updatedAt = now))
                val cleanNote = note.trim().ifEmpty { "门店消费" }
                dao.insertTransaction(
                    TransactionEntity(
                        memberId = member.id,
                        memberNameSnapshot = member.name,
                        memberTailSnapshot = member.phoneTail4,
                        type = "DEDUCT",
                        typeLabel = "储值扣费",
                        amountCents = -amountCents,
                        balanceBeforeCents = before,
                        balanceAfterCents = after,
                        note = cleanNote,
                        createdAt = now
                    )
                )
                CustomerReceiptSummary(
                    memberId = member.id,
                    memberName = member.name,
                    memberPhone = maskPhone(member.phone),
                    subject = "储值余额扣费（$cleanNote）",
                    leftLabel = "原余额",
                    leftVal = formatYuan(before),
                    operator = "−",
                    midLabel = "本次扣费",
                    midVal = formatYuan(amountCents),
                    rightLabel = "剩余余额",
                    rightVal = formatYuan(after),
                    timestampMillis = now
                )
            }
        }
    }

    /** 办理永久次卡（支持从储值余额扣款，或线下收款直接开卡） */
    suspend fun buyPassCard(
        memberId: Long,
        templateId: Long,
        payWithBalance: Boolean
    ): Result<CustomerReceiptSummary> {
        return runCatching {
            db.withTransaction {
                val member = dao.getMemberById(memberId) ?: throw IllegalStateException("会员不存在")
                val tpl = dao.getCardTemplateById(templateId) ?: throw IllegalStateException("次卡套餐不存在")
                val now = System.currentTimeMillis()
                val beforeBal = member.balanceCents
                val afterBal = if (payWithBalance) {
                    if (beforeBal < tpl.priceCents) {
                        throw IllegalStateException("储值余额不足，无法抵扣 ${formatYuan(tpl.priceCents)}")
                    }
                    beforeBal - tpl.priceCents
                } else beforeBal

                dao.updateMember(member.copy(balanceCents = afterBal, updatedAt = now))

                val existingPass = dao.getMemberPassByTemplate(memberId, tpl.id)
                val beforeCount = existingPass?.remainCount ?: 0
                val afterCount = beforeCount + tpl.totalCount
                val passId = if (existingPass != null) {
                    dao.updateMemberPass(
                        existingPass.copy(
                            cardName = tpl.name,
                            remainCount = afterCount,
                            totalCount = existingPass.totalCount + tpl.totalCount,
                            updatedAt = now
                        )
                    )
                    existingPass.id
                } else {
                    dao.insertMemberPass(
                        MemberPassEntity(
                            memberId = member.id,
                            templateId = tpl.id,
                            cardName = tpl.name,
                            remainCount = tpl.totalCount,
                            totalCount = tpl.totalCount,
                            updatedAt = now
                        )
                    )
                }

                dao.insertTransaction(
                    TransactionEntity(
                        memberId = member.id,
                        memberNameSnapshot = member.name,
                        memberTailSnapshot = member.phoneTail4,
                        type = if (payWithBalance) "BUY_CARD_BAL" else "BUY_CARD_OFFLINE",
                        typeLabel = if (payWithBalance) "余额办次卡" else "线下办次卡",
                        amountCents = if (payWithBalance) -tpl.priceCents else tpl.priceCents,
                        passDelta = tpl.totalCount,
                        passId = passId,
                        balanceBeforeCents = beforeBal,
                        balanceAfterCents = afterBal,
                        note = "${tpl.name}（永久有效 · ${if (payWithBalance) "余额抵扣" else "线下微信收款"}）",
                        createdAt = now
                    )
                )

                CustomerReceiptSummary(
                    memberId = member.id,
                    memberName = member.name,
                    memberPhone = maskPhone(member.phone),
                    subject = "办理永久次卡 · ${tpl.name}（${if (payWithBalance) "储值余额支付" else "线下收款"}）",
                    leftLabel = "原余次",
                    leftVal = "$beforeCount 次",
                    operator = "+",
                    midLabel = "新办次数",
                    midVal = "${tpl.totalCount} 次",
                    rightLabel = "现有余次",
                    rightVal = "$afterCount 次",
                    timestampMillis = now
                )
            }
        }
    }

    /** 核销待领取洗发水赠品 */
    suspend fun claimGift(giftId: Long): Result<String> {
        return runCatching {
            db.withTransaction {
                val gift = dao.getGiftById(giftId) ?: throw IllegalStateException("赠品记录不存在")
                if (gift.claimed) throw IllegalStateException("该赠品已核销领取")
                val member = dao.getMemberById(gift.memberId) ?: throw IllegalStateException("会员不存在")
                val now = System.currentTimeMillis()
                dao.updateGift(gift.copy(claimed = true, claimedAt = now, updatedAt = now))
                dao.insertTransaction(
                    TransactionEntity(
                        memberId = member.id,
                        memberNameSnapshot = member.name,
                        memberTailSnapshot = member.phoneTail4,
                        type = "GIFT_CLAIM",
                        typeLabel = "赠品核销",
                        balanceBeforeCents = member.balanceCents,
                        balanceAfterCents = member.balanceCents,
                        note = "已领取 ${gift.giftName} ×${gift.count}",
                        createdAt = now
                    )
                )
                "已核销 ${member.name} 的「${gift.giftName}」"
            }
        }
    }

    /** 错账一键冲正（退回金额或次数并追加冲正留痕记录） */
    suspend fun reverseTransaction(txId: Long): Result<String> {
        return runCatching {
            db.withTransaction {
                val tx = dao.getTransactionById(txId) ?: throw IllegalStateException("流水不存在")
                if (tx.reversed) throw IllegalStateException("该笔记录已经冲正过")
                if (tx.type == "REVERSE" || tx.type == "GIFT_CLAIM") {
                    throw IllegalStateException("该类型记录不支持冲正")
                }
                val member = dao.getMemberById(tx.memberId) ?: throw IllegalStateException("会员不存在")
                val now = System.currentTimeMillis()
                var newBal = member.balanceCents

                when (tx.type) {
                    "PASS_USE" -> {
                        val pid = tx.passId ?: throw IllegalStateException("找不到关联次卡")
                        val pass = dao.getMemberPassById(pid) ?: throw IllegalStateException("次卡不存在")
                        dao.updateMemberPass(pass.copy(remainCount = pass.remainCount + (-tx.passDelta), updatedAt = now))
                    }
                    "DEDUCT" -> {
                        newBal += (-tx.amountCents)
                    }
                    "RECHARGE" -> {
                        newBal = (newBal - tx.amountCents).coerceAtLeast(0L)
                    }
                    "BUY_CARD_BAL" -> {
                        newBal += (-tx.amountCents)
                        tx.passId?.let { pid ->
                            dao.getMemberPassById(pid)?.let { pass ->
                                dao.updateMemberPass(
                                    pass.copy(
                                        remainCount = (pass.remainCount - tx.passDelta).coerceAtLeast(0),
                                        totalCount = (pass.totalCount - tx.passDelta).coerceAtLeast(0),
                                        updatedAt = now
                                    )
                                )
                            }
                        }
                    }
                    "BUY_CARD_OFFLINE" -> {
                        tx.passId?.let { pid ->
                            dao.getMemberPassById(pid)?.let { pass ->
                                dao.updateMemberPass(
                                    pass.copy(
                                        remainCount = (pass.remainCount - tx.passDelta).coerceAtLeast(0),
                                        totalCount = (pass.totalCount - tx.passDelta).coerceAtLeast(0),
                                        updatedAt = now
                                    )
                                )
                            }
                        }
                    }
                }

                dao.updateMember(member.copy(balanceCents = newBal, updatedAt = now))
                dao.updateTransaction(tx.copy(reversed = true, updatedAt = now))
                dao.insertTransaction(
                    TransactionEntity(
                        memberId = member.id,
                        memberNameSnapshot = member.name,
                        memberTailSnapshot = member.phoneTail4,
                        type = "REVERSE",
                        typeLabel = "错账冲正",
                        amountCents = -tx.amountCents,
                        passDelta = -tx.passDelta,
                        passId = tx.passId,
                        balanceBeforeCents = member.balanceCents,
                        balanceAfterCents = newBal,
                        note = "撤销：${tx.typeLabel}（${tx.note}）",
                        reversed = true,
                        refTxId = tx.id,
                        createdAt = now
                    )
                )
                "已冲正「${tx.typeLabel}」并自动退回账户"
            }
        }
    }

    // ===== 规则与公告管理 =====
    suspend fun saveCardTemplate(tpl: CardTemplateEntity) {
        val stamped = tpl.copy(updatedAt = System.currentTimeMillis())
        if (stamped.id == 0L) dao.insertCardTemplate(stamped) else dao.updateCardTemplate(stamped)
    }

    suspend fun saveRechargeRule(rule: RechargeRuleEntity) {
        val stamped = rule.copy(updatedAt = System.currentTimeMillis())
        if (stamped.id == 0L) dao.insertRechargeRule(stamped) else dao.updateRechargeRule(stamped)
    }

    suspend fun saveAnnouncement(ann: AnnouncementEntity) {
        val stamped = ann.copy(updatedAt = System.currentTimeMillis())
        if (stamped.id == 0L) dao.insertAnnouncement(stamped) else dao.updateAnnouncement(stamped)
    }

    suspend fun deleteAnnouncement(id: Long) {
        db.withTransaction {
            val ann = dao.getAnnouncementById(id)
            if (ann != null && ann.syncUuid.isNotBlank()) {
                dao.insertTombstone(SyncTombstoneEntity("announcements", ann.syncUuid, System.currentTimeMillis()))
            }
            dao.deleteAnnouncement(id)
        }
    }

    private suspend fun SalonDao.updatePassAndMember(pass: MemberPassEntity, member: MemberEntity) {
        updateMemberPass(pass)
        updateMember(member)
    }

    companion object {
        fun formatYuan(cents: Long): String {
            val abs = kotlin.math.abs(cents)
            val yuan = abs / 100
            val frac = abs % 100
            val prefix = if (cents < 0) "-¥" else "¥"
            return if (frac == 0L) "$prefix$yuan" else "$prefix$yuan.${frac.toString().padStart(2, '0')}"
        }

        fun formatYuanFixed(cents: Long): String {
            val abs = kotlin.math.abs(cents)
            val yuan = abs / 100
            val frac = abs % 100
            val prefix = if (cents < 0) "-¥" else "¥"
            return "$prefix$yuan.${frac.toString().padStart(2, '0')}"
        }

        fun maskPhone(phone: String): String {
            if (phone.isBlank()) return "未留手机号"
            return if (phone.length >= 11) {
                "${phone.take(3)}****${phone.takeLast(4)}"
            } else phone
        }

        fun displayPhone(phone: String): String = phone.ifBlank { "未留手机号" }

        fun displayName(member: MemberEntity): String =
            member.name.ifBlank {
                if (member.phoneTail4.isNotBlank()) "尾号 ${member.phoneTail4}"
                else member.phone.ifBlank { "未命名会员" }
            }

        fun avatarChar(member: MemberEntity): String =
            member.name.trim().firstOrNull()?.toString()
                ?: member.phoneTail4.lastOrNull()?.toString()
                ?: "客"
    }
}
