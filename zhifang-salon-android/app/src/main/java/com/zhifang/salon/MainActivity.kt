package com.zhifang.salon

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zhifang.salon.ui.SalonViewModel
import com.zhifang.salon.ui.board.DisplayBoardScreen
import com.zhifang.salon.ui.cashier.CashierScreen
import com.zhifang.salon.ui.components.*
import com.zhifang.salon.ui.customer.CustomerConfirmScreen
import com.zhifang.salon.ui.members.MembersScreen
import com.zhifang.salon.ui.phone.PhoneRootApp
import com.zhifang.salon.ui.settings.SettingsScreen
import com.zhifang.salon.ui.stats.StatsScreen
import com.zhifang.salon.ui.theme.SalonColors
import com.zhifang.salon.ui.theme.ZhifangSalonTheme
import com.zhifang.salon.ui.voice.VoiceAssistantDialog
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private val vm: SalonViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!BuildConfig.IS_PHONE) {
            // 平板放前台常亮防息屏 + 沉浸横屏
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            WindowCompat.setDecorFitsSystemWindows(window, false)
            WindowInsetsControllerCompat(window, window.decorView).apply {
                hide(WindowInsetsCompat.Type.statusBars() or WindowInsetsCompat.Type.navigationBars())
                systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            // 手机竖屏轻量端保留系统状态栏与导航栏，边到边优雅沉浸
            WindowCompat.setDecorFitsSystemWindows(window, false)
        }

        setContent {
            ZhifangSalonTheme {
                if (BuildConfig.IS_PHONE) {
                    PhoneRootApp(
                        vm = vm,
                        onLaunchShare = { intent -> startActivity(intent) }
                    )
                } else {
                    ZhifangRootApp(
                        vm = vm,
                        onLaunchShare = { intent -> startActivity(intent) }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        vm.onAppResumed(granted)
    }
}

@Composable
private fun ZhifangRootApp(
    vm: SalonViewModel,
    onLaunchShare: (android.content.Intent) -> Unit
) {
    val context = LocalContext.current

    // 申请麦克风权限以启动离线唤醒词监听
    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) vm.startVoiceEngineIfPermitted()
        else vm.showToast("未授予麦克风权限，离线语音助手暂不可用")
    }

    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            vm.startVoiceEngineIfPermitted()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    // 文件导入选择器
    val restorePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { vm.restoreBackupFromUri(it) }
    }
    val csvImportPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { vm.importOldMembersCsv(it) }
    }
    val ggufImportPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { vm.importAndLoadLlmUri(it) }
    }

    val activeTab by vm.activeTab.collectAsStateWithLifecycle()
    val showDisplayBoard by vm.showDisplayBoard.collectAsStateWithLifecycle()
    val showCustomerConfirm by vm.showCustomerConfirm.collectAsStateWithLifecycle()
    val showNewMemberDialog by vm.showNewMemberDialog.collectAsStateWithLifecycle()
    val showPinPurpose by vm.showPinDialogPurpose.collectAsStateWithLifecycle()
    val toastMsg by vm.toastMessage.collectAsStateWithLifecycle()

    val settings by vm.settings.collectAsStateWithLifecycle()
    val allMembers by vm.allMembers.collectAsStateWithLifecycle()
    val allMemberPasses by vm.allMemberPasses.collectAsStateWithLifecycle()
    val memberListSelectedId by vm.memberListSelectedId.collectAsStateWithLifecycle()
    val activeMember by vm.activeMember.collectAsStateWithLifecycle()
    val templates by vm.cardTemplates.collectAsStateWithLifecycle()
    val rechargeRules by vm.rechargeRules.collectAsStateWithLifecycle()
    val announcements by vm.announcements.collectAsStateWithLifecycle()
    val allPendingGifts by vm.allPendingGifts.collectAsStateWithLifecycle()
    val recentTransactions by vm.recentTransactions.collectAsStateWithLifecycle()
    val activeMemberPasses by vm.activeMemberPasses.collectAsStateWithLifecycle()
    val activeMemberPendingGifts by vm.activeMemberPendingGifts.collectAsStateWithLifecycle()
    val activeMemberTransactions by vm.activeMemberTransactions.collectAsStateWithLifecycle()

    val searchQuery by vm.searchQuery.collectAsStateWithLifecycle()
    val searchResults by vm.searchResults.collectAsStateWithLifecycle()
    val keypadOpen by vm.keypadOpen.collectAsStateWithLifecycle()

    val actionMode by vm.actionMode.collectAsStateWithLifecycle()
    val selectedTemplateId by vm.selectedTemplateId.collectAsStateWithLifecycle()
    val passUseCount by vm.passUseCount.collectAsStateWithLifecycle()
    val customRechargeText by vm.customRechargeText.collectAsStateWithLifecycle()
    val deductAmountText by vm.deductAmountText.collectAsStateWithLifecycle()
    val deductNote by vm.deductNote.collectAsStateWithLifecycle()
    val buyPayWithBalance by vm.buyPayWithBalance.collectAsStateWithLifecycle()
    val lastReceiptSummary by vm.lastReceiptSummary.collectAsStateWithLifecycle()

    val showVoiceDialog by vm.showVoiceDialog.collectAsStateWithLifecycle()
    val voiceTranscript by vm.voiceTranscript.collectAsStateWithLifecycle()
    val parsedVoiceCmd by vm.parsedVoiceCommand.collectAsStateWithLifecycle()
    val llmReplyText by vm.llmReplyText.collectAsStateWithLifecycle()
    val ragSourceSummary by vm.ragSourceSummary.collectAsStateWithLifecycle()
    val voiceReady by vm.voiceEngine.engineReady.collectAsStateWithLifecycle()
    val isVoiceListening by vm.voiceEngine.isRecordingCommand.collectAsStateWithLifecycle()
    val isVoiceProcessing by vm.voiceEngine.isProcessingSpeech.collectAsStateWithLifecycle()
    val llmLoaded by vm.llmLoaded.collectAsStateWithLifecycle()
    val llmStatusText by vm.llmStatusText.collectAsStateWithLifecycle()
    val cloudSyncing by vm.cloudSyncing.collectAsStateWithLifecycle()
    val cloudSyncStatusText by vm.cloudSyncStatusText.collectAsStateWithLifecycle()

    val payQrBitmap = rememberQrBitmap(settings.customPayQrPath, "qr/wechat-pay-qr.jpg")
    val ownerQrBitmap = rememberQrBitmap(settings.customOwnerQrPath, "qr/wechat-owner-qr.jpg")
    var zoomQrState by remember { mutableStateOf<Pair<String, ImageBitmap>?>(null) }

    val pendingGiftMemberIds = remember(allPendingGifts) { allPendingGifts.map { it.memberId }.toSet() }

    // 自动消失 Toast
    LaunchedEffect(toastMsg) {
        if (toastMsg != null) {
            delay(2800L)
            vm.consumeToast()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    colors = listOf(Color(0xFFF5F0E6), Color(0xFFF0EBE0), Color(0xFFF4EFE4))
                )
            )
    ) {
        // 主工作台框架
        Row(modifier = Modifier.fillMaxSize()) {
            LeftNavRail(
                activeTab = activeTab,
                voiceReady = voiceReady,
                backupReady = settings.lastAutoBackupMillis > 0L,
                onSelectTab = { tab ->
                    when (tab) {
                        MainNavTab.BOARD -> vm.showDisplayBoard.value = true
                        MainNavTab.MEMBERS -> vm.openMembersTab()
                        else -> vm.activeTab.value = tab
                    }
                },
                onLockClick = { vm.showPinDialogPurpose.value = "manual" }
            )

            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                Column(modifier = Modifier.fillMaxSize()) {
                    TopBarHeader(
                        searchQuery = searchQuery,
                        keypadOpen = keypadOpen,
                        wakeWord = settings.wakeWord,
                        onSearchChange = { vm.onSearchQueryChanged(it) },
                        onToggleKeypad = { vm.keypadOpen.value = !keypadOpen },
                        onOpenVoice = { vm.openVoiceAssistantManual() }
                    )
                    HorizontalDivider(color = Color(0xBFE5DEC9), thickness = 1.dp)

                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        when (activeTab) {
                            MainNavTab.CASHIER -> CashierScreen(
                                member = activeMember,
                                templates = templates,
                                rechargeRules = rechargeRules,
                                memberPasses = activeMemberPasses,
                                pendingGifts = activeMemberPendingGifts,
                                transactions = activeMemberTransactions,
                                payQrBitmap = payQrBitmap,
                                actionMode = actionMode,
                                selectedTemplateId = selectedTemplateId,
                                passUseCount = passUseCount,
                                customRechargeText = customRechargeText,
                                deductAmountText = deductAmountText,
                                deductNote = deductNote,
                                buyPayWithBalance = buyPayWithBalance,
                                onSelectActionMode = { vm.actionMode.value = it },
                                onSelectPassTemplate = { vm.selectPassTemplate(it) },
                                onPassCountChange = { vm.passUseCount.value = it },
                                onCustomRechargeChange = { vm.customRechargeText.value = it },
                                onDeductAmountChange = { vm.deductAmountText.value = it },
                                onDeductNoteChange = { vm.deductNote.value = it },
                                onBuyPayModeChange = { vm.buyPayWithBalance.value = it },
                                onClaimGift = { vm.claimGift(it) },
                                onReverseTx = { vm.reverseTx(it) },
                                onCommitAction = { vm.commitCashierAction() },
                                onResetAction = { vm.resetCashierAction() },
                                onOpenCustomerConfirm = { vm.showCustomerConfirm.value = true },
                                onZoomPayQr = { title ->
                                    payQrBitmap?.let { zoomQrState = title to it }
                                }
                            )

                            MainNavTab.MEMBERS -> MembersScreen(
                                allMembers = allMembers,
                                selectedMemberId = memberListSelectedId,
                                templates = templates,
                                allMemberPasses = allMemberPasses,
                                allPendingGifts = allPendingGifts,
                                onSelectMember = { vm.selectMemberInList(it) },
                                onOpenNewMember = { vm.showNewMemberDialog.value = true },
                                onUpdateMemberProfile = { id, name, phone, onDone ->
                                    vm.updateMemberProfile(id, name, phone, onDone)
                                },
                                onDeleteMember = { vm.deleteMember(it) },
                                onGoToCashier = { vm.openMemberInCashier(it) }
                            )

                            MainNavTab.STATS -> StatsScreen(
                                allMembers = allMembers,
                                pendingGifts = allPendingGifts,
                                allTransactions = recentTransactions,
                                onExportExcel = { vm.exportExcelAndShare(onLaunchShare) }
                            )

                            MainNavTab.SETTINGS -> SettingsScreen(
                                settings = settings,
                                memberCount = allMembers.size,
                                voiceEngineReady = voiceReady,
                                llmLoaded = llmLoaded,
                                llmStatusText = llmStatusText,
                                cloudSyncing = cloudSyncing,
                                cloudSyncStatusText = cloudSyncStatusText,
                                cardTemplates = templates,
                                rechargeRules = rechargeRules,
                                announcements = announcements,
                                onShareBackup = { vm.shareBackupToWeChat(onLaunchShare) },
                                onImportBackup = { restorePicker.launch(arrayOf("*/*")) },
                                onExportExcel = { vm.exportExcelAndShare(onLaunchShare) },
                                onImportOldMembersCsv = { csvImportPicker.launch(arrayOf("text/*", "*/*")) },
                                onSaveWebDav = { en, u, a, p -> vm.saveWebDavConfig(en, u, a, p, syncImmediately = true) },
                                onTestWebDav = { u, a, p -> vm.testWebDavConnection(u, a, p) },
                                onSyncCloudNow = { vm.syncCloudNow(silent = false) },
                                onGenerateBindCode = {
                                    val code = vm.generateBindCode()
                                    if (code != null) vm.showToast("已复制手机绑定口令，请发到微信在手机端粘贴登录")
                                    else vm.showToast("请先填写并保存坚果云账号与应用密码")
                                    code
                                },
                                onApplyBindCode = { vm.applyBindCodeAndSync(it) },
                                onSaveWakeWord = { vm.updateWakeWord(it) },
                                onToggleLlm = { vm.toggleLlm(it) },
                                onPickLlmGguf = { ggufImportPicker.launch(arrayOf("*/*")) },
                                onTogglePinLock = { vm.setPinEnabled(it) },
                                onChangePin = { oldPin, newPin -> vm.changePinWithVerify(oldPin, newPin) },
                                onToggleVoiceConfirm = { vm.setVoiceConfirmEnabled(it) },
                                onSaveCardTemplate = { vm.saveCardTemplate(it) },
                                onSaveAnnouncement = { vm.saveAnnouncement(it) },
                                onDeleteAnnouncement = { vm.deleteAnnouncement(it) },
                                onPreviewBoard = { vm.showDisplayBoard.value = true }
                            )

                            MainNavTab.BOARD -> Unit
                        }
                    }
                }

                // 点击空白收起下拉搜索/数字键盘
                if (searchQuery.trim().isNotEmpty() || keypadOpen) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = 78.dp)
                            .clickable(
                                indication = null,
                                interactionSource = remember { MutableInteractionSource() }
                            ) {
                                vm.keypadOpen.value = false
                                if (searchQuery.isNotEmpty()) vm.onSearchQueryChanged("")
                            }
                    )
                }

                // 仅在输入姓名或手机号数字后呈现下拉式会员菜单
                if (searchQuery.trim().isNotEmpty()) {
                    SearchDropdownOverlay(
                        query = searchQuery.trim(),
                        results = searchResults,
                        activeMemberId = activeMember?.id,
                        pendingGiftMemberIds = pendingGiftMemberIds,
                        onPickMember = { vm.pickMember(it) },
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 70.dp, end = 90.dp)
                    )
                }

                // 尾号数字快输键盘浮层
                if (keypadOpen) {
                    NumericTailKeypad(
                        onDigit = { vm.onSearchQueryChanged(searchQuery + it) },
                        onClear = { vm.onSearchQueryChanged("") },
                        onBackspace = { if (searchQuery.isNotEmpty()) vm.onSearchQueryChanged(searchQuery.dropLast(1)) },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 70.dp, end = 270.dp)
                    )
                }
            }
        }

        // 04 全屏门店活动与价目展板
        if (showDisplayBoard) {
            DisplayBoardScreen(
                announcements = announcements.filter { it.enabled },
                rechargeRules = rechargeRules,
                cardTemplates = templates,
                ownerQrBitmap = ownerQrBitmap,
                pinEnabled = settings.pinEnabled,
                onRequestExitBoard = {
                    if (settings.pinEnabled) vm.showPinDialogPurpose.value = "board"
                    else vm.showDisplayBoard.value = false
                },
                onZoomOwnerQr = {
                    ownerQrBitmap?.let { zoomQrState = "扫码添加志芳发艺店主微信" to it }
                }
            )
        }

        // 03 「给顾客看」大字号消费确认屏
        if (showCustomerConfirm && activeMember != null) {
            CustomerConfirmScreen(
                member = activeMember!!,
                templates = templates,
                memberPasses = activeMemberPasses,
                pendingGifts = activeMemberPendingGifts,
                summary = lastReceiptSummary,
                onShareReceiptImage = { vm.shareReceiptImage(onLaunchShare) },
                onClose = { vm.showCustomerConfirm.value = false }
            )
        }

        // 02 离线语音助手浮卡
        if (showVoiceDialog) {
            VoiceAssistantDialog(
                isListening = isVoiceListening,
                isProcessing = isVoiceProcessing,
                transcript = voiceTranscript,
                parsedCommand = parsedVoiceCmd,
                llmReplyText = llmReplyText,
                ragSourceSummary = ragSourceSummary,
                onFinishSpeaking = { vm.finishVoiceSpeaking() },
                onRetryListen = { vm.retryVoiceListen() },
                onConfirmCommand = { vm.executeParsedVoiceCommand() },
                onDismiss = { vm.closeVoiceDialog() }
            )
        }

        // 4 位密码锁弹窗
        showPinPurpose?.let { purpose ->
            PinLockDialog(
                title = if (purpose == "board") "验证店主密码 · 返回管理台" else "前台已锁定 · 请输入店主密码",
                allowCancel = purpose == "board",
                onVerify = { vm.verifyPin(it) },
                onDismiss = { vm.showPinDialogPurpose.value = null }
            )
        }

        // 新建会员弹窗
        if (showNewMemberDialog) {
            NewMemberDialog(
                initialQuery = searchQuery.trim(),
                templates = templates,
                onDismiss = { vm.showNewMemberDialog.value = false },
                onCreate = { n, p, b, initialPasses, onError ->
                    vm.createMember(n, p, b, initialPasses, onError)
                }
            )
        }

        // 二维码点击全屏放大弹窗
        zoomQrState?.let { (title, bmp) ->
            QrZoomDialog(title = title, bitmap = bmp, onDismiss = { zoomQrState = null })
        }

        // 顶部磨砂 Toast 提示
        toastMsg?.let { msg ->
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 20.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0xEB22384C))
                    .border(1.dp, Color(0x80C4A265), RoundedCornerShape(999.dp))
                    .padding(horizontal = 24.dp, vertical = 12.dp)
            ) {
                Text(msg, color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
