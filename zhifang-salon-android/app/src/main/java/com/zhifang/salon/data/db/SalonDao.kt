package com.zhifang.salon.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SalonDao {
    // ===== 会员 =====
    @Query("SELECT * FROM members ORDER BY updatedAt DESC")
    fun observeAllMembers(): Flow<List<MemberEntity>>

    @Query("SELECT * FROM members ORDER BY updatedAt DESC")
    suspend fun getAllMembersOnce(): List<MemberEntity>

    @Query("SELECT * FROM members WHERE id = :id LIMIT 1")
    suspend fun getMemberById(id: Long): MemberEntity?

    @Query("SELECT * FROM members WHERE id = :id LIMIT 1")
    fun observeMemberById(id: Long): Flow<MemberEntity?>

    @Query("SELECT * FROM members WHERE phone = :phone LIMIT 1")
    suspend fun getMemberByPhone(phone: String): MemberEntity?

    @Query(
        """
        SELECT * FROM members
        WHERE name LIKE '%' || :keyword || '%'
           OR phone LIKE '%' || :keyword || '%'
           OR phoneTail4 LIKE '%' || :keyword || '%'
        ORDER BY updatedAt DESC
        LIMIT 20
        """
    )
    suspend fun searchMembers(keyword: String): List<MemberEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertMember(member: MemberEntity): Long

    @Update
    suspend fun updateMember(member: MemberEntity)

    @Query("DELETE FROM transactions WHERE memberId = :memberId")
    suspend fun deleteTransactionsByMember(memberId: Long)

    @Query("DELETE FROM gift_records WHERE memberId = :memberId")
    suspend fun deleteGiftsByMember(memberId: Long)

    @Query("DELETE FROM member_passes WHERE memberId = :memberId")
    suspend fun deletePassesByMember(memberId: Long)

    @Query("DELETE FROM members WHERE id = :memberId")
    suspend fun deleteMemberById(memberId: Long)

    // ===== 次卡模板 =====
    @Query("SELECT * FROM card_templates WHERE enabled = 1 ORDER BY sortOrder ASC, id ASC")
    fun observeCardTemplates(): Flow<List<CardTemplateEntity>>

    @Query("SELECT * FROM card_templates ORDER BY sortOrder ASC, id ASC")
    suspend fun getAllCardTemplatesOnce(): List<CardTemplateEntity>

    @Query("SELECT * FROM card_templates WHERE id = :id LIMIT 1")
    suspend fun getCardTemplateById(id: Long): CardTemplateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCardTemplate(template: CardTemplateEntity): Long

    @Update
    suspend fun updateCardTemplate(template: CardTemplateEntity)

    @Query("DELETE FROM card_templates WHERE id = :id")
    suspend fun deleteCardTemplate(id: Long)

    // ===== 满充赠礼规则 =====
    @Query("SELECT * FROM recharge_rules WHERE enabled = 1 ORDER BY minAmountCents ASC")
    fun observeRechargeRules(): Flow<List<RechargeRuleEntity>>

    @Query("SELECT * FROM recharge_rules ORDER BY minAmountCents ASC")
    suspend fun getAllRechargeRulesOnce(): List<RechargeRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRechargeRule(rule: RechargeRuleEntity): Long

    @Update
    suspend fun updateRechargeRule(rule: RechargeRuleEntity)

    // ===== 会员名下永久次卡 =====
    @Query("SELECT * FROM member_passes WHERE memberId = :memberId ORDER BY templateId ASC")
    fun observeMemberPasses(memberId: Long): Flow<List<MemberPassEntity>>

    @Query("SELECT * FROM member_passes ORDER BY templateId ASC")
    fun observeAllMemberPasses(): Flow<List<MemberPassEntity>>

    @Query("SELECT * FROM member_passes WHERE memberId = :memberId")
    suspend fun getMemberPassesOnce(memberId: Long): List<MemberPassEntity>

    @Query("SELECT * FROM member_passes")
    suspend fun getAllMemberPassesOnce(): List<MemberPassEntity>

    @Query("SELECT * FROM member_passes WHERE memberId = :memberId AND templateId = :templateId LIMIT 1")
    suspend fun getMemberPassByTemplate(memberId: Long, templateId: Long): MemberPassEntity?

    @Query("SELECT * FROM member_passes WHERE id = :passId LIMIT 1")
    suspend fun getMemberPassById(passId: Long): MemberPassEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMemberPass(pass: MemberPassEntity): Long

    @Update
    suspend fun updateMemberPass(pass: MemberPassEntity)

    // ===== 赠品记录 =====
    @Query("SELECT * FROM gift_records WHERE memberId = :memberId ORDER BY claimed ASC, createdAt DESC")
    fun observeMemberGifts(memberId: Long): Flow<List<GiftRecordEntity>>

    @Query("SELECT * FROM gift_records WHERE claimed = 0")
    fun observeAllPendingGifts(): Flow<List<GiftRecordEntity>>

    @Query("SELECT * FROM gift_records")
    suspend fun getAllGiftsOnce(): List<GiftRecordEntity>

    @Query("SELECT * FROM gift_records WHERE id = :id LIMIT 1")
    suspend fun getGiftById(id: Long): GiftRecordEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGift(gift: GiftRecordEntity): Long

    @Update
    suspend fun updateGift(gift: GiftRecordEntity)

    // ===== 交易流水 =====
    @Query("SELECT * FROM transactions WHERE memberId = :memberId ORDER BY createdAt DESC LIMIT 50")
    fun observeMemberTransactions(memberId: Long): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions ORDER BY createdAt DESC LIMIT 200")
    fun observeRecentTransactions(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE createdAt >= :sinceMillis ORDER BY createdAt DESC")
    fun observeTransactionsSince(sinceMillis: Long): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions ORDER BY createdAt DESC")
    suspend fun getAllTransactionsOnce(): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE id = :id LIMIT 1")
    suspend fun getTransactionById(id: Long): TransactionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTransaction(tx: TransactionEntity): Long

    @Update
    suspend fun updateTransaction(tx: TransactionEntity)

    // ===== 门店活动公告 =====
    @Query("SELECT * FROM announcements WHERE enabled = 1 ORDER BY sortOrder ASC, id ASC")
    fun observeEnabledAnnouncements(): Flow<List<AnnouncementEntity>>

    @Query("SELECT * FROM announcements ORDER BY sortOrder ASC, id ASC")
    fun observeAllAnnouncements(): Flow<List<AnnouncementEntity>>

    @Query("SELECT * FROM announcements ORDER BY sortOrder ASC, id ASC")
    suspend fun getAllAnnouncementsOnce(): List<AnnouncementEntity>

    @Query("SELECT * FROM announcements WHERE id = :id LIMIT 1")
    suspend fun getAnnouncementById(id: Long): AnnouncementEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAnnouncement(announcement: AnnouncementEntity): Long

    @Update
    suspend fun updateAnnouncement(announcement: AnnouncementEntity)

    @Query("DELETE FROM announcements WHERE id = :id")
    suspend fun deleteAnnouncement(id: Long)

    // ===== 多设备同步墓碑 =====
    @Query("SELECT * FROM sync_tombstones")
    suspend fun getAllTombstonesOnce(): List<SyncTombstoneEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTombstone(tombstone: SyncTombstoneEntity)

    @Query("DELETE FROM sync_tombstones")
    suspend fun clearTombstones()

    // ===== 恢复备份前清空 =====
    @Query("DELETE FROM transactions")
    suspend fun clearTransactions()

    @Query("DELETE FROM gift_records")
    suspend fun clearGifts()

    @Query("DELETE FROM member_passes")
    suspend fun clearMemberPasses()

    @Query("DELETE FROM members")
    suspend fun clearMembers()

    @Query("DELETE FROM card_templates")
    suspend fun clearCardTemplates()

    @Query("DELETE FROM recharge_rules")
    suspend fun clearRechargeRules()

    @Query("DELETE FROM announcements")
    suspend fun clearAnnouncements()
}
