package com.zhifang.salon.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        MemberEntity::class,
        CardTemplateEntity::class,
        RechargeRuleEntity::class,
        MemberPassEntity::class,
        GiftRecordEntity::class,
        TransactionEntity::class,
        AnnouncementEntity::class,
        SyncTombstoneEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class SalonDatabase : RoomDatabase() {
    abstract fun salonDao(): SalonDao

    companion object {
        @Volatile
        private var INSTANCE: SalonDatabase? = null

        /** v1 -> v2 无损迁移：将 members.phone 唯一索引改为普通索引，支持多名仅存姓名的无手机号会员并存 */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP INDEX IF EXISTS index_members_phone")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_members_phone ON members(phone)")
            }
        }

        /** v2 -> v3 无损迁移：全表补齐 syncUuid 与 updatedAt，并新增删除墓碑表 sync_tombstones 以支持坚果云多设备智能合并同步 */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE members ADD COLUMN syncUuid TEXT NOT NULL DEFAULT ''")
                db.execSQL("UPDATE members SET syncUuid = lower(hex(randomblob(16))) WHERE syncUuid = ''")

                db.execSQL("ALTER TABLE card_templates ADD COLUMN syncUuid TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE card_templates ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 1")
                db.execSQL(
                    """
                    UPDATE card_templates SET syncUuid = CASE code
                        WHEN 'male_cut' THEN 'tpl_male_cut'
                        WHEN 'dye_cut' THEN 'tpl_dye_cut'
                        WHEN 'wash' THEN 'tpl_wash'
                        ELSE 'tpl_' || code || '_' || id
                    END WHERE syncUuid = ''
                    """.trimIndent()
                )

                db.execSQL("ALTER TABLE recharge_rules ADD COLUMN syncUuid TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE recharge_rules ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 1")
                db.execSQL(
                    """
                    UPDATE recharge_rules SET syncUuid = CASE minAmountCents
                        WHEN 30000 THEN 'rule_30000'
                        WHEN 50000 THEN 'rule_50000'
                        ELSE 'rule_' || minAmountCents || '_' || id
                    END WHERE syncUuid = ''
                    """.trimIndent()
                )

                db.execSQL("ALTER TABLE member_passes ADD COLUMN syncUuid TEXT NOT NULL DEFAULT ''")
                db.execSQL("UPDATE member_passes SET syncUuid = lower(hex(randomblob(16))) WHERE syncUuid = ''")

                db.execSQL("ALTER TABLE gift_records ADD COLUMN syncUuid TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE gift_records ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE gift_records SET syncUuid = lower(hex(randomblob(16))), updatedAt = COALESCE(claimedAt, createdAt) WHERE syncUuid = ''")

                db.execSQL("ALTER TABLE transactions ADD COLUMN syncUuid TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE transactions ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE transactions SET syncUuid = lower(hex(randomblob(16))), updatedAt = createdAt WHERE syncUuid = ''")

                db.execSQL("ALTER TABLE announcements ADD COLUMN syncUuid TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE announcements ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 1")
                db.execSQL(
                    """
                    UPDATE announcements SET syncUuid = CASE
                        WHEN sortOrder IN (1, 2, 3) AND id <= 3 THEN 'ann_seed_' || sortOrder
                        ELSE 'ann_' || lower(hex(randomblob(8)))
                    END WHERE syncUuid = ''
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS sync_tombstones (
                        tableName TEXT NOT NULL,
                        syncUuid TEXT NOT NULL,
                        deletedAt INTEGER NOT NULL,
                        PRIMARY KEY(tableName, syncUuid)
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): SalonDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SalonDatabase::class.java,
                    "zhifang_salon.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
