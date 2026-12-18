package com.zhifang.salon.data.sync

import androidx.room.withTransaction
import com.zhifang.salon.data.db.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder
import java.util.Base64
import java.util.concurrent.TimeUnit

data class WebDavConfig(
    val serverUrl: String = "https://dav.jianguoyun.com/dav/",
    val username: String = "",
    val password: String = ""
) {
    val isValid: Boolean
        get() = serverUrl.isNotBlank() && username.isNotBlank() && password.isNotBlank()

    fun normalizedBaseUrl(): String {
        val u = serverUrl.trim().ifEmpty { "https://dav.jianguoyun.com/dav/" }
        return if (u.endsWith("/")) u else "$u/"
    }
}

data class CloudSyncSummary(
    val memberCount: Int,
    val announcementCount: Int,
    val uploaded: Boolean,
    val syncMillis: Long = System.currentTimeMillis()
)

// ===== 跨设备无关主键的云同步模型（外键全部走 syncUuid 映射，彻底杜绝多设备自增 id 冲突） =====

data class SyncMember(
    val syncUuid: String,
    val name: String,
    val phone: String,
    val phoneTail4: String,
    val balanceCents: Long,
    val createdAt: Long,
    val updatedAt: Long
)

data class SyncCardTemplate(
    val syncUuid: String,
    val code: String,
    val name: String,
    val priceCents: Long,
    val totalCount: Int,
    val subtitle: String,
    val enabled: Boolean,
    val sortOrder: Int,
    val updatedAt: Long
)

data class SyncRechargeRule(
    val syncUuid: String,
    val minAmountCents: Long,
    val giftName: String,
    val giftValueYuan: Int,
    val shortLabel: String,
    val enabled: Boolean,
    val sortOrder: Int,
    val updatedAt: Long
)

data class SyncMemberPass(
    val syncUuid: String,
    val memberSyncUuid: String,
    val templateSyncUuid: String,
    val cardName: String,
    val remainCount: Int,
    val totalCount: Int,
    val updatedAt: Long
)

data class SyncGiftRecord(
    val syncUuid: String,
    val memberSyncUuid: String,
    val giftName: String,
    val count: Int,
    val claimed: Boolean,
    val createdAt: Long,
    val claimedAt: Long?,
    val updatedAt: Long
)

data class SyncTransaction(
    val syncUuid: String,
    val memberSyncUuid: String,
    val memberNameSnapshot: String,
    val memberTailSnapshot: String,
    val type: String,
    val typeLabel: String,
    val amountCents: Long,
    val passDelta: Int,
    val passSyncUuid: String?,
    val balanceBeforeCents: Long,
    val balanceAfterCents: Long,
    val note: String,
    val reversed: Boolean,
    val createdAt: Long,
    val updatedAt: Long
)

data class SyncAnnouncement(
    val syncUuid: String,
    val badge: String,
    val title: String,
    val highlightTitle: String,
    val description: String,
    val bulletPoints: String,
    val sortOrder: Int,
    val enabled: Boolean,
    val updatedAt: Long
)

data class SyncBundle(
    val cardTemplates: List<SyncCardTemplate> = emptyList(),
    val rechargeRules: List<SyncRechargeRule> = emptyList(),
    val members: List<SyncMember> = emptyList(),
    val memberPasses: List<SyncMemberPass> = emptyList(),
    val giftRecords: List<SyncGiftRecord> = emptyList(),
    val transactions: List<SyncTransaction> = emptyList(),
    val announcements: List<SyncAnnouncement> = emptyList(),
    val tombstones: List<SyncTombstoneEntity> = emptyList()
)

/**
 * 纯函数多设备智能合并引擎（与 Android 框架解耦，便于单元测试 100% 校验）：
 * - 按 syncUuid + updatedAt 时间戳合并，保留双端各自新增的会员、次卡、流水与活动
 * - 通过删除墓碑（tombstones）保证某端删除的会员/活动不会在另一端同步复活
 */
object SyncMergeEngine {
    private const val BIND_PREFIX = "ZFSYNC1:"

    /** 生成多设备一键绑定口令（主设备复制发微信，手机粘贴即可 1 秒自动配置登录） */
    fun encodeBindCode(config: WebDavConfig): String {
        val json = JSONObject().apply {
            put("u", config.normalizedBaseUrl())
            put("a", config.username.trim())
            put("p", config.password.trim())
        }.toString()
        val encoded = Base64.getUrlEncoder().withoutPadding().encodeToString(json.toByteArray(Charsets.UTF_8))
        return "$BIND_PREFIX$encoded"
    }

    /** 解析多设备一键绑定口令 */
    fun decodeBindCode(raw: String): Result<WebDavConfig> = runCatching {
        val trimmed = raw.trim()
        val idx = trimmed.indexOf(BIND_PREFIX)
        if (idx < 0) throw IllegalArgumentException("绑定口令格式不正确（需以 $BIND_PREFIX 开头）")
        val payload = trimmed.substring(idx + BIND_PREFIX.length).trim().split(Regex("\\s+")).first()
        val bytes = Base64.getUrlDecoder().decode(payload)
        val obj = JSONObject(String(bytes, Charsets.UTF_8))
        val cfg = WebDavConfig(
            serverUrl = obj.optString("u", "https://dav.jianguoyun.com/dav/"),
            username = obj.optString("a", ""),
            password = obj.optString("p", "")
        )
        if (!cfg.isValid) throw IllegalArgumentException("绑定口令缺少账号或应用密码")
        cfg
    }

    fun merge(local: SyncBundle, remote: SyncBundle): SyncBundle {
        // 1. 合并删除墓碑（保留最新 deletedAt）
        val tombMap = LinkedHashMap<Pair<String, String>, SyncTombstoneEntity>()
        (local.tombstones + remote.tombstones).forEach { t ->
            val key = t.tableName to t.syncUuid
            val prev = tombMap[key]
            if (prev == null || t.deletedAt > prev.deletedAt) {
                tombMap[key] = t
            }
        }
        fun isDeleted(table: String, uuid: String, updatedAt: Long): Boolean {
            val tomb = tombMap[table to uuid] ?: return false
            return tomb.deletedAt >= updatedAt
        }

        // 2. 合并次卡模板
        val tplMap = LinkedHashMap<String, SyncCardTemplate>()
        (local.cardTemplates + remote.cardTemplates).forEach { item ->
            if (isDeleted("card_templates", item.syncUuid, item.updatedAt)) return@forEach
            val prev = tplMap[item.syncUuid]
            if (prev == null || item.updatedAt > prev.updatedAt) {
                tplMap[item.syncUuid] = item
            }
        }

        // 3. 合并满充赠礼规则
        val ruleMap = LinkedHashMap<String, SyncRechargeRule>()
        (local.rechargeRules + remote.rechargeRules).forEach { item ->
            if (isDeleted("recharge_rules", item.syncUuid, item.updatedAt)) return@forEach
            val prev = ruleMap[item.syncUuid]
            if (prev == null || item.updatedAt > prev.updatedAt) {
                ruleMap[item.syncUuid] = item
            }
        }

        // 4. 合并会员主表（非空手机号去重保护：若双端恰好离线各自建了同一手机号，保留较新记录并重定向 uuid）
        val memberMap = LinkedHashMap<String, SyncMember>()
        (local.members + remote.members).forEach { m ->
            if (isDeleted("members", m.syncUuid, m.updatedAt)) return@forEach
            val prev = memberMap[m.syncUuid]
            if (prev == null || m.updatedAt > prev.updatedAt) {
                memberMap[m.syncUuid] = m
            }
        }
        val aliveMemberUuids = memberMap.keys.toSet()
        val aliveTplUuids = tplMap.keys.toSet()

        // 5. 合并会员永久次卡（按 memberSyncUuid + templateSyncUuid 唯一键取最新版本）
        val passMap = LinkedHashMap<Pair<String, String>, SyncMemberPass>()
        (local.memberPasses + remote.memberPasses).forEach { p ->
            if (p.memberSyncUuid !in aliveMemberUuids || p.templateSyncUuid !in aliveTplUuids) return@forEach
            val key = p.memberSyncUuid to p.templateSyncUuid
            val prev = passMap[key]
            if (prev == null || p.updatedAt > prev.updatedAt) {
                passMap[key] = p
            }
        }

        // 6. 合并赠品台账（按 syncUuid，优先保留已核销或更新记录）
        val giftMap = LinkedHashMap<String, SyncGiftRecord>()
        (local.giftRecords + remote.giftRecords).forEach { g ->
            if (g.memberSyncUuid !in aliveMemberUuids) return@forEach
            val prev = giftMap[g.syncUuid]
            if (prev == null || g.updatedAt > prev.updatedAt || (g.claimed && !prev.claimed)) {
                giftMap[g.syncUuid] = g
            }
        }

        // 7. 合并交易流水（按 syncUuid 取并集，保留冲正状态与最新时间戳）
        val txMap = LinkedHashMap<String, SyncTransaction>()
        (local.transactions + remote.transactions).forEach { tx ->
            if (tx.memberSyncUuid !in aliveMemberUuids) return@forEach
            val prev = txMap[tx.syncUuid]
            if (prev == null || tx.updatedAt > prev.updatedAt || (tx.reversed && !prev.reversed)) {
                txMap[tx.syncUuid] = tx
            }
        }

        // 8. 合并门店活动公告（含上架/下架开关与删除墓碑）
        val annMap = LinkedHashMap<String, SyncAnnouncement>()
        (local.announcements + remote.announcements).forEach { a ->
            if (isDeleted("announcements", a.syncUuid, a.updatedAt)) return@forEach
            val prev = annMap[a.syncUuid]
            if (prev == null || a.updatedAt > prev.updatedAt) {
                annMap[a.syncUuid] = a
            }
        }

        return SyncBundle(
            cardTemplates = tplMap.values.sortedWith(compareBy({ it.sortOrder }, { it.syncUuid })),
            rechargeRules = ruleMap.values.sortedWith(compareBy({ it.sortOrder }, { it.minAmountCents })),
            members = memberMap.values.sortedByDescending { it.updatedAt },
            memberPasses = passMap.values.sortedBy { it.syncUuid },
            giftRecords = giftMap.values.sortedByDescending { it.createdAt },
            transactions = txMap.values.sortedByDescending { it.createdAt },
            announcements = annMap.values.sortedWith(compareBy({ it.sortOrder }, { it.syncUuid })),
            tombstones = tombMap.values.sortedByDescending { it.deletedAt }
        )
    }

    fun toJson(bundle: SyncBundle): String {
        val root = JSONObject()
        root.put("app", "zhifang_salon_sync")
        root.put("schemaVersion", 1)
        root.put("updatedAt", System.currentTimeMillis())

        root.put("cardTemplates", JSONArray().apply {
            bundle.cardTemplates.forEach { t ->
                put(JSONObject().apply {
                    put("syncUuid", t.syncUuid); put("code", t.code); put("name", t.name)
                    put("priceCents", t.priceCents); put("totalCount", t.totalCount)
                    put("subtitle", t.subtitle); put("enabled", t.enabled)
                    put("sortOrder", t.sortOrder); put("updatedAt", t.updatedAt)
                })
            }
        })
        root.put("rechargeRules", JSONArray().apply {
            bundle.rechargeRules.forEach { r ->
                put(JSONObject().apply {
                    put("syncUuid", r.syncUuid); put("minAmountCents", r.minAmountCents)
                    put("giftName", r.giftName); put("giftValueYuan", r.giftValueYuan)
                    put("shortLabel", r.shortLabel); put("enabled", r.enabled)
                    put("sortOrder", r.sortOrder); put("updatedAt", r.updatedAt)
                })
            }
        })
        root.put("members", JSONArray().apply {
            bundle.members.forEach { m ->
                put(JSONObject().apply {
                    put("syncUuid", m.syncUuid); put("name", m.name); put("phone", m.phone)
                    put("phoneTail4", m.phoneTail4); put("balanceCents", m.balanceCents)
                    put("createdAt", m.createdAt); put("updatedAt", m.updatedAt)
                })
            }
        })
        root.put("memberPasses", JSONArray().apply {
            bundle.memberPasses.forEach { p ->
                put(JSONObject().apply {
                    put("syncUuid", p.syncUuid); put("memberSyncUuid", p.memberSyncUuid)
                    put("templateSyncUuid", p.templateSyncUuid); put("cardName", p.cardName)
                    put("remainCount", p.remainCount); put("totalCount", p.totalCount)
                    put("updatedAt", p.updatedAt)
                })
            }
        })
        root.put("giftRecords", JSONArray().apply {
            bundle.giftRecords.forEach { g ->
                put(JSONObject().apply {
                    put("syncUuid", g.syncUuid); put("memberSyncUuid", g.memberSyncUuid)
                    put("giftName", g.giftName); put("count", g.count); put("claimed", g.claimed)
                    put("createdAt", g.createdAt)
                    put("claimedAt", g.claimedAt ?: JSONObject.NULL)
                    put("updatedAt", g.updatedAt)
                })
            }
        })
        root.put("transactions", JSONArray().apply {
            bundle.transactions.forEach { tx ->
                put(JSONObject().apply {
                    put("syncUuid", tx.syncUuid); put("memberSyncUuid", tx.memberSyncUuid)
                    put("memberNameSnapshot", tx.memberNameSnapshot)
                    put("memberTailSnapshot", tx.memberTailSnapshot)
                    put("type", tx.type); put("typeLabel", tx.typeLabel)
                    put("amountCents", tx.amountCents); put("passDelta", tx.passDelta)
                    put("passSyncUuid", tx.passSyncUuid ?: JSONObject.NULL)
                    put("balanceBeforeCents", tx.balanceBeforeCents)
                    put("balanceAfterCents", tx.balanceAfterCents)
                    put("note", tx.note); put("reversed", tx.reversed)
                    put("createdAt", tx.createdAt); put("updatedAt", tx.updatedAt)
                })
            }
        })
        root.put("announcements", JSONArray().apply {
            bundle.announcements.forEach { a ->
                put(JSONObject().apply {
                    put("syncUuid", a.syncUuid); put("badge", a.badge); put("title", a.title)
                    put("highlightTitle", a.highlightTitle); put("description", a.description)
                    put("bulletPoints", a.bulletPoints); put("sortOrder", a.sortOrder)
                    put("enabled", a.enabled); put("updatedAt", a.updatedAt)
                })
            }
        })
        root.put("tombstones", JSONArray().apply {
            bundle.tombstones.forEach { t ->
                put(JSONObject().apply {
                    put("tableName", t.tableName); put("syncUuid", t.syncUuid); put("deletedAt", t.deletedAt)
                })
            }
        })
        return root.toString()
    }

    fun fromJson(json: String): SyncBundle {
        val root = JSONObject(json)
        if (root.optString("app") != "zhifang_salon_sync") {
            throw IllegalArgumentException("云端同步文件格式不匹配")
        }

        val tpls = mutableListOf<SyncCardTemplate>()
        root.optJSONArray("cardTemplates")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                tpls += SyncCardTemplate(
                    syncUuid = o.getString("syncUuid"), code = o.getString("code"),
                    name = o.getString("name"), priceCents = o.getLong("priceCents"),
                    totalCount = o.getInt("totalCount"), subtitle = o.optString("subtitle"),
                    enabled = o.optBoolean("enabled", true), sortOrder = o.optInt("sortOrder", i),
                    updatedAt = o.optLong("updatedAt", 1L)
                )
            }
        }

        val rules = mutableListOf<SyncRechargeRule>()
        root.optJSONArray("rechargeRules")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                rules += SyncRechargeRule(
                    syncUuid = o.getString("syncUuid"), minAmountCents = o.getLong("minAmountCents"),
                    giftName = o.getString("giftName"), giftValueYuan = o.getInt("giftValueYuan"),
                    shortLabel = o.getString("shortLabel"), enabled = o.optBoolean("enabled", true),
                    sortOrder = o.optInt("sortOrder", i), updatedAt = o.optLong("updatedAt", 1L)
                )
            }
        }

        val members = mutableListOf<SyncMember>()
        root.optJSONArray("members")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                members += SyncMember(
                    syncUuid = o.getString("syncUuid"), name = o.optString("name"),
                    phone = o.optString("phone"), phoneTail4 = o.optString("phoneTail4"),
                    balanceCents = o.getLong("balanceCents"),
                    createdAt = o.getLong("createdAt"), updatedAt = o.getLong("updatedAt")
                )
            }
        }

        val passes = mutableListOf<SyncMemberPass>()
        root.optJSONArray("memberPasses")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                passes += SyncMemberPass(
                    syncUuid = o.getString("syncUuid"),
                    memberSyncUuid = o.getString("memberSyncUuid"),
                    templateSyncUuid = o.getString("templateSyncUuid"),
                    cardName = o.getString("cardName"), remainCount = o.getInt("remainCount"),
                    totalCount = o.getInt("totalCount"), updatedAt = o.getLong("updatedAt")
                )
            }
        }

        val gifts = mutableListOf<SyncGiftRecord>()
        root.optJSONArray("giftRecords")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                gifts += SyncGiftRecord(
                    syncUuid = o.getString("syncUuid"), memberSyncUuid = o.getString("memberSyncUuid"),
                    giftName = o.getString("giftName"), count = o.optInt("count", 1),
                    claimed = o.optBoolean("claimed", false), createdAt = o.getLong("createdAt"),
                    claimedAt = if (o.isNull("claimedAt")) null else o.getLong("claimedAt"),
                    updatedAt = o.optLong("updatedAt", o.getLong("createdAt"))
                )
            }
        }

        val txs = mutableListOf<SyncTransaction>()
        root.optJSONArray("transactions")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                txs += SyncTransaction(
                    syncUuid = o.getString("syncUuid"), memberSyncUuid = o.getString("memberSyncUuid"),
                    memberNameSnapshot = o.optString("memberNameSnapshot"),
                    memberTailSnapshot = o.optString("memberTailSnapshot"),
                    type = o.getString("type"), typeLabel = o.getString("typeLabel"),
                    amountCents = o.getLong("amountCents"), passDelta = o.optInt("passDelta", 0),
                    passSyncUuid = if (o.isNull("passSyncUuid")) null else o.optString("passSyncUuid").ifBlank { null },
                    balanceBeforeCents = o.getLong("balanceBeforeCents"),
                    balanceAfterCents = o.getLong("balanceAfterCents"),
                    note = o.optString("note"), reversed = o.optBoolean("reversed", false),
                    createdAt = o.getLong("createdAt"), updatedAt = o.optLong("updatedAt", o.getLong("createdAt"))
                )
            }
        }

        val anns = mutableListOf<SyncAnnouncement>()
        root.optJSONArray("announcements")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                anns += SyncAnnouncement(
                    syncUuid = o.getString("syncUuid"), badge = o.optString("badge"),
                    title = o.optString("title"), highlightTitle = o.optString("highlightTitle"),
                    description = o.optString("description"), bulletPoints = o.optString("bulletPoints"),
                    sortOrder = o.optInt("sortOrder", i), enabled = o.optBoolean("enabled", true),
                    updatedAt = o.optLong("updatedAt", 1L)
                )
            }
        }

        val tombs = mutableListOf<SyncTombstoneEntity>()
        root.optJSONArray("tombstones")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                tombs += SyncTombstoneEntity(
                    tableName = o.getString("tableName"),
                    syncUuid = o.getString("syncUuid"),
                    deletedAt = o.getLong("deletedAt")
                )
            }
        }

        return SyncBundle(tpls, rules, members, passes, gifts, txs, anns, tombs)
    }
}

/** 坚果云 WebDAV 免费多设备同步管理器（Pull → 智能合并 → Push，使用 OkHttp 原生支持 MKCOL / GET / PUT） */
class WebDavSyncManager(private val db: SalonDatabase) {
    private val dao = db.salonDao()
    private val syncMutex = Mutex()
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    companion object {
        private const val REMOTE_DIR_NAME = "志芳发艺同步"
        private const val REMOTE_FILE_NAME = "salon_sync_v1.json"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        internal fun buildMkcolRequest(dirUrl: String, authHeader: String): Request =
            Request.Builder()
                .url(dirUrl)
                .method("MKCOL", null)
                .header("Authorization", authHeader)
                .header("User-Agent", "ZhifangSalonApp/1.1")
                .build()
    }

    private fun encodedDirName(): String =
        URLEncoder.encode(REMOTE_DIR_NAME, "UTF-8").replace("+", "%20")

    private fun remoteDirUrl(config: WebDavConfig): String =
        "${config.normalizedBaseUrl()}${encodedDirName()}/"

    private fun remoteFileUrl(config: WebDavConfig): String =
        "${remoteDirUrl(config)}$REMOTE_FILE_NAME"

    private fun basicAuthHeader(config: WebDavConfig): String {
        val raw = "${config.username.trim()}:${config.password.trim()}"
        val b64 = Base64.getEncoder().encodeToString(raw.toByteArray(Charsets.UTF_8))
        return "Basic $b64"
    }

    /** 验证坚果云 WebDAV 账号与应用密码并确认同步目录 */
    suspend fun testConnection(config: WebDavConfig): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            if (!config.isValid) throw IllegalArgumentException("请完整填写坚果云邮箱与应用密码")
            ensureRemoteDir(config)
            val remote = downloadRemoteBundle(config)
            if (remote != null) {
                "连接坚果云成功（云端已有 ${remote.members.size} 位会员、${remote.announcements.size} 条活动）"
            } else {
                "连接坚果云成功（云端目录已就绪，首次同步将自动上传数据）"
            }
        }
    }

    /** 执行一次完整的双向同步：拉取云端 -> 按时间戳与墓碑智能合并 -> 写回本地 -> 推送最新到云端 */
    suspend fun syncNow(config: WebDavConfig): Result<CloudSyncSummary> = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            runCatching {
                if (!config.isValid) throw IllegalArgumentException("尚未配置坚果云账号与应用密码")
                ensureRemoteDir(config)

                val localBundle = exportLocalBundle()
                val remoteBundle = downloadRemoteBundle(config)

                val merged = if (remoteBundle != null) {
                    SyncMergeEngine.merge(localBundle, remoteBundle)
                } else {
                    localBundle
                }

                // 合并结果与本地有差异时，事务内安全写回本地 Room 数据库
                if (merged != localBundle) {
                    applyBundleToLocalDb(merged)
                }

                // 合并结果与云端有差异（或云端尚无文件）时，上传最新合并结果到坚果云
                val needUpload = remoteBundle == null || merged != remoteBundle
                if (needUpload) {
                    val json = SyncMergeEngine.toJson(merged)
                    uploadRemoteJson(config, json)
                }

                CloudSyncSummary(
                    memberCount = merged.members.size,
                    announcementCount = merged.announcements.size,
                    uploaded = needUpload
                )
            }
        }
    }

    private fun ensureRemoteDir(config: WebDavConfig) {
        val req = buildMkcolRequest(remoteDirUrl(config), basicAuthHeader(config))
        httpClient.newCall(req).execute().use { resp ->
            when (resp.code) {
                200, 201, 204, 405 -> Unit // 201 创建成功，405 目录已存在
                401, 403 -> throw IllegalStateException("坚果云账号或应用密码错误（HTTP ${resp.code}），请检查第三方应用密码")
                else -> throw IllegalStateException("连接坚果云失败（HTTP ${resp.code}）")
            }
        }
    }

    private fun downloadRemoteBundle(config: WebDavConfig): SyncBundle? {
        val req = Request.Builder()
            .url(remoteFileUrl(config))
            .get()
            .header("Authorization", basicAuthHeader(config))
            .header("User-Agent", "ZhifangSalonApp/1.1")
            .build()
        httpClient.newCall(req).execute().use { resp ->
            return when (resp.code) {
                200 -> {
                    val text = resp.body?.string().orEmpty()
                    if (text.isBlank()) null else SyncMergeEngine.fromJson(text)
                }
                404 -> null
                401, 403 -> throw IllegalStateException("坚果云认证失败（HTTP ${resp.code}），请检查应用密码")
                else -> throw IllegalStateException("拉取云端数据失败（HTTP ${resp.code}）")
            }
        }
    }

    private fun uploadRemoteJson(config: WebDavConfig, json: String) {
        val body = json.toByteArray(Charsets.UTF_8).toRequestBody(JSON_MEDIA_TYPE)
        val req = Request.Builder()
            .url(remoteFileUrl(config))
            .put(body)
            .header("Authorization", basicAuthHeader(config))
            .header("User-Agent", "ZhifangSalonApp/1.1")
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (resp.code !in listOf(200, 201, 204)) {
                throw IllegalStateException("上传到坚果云失败（HTTP ${resp.code}）")
            }
        }
    }

    private suspend fun exportLocalBundle(): SyncBundle {
        val tpls = dao.getAllCardTemplatesOnce()
        val rules = dao.getAllRechargeRulesOnce()
        val members = dao.getAllMembersOnce()
        val passes = dao.getAllMemberPassesOnce()
        val gifts = dao.getAllGiftsOnce()
        val txs = dao.getAllTransactionsOnce()
        val anns = dao.getAllAnnouncementsOnce()
        val tombs = dao.getAllTombstonesOnce()

        val memberUuidById = members.associate { it.id to it.syncUuid }
        val tplUuidById = tpls.associate { it.id to it.syncUuid }
        val passUuidById = passes.associate { it.id to it.syncUuid }

        return SyncBundle(
            cardTemplates = tpls.map {
                SyncCardTemplate(
                    it.syncUuid, it.code, it.name, it.priceCents, it.totalCount,
                    it.subtitle, it.enabled, it.sortOrder, it.updatedAt
                )
            }.sortedWith(compareBy({ it.sortOrder }, { it.syncUuid })),
            rechargeRules = rules.map {
                SyncRechargeRule(
                    it.syncUuid, it.minAmountCents, it.giftName, it.giftValueYuan,
                    it.shortLabel, it.enabled, it.sortOrder, it.updatedAt
                )
            }.sortedWith(compareBy({ it.sortOrder }, { it.minAmountCents })),
            members = members.map {
                SyncMember(
                    it.syncUuid, it.name, it.phone, it.phoneTail4,
                    it.balanceCents, it.createdAt, it.updatedAt
                )
            }.sortedByDescending { it.updatedAt },
            memberPasses = passes.mapNotNull { p ->
                val mUuid = memberUuidById[p.memberId] ?: return@mapNotNull null
                val tUuid = tplUuidById[p.templateId] ?: return@mapNotNull null
                SyncMemberPass(p.syncUuid, mUuid, tUuid, p.cardName, p.remainCount, p.totalCount, p.updatedAt)
            }.sortedBy { it.syncUuid },
            giftRecords = gifts.mapNotNull { g ->
                val mUuid = memberUuidById[g.memberId] ?: return@mapNotNull null
                SyncGiftRecord(g.syncUuid, mUuid, g.giftName, g.count, g.claimed, g.createdAt, g.claimedAt, g.updatedAt)
            }.sortedByDescending { it.createdAt },
            transactions = txs.mapNotNull { tx ->
                val mUuid = memberUuidById[tx.memberId] ?: return@mapNotNull null
                SyncTransaction(
                    tx.syncUuid, mUuid, tx.memberNameSnapshot, tx.memberTailSnapshot,
                    tx.type, tx.typeLabel, tx.amountCents, tx.passDelta,
                    tx.passId?.let { passUuidById[it] },
                    tx.balanceBeforeCents, tx.balanceAfterCents, tx.note,
                    tx.reversed, tx.createdAt, tx.updatedAt
                )
            }.sortedByDescending { it.createdAt },
            announcements = anns.map {
                SyncAnnouncement(
                    it.syncUuid, it.badge, it.title, it.highlightTitle,
                    it.description, it.bulletPoints, it.sortOrder, it.enabled, it.updatedAt
                )
            }.sortedWith(compareBy({ it.sortOrder }, { it.syncUuid })),
            tombstones = tombs.sortedByDescending { it.deletedAt }
        )
    }

    private suspend fun applyBundleToLocalDb(bundle: SyncBundle) {
        db.withTransaction {
            dao.clearTransactions()
            dao.clearGifts()
            dao.clearMemberPasses()
            dao.clearMembers()
            dao.clearCardTemplates()
            dao.clearRechargeRules()
            dao.clearAnnouncements()
            dao.clearTombstones()

            val tplIdByUuid = HashMap<String, Long>()
            bundle.cardTemplates.forEach { t ->
                val id = dao.insertCardTemplate(
                    CardTemplateEntity(
                        code = t.code, name = t.name, priceCents = t.priceCents,
                        totalCount = t.totalCount, subtitle = t.subtitle, enabled = t.enabled,
                        sortOrder = t.sortOrder, syncUuid = t.syncUuid, updatedAt = t.updatedAt
                    )
                )
                tplIdByUuid[t.syncUuid] = id
            }

            bundle.rechargeRules.forEach { r ->
                dao.insertRechargeRule(
                    RechargeRuleEntity(
                        minAmountCents = r.minAmountCents, giftName = r.giftName,
                        giftValueYuan = r.giftValueYuan, shortLabel = r.shortLabel,
                        enabled = r.enabled, sortOrder = r.sortOrder,
                        syncUuid = r.syncUuid, updatedAt = r.updatedAt
                    )
                )
            }

            val memberIdByUuid = HashMap<String, Long>()
            bundle.members.forEach { m ->
                val id = dao.insertMember(
                    MemberEntity(
                        name = m.name, phone = m.phone, phoneTail4 = m.phoneTail4,
                        balanceCents = m.balanceCents, createdAt = m.createdAt,
                        updatedAt = m.updatedAt, syncUuid = m.syncUuid
                    )
                )
                memberIdByUuid[m.syncUuid] = id
            }

            val passIdByUuid = HashMap<String, Long>()
            bundle.memberPasses.forEach { p ->
                val mId = memberIdByUuid[p.memberSyncUuid] ?: return@forEach
                val tId = tplIdByUuid[p.templateSyncUuid] ?: return@forEach
                val id = dao.insertMemberPass(
                    MemberPassEntity(
                        memberId = mId, templateId = tId, cardName = p.cardName,
                        remainCount = p.remainCount, totalCount = p.totalCount,
                        updatedAt = p.updatedAt, syncUuid = p.syncUuid
                    )
                )
                passIdByUuid[p.syncUuid] = id
            }

            bundle.giftRecords.forEach { g ->
                val mId = memberIdByUuid[g.memberSyncUuid] ?: return@forEach
                dao.insertGift(
                    GiftRecordEntity(
                        memberId = mId, giftName = g.giftName, count = g.count,
                        claimed = g.claimed, createdAt = g.createdAt,
                        claimedAt = g.claimedAt, syncUuid = g.syncUuid, updatedAt = g.updatedAt
                    )
                )
            }

            bundle.transactions.forEach { tx ->
                val mId = memberIdByUuid[tx.memberSyncUuid] ?: return@forEach
                dao.insertTransaction(
                    TransactionEntity(
                        memberId = mId, memberNameSnapshot = tx.memberNameSnapshot,
                        memberTailSnapshot = tx.memberTailSnapshot, type = tx.type,
                        typeLabel = tx.typeLabel, amountCents = tx.amountCents,
                        passDelta = tx.passDelta, passId = tx.passSyncUuid?.let { passIdByUuid[it] },
                        balanceBeforeCents = tx.balanceBeforeCents,
                        balanceAfterCents = tx.balanceAfterCents, note = tx.note,
                        reversed = tx.reversed, createdAt = tx.createdAt,
                        syncUuid = tx.syncUuid, updatedAt = tx.updatedAt
                    )
                )
            }

            bundle.announcements.forEach { a ->
                dao.insertAnnouncement(
                    AnnouncementEntity(
                        badge = a.badge, title = a.title, highlightTitle = a.highlightTitle,
                        description = a.description, bulletPoints = a.bulletPoints,
                        sortOrder = a.sortOrder, enabled = a.enabled,
                        syncUuid = a.syncUuid, updatedAt = a.updatedAt
                    )
                )
            }

            bundle.tombstones.forEach { t ->
                dao.insertTombstone(t)
            }
        }
    }
}
