package com.zhifang.salon.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.zhifang.salon.data.db.AnnouncementEntity
import com.zhifang.salon.data.db.CardTemplateEntity
import com.zhifang.salon.data.db.RechargeRuleEntity
import com.zhifang.salon.data.repo.AppSettings
import com.zhifang.salon.data.repo.SalonRepository
import com.zhifang.salon.ui.theme.SalonColors
import com.zhifang.salon.ui.theme.frostedGlass
import com.zhifang.salon.ui.theme.frostedGlassSlate
import com.zhifang.salon.ui.theme.salonCardSurface
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 06 设置、规则管理与数据备份中心 */
@Composable
fun SettingsScreen(
    settings: AppSettings,
    memberCount: Int,
    voiceEngineReady: Boolean,
    llmLoaded: Boolean,
    llmStatusText: String,
    cloudSyncing: Boolean,
    cloudSyncStatusText: String,
    cardTemplates: List<CardTemplateEntity>,
    rechargeRules: List<RechargeRuleEntity>,
    announcements: List<AnnouncementEntity>,
    onShareBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onExportExcel: () -> Unit,
    onImportOldMembersCsv: () -> Unit,
    onSaveWebDav: (enabled: Boolean, url: String, username: String, password: String) -> Unit,
    onTestWebDav: (url: String, username: String, password: String) -> Unit,
    onSyncCloudNow: () -> Unit,
    onGenerateBindCode: () -> String?,
    onApplyBindCode: (String) -> Unit,
    onSaveWakeWord: (String) -> Unit,
    onToggleLlm: (Boolean) -> Unit,
    onPickLlmGguf: () -> Unit,
    onTogglePinLock: (Boolean) -> Unit,
    onChangePin: (oldPin: String, newPin: String) -> Result<Unit>,
    onToggleVoiceConfirm: (Boolean) -> Unit,
    onSaveCardTemplate: (CardTemplateEntity) -> Unit,
    onSaveAnnouncement: (AnnouncementEntity) -> Unit,
    onDeleteAnnouncement: (Long) -> Unit,
    onPreviewBoard: () -> Unit
) {
    var wakeWordInput by remember(settings.wakeWord) { mutableStateOf(settings.wakeWord) }
    var editingCard by remember { mutableStateOf<CardTemplateEntity?>(null) }
    var editingAnn by remember { mutableStateOf<AnnouncementEntity?>(null) }
    var showChangePinDialog by remember { mutableStateOf(false) }
    var showBindCodePasteDialog by remember { mutableStateOf(false) }

    var davUrl by remember(settings.webDavUrl) { mutableStateOf(settings.webDavUrl) }
    var davUser by remember(settings.webDavUsername) { mutableStateOf(settings.webDavUsername) }
    var davPass by remember(settings.webDavPassword) { mutableStateOf(settings.webDavPassword) }
    var davEnabled by remember(settings.webDavEnabled) { mutableStateOf(settings.webDavEnabled) }
    val clipboard = LocalClipboardManager.current

    val lastBackupLabel = remember(settings.lastAutoBackupMillis) {
        if (settings.lastAutoBackupMillis <= 0L) "尚未手动分享备份"
        else SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA).format(Date(settings.lastAutoBackupMillis))
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 26.dp, vertical = 22.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // 第零行：坚果云 WebDAV 免费多设备实时同步卡片（平板 + 手机双向同步）
        Column(
            modifier = Modifier.fillMaxWidth().salonCardSurface().padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("多设备云同步（坚果云 WebDAV · 0 元/月）", fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = SalonColors.TextMain)
                    Text(cloudSyncStatusText, fontSize = 12.5.sp, color = if (settings.webDavEnabled && settings.isWebDavConfigured) SalonColors.Green else SalonColors.TextSub)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatusPill(
                        text = when {
                            cloudSyncing -> "同步中..."
                            settings.webDavEnabled && settings.isWebDavConfigured -> "自动同步已开启"
                            else -> "未开启"
                        },
                        bg = if (settings.webDavEnabled && settings.isWebDavConfigured) SalonColors.GreenBg else SalonColors.GoldBg,
                        fg = if (settings.webDavEnabled && settings.isWebDavConfigured) SalonColors.Green else SalonColors.GoldDark
                    )
                    Switch(
                        checked = davEnabled,
                        onCheckedChange = { checked ->
                            davEnabled = checked
                            onSaveWebDav(checked, davUrl, davUser, davPass)
                        }
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = davUrl,
                    onValueChange = { davUrl = it },
                    label = { Text("服务器地址（默认坚果云）") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1.1f)
                )
                OutlinedTextField(
                    value = davUser,
                    onValueChange = { davUser = it },
                    label = { Text("坚果云账号（邮箱）") },
                    placeholder = { Text("例如：xxx@qq.com") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = davPass,
                    onValueChange = { davPass = it },
                    label = { Text("第三方应用密码") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .weight(1.2f)
                        .height(44.dp)
                        .frostedGlassSlate(RoundedCornerShape(12.dp))
                        .clickable(enabled = !cloudSyncing) {
                            davEnabled = true
                            onSaveWebDav(true, davUrl, davUser, davPass)
                        },
                    contentAlignment = Alignment.Center
                ) { Text("保存并立即双向同步", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Color.White) }

                Box(
                    modifier = Modifier
                        .weight(0.9f)
                        .height(44.dp)
                        .frostedGlass(RoundedCornerShape(12.dp))
                        .clickable(enabled = !cloudSyncing) { onTestWebDav(davUrl, davUser, davPass) },
                    contentAlignment = Alignment.Center
                ) { Text("测试连接", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = SalonColors.Slate) }

                Box(
                    modifier = Modifier
                        .weight(0.9f)
                        .height(44.dp)
                        .frostedGlass(RoundedCornerShape(12.dp))
                        .clickable(enabled = !cloudSyncing) { onSyncCloudNow() },
                    contentAlignment = Alignment.Center
                ) { Text("立即同步", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = SalonColors.TextMain) }

                Box(
                    modifier = Modifier
                        .weight(1.1f)
                        .height(44.dp)
                        .frostedGlass(RoundedCornerShape(12.dp))
                        .clickable {
                            val code = onGenerateBindCode()
                            if (code != null) {
                                clipboard.setText(AnnotatedString(code))
                            }
                        },
                    contentAlignment = Alignment.Center
                ) { Text("复制手机绑定口令", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = SalonColors.GoldDark) }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .frostedGlass(RoundedCornerShape(12.dp))
                        .clickable { showBindCodePasteDialog = true },
                    contentAlignment = Alignment.Center
                ) { Text("粘贴口令登录", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = SalonColors.Slate) }
            }
        }

        // 第一行：数据防丢备份 + 本地离线语音助手
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // 卡片 1：数据安全与防丢备份
            Column(
                modifier = Modifier.weight(1f).salonCardSurface().padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("数据安全与防丢备份（0 元单机）", fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = SalonColors.TextMain)
                    StatusPill("SQLite 离线", SalonColors.GreenBg, SalonColors.Green)
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(SalonColors.BgWarmTint)
                        .border(1.dp, SalonColors.BorderWarm, RoundedCornerShape(14.dp))
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("本地目录：Documents/志芳发艺备份/", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = SalonColors.TextMain)
                        Text("上次备份：$lastBackupLabel · 共 $memberCount 位会员", fontSize = 12.sp, color = SalonColors.TextSub)
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .frostedGlassSlate(RoundedCornerShape(13.dp))
                        .clickable { onShareBackup() },
                    contentAlignment = Alignment.Center
                ) {
                    Text("一键备份数据并分享发微信 / 网盘", fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .frostedGlass(RoundedCornerShape(13.dp))
                            .clickable { onImportBackup() },
                        contentAlignment = Alignment.Center
                    ) { Text("导入备份恢复", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = SalonColors.TextMain) }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .frostedGlass(RoundedCornerShape(13.dp))
                            .clickable { onExportExcel() },
                        contentAlignment = Alignment.Center
                    ) { Text("导出 Excel 账单", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = SalonColors.TextMain) }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                        .frostedGlass(RoundedCornerShape(13.dp))
                        .clickable { onImportOldMembersCsv() },
                    contentAlignment = Alignment.Center
                ) { Text("批量导入老会员 CSV（格式：姓名,手机号,余额）", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = SalonColors.Slate) }
            }

            // 卡片 2：本地离线语音与 Qwen2.5-1.5B 模型
            Column(
                modifier = Modifier.weight(1f).salonCardSurface().padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(13.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("离线语音助手（vivo Pad3 适配）", fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = SalonColors.TextMain)
                    StatusPill(
                        text = if (voiceEngineReady) "本地语音就绪" else "正在加载模型",
                        bg = if (voiceEngineReady) SalonColors.GreenBg else SalonColors.GoldBg,
                        fg = if (voiceEngineReady) SalonColors.Green else SalonColors.GoldDark
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(SalonColors.BgWarmTint)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("自定义唤醒词", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = SalonColors.TextMain)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = wakeWordInput,
                            onValueChange = { wakeWordInput = it.take(8) },
                            singleLine = true,
                            modifier = Modifier.width(130.dp),
                            shape = RoundedCornerShape(10.dp)
                        )
                        Box(
                            modifier = Modifier
                                .height(40.dp)
                                .frostedGlass(RoundedCornerShape(10.dp))
                                .clickable { onSaveWakeWord(wakeWordInput) }
                                .padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center
                        ) { Text("保存", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = SalonColors.Slate) }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(SalonColors.BgWarmTint)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("语音识别（SenseVoice-Small int8）", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = SalonColors.TextMain)
                    Text("内置免配置 · 约 228MB", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = SalonColors.GoldDark)
                }

                // 方案 B：Qwen2.5-1.5B GGUF 本地大模型管理
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(SalonColors.BgWarmTint)
                        .border(1.dp, SalonColors.BorderWarm, RoundedCornerShape(14.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("端侧本地大模型（Qwen2.5-1.5B GGUF）", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = SalonColors.TextMain)
                            Text(llmStatusText, fontSize = 12.sp, color = if (llmLoaded) SalonColors.Green else SalonColors.TextSub)
                        }
                        Switch(checked = settings.llmEnabled, onCheckedChange = onToggleLlm)
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(40.dp)
                            .frostedGlass(RoundedCornerShape(11.dp))
                            .clickable { onPickLlmGguf() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (llmLoaded) "重新选择 GGUF 模型文件" else "导入 qwen2.5-1.5b-instruct-q4_k_m.gguf",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = SalonColors.Slate
                        )
                    }
                }
            }
        }

        // 第二行：次卡与充送规则 + 密码锁与门店活动公告
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // 卡片 3：次卡与充送规则配置
            Column(
                modifier = Modifier.weight(1f).salonCardSurface().padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("次卡与充送规则配置", fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = SalonColors.TextMain)
                    Box(
                        modifier = Modifier
                            .height(34.dp)
                            .frostedGlass(RoundedCornerShape(10.dp))
                            .clickable {
                                editingCard = CardTemplateEntity(
                                    code = "custom_${System.currentTimeMillis()}",
                                    name = "",
                                    priceCents = 10000L,
                                    totalCount = 10,
                                    sortOrder = cardTemplates.size + 1
                                )
                            }
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center
                    ) { Text("＋ 新增次卡", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = SalonColors.Slate) }
                }

                cardTemplates.forEach { tpl ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(SalonColors.BgWarmTint)
                            .clickable { editingCard = tpl }
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("${tpl.name}（永久有效）", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = SalonColors.TextMain)
                        Text("${SalonRepository.formatYuan(tpl.priceCents)} / ${tpl.totalCount} 次  ›", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = SalonColors.GoldDark)
                    }
                }

                rechargeRules.forEach { r ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(SalonColors.GoldBg)
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("满充赠礼规则", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF6B5326))
                        Text("充 ${SalonRepository.formatYuan(r.minAmountCents)} 赠 ${r.giftName}", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = SalonColors.GoldDark)
                    }
                }
            }

            // 卡片 4：密码锁与展板活动公告管理
            Column(
                modifier = Modifier.weight(1f).salonCardSurface().padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("前台密码锁与活动展板", fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = SalonColors.TextMain)
                    Box(
                        modifier = Modifier
                            .height(34.dp)
                            .frostedGlass(RoundedCornerShape(10.dp))
                            .clickable { onPreviewBoard() }
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center
                    ) { Text("预览全屏展板", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = SalonColors.Slate) }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("从全屏价目展板返回管理台需输 4 位密码", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = SalonColors.TextMain)
                        Text("防顾客或小孩误改余额", fontSize = 12.sp, color = SalonColors.TextMuted)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(
                            modifier = Modifier
                                .height(32.dp)
                                .frostedGlass(RoundedCornerShape(9.dp))
                                .clickable { showChangePinDialog = true }
                                .padding(horizontal = 10.dp),
                            contentAlignment = Alignment.Center
                        ) { Text("改密码", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = SalonColors.Slate) }
                        Switch(checked = settings.pinEnabled, onCheckedChange = onTogglePinLock)
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("扣费 / 充值语音二次确认防错", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = SalonColors.TextMain)
                        Text("查询直接播报，金额或扣次必须确认才入账", fontSize = 12.sp, color = SalonColors.TextMuted)
                    }
                    Switch(checked = settings.voiceConfirmEnabled, onCheckedChange = onToggleVoiceConfirm)
                }

                HorizontalDivider(color = SalonColors.BorderSoft)

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("展板轮播活动公告（${announcements.size} 条）", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = SalonColors.TextMain)
                    Box(
                        modifier = Modifier
                            .height(32.dp)
                            .frostedGlass(RoundedCornerShape(9.dp))
                            .clickable {
                                editingAnn = AnnouncementEntity(
                                    badge = "门店最新活动",
                                    title = "",
                                    highlightTitle = "",
                                    description = "",
                                    bulletPoints = "",
                                    sortOrder = announcements.size + 1
                                )
                            }
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center
                    ) { Text("＋ 发布新活动", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = SalonColors.Slate) }
                }

                announcements.forEach { ann ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(11.dp))
                            .background(SalonColors.BgWarmTint)
                            .clickable { editingAnn = ann }
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = if (ann.enabled) "展示中" else "已下架",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (ann.enabled) SalonColors.Green else SalonColors.TextMuted,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (ann.enabled) SalonColors.GreenBg else Color(0xFFE9E4D9))
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                            Text(
                                text = "${ann.title} ${ann.highlightTitle}".trim(),
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (ann.enabled) SalonColors.TextMain else SalonColors.TextMuted
                            )
                        }
                        Text("编辑 ›", fontSize = 12.5.sp, color = SalonColors.GoldDark, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    // 粘贴多设备绑定口令弹窗
    if (showBindCodePasteDialog) {
        var codeInput by remember { mutableStateOf("") }
        Dialog(onDismissRequest = { showBindCodePasteDialog = false }) {
            Column(
                modifier = Modifier.width(440.dp).clip(RoundedCornerShape(22.dp)).background(Color.White).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("粘贴多设备绑定口令", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = SalonColors.TextMain)
                Text("将主设备复制的 ZFSYNC1:... 口令粘贴到下方，点击确定即可自动配置并同步全店数据。", fontSize = 12.5.sp, color = SalonColors.TextSub)
                OutlinedTextField(
                    value = codeInput,
                    onValueChange = { codeInput = it },
                    label = { Text("绑定口令") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(modifier = Modifier.weight(1f).height(44.dp).frostedGlass(RoundedCornerShape(12.dp)).clickable { showBindCodePasteDialog = false }, contentAlignment = Alignment.Center) {
                        Text("取消", fontWeight = FontWeight.Bold)
                    }
                    Box(modifier = Modifier.weight(1f).height(44.dp).frostedGlassSlate(RoundedCornerShape(12.dp)).clickable {
                        if (codeInput.isNotBlank()) {
                            onApplyBindCode(codeInput)
                            showBindCodePasteDialog = false
                        }
                    }, contentAlignment = Alignment.Center) {
                        Text("确认绑定并同步", fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            }
        }
    }

    // 修改密码弹窗（必须先校验原始密码）
    if (showChangePinDialog) {
        var oldPin by remember { mutableStateOf("") }
        var newPin by remember { mutableStateOf("") }
        var confirmPin by remember { mutableStateOf("") }
        var errorMsg by remember { mutableStateOf<String?>(null) }

        Dialog(onDismissRequest = { showChangePinDialog = false }) {
            Column(
                modifier = Modifier
                    .width(400.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color.White)
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("修改 4 位管理密码", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = SalonColors.TextMain)
                Text("请先验证当前管理密码，验证通过后设置新密码", fontSize = 12.5.sp, color = SalonColors.TextSub)

                OutlinedTextField(
                    value = oldPin,
                    onValueChange = {
                        oldPin = it.filter { ch -> ch.isDigit() }.take(4)
                        errorMsg = null
                    },
                    label = { Text("原始 4 位管理密码") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = newPin,
                    onValueChange = {
                        newPin = it.filter { ch -> ch.isDigit() }.take(4)
                        errorMsg = null
                    },
                    label = { Text("输入新的 4 位数字密码") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = confirmPin,
                    onValueChange = {
                        confirmPin = it.filter { ch -> ch.isDigit() }.take(4)
                        errorMsg = null
                    },
                    label = { Text("再次确认新的 4 位密码") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                errorMsg?.let { msg ->
                    Text(
                        text = msg,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = SalonColors.Coral
                    )
                }

                Row(
                    modifier = Modifier.padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .frostedGlass(RoundedCornerShape(12.dp))
                            .clickable { showChangePinDialog = false },
                        contentAlignment = Alignment.Center
                    ) { Text("取消", fontWeight = FontWeight.Bold, color = SalonColors.TextMain) }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .frostedGlassSlate(RoundedCornerShape(12.dp))
                            .clickable {
                                when {
                                    oldPin.length != 4 -> errorMsg = "请输入 4 位原始密码"
                                    newPin.length != 4 -> errorMsg = "请输入 4 位新密码"
                                    newPin != confirmPin -> errorMsg = "两次输入的新密码不一致"
                                    else -> {
                                        onChangePin(oldPin, newPin)
                                            .onSuccess { showChangePinDialog = false }
                                            .onFailure {
                                                errorMsg = it.message ?: "原始密码错误，请重新输入"
                                                oldPin = ""
                                            }
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) { Text("验证并保存", fontWeight = FontWeight.Bold, color = Color.White) }
                }
            }
        }
    }

    // 编辑次卡模板弹窗
    editingCard?.let { card ->
        var name by remember(card) { mutableStateOf(card.name) }
        var priceText by remember(card) { mutableStateOf((card.priceCents / 100L).toString()) }
        var countText by remember(card) { mutableStateOf(card.totalCount.toString()) }
        var sub by remember(card) { mutableStateOf(card.subtitle) }
        Dialog(onDismissRequest = { editingCard = null }) {
            Column(
                modifier = Modifier.width(440.dp).clip(RoundedCornerShape(22.dp)).background(Color.White).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(if (card.id == 0L) "新增永久次卡" else "编辑次卡套餐", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("次卡名称") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = priceText, onValueChange = { priceText = it.filter { c -> c.isDigit() } }, label = { Text("售价（元）") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = countText, onValueChange = { countText = it.filter { c -> c.isDigit() } }, label = { Text("总次数") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(value = sub, onValueChange = { sub = it }, label = { Text("展板卖点说明") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(modifier = Modifier.weight(1f).height(44.dp).frostedGlass(RoundedCornerShape(12.dp)).clickable { editingCard = null }, contentAlignment = Alignment.Center) { Text("取消", fontWeight = FontWeight.Bold) }
                    Box(modifier = Modifier.weight(1f).height(44.dp).frostedGlassSlate(RoundedCornerShape(12.dp)).clickable {
                        val p = (priceText.toLongOrNull() ?: 100L) * 100L
                        val cnt = (countText.toIntOrNull() ?: 8).coerceAtLeast(1)
                        if (name.isNotBlank()) {
                            onSaveCardTemplate(card.copy(name = name.trim(), priceCents = p, totalCount = cnt, subtitle = sub.trim()))
                            editingCard = null
                        }
                    }, contentAlignment = Alignment.Center) { Text("保存套餐", fontWeight = FontWeight.Bold, color = Color.White) }
                }
            }
        }
    }

    // 编辑活动公告弹窗（支持上架 / 下架与删除，实时同步 SQLite 数据库）
    editingAnn?.let { ann ->
        var badge by remember(ann) { mutableStateOf(ann.badge) }
        var title by remember(ann) { mutableStateOf(ann.title) }
        var hl by remember(ann) { mutableStateOf(ann.highlightTitle) }
        var desc by remember(ann) { mutableStateOf(ann.description) }
        var bullets by remember(ann) { mutableStateOf(ann.bulletPoints) }
        var enabled by remember(ann) { mutableStateOf(ann.enabled) }
        Dialog(onDismissRequest = { editingAnn = null }) {
            Column(
                modifier = Modifier.width(520.dp).clip(RoundedCornerShape(22.dp)).background(Color.White).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(if (ann.id == 0L) "发布新门店活动" else "编辑展板活动", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = if (enabled) "当前上架展示" else "已下架（不展示）",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (enabled) SalonColors.Green else SalonColors.TextMuted
                        )
                        Switch(checked = enabled, onCheckedChange = { enabled = it })
                    }
                }
                OutlinedTextField(value = badge, onValueChange = { badge = it }, label = { Text("顶部角标") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("主标题第一行") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = hl, onValueChange = { hl = it }, label = { Text("金色高亮标题") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("活动说明正文") }, maxLines = 3, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = bullets, onValueChange = { bullets = it }, label = { Text("要点列表（每行一条）") }, maxLines = 3, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (ann.id != 0L) {
                        Box(modifier = Modifier.height(44.dp).frostedGlass(RoundedCornerShape(12.dp)).clickable { onDeleteAnnouncement(ann.id); editingAnn = null }.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                            Text("删除", fontWeight = FontWeight.Bold, color = SalonColors.Coral)
                        }
                    }
                    Box(modifier = Modifier.weight(1f).height(44.dp).frostedGlass(RoundedCornerShape(12.dp)).clickable { editingAnn = null }, contentAlignment = Alignment.Center) { Text("取消", fontWeight = FontWeight.Bold) }
                    Box(modifier = Modifier.weight(1f).height(44.dp).frostedGlassSlate(RoundedCornerShape(12.dp)).clickable {
                        if (title.isNotBlank()) {
                            onSaveAnnouncement(
                                ann.copy(
                                    badge = badge.trim(),
                                    title = title.trim(),
                                    highlightTitle = hl.trim(),
                                    description = desc.trim(),
                                    bulletPoints = bullets.trim(),
                                    enabled = enabled
                                )
                            )
                            editingAnn = null
                        }
                    }, contentAlignment = Alignment.Center) { Text("保存同步数据库", fontWeight = FontWeight.Bold, color = Color.White) }
                }
            }
        }
    }
}

@Composable
private fun StatusPill(text: String, bg: Color, fg: Color) {
    Text(
        text = text,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        color = fg,
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .padding(horizontal = 12.dp, vertical = 4.dp)
    )
}
