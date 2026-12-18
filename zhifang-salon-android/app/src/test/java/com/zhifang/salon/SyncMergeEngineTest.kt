package com.zhifang.salon

import com.zhifang.salon.data.db.SyncTombstoneEntity
import com.zhifang.salon.data.sync.*
import org.junit.Assert.*
import org.junit.Test

class SyncMergeEngineTest {

    @Test
    fun bindCodeEncodeAndDecodeRoundTrip() {
        val cfg = WebDavConfig(
            serverUrl = "https://dav.jianguoyun.com/dav",
            username = "test@example.com",
            password = "sample_app_password"
        )
        val code = SyncMergeEngine.encodeBindCode(cfg)
        assertTrue(code.startsWith("ZFSYNC1:"))

        val decoded = SyncMergeEngine.decodeBindCode("  这是绑定口令：$code  ").getOrThrow()
        assertEquals("https://dav.jianguoyun.com/dav/", decoded.serverUrl)
        assertEquals("test@example.com", decoded.username)
        assertEquals("sample_app_password", decoded.password)
    }

    @Test
    fun mergeCombinesAdditionsUpdatesAndRespectsTombstones() {
        val tpl = SyncCardTemplate("tpl_male_cut", "male_cut", "男发卡", 10000L, 8, "", true, 1, 100L)

        // 平板本地：有老会员 A（余额改到了 500）、已删会员 B（写墓碑 t=300）、活动 1（被修改上架）
        val local = SyncBundle(
            cardTemplates = listOf(tpl),
            members = listOf(
                SyncMember("m_a", "王强", "13800008832", "8832", 50000L, 10L, 500L)
            ),
            memberPasses = listOf(
                SyncMemberPass("p_a1", "m_a", "tpl_male_cut", "男发卡", 6, 8, 500L)
            ),
            announcements = listOf(
                SyncAnnouncement("ann_1", "新活动", "夏季特惠", "满300送洗发水", "详情", "要点1", 1, true, 600L)
            ),
            tombstones = listOf(
                SyncTombstoneEntity("members", "m_deleted", 300L)
            )
        )

        // 手机云端：老会员 A 还是旧余额 400(t=200)、还没删会员 B(t=100)、但手机新加了会员 C(t=400) 与活动 2
        val remote = SyncBundle(
            cardTemplates = listOf(tpl),
            members = listOf(
                SyncMember("m_a", "王强", "13800008832", "8832", 40000L, 10L, 200L),
                SyncMember("m_deleted", "旧测试号", "13900001111", "1111", 10000L, 10L, 100L),
                SyncMember("m_c", "李敏", "", "", 20000L, 400L, 400L)
            ),
            memberPasses = listOf(
                SyncMemberPass("p_del", "m_deleted", "tpl_male_cut", "男发卡", 3, 8, 100L),
                SyncMemberPass("p_c1", "m_c", "tpl_male_cut", "男发卡", 8, 8, 400L)
            ),
            announcements = listOf(
                SyncAnnouncement("ann_1", "旧活动", "旧标题", "", "", "", 1, true, 100L),
                SyncAnnouncement("ann_2", "手机新增", "染发特惠", "立减50", "详情", "", 2, true, 450L)
            )
        )

        val merged = SyncMergeEngine.merge(local, remote)

        // 1. 会员 A 保留较新余额 50000，会员 C 保留，已删会员 m_deleted 彻底剔除不复活
        assertEquals(2, merged.members.size)
        assertEquals(50000L, merged.members.first { it.syncUuid == "m_a" }.balanceCents)
        assertTrue(merged.members.any { it.syncUuid == "m_c" && it.name == "李敏" })
        assertFalse(merged.members.any { it.syncUuid == "m_deleted" })

        // 2. 已删会员关联次卡被级联清理，A 和 C 次卡均保留
        assertEquals(2, merged.memberPasses.size)
        assertFalse(merged.memberPasses.any { it.memberSyncUuid == "m_deleted" })

        // 3. 活动 1 保留新版，活动 2 合并保留
        assertEquals(2, merged.announcements.size)
        assertEquals("夏季特惠", merged.announcements.first { it.syncUuid == "ann_1" }.title)
        assertEquals("染发特惠", merged.announcements.first { it.syncUuid == "ann_2" }.title)

        // 4. JSON 往返序列化完全一致
        val json = SyncMergeEngine.toJson(merged)
        val restored = SyncMergeEngine.fromJson(json)
        assertEquals(merged, restored)
    }

    @Test
    fun okHttpBuildsWebDavMkcolRequestWithoutProtocolError() {
        val req = WebDavSyncManager.buildMkcolRequest(
            dirUrl = "https://dav.jianguoyun.com/dav/%E5%BF%97%E8%8A%B3%E5%8F%91%E8%89%BA%E5%90%8C%E6%AD%A5/",
            authHeader = "Basic dGVzdDp0ZXN0"
        )
        assertEquals("MKCOL", req.method)
        assertNull(req.body)
        assertEquals("Basic dGVzdDp0ZXN0", req.header("Authorization"))
    }
}
