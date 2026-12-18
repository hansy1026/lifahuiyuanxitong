package com.zhifang.salon.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

fun newSyncUuid(): String = UUID.randomUUID().toString().replace("-", "")

/** 会员主表：所有金额均以整数“分”保存，杜绝浮点误差（允许仅存姓名不填手机号，或仅存手机号不填姓名） */
@Entity(
    tableName = "members",
    indices = [Index(value = ["phoneTail4"]), Index(value = ["phone"])]
)
data class MemberEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val phone: String,
    val phoneTail4: String,
    val balanceCents: Long = 0L,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val syncUuid: String = newSyncUuid()
)

/** 永久次卡模板表（管理端可随时改价、改次数或新增） */
@Entity(tableName = "card_templates")
data class CardTemplateEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val code: String,
    val name: String,
    val priceCents: Long,
    val totalCount: Int,
    val subtitle: String = "",
    val enabled: Boolean = true,
    val sortOrder: Int = 0,
    val syncUuid: String = newSyncUuid(),
    val updatedAt: Long = System.currentTimeMillis()
)

/** 满充赠礼规则表（例如充300送58元洗发水、充500送128元洗发水） */
@Entity(tableName = "recharge_rules")
data class RechargeRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val minAmountCents: Long,
    val giftName: String,
    val giftValueYuan: Int,
    val shortLabel: String,
    val enabled: Boolean = true,
    val sortOrder: Int = 0,
    val syncUuid: String = newSyncUuid(),
    val updatedAt: Long = System.currentTimeMillis()
)

/** 会员持有的永久次卡实例 */
@Entity(
    tableName = "member_passes",
    foreignKeys = [
        ForeignKey(
            entity = MemberEntity::class,
            parentColumns = ["id"],
            childColumns = ["memberId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["memberId", "templateId"], unique = true)]
)
data class MemberPassEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val memberId: Long,
    val templateId: Long,
    val cardName: String,
    val remainCount: Int,
    val totalCount: Int,
    val updatedAt: Long = System.currentTimeMillis(),
    val syncUuid: String = newSyncUuid()
)

/** 洗发水等满充赠品台账（支持待领取 / 已领取核销） */
@Entity(
    tableName = "gift_records",
    foreignKeys = [
        ForeignKey(
            entity = MemberEntity::class,
            parentColumns = ["id"],
            childColumns = ["memberId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["memberId"]), Index(value = ["claimed"])]
)
data class GiftRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val memberId: Long,
    val txId: Long = 0L,
    val giftName: String,
    val count: Int = 1,
    val claimed: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val claimedAt: Long? = null,
    val syncUuid: String = newSyncUuid(),
    val updatedAt: Long = System.currentTimeMillis()
)

/** 全量账务流水表（支持一键冲正退回并留痕） */
@Entity(
    tableName = "transactions",
    foreignKeys = [
        ForeignKey(
            entity = MemberEntity::class,
            parentColumns = ["id"],
            childColumns = ["memberId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["memberId"]), Index(value = ["createdAt"])]
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val memberId: Long,
    val memberNameSnapshot: String,
    val memberTailSnapshot: String,
    /** PASS_USE | RECHARGE | DEDUCT | BUY_CARD_BAL | BUY_CARD_OFFLINE | GIFT_CLAIM | REVERSE */
    val type: String,
    val typeLabel: String,
    val amountCents: Long = 0L,
    val passDelta: Int = 0,
    val passId: Long? = null,
    val balanceBeforeCents: Long = 0L,
    val balanceAfterCents: Long = 0L,
    val note: String = "",
    val reversed: Boolean = false,
    val refTxId: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val syncUuid: String = newSyncUuid(),
    val updatedAt: Long = System.currentTimeMillis()
)

/** 门店全屏展板活动公告表 */
@Entity(tableName = "announcements")
data class AnnouncementEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val badge: String,
    val title: String,
    val highlightTitle: String,
    val description: String,
    /** 以换行符分隔的 3 条高亮要点 */
    val bulletPoints: String,
    val posterImagePath: String? = null,
    val sortOrder: Int = 0,
    val enabled: Boolean = true,
    val syncUuid: String = newSyncUuid(),
    val updatedAt: Long = System.currentTimeMillis()
)

/** 多设备云同步软删除墓碑表：防止某台设备删掉的会员或活动被另一台旧数据同步“复活” */
@Entity(
    tableName = "sync_tombstones",
    primaryKeys = ["tableName", "syncUuid"]
)
data class SyncTombstoneEntity(
    val tableName: String,
    val syncUuid: String,
    val deletedAt: Long = System.currentTimeMillis()
)
