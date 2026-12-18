package com.zhifang.salon.data.backup

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import androidx.core.content.FileProvider
import androidx.room.withTransaction
import com.zhifang.salon.data.db.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 纯离线单机数据安全核心：
 * 1. 自动每日本地快照（Documents/志芳发艺备份/）
 * 2. 一键导出 .zfbak JSON 备份并调起系统分享（直接发微信“文件传输助手”或网盘）
 * 3. 从 .zfbak 一键完整恢复所有会员/次卡/赠品/流水/活动规则
 * 4. 导出 Excel UTF-8 BOM CSV 账单 & 批量导入老会员 CSV
 */
class BackupManager(
    private val context: Context,
    private val db: SalonDatabase
) {
    private val dao = db.salonDao()

    private fun dateTag(): String =
        SimpleDateFormat("yyyyMMdd_HHmm", Locale.CHINA).format(Date())

    /** 打包全部数据为 JSON 字符串 */
    suspend fun serializeAllToJson(): String {
        val root = JSONObject()
        root.put("app", "zhifang_salon")
        root.put("version", 1)
        root.put("exportedAt", System.currentTimeMillis())

        val membersArr = JSONArray()
        dao.getAllMembersOnce().forEach { m ->
            membersArr.put(JSONObject().apply {
                put("id", m.id); put("name", m.name); put("phone", m.phone)
                put("phoneTail4", m.phoneTail4); put("balanceCents", m.balanceCents)
                put("createdAt", m.createdAt); put("updatedAt", m.updatedAt)
            })
        }
        root.put("members", membersArr)

        val tplArr = JSONArray()
        dao.getAllCardTemplatesOnce().forEach { t ->
            tplArr.put(JSONObject().apply {
                put("id", t.id); put("code", t.code); put("name", t.name)
                put("priceCents", t.priceCents); put("totalCount", t.totalCount)
                put("subtitle", t.subtitle); put("enabled", t.enabled); put("sortOrder", t.sortOrder)
            })
        }
        root.put("cardTemplates", tplArr)

        val rulesArr = JSONArray()
        dao.getAllRechargeRulesOnce().forEach { r ->
            rulesArr.put(JSONObject().apply {
                put("id", r.id); put("minAmountCents", r.minAmountCents)
                put("giftName", r.giftName); put("giftValueYuan", r.giftValueYuan)
                put("shortLabel", r.shortLabel); put("enabled", r.enabled); put("sortOrder", r.sortOrder)
            })
        }
        root.put("rechargeRules", rulesArr)

        val passesArr = JSONArray()
        dao.getAllMemberPassesOnce().forEach { p ->
            passesArr.put(JSONObject().apply {
                put("id", p.id); put("memberId", p.memberId); put("templateId", p.templateId)
                put("cardName", p.cardName); put("remainCount", p.remainCount)
                put("totalCount", p.totalCount); put("updatedAt", p.updatedAt)
            })
        }
        root.put("memberPasses", passesArr)

        val giftsArr = JSONArray()
        dao.getAllGiftsOnce().forEach { g ->
            giftsArr.put(JSONObject().apply {
                put("id", g.id); put("memberId", g.memberId); put("txId", g.txId)
                put("giftName", g.giftName); put("count", g.count); put("claimed", g.claimed)
                put("createdAt", g.createdAt); put("claimedAt", g.claimedAt ?: JSONObject.NULL)
            })
        }
        root.put("giftRecords", giftsArr)

        val txsArr = JSONArray()
        dao.getAllTransactionsOnce().forEach { tx ->
            txsArr.put(JSONObject().apply {
                put("id", tx.id); put("memberId", tx.memberId)
                put("memberNameSnapshot", tx.memberNameSnapshot)
                put("memberTailSnapshot", tx.memberTailSnapshot)
                put("type", tx.type); put("typeLabel", tx.typeLabel)
                put("amountCents", tx.amountCents); put("passDelta", tx.passDelta)
                put("passId", tx.passId ?: JSONObject.NULL)
                put("balanceBeforeCents", tx.balanceBeforeCents)
                put("balanceAfterCents", tx.balanceAfterCents)
                put("note", tx.note); put("reversed", tx.reversed)
                put("refTxId", tx.refTxId ?: JSONObject.NULL)
                put("createdAt", tx.createdAt)
            })
        }
        root.put("transactions", txsArr)

        val annArr = JSONArray()
        dao.getAllAnnouncementsOnce().forEach { a ->
            annArr.put(JSONObject().apply {
                put("id", a.id); put("badge", a.badge); put("title", a.title)
                put("highlightTitle", a.highlightTitle); put("description", a.description)
                put("bulletPoints", a.bulletPoints)
                put("posterImagePath", a.posterImagePath ?: JSONObject.NULL)
                put("sortOrder", a.sortOrder); put("enabled", a.enabled)
            })
        }
        root.put("announcements", annArr)

        return root.toString(2)
    }

    /** 写入每日本地自动备份快照 */
    suspend fun createLocalBackupFile(): File {
        val json = serializeAllToJson()
        val docsBase = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: context.filesDir
        val backupDir = File(docsBase, "志芳发艺备份").apply { mkdirs() }
        val file = File(backupDir, "志芳发艺备份_${dateTag()}.zfbak")
        file.writeText(json, Charsets.UTF_8)
        return file
    }

    /** 调起安卓系统分享面板（可一键发微信“文件传输助手”或网盘） */
    fun buildShareIntent(file: File, mimeType: String, title: String): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(sendIntent, title).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    /** 从 .zfbak 备份文件完整恢复 */
    suspend fun restoreFromUri(uri: Uri): Result<Int> = runCatching {
        val content = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            ?: throw IllegalStateException("无法读取所选备份文件")
        val root = JSONObject(content)
        if (root.optString("app") != "zhifang_salon") {
            throw IllegalArgumentException("不是有效的志芳发艺备份文件（.zfbak）")
        }

        var memberCount = 0
        db.withTransaction {
            dao.clearTransactions()
            dao.clearGifts()
            dao.clearMemberPasses()
            dao.clearMembers()
            dao.clearCardTemplates()
            dao.clearRechargeRules()
            dao.clearAnnouncements()

            val tplArr = root.optJSONArray("cardTemplates") ?: JSONArray()
            for (i in 0 until tplArr.length()) {
                val o = tplArr.getJSONObject(i)
                val code = o.getString("code")
                val fallbackUuid = when (code) {
                    "male_cut" -> "tpl_male_cut"
                    "dye_cut" -> "tpl_dye_cut"
                    "wash" -> "tpl_wash"
                    else -> "tpl_${code}_${o.getLong("id")}"
                }
                dao.insertCardTemplate(
                    CardTemplateEntity(
                        id = o.getLong("id"), code = code, name = o.getString("name"),
                        priceCents = o.getLong("priceCents"), totalCount = o.getInt("totalCount"),
                        subtitle = o.optString("subtitle"), enabled = o.optBoolean("enabled", true),
                        sortOrder = o.optInt("sortOrder", i),
                        syncUuid = o.optString("syncUuid").ifBlank { fallbackUuid },
                        updatedAt = o.optLong("updatedAt", System.currentTimeMillis())
                    )
                )
            }

            val rulesArr = root.optJSONArray("rechargeRules") ?: JSONArray()
            for (i in 0 until rulesArr.length()) {
                val o = rulesArr.getJSONObject(i)
                val minAmt = o.getLong("minAmountCents")
                val fallbackUuid = when (minAmt) {
                    30000L -> "rule_30000"
                    50000L -> "rule_50000"
                    else -> "rule_${minAmt}_${o.getLong("id")}"
                }
                dao.insertRechargeRule(
                    RechargeRuleEntity(
                        id = o.getLong("id"), minAmountCents = minAmt,
                        giftName = o.getString("giftName"), giftValueYuan = o.getInt("giftValueYuan"),
                        shortLabel = o.getString("shortLabel"), enabled = o.optBoolean("enabled", true),
                        sortOrder = o.optInt("sortOrder", i),
                        syncUuid = o.optString("syncUuid").ifBlank { fallbackUuid },
                        updatedAt = o.optLong("updatedAt", System.currentTimeMillis())
                    )
                )
            }

            val membersArr = root.optJSONArray("members") ?: JSONArray()
            memberCount = membersArr.length()
            for (i in 0 until membersArr.length()) {
                val o = membersArr.getJSONObject(i)
                dao.insertMember(
                    MemberEntity(
                        id = o.getLong("id"), name = o.getString("name"), phone = o.getString("phone"),
                        phoneTail4 = o.getString("phoneTail4"), balanceCents = o.getLong("balanceCents"),
                        createdAt = o.getLong("createdAt"), updatedAt = o.getLong("updatedAt"),
                        syncUuid = o.optString("syncUuid").ifBlank { newSyncUuid() }
                    )
                )
            }

            val passesArr = root.optJSONArray("memberPasses") ?: JSONArray()
            for (i in 0 until passesArr.length()) {
                val o = passesArr.getJSONObject(i)
                dao.insertMemberPass(
                    MemberPassEntity(
                        id = o.getLong("id"), memberId = o.getLong("memberId"),
                        templateId = o.getLong("templateId"), cardName = o.getString("cardName"),
                        remainCount = o.getInt("remainCount"), totalCount = o.getInt("totalCount"),
                        updatedAt = o.getLong("updatedAt"),
                        syncUuid = o.optString("syncUuid").ifBlank { newSyncUuid() }
                    )
                )
            }

            val giftsArr = root.optJSONArray("giftRecords") ?: JSONArray()
            for (i in 0 until giftsArr.length()) {
                val o = giftsArr.getJSONObject(i)
                dao.insertGift(
                    GiftRecordEntity(
                        id = o.getLong("id"), memberId = o.getLong("memberId"),
                        txId = o.optLong("txId", 0L), giftName = o.getString("giftName"),
                        count = o.optInt("count", 1), claimed = o.optBoolean("claimed", false),
                        createdAt = o.getLong("createdAt"),
                        claimedAt = if (o.isNull("claimedAt")) null else o.getLong("claimedAt"),
                        syncUuid = o.optString("syncUuid").ifBlank { newSyncUuid() },
                        updatedAt = o.optLong("updatedAt", o.getLong("createdAt"))
                    )
                )
            }

            val txsArr = root.optJSONArray("transactions") ?: JSONArray()
            for (i in 0 until txsArr.length()) {
                val o = txsArr.getJSONObject(i)
                dao.insertTransaction(
                    TransactionEntity(
                        id = o.getLong("id"), memberId = o.getLong("memberId"),
                        memberNameSnapshot = o.getString("memberNameSnapshot"),
                        memberTailSnapshot = o.getString("memberTailSnapshot"),
                        type = o.getString("type"), typeLabel = o.getString("typeLabel"),
                        amountCents = o.getLong("amountCents"), passDelta = o.optInt("passDelta", 0),
                        passId = if (o.isNull("passId")) null else o.getLong("passId"),
                        balanceBeforeCents = o.getLong("balanceBeforeCents"),
                        balanceAfterCents = o.getLong("balanceAfterCents"),
                        note = o.optString("note"), reversed = o.optBoolean("reversed", false),
                        refTxId = if (o.isNull("refTxId")) null else o.getLong("refTxId"),
                        createdAt = o.getLong("createdAt"),
                        syncUuid = o.optString("syncUuid").ifBlank { newSyncUuid() },
                        updatedAt = o.optLong("updatedAt", o.getLong("createdAt"))
                    )
                )
            }

            val annArr = root.optJSONArray("announcements") ?: JSONArray()
            for (i in 0 until annArr.length()) {
                val o = annArr.getJSONObject(i)
                val sortOrd = o.optInt("sortOrder", i)
                val idVal = o.getLong("id")
                val fallbackUuid = if (sortOrd in 1..3 && idVal <= 3L) "ann_seed_$sortOrd" else newSyncUuid()
                dao.insertAnnouncement(
                    AnnouncementEntity(
                        id = idVal, badge = o.getString("badge"), title = o.getString("title"),
                        highlightTitle = o.getString("highlightTitle"), description = o.getString("description"),
                        bulletPoints = o.getString("bulletPoints"),
                        posterImagePath = if (o.isNull("posterImagePath")) null else o.getString("posterImagePath"),
                        sortOrder = sortOrd, enabled = o.optBoolean("enabled", true),
                        syncUuid = o.optString("syncUuid").ifBlank { fallbackUuid },
                        updatedAt = o.optLong("updatedAt", System.currentTimeMillis())
                    )
                )
            }
            dao.clearTombstones()
        }
        memberCount
    }

    /** 导出 Excel 兼容的 UTF-8 BOM CSV 会员及流水对账表 */
    suspend fun exportMembersAndLedgerCsv(): File {
        val sb = StringBuilder("\uFEFF")
        sb.appendLine("姓名,手机号,当前储值余额(元),持有次卡明细,待领赠品")
        val members = dao.getAllMembersOnce()
        val allPasses = dao.getAllMemberPassesOnce().groupBy { it.memberId }
        val allGifts = dao.getAllGiftsOnce().filter { !it.claimed }.groupBy { it.memberId }

        members.forEach { m ->
            val passStr = (allPasses[m.id] ?: emptyList())
                .filter { it.remainCount > 0 }
                .joinToString(" / ") { "${it.cardName}:${it.remainCount}次" }
            val giftStr = (allGifts[m.id] ?: emptyList())
                .joinToString(" / ") { "${it.giftName}x${it.count}" }
            val balYuan = "%.2f".format(m.balanceCents / 100.0)
            sb.appendLine("${escapeCsv(m.name)},${escapeCsv(m.phone)},$balYuan,${escapeCsv(passStr)},${escapeCsv(giftStr)}")
        }

        sb.appendLine()
        sb.appendLine("时间,会员姓名,尾号,交易类型,变动金额(元),变动次数,备注,状态")
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA)
        dao.getAllTransactionsOnce().forEach { tx ->
            val amt = if (tx.amountCents != 0L) "%.2f".format(tx.amountCents / 100.0) else ""
            val pass = if (tx.passDelta != 0) tx.passDelta.toString() else ""
            val status = if (tx.reversed) "已冲正" else "正常"
            sb.appendLine("${fmt.format(Date(tx.createdAt))},${escapeCsv(tx.memberNameSnapshot)},${tx.memberTailSnapshot},${escapeCsv(tx.typeLabel)},$amt,$pass,${escapeCsv(tx.note)},$status")
        }

        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, "志芳发艺_会员与对账表_${dateTag()}.csv")
        file.writeText(sb.toString(), Charsets.UTF_8)
        return file
    }

    /** 从 Excel CSV 批量导入老会员（格式：姓名,手机号,余额元） */
    suspend fun importOldMembersFromCsv(uri: Uri): Result<Int> = runCatching {
        val lines = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.readLines()
            ?: throw IllegalStateException("无法读取 CSV 文件")
        var imported = 0
        db.withTransaction {
            val now = System.currentTimeMillis()
            lines.forEachIndexed { idx, rawLine ->
                val line = rawLine.removePrefix("\uFEFF").trim()
                if (line.isEmpty()) return@forEachIndexed
                if (idx == 0 && (line.contains("姓名") || line.contains("手机"))) return@forEachIndexed
                val cols = line.split(",", "，", "\t").map { it.trim().trim('"') }
                if (cols.size < 2) return@forEachIndexed
                val name = cols[0]
                val phone = cols[1].replace(" ", "")
                val balYuan = cols.getOrNull(2)?.toDoubleOrNull() ?: 0.0
                if (name.isEmpty() || phone.length < 4) return@forEachIndexed
                if (dao.getMemberByPhone(phone) != null) return@forEachIndexed
                val cents = kotlin.math.round(balYuan * 100).toLong().coerceAtLeast(0L)
                val newId = dao.insertMember(
                    MemberEntity(
                        name = name,
                        phone = phone,
                        phoneTail4 = phone.takeLast(4),
                        balanceCents = cents,
                        createdAt = now,
                        updatedAt = now
                    )
                )
                if (cents > 0L) {
                    dao.insertTransaction(
                        TransactionEntity(
                            memberId = newId,
                            memberNameSnapshot = name,
                            memberTailSnapshot = phone.takeLast(4),
                            type = "RECHARGE",
                            typeLabel = "老会员导入",
                            amountCents = cents,
                            balanceBeforeCents = 0L,
                            balanceAfterCents = cents,
                            note = "Excel 批量导入初始余额",
                            createdAt = now
                        )
                    )
                }
                imported++
            }
        }
        imported
    }

    private fun escapeCsv(v: String): String {
        return if (v.contains(",") || v.contains("\"") || v.contains("\n")) {
            "\"${v.replace("\"", "\"\"")}\""
        } else v
    }
}
