package com.zhifang.salon.ui.phone

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zhifang.salon.data.db.*
import com.zhifang.salon.data.repo.AppSettings
import com.zhifang.salon.data.repo.SalonRepository
import com.zhifang.salon.ui.SalonViewModel
import com.zhifang.salon.ui.cashier.CashierActionMode
import com.zhifang.salon.ui.components.NewMemberDialog
import com.zhifang.salon.ui.components.QrZoomDialog
import com.zhifang.salon.ui.components.rememberQrBitmap
import com.zhifang.salon.ui.theme.*
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToLong

private enum class PhoneTab(val label: String, val icon: ImageVector) {
    CASHIER("收银", Icons.Outlined.PointOfSale),
    MEMBERS("会员", Icons.Outlined.People),
    STATS("统计", Icons.Outlined.PieChart),
    SETTINGS("设置", Icons.Outlined.Settings)
}

/** 安卓手机竖屏专属轻量管理端（约 18MB，与店内 vivo Pad3 通过坚果云 WebDAV 自动双向同步） */
@Composable
fun PhoneRootApp(
    vm: SalonViewModel,
    onLaunchShare: (Intent) -> Unit
) {
    val restorePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { vm.restoreBackupFromUri(it) }
    }
    val csvImportPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { vm.importOldMembersCsv(it) }
    }

    var currentTab by remember { mutableStateOf(PhoneTab.MEMBERS) }
    var detailMemberId by remember { mutableStateOf<Long?>(null) }
    var showActionSheet by remember { mutableStateOf(false) }
    var zoomQrState by remember { mutableStateOf<Pair<String, ImageBitmap>?>(null) }

    val settings by vm.settings.collectAsStateWithLifecycle()
    val allMembers by vm.allMembers.collectAsStateWithLifecycle()
    val allMemberPasses by vm.allMemberPasses.collectAsStateWithLifecycle()
    val allPendingGifts by vm.allPendingGifts.collectAsStateWithLifecycle()
    val recentTransactions by vm.recentTransactions.collectAsStateWithLifecycle()
    val templates by vm.cardTemplates.collectAsStateWithLifecycle()
    val rechargeRules by vm.rechargeRules.collectAsStateWithLifecycle()
    val announcements by vm.announcements.collectAsStateWithLifecycle()

    val activeMember by vm.activeMember.collectAsStateWithLifecycle()
    val activeMemberPasses by vm.activeMemberPasses.collectAsStateWithLifecycle()
    val activeMemberPendingGifts by vm.activeMemberPendingGifts.collectAsStateWithLifecycle()
    val activeMemberTransactions by vm.activeMemberTransactions.collectAsStateWithLifecycle()

    val actionMode by vm.actionMode.collectAsStateWithLifecycle()
    val selectedTemplateId by vm.selectedTemplateId.collectAsStateWithLifecycle()
    val passUseCount by vm.passUseCount.collectAsStateWithLifecycle()
    val customRechargeText by vm.customRechargeText.collectAsStateWithLifecycle()
    val deductAmountText by vm.deductAmountText.collectAsStateWithLifecycle()
    val deductNote by vm.deductNote.collectAsStateWithLifecycle()
    val buyPayWithBalance by vm.buyPayWithBalance.collectAsStateWithLifecycle()

    val showNewMemberDialog by vm.showNewMemberDialog.collectAsStateWithLifecycle()
    val cloudSyncing by vm.cloudSyncing.collectAsStateWithLifecycle()
    val cloudSyncStatusText by vm.cloudSyncStatusText.collectAsStateWithLifecycle()
    val toastMsg by vm.toastMessage.collectAsStateWithLifecycle()

    val payQrBitmap = rememberQrBitmap(settings.customPayQrPath, "qr/wechat-pay-qr.jpg")

    LaunchedEffect(toastMsg) {
        if (toastMsg != null) {
            delay(2800L)
            vm.consumeToast()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFFF6F1E7), Color(0xFFEEE8DC))))
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 顶部紧凑品牌与云同步状态栏
            PhoneTopBar(
                configured = settings.isWebDavConfigured && settings.webDavEnabled,
                syncing = cloudSyncing,
                onSyncClick = {
                    if (settings.isWebDavConfigured) {
                        vm.syncCloudNow(silent = false)
                    } else {
                        currentTab = PhoneTab.SETTINGS
                        vm.showToast("请先在设置页绑定坚果云账号或粘贴口令")
                    }
                }
            )
            HorizontalDivider(color = SalonColors.BorderWarm, thickness = 1.dp)

            // 中间内容区
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (currentTab) {
                    PhoneTab.MEMBERS -> PhoneMembersTab(
                        allMembers = allMembers,
                        allMemberPasses = allMemberPasses,
                        allPendingGifts = allPendingGifts,
                        onOpenNewMember = { vm.showNewMemberDialog.value = true },
                        onOpenMemberDetail = { detailMemberId = it.id }
                    )

                    PhoneTab.CASHIER -> PhoneCashierTab(
                        allMembers = allMembers,
                        member = activeMember,
                        templates = templates,
                        rechargeRules = rechargeRules,
                        memberPasses = activeMemberPasses,
                        pendingGifts = activeMemberPendingGifts,
                        transactions = activeMemberTransactions,
                        onPickMember = { vm.pickMember(it) },
                        onClaimGift = { vm.claimGift(it) },
                        onReverseTx = { vm.reverseTx(it) },
                        onClickPassCard = { tplId ->
                            vm.selectPassTemplate(tplId)
                            showActionSheet = true
                        },
                        onClickAction = { mode ->
                            vm.actionMode.value = mode
                            showActionSheet = true
                        }
                    )

                    PhoneTab.STATS -> PhoneStatsTab(
                        allMembers = allMembers,
                        pendingGifts = allPendingGifts,
                        allTransactions = recentTransactions,
                        onExportExcel = { vm.exportExcelAndShare(onLaunchShare) }
                    )

                    PhoneTab.SETTINGS -> PhoneSettingsTab(
                        settings = settings,
                        memberCount = allMembers.size,
                        cloudSyncing = cloudSyncing,
                        cloudSyncStatusText = cloudSyncStatusText,
                        cardTemplates = templates,
                        rechargeRules = rechargeRules,
                        announcements = announcements,
                        onSaveWebDav = { en, u, a, p -> vm.saveWebDavConfig(en, u, a, p, syncImmediately = true) },
                        onTestWebDav = { u, a, p -> vm.testWebDavConnection(u, a, p) },
                        onSyncNow = { vm.syncCloudNow(silent = false) },
                        onGenerateBindCode = {
                            val code = vm.generateBindCode()
                            if (code != null) vm.showToast("已复制多设备绑定口令，可发微信给其他设备")
                            else vm.showToast("请先填写并保存坚果云账号与应用密码")
                            code
                        },
                        onApplyBindCode = { vm.applyBindCodeAndSync(it) },
                        onSaveCardTemplate = { vm.saveCardTemplate(it) },
                        onSaveAnnouncement = { vm.saveAnnouncement(it) },
                        onDeleteAnnouncement = { vm.deleteAnnouncement(it) },
                        onShareBackup = { vm.shareBackupToWeChat(onLaunchShare) },
                        onImportBackup = { restorePicker.launch(arrayOf("*/*")) },
                        onExportExcel = { vm.exportExcelAndShare(onLaunchShare) },
                        onImportOldMembersCsv = { csvImportPicker.launch(arrayOf("text/*", "*/*")) }
                    )
                }
            }

            // 底部 4 Tab 导航栏
            PhoneBottomNavBar(
                currentTab = currentTab,
                onSelect = { currentTab = it }
            )
        }

        // 会员详情弹窗（查看完整手机号、余额、次卡、编辑、删除、去收银）
        detailMemberId?.let { id ->
            val target = allMembers.firstOrNull { it.id == id }
            if (target == null) {
                detailMemberId = null
            } else {
                PhoneMemberDetailDialog(
                    member = target,
                    templates = templates,
                    memberPasses = allMemberPasses.filter { it.memberId == target.id },
                    pendingGifts = allPendingGifts.filter { it.memberId == target.id },
                    onDismiss = { detailMemberId = null },
                    onUpdateProfile = { newName, newPhone, onDone ->
                        vm.updateMemberProfile(target.id, newName, newPhone, onDone)
                    },
                    onDeleteMember = {
                        vm.deleteMember(target.id)
                        detailMemberId = null
                    },
                    onGoToCashier = {
                        vm.openMemberInCashier(target)
                        detailMemberId = null
                        currentTab = PhoneTab.CASHIER
                    }
                )
            }
        }

        // 手机收银操作确认弹窗（次卡核销 / 充300 / 充500 / 自定义储值 / 自定义扣费 / 办次卡）
        if (showActionSheet && activeMember != null) {
            PhoneCashierActionDialog(
                member = activeMember!!,
                templates = templates,
                rechargeRules = rechargeRules,
                memberPasses = activeMemberPasses,
                payQrBitmap = payQrBitmap,
                actionMode = actionMode,
                selectedTemplateId = selectedTemplateId,
                passUseCount = passUseCount,
                customRechargeText = customRechargeText,
                deductAmountText = deductAmountText,
                deductNote = deductNote,
                buyPayWithBalance = buyPayWithBalance,
                onSelectTemplateId = { vm.selectedTemplateId.value = it },
                onPassCountChange = { vm.passUseCount.value = it },
                onCustomRechargeChange = { vm.customRechargeText.value = it },
                onDeductAmountChange = { vm.deductAmountText.value = it },
                onDeductNoteChange = { vm.deductNote.value = it },
                onBuyPayModeChange = { vm.buyPayWithBalance.value = it },
                onZoomQr = { title -> payQrBitmap?.let { zoomQrState = title to it } },
                onConfirm = {
                    vm.commitCashierAction()
                    showActionSheet = false
                },
                onDismiss = { showActionSheet = false }
            )
        }

        // 新建会员弹窗（复用支持仅填姓名/手机号 + 自定义各次卡初始余次的组件）
        if (showNewMemberDialog) {
            NewMemberDialog(
                initialQuery = "",
                templates = templates,
                onDismiss = { vm.showNewMemberDialog.value = false },
                onCreate = { n, p, b, initialPasses, onError ->
                    vm.createMember(n, p, b, initialPasses, onError)
                }
            )
        }

        zoomQrState?.let { (title, bmp) ->
            QrZoomDialog(title = title, bitmap = bmp, onDismiss = { zoomQrState = null })
        }

        // 顶部 Toast
        toastMsg?.let { msg ->
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 12.dp, start = 20.dp, end = 20.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0xEB22384C))
                    .border(1.dp, Color(0x80C4A265), RoundedCornerShape(999.dp))
                    .padding(horizontal = 20.dp, vertical = 10.dp)
            ) {
                Text(msg, color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun PhoneTopBar(
    configured: Boolean,
    syncing: Boolean,
    onSyncClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xCCF5F0E6))
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(SalonColors.Slate),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Outlined.ContentCut, contentDescription = null, tint = SalonColors.GoldBright, modifier = Modifier.size(20.dp))
            }
            Column {
                Text("志芳发艺", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = SalonColors.TextMain)
                Text("掌上多设备管理端", fontSize = 11.sp, color = SalonColors.TextMuted)
            }
        }

        Row(
            modifier = Modifier
                .height(34.dp)
                .frostedGlass()
                .clickable(enabled = !syncing) { onSyncClick() }
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            syncing -> SalonColors.Gold
                            configured -> SalonColors.GreenDot
                            else -> SalonColors.TextMuted
                        }
                    )
            )
            Text(
                text = when {
                    syncing -> "同步中..."
                    configured -> "云同步"
                    else -> "配置同步"
                },
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
                color = SalonColors.Slate
            )
        }
    }
}

@Composable
private fun PhoneBottomNavBar(
    currentTab: PhoneTab,
    onSelect: (PhoneTab) -> Unit
) {
    Surface(
        color = Color(0xF5FCFAF5),
        shadowElevation = 10.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
            HorizontalDivider(color = SalonColors.BorderWarm, thickness = 1.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(62.dp)
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically
            ) {
                PhoneTab.entries.forEach { tab ->
                    val selected = tab == currentTab
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable { onSelect(tab) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = tab.label,
                            tint = if (selected) SalonColors.Slate else SalonColors.TextMuted,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = tab.label,
                            fontSize = 11.5.sp,
                            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                            color = if (selected) SalonColors.Slate else SalonColors.TextMuted
                        )
                    }
                }
            }
        }
    }
}

// =========================================================================================
// Tab 1: 手机竖屏会员列表页
// =========================================================================================
@Composable
private fun PhoneMembersTab(
    allMembers: List<MemberEntity>,
    allMemberPasses: List<MemberPassEntity>,
    allPendingGifts: List<GiftRecordEntity>,
    onOpenNewMember: () -> Unit,
    onOpenMemberDetail: (MemberEntity) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val passesByMember = remember(allMemberPasses) { allMemberPasses.groupBy { it.memberId } }
    val giftsByMember = remember(allPendingGifts) { allPendingGifts.groupBy { it.memberId } }

    val filtered = remember(allMembers, query) {
        val kw = query.trim()
        if (kw.isEmpty()) allMembers
        else allMembers.filter {
            it.name.contains(kw, ignoreCase = true) ||
                it.phone.contains(kw) ||
                it.phoneTail4.contains(kw)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "全部会员（${filtered.size}/${allMembers.size}）",
                fontSize = 17.sp,
                fontWeight = FontWeight.ExtraBold,
                color = SalonColors.TextMain
            )
            Row(
                modifier = Modifier
                    .height(38.dp)
                    .frostedGlassSlate()
                    .clickable { onOpenNewMember() }
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(Icons.Outlined.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                Text("新会员", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
        }

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("输入顾客姓名或手机号数字筛选", fontSize = 13.5.sp) },
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(19.dp)) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) {
                        Icon(Icons.Outlined.Close, contentDescription = "清空", modifier = Modifier.size(18.dp))
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        )

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (allMembers.isEmpty()) "暂无会员档案，可点右上角「＋ 新会员」或去设置页同步云端数据" else "未找到匹配会员",
                    fontSize = 14.sp,
                    color = SalonColors.TextMuted
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 12.dp)
            ) {
                items(filtered, key = { it.id }) { m ->
                    val remainPasses = passesByMember[m.id].orEmpty().sumOf { it.remainCount }
                    val giftCnt = giftsByMember[m.id].orEmpty().sumOf { it.count }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .salonCardSurface(RoundedCornerShape(16.dp), elevation = 4.dp)
                            .clickable { onOpenMemberDetail(m) }
                            .padding(horizontal = 14.dp, vertical = 13.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(11.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(SalonColors.Slate),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(SalonRepository.avatarChar(m), color = SalonColors.GoldBright, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                            }
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(SalonRepository.displayName(m), fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = SalonColors.TextMain)
                                    if (giftCnt > 0) {
                                        Text(
                                            "待领赠品",
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = SalonColors.GoldDark,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(999.dp))
                                                .background(SalonColors.GoldBg)
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Text(SalonRepository.displayPhone(m.phone), fontSize = 13.sp, color = SalonColors.TextSub)
                            }
                        }

                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = SalonRepository.formatYuanFixed(m.balanceCents),
                                fontSize = 16.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = SalonColors.Slate
                            )
                            Text(
                                text = if (remainPasses > 0) "次卡余 $remainPasses 次" else "暂无次卡",
                                fontSize = 11.5.sp,
                                color = if (remainPasses > 0) SalonColors.GoldDark else SalonColors.TextMuted
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PhoneMemberDetailDialog(
    member: MemberEntity,
    templates: List<CardTemplateEntity>,
    memberPasses: List<MemberPassEntity>,
    pendingGifts: List<GiftRecordEntity>,
    onDismiss: () -> Unit,
    onUpdateProfile: (String, String, (Result<MemberEntity>) -> Unit) -> Unit,
    onDeleteMember: () -> Unit,
    onGoToCashier: () -> Unit
) {
    var editing by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val passMap = remember(memberPasses) { memberPasses.associateBy { it.templateId } }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .heightIn(max = 680.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(Color(0xFAFCFAF5))
                .border(1.dp, Color.White, RoundedCornerShape(22.dp))
        ) {
            Box(modifier = Modifier.fillMaxWidth().height(5.dp).background(SalonColors.Gold))
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(
                            modifier = Modifier.size(44.dp).clip(CircleShape).background(SalonColors.Slate),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(SalonRepository.avatarChar(member), color = SalonColors.GoldBright, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                        }
                        Column {
                            Text(SalonRepository.displayName(member), fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = SalonColors.TextMain)
                            Text(SalonRepository.displayPhone(member.phone), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = SalonColors.Slate)
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Outlined.Close, contentDescription = "关闭")
                    }
                }

                // 余额卡
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Brush.linearGradient(listOf(Color(0xFF2D4860), Color(0xFF1F3447))))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text("当前储值余额（全店通用）", fontSize = 12.sp, color = Color(0xCCFFFFFF))
                    Text(SalonRepository.formatYuanFixed(member.balanceCents), fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                }

                // 永久次卡明细
                Text("名下永久次卡", fontSize = 14.5.sp, fontWeight = FontWeight.ExtraBold, color = SalonColors.TextMain)
                templates.forEach { tpl ->
                    val pass = passMap[tpl.id]
                    val remain = pass?.remainCount ?: 0
                    val total = pass?.totalCount ?: tpl.totalCount
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (remain > 0) SalonColors.GoldBg else SalonColors.BgWarmTint)
                            .border(1.dp, if (remain > 0) SalonColors.GoldBorder else SalonColors.BorderSoft, RoundedCornerShape(12.dp))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(tpl.name, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = SalonColors.TextMain)
                        Text(
                            text = if (remain > 0) "剩 $remain / $total 次" else if (pass != null) "已用完 (0次)" else "未办理",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (remain > 0) Color(0xFF7B571A) else SalonColors.TextMuted
                        )
                    }
                }

                if (pendingGifts.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(SalonColors.GoldBg)
                            .padding(12.dp)
                    ) {
                        Text("待领取洗发水赠品", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = SalonColors.GoldDark)
                        pendingGifts.forEach { g ->
                            Text("• ${g.giftName} × ${g.count}", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF6B4D18))
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .frostedGlassSlate(RoundedCornerShape(13.dp))
                        .clickable { onGoToCashier() },
                    contentAlignment = Alignment.Center
                ) { Text("前往收银台记账 / 充值", fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = Color.White) }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .frostedGlass(RoundedCornerShape(12.dp))
                            .clickable { editing = true },
                        contentAlignment = Alignment.Center
                    ) { Text("编辑资料", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = SalonColors.Slate) }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(SalonColors.CoralBg)
                            .border(1.dp, SalonColors.Coral.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                            .clickable { confirmDelete = true },
                        contentAlignment = Alignment.Center
                    ) { Text("删除会员", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = SalonColors.Coral) }
                }
            }
        }
    }

    if (editing) {
        var name by remember(member) { mutableStateOf(member.name) }
        var phone by remember(member) { mutableStateOf(member.phone) }
        var err by remember { mutableStateOf<String?>(null) }
        Dialog(onDismissRequest = { editing = false }) {
            Column(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("编辑姓名与手机号", fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
                OutlinedTextField(value = name, onValueChange = { name = it; err = null }, label = { Text("顾客姓名（与手机号至少填一项）") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = phone, onValueChange = { phone = it.filter { c -> c.isDigit() }.take(11); err = null }, label = { Text("完整手机号（选填）") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.fillMaxWidth())
                err?.let { Text(it, fontSize = 12.5.sp, color = SalonColors.Coral) }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(modifier = Modifier.weight(1f).height(42.dp).frostedGlass(RoundedCornerShape(11.dp)).clickable { editing = false }, contentAlignment = Alignment.Center) { Text("取消", fontWeight = FontWeight.Bold) }
                    Box(modifier = Modifier.weight(1f).height(42.dp).frostedGlassSlate(RoundedCornerShape(11.dp)).clickable {
                        onUpdateProfile(name, phone) { res ->
                            res.onSuccess { editing = false }.onFailure { err = it.message }
                        }
                    }, contentAlignment = Alignment.Center) { Text("保存", fontWeight = FontWeight.Bold, color = Color.White) }
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("确认永久删除该会员？", fontWeight = FontWeight.ExtraBold) },
            text = { Text("将从本地及云端同步删除「${SalonRepository.displayName(member)}」的余额、次卡和历史流水，不可撤销。") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; onDeleteMember() }) {
                    Text("确认删除", color = SalonColors.Coral, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("取消") }
            }
        )
    }
}

// =========================================================================================
// Tab 2: 手机竖屏收银台
// =========================================================================================
@Composable
private fun PhoneCashierTab(
    allMembers: List<MemberEntity>,
    member: MemberEntity?,
    templates: List<CardTemplateEntity>,
    rechargeRules: List<RechargeRuleEntity>,
    memberPasses: List<MemberPassEntity>,
    pendingGifts: List<GiftRecordEntity>,
    transactions: List<TransactionEntity>,
    onPickMember: (MemberEntity) -> Unit,
    onClaimGift: (Long) -> Unit,
    onReverseTx: (Long) -> Unit,
    onClickPassCard: (Long) -> Unit,
    onClickAction: (CashierActionMode) -> Unit
) {
    var search by remember { mutableStateOf("") }
    val matched = remember(allMembers, search) {
        val kw = search.trim()
        if (kw.isEmpty()) emptyList()
        else allMembers.filter { it.name.contains(kw, ignoreCase = true) || it.phone.contains(kw) }.take(5)
    }
    val passMap = remember(memberPasses) { memberPasses.associateBy { it.templateId } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 搜索切换会员
        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            placeholder = { Text("输入姓名或手机号数字切换结账会员", fontSize = 13.5.sp) },
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(19.dp)) },
            trailingIcon = {
                if (search.isNotEmpty()) {
                    IconButton(onClick = { search = "" }) { Icon(Icons.Outlined.Close, contentDescription = null, modifier = Modifier.size(18.dp)) }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        )

        if (search.trim().isNotEmpty()) {
            Column(
                modifier = Modifier.fillMaxWidth().salonCardSurface(RoundedCornerShape(14.dp)).padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (matched.isEmpty()) {
                    Text("未找到包含「${search.trim()}」的会员", fontSize = 13.sp, color = SalonColors.TextMuted, modifier = Modifier.padding(10.dp))
                } else {
                    matched.forEach { m ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(SalonColors.BgWarmTint)
                                .clickable {
                                    onPickMember(m)
                                    search = ""
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("${SalonRepository.displayName(m)} · ${SalonRepository.maskPhone(m.phone)}", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text(SalonRepository.formatYuanFixed(m.balanceCents), fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = SalonColors.Slate)
                        }
                    }
                }
            }
        }

        if (member == null) {
            Box(
                modifier = Modifier.fillMaxWidth().salonCardSurface().padding(28.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("暂无选中会员，请前往「会员」页新建或从上方搜索", fontSize = 14.sp, color = SalonColors.TextSub)
            }
            return
        }

        // 当前会员余额与待领赠品卡
        Column(
            modifier = Modifier.fillMaxWidth().salonCardSurface(RoundedCornerShape(18.dp)).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text(SalonRepository.displayName(member), fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, color = SalonColors.TextMain)
                    Text(SalonRepository.displayPhone(member.phone), fontSize = 13.5.sp, color = SalonColors.TextSub)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("储值余额", fontSize = 11.5.sp, color = SalonColors.TextMuted)
                    Text(SalonRepository.formatYuanFixed(member.balanceCents), fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = SalonColors.Slate)
                }
            }

            pendingGifts.forEach { g ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(SalonColors.GoldBg)
                        .border(1.dp, SalonColors.GoldBorder, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("待领：${g.giftName} × ${g.count}", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF6B5326))
                    Box(
                        modifier = Modifier.frostedGlass().clickable { onClaimGift(g.id) }.padding(horizontal = 12.dp, vertical = 5.dp)
                    ) { Text("确认已领", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = SalonColors.GoldDark) }
                }
            }
        }

        // 永久次卡核销（点即弹出核销确认框）
        Text("永久次卡核销（点击核销扣次）", fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = SalonColors.TextMain)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            templates.forEach { tpl ->
                val pass = passMap[tpl.id]
                val remain = pass?.remainCount ?: 0
                val total = pass?.totalCount ?: 0
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .salonCardSurface(RoundedCornerShape(14.dp), elevation = 4.dp)
                        .clickable { onClickPassCard(tpl.id) }
                        .padding(horizontal = 15.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(tpl.name, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = SalonColors.TextMain)
                        Text("${SalonRepository.formatYuan(tpl.priceCents)} / ${tpl.totalCount}次 · 永久有效", fontSize = 11.5.sp, color = SalonColors.TextMuted)
                    }
                    Text(
                        text = if (total > 0) "剩 $remain / $total 次 ›" else "未办理 ›",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (remain > 0) SalonColors.Slate else SalonColors.TextMuted
                    )
                }
            }
        }

        // 快捷充值、扣费与办次卡（2 + 3 布局）
        Text("快捷充值 / 扣费 / 办次卡", fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = SalonColors.TextMain)
        val r300 = rechargeRules.getOrNull(0)?.shortLabel ?: "充300送58洗发水"
        val r500 = rechargeRules.getOrNull(1)?.shortLabel ?: "充500送128洗发水"
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier.weight(1f).height(44.dp).frostedGlassGold(RoundedCornerShape(13.dp)).clickable { onClickAction(CashierActionMode.RECHARGE_300) },
                contentAlignment = Alignment.Center
            ) { Text(r300, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = SalonColors.TextMain, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            Box(
                modifier = Modifier.weight(1f).height(44.dp).frostedGlassSlate(RoundedCornerShape(13.dp)).clickable { onClickAction(CashierActionMode.RECHARGE_500) },
                contentAlignment = Alignment.Center
            ) { Text(r500, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier.weight(1f).height(42.dp).frostedGlass(RoundedCornerShape(12.dp)).clickable { onClickAction(CashierActionMode.CUSTOM_RECHARGE) },
                contentAlignment = Alignment.Center
            ) { Text("自定义储值", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = SalonColors.TextMain) }
            Box(
                modifier = Modifier.weight(1f).height(42.dp).frostedGlass(RoundedCornerShape(12.dp)).clickable { onClickAction(CashierActionMode.CUSTOM_DEDUCT) },
                contentAlignment = Alignment.Center
            ) { Text("自定义扣费", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = SalonColors.TextMain) }
            Box(
                modifier = Modifier.weight(1f).height(42.dp).frostedGlass(RoundedCornerShape(12.dp)).clickable { onClickAction(CashierActionMode.BUY_CARD) },
                contentAlignment = Alignment.Center
            ) { Text("办次卡", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = SalonColors.Slate) }
        }

        // 近期流水（支持冲正）
        Text("该会员近期流水", fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = SalonColors.TextMain)
        Column(modifier = Modifier.fillMaxWidth().salonCardSurface(RoundedCornerShape(14.dp))) {
            if (transactions.isEmpty()) {
                Text("暂无消费与充值记录", fontSize = 13.sp, color = SalonColors.TextMuted, modifier = Modifier.padding(18.dp))
            } else {
                val fmt = remember { SimpleDateFormat("MM-dd HH:mm", Locale.CHINA) }
                transactions.take(8).forEachIndexed { idx, tx ->
                    val deltaStr = when {
                        tx.type == "PASS_USE" -> "扣${-tx.passDelta}次"
                        tx.type == "BUY_CARD_OFFLINE" -> "+${tx.passDelta}次"
                        tx.type == "GIFT_CLAIM" -> "赠品已领"
                        tx.type == "REVERSE" -> "已退回"
                        tx.amountCents > 0 -> "+${SalonRepository.formatYuan(tx.amountCents)}"
                        tx.amountCents < 0 -> SalonRepository.formatYuan(tx.amountCents)
                        else -> "-"
                    }
                    val canRev = !tx.reversed && tx.type != "REVERSE" && tx.type != "GIFT_CLAIM"
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${tx.typeLabel} · $deltaStr", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = SalonColors.TextMain)
                            Text("${fmt.format(Date(tx.createdAt))} · ${tx.note}", fontSize = 11.5.sp, color = SalonColors.TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (canRev) {
                            Text(
                                "冲正",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = SalonColors.Slate,
                                modifier = Modifier
                                    .frostedGlass()
                                    .clickable { onReverseTx(tx.id) }
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        } else if (tx.reversed) {
                            Text("已冲正", fontSize = 11.5.sp, color = SalonColors.TextMuted)
                        }
                    }
                    if (idx < minOf(transactions.size, 8) - 1) HorizontalDivider(color = SalonColors.BorderSoft)
                }
            }
        }
    }
}

@Composable
private fun PhoneCashierActionDialog(
    member: MemberEntity,
    templates: List<CardTemplateEntity>,
    rechargeRules: List<RechargeRuleEntity>,
    memberPasses: List<MemberPassEntity>,
    payQrBitmap: ImageBitmap?,
    actionMode: CashierActionMode,
    selectedTemplateId: Long?,
    passUseCount: Int,
    customRechargeText: String,
    deductAmountText: String,
    deductNote: String,
    buyPayWithBalance: Boolean,
    onSelectTemplateId: (Long) -> Unit,
    onPassCountChange: (Int) -> Unit,
    onCustomRechargeChange: (String) -> Unit,
    onDeductAmountChange: (String) -> Unit,
    onDeductNoteChange: (String) -> Unit,
    onBuyPayModeChange: (Boolean) -> Unit,
    onZoomQr: (String) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val curTpl = templates.firstOrNull { it.id == selectedTemplateId } ?: templates.firstOrNull()
    val curPass = curTpl?.let { t -> memberPasses.firstOrNull { it.templateId == t.id } }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .heightIn(max = 660.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(Color(0xFAFCFAF5))
                .border(1.dp, Color.White, RoundedCornerShape(22.dp))
        ) {
            Box(modifier = Modifier.fillMaxWidth().height(5.dp).background(SalonColors.Gold))
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = when (actionMode) {
                        CashierActionMode.PASS_USE -> "${curTpl?.name ?: "永久次卡"} · 核销扣次"
                        CashierActionMode.RECHARGE_300 -> "一次性充 300 赠 58 元洗发水"
                        CashierActionMode.RECHARGE_500 -> "一次性充 500 赠 128 元洗发水"
                        CashierActionMode.CUSTOM_RECHARGE -> "自定义金额储值"
                        CashierActionMode.CUSTOM_DEDUCT -> "储值余额扣费"
                        CashierActionMode.BUY_CARD -> "办理永久次卡"
                    },
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = SalonColors.TextMain
                )
                Text("当前会员：${SalonRepository.displayName(member)} · 余额 ${SalonRepository.formatYuanFixed(member.balanceCents)}", fontSize = 13.sp, color = SalonColors.TextSub)

                when (actionMode) {
                    CashierActionMode.PASS_USE -> {
                        val before = curPass?.remainCount ?: 0
                        val after = (before - passUseCount).coerceAtLeast(0)
                        Box(
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(SalonColors.BgWarmTint).padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (before <= 0) "当前剩余 0 次，请先办理此次卡" else "原余 $before 次  −  本次 $passUseCount 次  =  结余 $after 次",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (before <= 0) SalonColors.Coral else SalonColors.Slate
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("核销次数：", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Box(modifier = Modifier.size(38.dp).frostedGlass(RoundedCornerShape(10.dp)).clickable { if (passUseCount > 1) onPassCountChange(passUseCount - 1) }, contentAlignment = Alignment.Center) { Text("−", fontSize = 20.sp, fontWeight = FontWeight.Bold) }
                            Text("$passUseCount 次", fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
                            Box(modifier = Modifier.size(38.dp).frostedGlass(RoundedCornerShape(10.dp)).clickable { if (passUseCount < before) onPassCountChange(passUseCount + 1) }, contentAlignment = Alignment.Center) { Text("＋", fontSize = 18.sp, fontWeight = FontWeight.Bold) }
                        }
                    }

                    CashierActionMode.RECHARGE_300, CashierActionMode.RECHARGE_500 -> {
                        val rule = if (actionMode == CashierActionMode.RECHARGE_500) rechargeRules.getOrNull(1) else rechargeRules.getOrNull(0)
                        val amt = rule?.minAmountCents ?: if (actionMode == CashierActionMode.RECHARGE_500) 50000L else 30000L
                        val gift = rule?.giftName ?: if (actionMode == CashierActionMode.RECHARGE_500) "128元洗发水" else "58元洗发水"
                        Column(
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(SalonColors.GoldBg).padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text("充值后余额：${SalonRepository.formatYuan(member.balanceCents + amt)}", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = SalonColors.Slate)
                            Text("自动登记待领赠品：$gift × 1", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = SalonColors.GoldDark)
                        }
                        if (payQrBitmap != null) {
                            PhonePayQrPreview(payQrBitmap) { onZoomQr("志芳发艺 · 微信收款码") }
                        }
                    }

                    CashierActionMode.CUSTOM_RECHARGE -> {
                        OutlinedTextField(
                            value = customRechargeText,
                            onValueChange = { onCustomRechargeChange(it.filter { c -> c.isDigit() || c == '.' }) },
                            label = { Text("输入储值金额（元）") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(100, 200, 300, 500, 1000).forEach { v ->
                                Box(
                                    modifier = Modifier.weight(1f).height(34.dp).frostedGlass().clickable { onCustomRechargeChange(v.toString()) },
                                    contentAlignment = Alignment.Center
                                ) { Text("¥$v", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                            }
                        }
                        if (payQrBitmap != null) {
                            PhonePayQrPreview(payQrBitmap) { onZoomQr("志芳发艺 · 微信收款码") }
                        }
                    }

                    CashierActionMode.CUSTOM_DEDUCT -> {
                        val amtCents = ((deductAmountText.toDoubleOrNull() ?: 0.0) * 100).roundToLong()
                        OutlinedTextField(
                            value = deductAmountText,
                            onValueChange = { onDeductAmountChange(it.filter { c -> c.isDigit() || c == '.' }) },
                            label = { Text("输入扣费金额（元）") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(20, 30, 40, 50, 100).forEach { v ->
                                Box(
                                    modifier = Modifier.weight(1f).height(34.dp).frostedGlass().clickable { onDeductAmountChange(v.toString()) },
                                    contentAlignment = Alignment.Center
                                ) { Text("¥$v", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                            }
                        }
                        OutlinedTextField(
                            value = deductNote,
                            onValueChange = onDeductNoteChange,
                            label = { Text("消费备注（如剪发、烫染）") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (amtCents > member.balanceCents) {
                            Text("提示：当前余额不足", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = SalonColors.Coral)
                        }
                    }

                    CashierActionMode.BUY_CARD -> {
                        Text("选择次卡套餐", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            templates.forEach { tpl ->
                                val sel = tpl.id == curTpl?.id
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(11.dp))
                                        .background(if (sel) SalonColors.Slate else SalonColors.BgWarmTint)
                                        .clickable { onSelectTemplateId(tpl.id) }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(tpl.name, fontWeight = FontWeight.Bold, color = if (sel) Color.White else SalonColors.TextMain)
                                    Text("${SalonRepository.formatYuan(tpl.priceCents)} / ${tpl.totalCount}次", fontWeight = FontWeight.Bold, color = if (sel) SalonColors.GoldBright else SalonColors.GoldDark)
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(
                                modifier = Modifier.weight(1f).height(40.dp).then(if (buyPayWithBalance) Modifier.frostedGlassSlate(RoundedCornerShape(11.dp)) else Modifier.frostedGlass(RoundedCornerShape(11.dp))).clickable { onBuyPayModeChange(true) },
                                contentAlignment = Alignment.Center
                            ) { Text("储值余额扣款", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (buyPayWithBalance) Color.White else SalonColors.TextMain) }
                            Box(
                                modifier = Modifier.weight(1f).height(40.dp).then(if (!buyPayWithBalance) Modifier.frostedGlassSlate(RoundedCornerShape(11.dp)) else Modifier.frostedGlass(RoundedCornerShape(11.dp))).clickable { onBuyPayModeChange(false) },
                                contentAlignment = Alignment.Center
                            ) { Text("线下微信收款", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (!buyPayWithBalance) Color.White else SalonColors.TextMain) }
                        }
                        if (!buyPayWithBalance && payQrBitmap != null) {
                            PhonePayQrPreview(payQrBitmap) { onZoomQr("志芳发艺 · 微信收款码") }
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(modifier = Modifier.weight(1f).height(46.dp).frostedGlass(RoundedCornerShape(12.dp)).clickable { onDismiss() }, contentAlignment = Alignment.Center) {
                        Text("取消", fontWeight = FontWeight.Bold, color = SalonColors.TextMain)
                    }
                    Box(modifier = Modifier.weight(1.4f).height(46.dp).frostedGlassSlate(RoundedCornerShape(12.dp)).clickable { onConfirm() }, contentAlignment = Alignment.Center) {
                        Text("确认入账", fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
private fun PhonePayQrPreview(bitmap: ImageBitmap, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White)
            .border(1.dp, SalonColors.BorderWarm, RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Image(bitmap = bitmap, contentDescription = "微信收款码", contentScale = ContentScale.Crop, modifier = Modifier.size(64.dp).clip(RoundedCornerShape(8.dp)))
        Column {
            Text("微信收款码（点击全屏放大）", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = SalonColors.TextMain)
            Text("收款后点击下方「确认入账」自动同步平板", fontSize = 11.5.sp, color = SalonColors.TextSub)
        }
    }
}

// =========================================================================================
// Tab 3: 手机竖屏经营统计
// =========================================================================================
@Composable
private fun PhoneStatsTab(
    allMembers: List<MemberEntity>,
    pendingGifts: List<GiftRecordEntity>,
    allTransactions: List<TransactionEntity>,
    onExportExcel: () -> Unit
) {
    val todayStart = remember {
        Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
    val todayTxs = remember(allTransactions, todayStart) { allTransactions.filter { it.createdAt >= todayStart && !it.reversed } }
    val todayIncome = todayTxs.filter { it.type == "RECHARGE" || it.type == "BUY_CARD_OFFLINE" }.sumOf { it.amountCents }
    val totalBalance = allMembers.sumOf { it.balanceCents }
    val pendingGiftTotal = pendingGifts.sumOf { it.count }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PhoneStatCard("今日实收", SalonRepository.formatYuanFixed(todayIncome), Modifier.weight(1f))
            PhoneStatCard("会员总数", "${allMembers.size} 位", Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PhoneStatCard("总未消费余额", SalonRepository.formatYuanFixed(totalBalance), Modifier.weight(1f))
            PhoneStatCard("待领洗发水", "$pendingGiftTotal 瓶", Modifier.weight(1f))
        }

        Box(
            modifier = Modifier.fillMaxWidth().height(44.dp).frostedGlassSlate(RoundedCornerShape(13.dp)).clickable { onExportExcel() },
            contentAlignment = Alignment.Center
        ) { Text("导出 Excel 会员与对账表", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White) }

        Text("全店近期交易流水", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = SalonColors.TextMain)
        Column(modifier = Modifier.fillMaxWidth().salonCardSurface(RoundedCornerShape(16.dp))) {
            val fmt = remember { SimpleDateFormat("MM-dd HH:mm", Locale.CHINA) }
            if (allTransactions.isEmpty()) {
                Text("暂无流水记录", fontSize = 13.sp, color = SalonColors.TextMuted, modifier = Modifier.padding(18.dp))
            } else {
                allTransactions.take(25).forEachIndexed { idx, tx ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${tx.memberNameSnapshot} · ${tx.typeLabel}", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = SalonColors.TextMain)
                            Text("${fmt.format(Date(tx.createdAt))} · ${tx.note}", fontSize = 11.5.sp, color = SalonColors.TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        val rightText = when {
                            tx.type == "PASS_USE" -> "扣${-tx.passDelta}次"
                            tx.amountCents > 0 -> "+${SalonRepository.formatYuan(tx.amountCents)}"
                            tx.amountCents < 0 -> SalonRepository.formatYuan(tx.amountCents)
                            else -> tx.typeLabel
                        }
                        Text(rightText, fontSize = 13.5.sp, fontWeight = FontWeight.ExtraBold, color = SalonColors.Slate)
                    }
                    if (idx < minOf(allTransactions.size, 25) - 1) HorizontalDivider(color = SalonColors.BorderSoft)
                }
            }
        }
    }
}

@Composable
private fun PhoneStatCard(label: String, value: String, modifier: Modifier) {
    Column(
        modifier = modifier.salonCardSurface(RoundedCornerShape(16.dp), elevation = 4.dp).padding(15.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Text(label, fontSize = 12.sp, color = SalonColors.TextMuted)
        Text(value, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, color = SalonColors.Slate)
    }
}

// =========================================================================================
// Tab 4: 手机竖屏设置（坚果云多设备同步 + 门店活动上下架 + 套餐与备份）
// =========================================================================================
@Composable
private fun PhoneSettingsTab(
    settings: AppSettings,
    memberCount: Int,
    cloudSyncing: Boolean,
    cloudSyncStatusText: String,
    cardTemplates: List<CardTemplateEntity>,
    rechargeRules: List<RechargeRuleEntity>,
    announcements: List<AnnouncementEntity>,
    onSaveWebDav: (Boolean, String, String, String) -> Unit,
    onTestWebDav: (String, String, String) -> Unit,
    onSyncNow: () -> Unit,
    onGenerateBindCode: () -> String?,
    onApplyBindCode: (String) -> Unit,
    onSaveCardTemplate: (CardTemplateEntity) -> Unit,
    onSaveAnnouncement: (AnnouncementEntity) -> Unit,
    onDeleteAnnouncement: (Long) -> Unit,
    onShareBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onExportExcel: () -> Unit,
    onImportOldMembersCsv: () -> Unit
) {
    var davUrl by remember(settings.webDavUrl) { mutableStateOf(settings.webDavUrl) }
    var davUser by remember(settings.webDavUsername) { mutableStateOf(settings.webDavUsername) }
    var davPass by remember(settings.webDavPassword) { mutableStateOf(settings.webDavPassword) }
    var davEnabled by remember(settings.webDavEnabled) { mutableStateOf(settings.webDavEnabled) }
    var showPasteBindDialog by remember { mutableStateOf(false) }
    var editingAnn by remember { mutableStateOf<AnnouncementEntity?>(null) }
    var editingCard by remember { mutableStateOf<CardTemplateEntity?>(null) }
    val clipboard = LocalClipboardManager.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 卡片 1：坚果云 WebDAV 多设备云同步
        Column(
            modifier = Modifier.fillMaxWidth().salonCardSurface(RoundedCornerShape(18.dp)).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(11.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("坚果云多设备云同步（0元）", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = SalonColors.TextMain)
                    Text(cloudSyncStatusText, fontSize = 12.sp, color = if (settings.webDavEnabled && settings.isWebDavConfigured) SalonColors.Green else SalonColors.TextSub)
                }
                Switch(
                    checked = davEnabled,
                    onCheckedChange = {
                        davEnabled = it
                        onSaveWebDav(it, davUrl, davUser, davPass)
                    }
                )
            }

            // 手机最常用：直接粘贴主平板发来的绑定口令一键登录
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .frostedGlassGold(RoundedCornerShape(12.dp))
                    .clickable { showPasteBindDialog = true },
                contentAlignment = Alignment.Center
            ) { Text("粘贴平板绑定口令 · 一键登录同步", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = SalonColors.TextMain) }

            OutlinedTextField(value = davUrl, onValueChange = { davUrl = it }, label = { Text("服务器地址") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = davUser, onValueChange = { davUser = it }, label = { Text("坚果云账号（邮箱）") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(
                value = davPass,
                onValueChange = { davPass = it },
                label = { Text("坚果云应用密码") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier.weight(1.3f).height(42.dp).frostedGlassSlate(RoundedCornerShape(11.dp)).clickable(enabled = !cloudSyncing) {
                        davEnabled = true
                        onSaveWebDav(true, davUrl, davUser, davPass)
                    },
                    contentAlignment = Alignment.Center
                ) { Text("保存并同步", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Color.White) }
                Box(
                    modifier = Modifier.weight(1f).height(42.dp).frostedGlass(RoundedCornerShape(11.dp)).clickable(enabled = !cloudSyncing) { onTestWebDav(davUrl, davUser, davPass) },
                    contentAlignment = Alignment.Center
                ) { Text("测试连接", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = SalonColors.Slate) }
                Box(
                    modifier = Modifier.weight(1f).height(42.dp).frostedGlass(RoundedCornerShape(11.dp)).clickable(enabled = !cloudSyncing) { onSyncNow() },
                    contentAlignment = Alignment.Center
                ) { Text("立即同步", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = SalonColors.TextMain) }
            }

            Box(
                modifier = Modifier.fillMaxWidth().height(38.dp).frostedGlass(RoundedCornerShape(11.dp)).clickable {
                    onGenerateBindCode()?.let { clipboard.setText(AnnotatedString(it)) }
                },
                contentAlignment = Alignment.Center
            ) { Text("复制当前绑定口令（给其他设备粘贴登录）", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = SalonColors.GoldDark) }
        }

        // 卡片 2：门店活动管理（手机改完自动同步到店内平板展板）
        Column(
            modifier = Modifier.fillMaxWidth().salonCardSurface(RoundedCornerShape(18.dp)).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("门店活动管理（${announcements.size} 条）", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = SalonColors.TextMain)
                Box(
                    modifier = Modifier
                        .height(32.dp)
                        .frostedGlass(RoundedCornerShape(9.dp))
                        .clickable {
                            editingAnn = AnnouncementEntity(
                                badge = "门店最新活动", title = "", highlightTitle = "",
                                description = "", bulletPoints = "", sortOrder = announcements.size + 1
                            )
                        }
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center
                ) { Text("＋ 新活动", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = SalonColors.Slate) }
            }
            announcements.forEach { ann ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(11.dp))
                        .background(SalonColors.BgWarmTint)
                        .clickable { editingAnn = ann }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (ann.enabled) "展示中" else "已下架",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (ann.enabled) SalonColors.Green else SalonColors.TextMuted,
                            modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(if (ann.enabled) SalonColors.GreenBg else Color(0xFFE9E4D9)).padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                        Text("${ann.title} ${ann.highlightTitle}".trim(), fontSize = 13.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text("编辑 ›", fontSize = 12.5.sp, color = SalonColors.GoldDark, fontWeight = FontWeight.Bold)
                }
            }
        }

        // 卡片 3：次卡套餐管理
        Column(
            modifier = Modifier.fillMaxWidth().salonCardSurface(RoundedCornerShape(18.dp)).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("次卡与充送规则", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = SalonColors.TextMain)
                Box(
                    modifier = Modifier.height(32.dp).frostedGlass(RoundedCornerShape(9.dp)).clickable {
                        editingCard = CardTemplateEntity(code = "custom_${System.currentTimeMillis()}", name = "", priceCents = 10000L, totalCount = 10, sortOrder = cardTemplates.size + 1)
                    }.padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center
                ) { Text("＋ 新增次卡", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = SalonColors.Slate) }
            }
            cardTemplates.forEach { tpl ->
                Row(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(SalonColors.BgWarmTint).clickable { editingCard = tpl }.padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(tpl.name, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                    Text("${SalonRepository.formatYuan(tpl.priceCents)} / ${tpl.totalCount}次 ›", fontSize = 13.sp, color = SalonColors.GoldDark, fontWeight = FontWeight.Bold)
                }
            }
            rechargeRules.forEach { r ->
                Row(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(SalonColors.GoldBg).padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("满充赠礼", fontSize = 13.sp, color = Color(0xFF6B5326))
                    Text("充 ${SalonRepository.formatYuan(r.minAmountCents)} 赠 ${r.giftName}", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = SalonColors.GoldDark)
                }
            }
        }

        // 卡片 4：本地备份与恢复
        Column(
            modifier = Modifier.fillMaxWidth().salonCardSurface(RoundedCornerShape(18.dp)).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("本地防丢备份（当前 $memberCount 位会员）", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = SalonColors.TextMain)
            Box(modifier = Modifier.fillMaxWidth().height(42.dp).frostedGlassSlate(RoundedCornerShape(11.dp)).clickable { onShareBackup() }, contentAlignment = Alignment.Center) {
                Text("一键备份发微信 / 网盘", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(modifier = Modifier.weight(1f).height(40.dp).frostedGlass(RoundedCornerShape(11.dp)).clickable { onImportBackup() }, contentAlignment = Alignment.Center) { Text("导入 .zfbak 恢复", fontSize = 12.5.sp, fontWeight = FontWeight.Bold) }
                Box(modifier = Modifier.weight(1f).height(40.dp).frostedGlass(RoundedCornerShape(11.dp)).clickable { onExportExcel() }, contentAlignment = Alignment.Center) { Text("导出 Excel", fontSize = 12.5.sp, fontWeight = FontWeight.Bold) }
            }
            Box(modifier = Modifier.fillMaxWidth().height(38.dp).frostedGlass(RoundedCornerShape(11.dp)).clickable { onImportOldMembersCsv() }, contentAlignment = Alignment.Center) {
                Text("批量导入老会员 CSV", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = SalonColors.Slate)
            }
        }
    }

    if (showPasteBindDialog) {
        var codeInput by remember { mutableStateOf("") }
        Dialog(onDismissRequest = { showPasteBindDialog = false }) {
            Column(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("粘贴绑定口令一键登录", fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
                Text("粘贴主平板复制的 ZFSYNC1:... 口令，确认后自动绑定坚果云并同步全部会员和活动。", fontSize = 12.5.sp, color = SalonColors.TextSub)
                OutlinedTextField(value = codeInput, onValueChange = { codeInput = it }, label = { Text("绑定口令") }, maxLines = 4, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(modifier = Modifier.weight(1f).height(42.dp).frostedGlass(RoundedCornerShape(11.dp)).clickable { showPasteBindDialog = false }, contentAlignment = Alignment.Center) { Text("取消", fontWeight = FontWeight.Bold) }
                    Box(modifier = Modifier.weight(1f).height(42.dp).frostedGlassSlate(RoundedCornerShape(11.dp)).clickable {
                        if (codeInput.isNotBlank()) {
                            onApplyBindCode(codeInput)
                            showPasteBindDialog = false
                        }
                    }, contentAlignment = Alignment.Center) { Text("绑定并同步", fontWeight = FontWeight.Bold, color = Color.White) }
                }
            }
        }
    }

    editingAnn?.let { ann ->
        var badge by remember(ann) { mutableStateOf(ann.badge) }
        var title by remember(ann) { mutableStateOf(ann.title) }
        var hl by remember(ann) { mutableStateOf(ann.highlightTitle) }
        var desc by remember(ann) { mutableStateOf(ann.description) }
        var bullets by remember(ann) { mutableStateOf(ann.bulletPoints) }
        var enabled by remember(ann) { mutableStateOf(ann.enabled) }
        Dialog(onDismissRequest = { editingAnn = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Column(
                modifier = Modifier.fillMaxWidth(0.92f).heightIn(max = 640.dp).clip(RoundedCornerShape(20.dp)).background(Color.White).verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(if (ann.id == 0L) "发布新活动" else "编辑门店活动", fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(if (enabled) "上架展示" else "已下架", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (enabled) SalonColors.Green else SalonColors.TextMuted)
                        Switch(checked = enabled, onCheckedChange = { enabled = it })
                    }
                }
                OutlinedTextField(value = badge, onValueChange = { badge = it }, label = { Text("顶部角标") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("主标题") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = hl, onValueChange = { hl = it }, label = { Text("金色高亮标题") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("活动说明正文") }, maxLines = 3, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = bullets, onValueChange = { bullets = it }, label = { Text("要点（每行一条）") }, maxLines = 3, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (ann.id != 0L) {
                        Box(modifier = Modifier.height(42.dp).frostedGlass(RoundedCornerShape(11.dp)).clickable { onDeleteAnnouncement(ann.id); editingAnn = null }.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                            Text("删除", color = SalonColors.Coral, fontWeight = FontWeight.Bold)
                        }
                    }
                    Box(modifier = Modifier.weight(1f).height(42.dp).frostedGlass(RoundedCornerShape(11.dp)).clickable { editingAnn = null }, contentAlignment = Alignment.Center) { Text("取消", fontWeight = FontWeight.Bold) }
                    Box(modifier = Modifier.weight(1f).height(42.dp).frostedGlassSlate(RoundedCornerShape(11.dp)).clickable {
                        if (title.isNotBlank()) {
                            onSaveAnnouncement(ann.copy(badge = badge.trim(), title = title.trim(), highlightTitle = hl.trim(), description = desc.trim(), bulletPoints = bullets.trim(), enabled = enabled))
                            editingAnn = null
                        }
                    }, contentAlignment = Alignment.Center) { Text("保存同步", fontWeight = FontWeight.Bold, color = Color.White) }
                }
            }
        }
    }

    editingCard?.let { card ->
        var name by remember(card) { mutableStateOf(card.name) }
        var priceText by remember(card) { mutableStateOf((card.priceCents / 100L).toString()) }
        var countText by remember(card) { mutableStateOf(card.totalCount.toString()) }
        var sub by remember(card) { mutableStateOf(card.subtitle) }
        Dialog(onDismissRequest = { editingCard = null }) {
            Column(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(if (card.id == 0L) "新增永久次卡" else "编辑次卡套餐", fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("次卡名称") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = priceText, onValueChange = { priceText = it.filter { c -> c.isDigit() } }, label = { Text("售价(元)") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = countText, onValueChange = { countText = it.filter { c -> c.isDigit() } }, label = { Text("总次数") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(value = sub, onValueChange = { sub = it }, label = { Text("卖点说明") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(modifier = Modifier.weight(1f).height(42.dp).frostedGlass(RoundedCornerShape(11.dp)).clickable { editingCard = null }, contentAlignment = Alignment.Center) { Text("取消", fontWeight = FontWeight.Bold) }
                    Box(modifier = Modifier.weight(1f).height(42.dp).frostedGlassSlate(RoundedCornerShape(11.dp)).clickable {
                        if (name.isNotBlank()) {
                            onSaveCardTemplate(card.copy(name = name.trim(), priceCents = (priceText.toLongOrNull() ?: 100L) * 100L, totalCount = (countText.toIntOrNull() ?: 8).coerceAtLeast(1), subtitle = sub.trim()))
                            editingCard = null
                        }
                    }, contentAlignment = Alignment.Center) { Text("保存同步", fontWeight = FontWeight.Bold, color = Color.White) }
                }
            }
        }
    }
}
