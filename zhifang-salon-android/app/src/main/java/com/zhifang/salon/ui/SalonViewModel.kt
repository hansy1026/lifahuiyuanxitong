package com.zhifang.salon.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Environment
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.zhifang.salon.BuildConfig
import com.zhifang.salon.data.backup.BackupManager
import com.zhifang.salon.data.db.*
import com.zhifang.salon.data.repo.*
import com.zhifang.salon.data.sync.SyncMergeEngine
import com.zhifang.salon.data.sync.WebDavConfig
import com.zhifang.salon.data.sync.WebDavSyncManager
import com.zhifang.salon.ui.cashier.CashierActionMode
import com.zhifang.salon.ui.components.MainNavTab
import com.zhifang.salon.ui.customer.ReceiptImageRenderer
import com.zhifang.salon.voice.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToLong

@OptIn(ExperimentalCoroutinesApi::class)
class SalonViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val db = SalonDatabase.getInstance(appContext)
    val repo = SalonRepository(db)
    val settingsStore = AppSettingsStore(appContext)
    val backupManager = BackupManager(appContext, db)
    val webDavSyncManager = WebDavSyncManager(db)
    private val tts = TtsSpeaker(appContext)
    private var autoSyncJob: Job? = null

    // ===== 坚果云多设备同步状态 =====
    val cloudSyncing = MutableStateFlow(false)
    val cloudSyncStatusText = MutableStateFlow("未配置多设备云同步")

    // ===== 导航与弹窗状态 =====
    val activeTab = MutableStateFlow(MainNavTab.CASHIER)
    val showDisplayBoard = MutableStateFlow(false)
    val showCustomerConfirm = MutableStateFlow(false)
    val showNewMemberDialog = MutableStateFlow(false)
    val showPinDialogPurpose = MutableStateFlow<String?>(null) // "board" | "manual" | null
    val toastMessage = MutableStateFlow<String?>(null)

    // ===== 搜索状态（仅输入非空时展示下拉菜单） =====
    val searchQuery = MutableStateFlow("")
    val searchResults = MutableStateFlow<List<MemberEntity>>(emptyList())
    val keypadOpen = MutableStateFlow(false)

    // ===== 当前选中会员与收银操作状态 =====
    val activeMemberId = MutableStateFlow<Long?>(null)
    val memberListSelectedId = MutableStateFlow<Long?>(null)
    val actionMode = MutableStateFlow(CashierActionMode.PASS_USE)
    val selectedTemplateId = MutableStateFlow<Long?>(null)
    val passUseCount = MutableStateFlow(1)
    val customRechargeText = MutableStateFlow("200")
    val deductAmountText = MutableStateFlow("40")
    val deductNote = MutableStateFlow("剪发造型")
    val buyPayWithBalance = MutableStateFlow(false)
    val lastReceiptSummary = MutableStateFlow<CustomerReceiptSummary?>(null)

    // ===== 语音助手 & 本地 RAG + Qwen2.5-1.5B 大模型状态 =====
    val showVoiceDialog = MutableStateFlow(false)
    val voiceTranscript = MutableStateFlow("")
    val parsedVoiceCommand = MutableStateFlow<ParsedVoiceCommand?>(null)
    val llmReplyText = MutableStateFlow<String?>(null)
    val ragSourceSummary = MutableStateFlow<String?>(null)
    val llmLoaded = MutableStateFlow(false)
    val llmStatusText = MutableStateFlow("等待导入 qwen2.5-1.5b-instruct-q4_k_m.gguf")

    val voiceEngine: OfflineVoiceEngine = OfflineVoiceEngine(
        context = appContext,
        onWakeTriggered = { handleVoiceWakeTriggered() },
        onTranscriptReady = { text -> handleRecognizedSpeech(text) }
    )

    private fun isVoiceWakeBlocked(): Boolean =
        showDisplayBoard.value || showPinDialogPurpose.value != null

    private fun handleVoiceWakeTriggered() {
        if (isVoiceWakeBlocked()) {
            voiceEngine.setWakeWordSuppressed(true)
            return
        }
        voiceTranscript.value = ""
        parsedVoiceCommand.value = null
        llmReplyText.value = null
        ragSourceSummary.value = null
        showVoiceDialog.value = true
    }

    // ===== 响应式数据流 =====
    val settings: StateFlow<AppSettings> = settingsStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val allMembers: StateFlow<List<MemberEntity>> = repo.observeAllMembers()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val allMemberPasses: StateFlow<List<MemberPassEntity>> = repo.observeAllMemberPasses()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val cardTemplates: StateFlow<List<CardTemplateEntity>> = repo.observeCardTemplates()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val rechargeRules: StateFlow<List<RechargeRuleEntity>> = repo.observeRechargeRules()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val announcements: StateFlow<List<AnnouncementEntity>> = repo.observeAllAnnouncements()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val allPendingGifts: StateFlow<List<GiftRecordEntity>> = repo.observeAllPendingGifts()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val recentTransactions: StateFlow<List<TransactionEntity>> = repo.observeRecentTransactions()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val activeMember: StateFlow<MemberEntity?> = activeMemberId
        .flatMapLatest { id -> if (id == null) flowOf(null) else repo.observeMemberById(id) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val activeMemberPasses: StateFlow<List<MemberPassEntity>> = activeMemberId
        .flatMapLatest { id -> if (id == null) flowOf(emptyList()) else repo.observeMemberPasses(id) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val activeMemberPendingGifts: StateFlow<List<GiftRecordEntity>> = activeMemberId
        .flatMapLatest { id ->
            if (id == null) flowOf(emptyList())
            else repo.observeMemberGifts(id).map { list -> list.filter { !it.claimed } }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val activeMemberTransactions: StateFlow<List<TransactionEntity>> = activeMemberId
        .flatMapLatest { id -> if (id == null) flowOf(emptyList()) else repo.observeMemberTransactions(id) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    init {
        viewModelScope.launch {
            repo.ensureSeedDefaults()
            val members = repo.getAllMembersOnce()
            if (members.isNotEmpty() && activeMemberId.value == null) {
                activeMemberId.value = members.first().id
            }
            val tpls = repo.getAllCardTemplatesOnce()
            if (tpls.isNotEmpty() && selectedTemplateId.value == null) {
                selectedTemplateId.value = tpls.first().id
            }
            // 自动检查每日快照、外置 Qwen GGUF 模型（仅平板版）与坚果云多设备拉取同步
            autoBackupIfNeeded()
            if (!BuildConfig.IS_PHONE) {
                tryAutoLoadLocalLlm()
            }
            val savedSettings = runCatching { settingsStore.settingsFlow.first() }.getOrNull()
            if (savedSettings != null && savedSettings.webDavEnabled && savedSettings.isWebDavConfigured) {
                syncCloudNow(silent = true)
            } else if (savedSettings != null && savedSettings.lastCloudSyncMillis > 0L) {
                cloudSyncStatusText.value = "上次同步：${formatShortTime(savedSettings.lastCloudSyncMillis)}"
            }
        }

        // 展板界面与锁屏密码弹窗期间禁止语音唤醒，退出后恢复监听
        viewModelScope.launch {
            combine(showDisplayBoard, showPinDialogPurpose) { onBoard, pinPurpose ->
                onBoard || pinPurpose != null
            }.distinctUntilChanged().collect { blocked ->
                voiceEngine.setWakeWordSuppressed(blocked)
                if (blocked && showVoiceDialog.value) {
                    showVoiceDialog.value = false
                }
            }
        }
    }

    fun startVoiceEngineIfPermitted() {
        if (BuildConfig.IS_PHONE) return
        viewModelScope.launch {
            val savedWakeWord = runCatching { settingsStore.settingsFlow.first().wakeWord }
                .getOrDefault(settings.value.wakeWord)
            if (!voiceEngine.engineReady.value) {
                voiceEngine.initialize(savedWakeWord)
            } else {
                voiceEngine.updateWakeWord(savedWakeWord)
                voiceEngine.ensureListeningActive()
            }
        }
    }

    /** App 从文件管理器、微信分享或后台切回前台时恢复离线语音麦克风采集并拉取云端最新变更 */
    fun onAppResumed(hasMicPermission: Boolean) {
        if (!BuildConfig.IS_PHONE && hasMicPermission) {
            if (voiceEngine.engineReady.value) {
                voiceEngine.ensureListeningActive()
            } else {
                startVoiceEngineIfPermitted()
            }
        }
        val cur = settings.value
        if (cur.webDavEnabled && cur.isWebDavConfigured) {
            scheduleAutoCloudSync(delayMs = 400L)
        }
    }

    fun showToast(msg: String) {
        toastMessage.value = msg
    }

    fun consumeToast() {
        toastMessage.value = null
    }

    // ===== 搜索交互（输入后才弹出下拉匹配项） =====
    fun onSearchQueryChanged(q: String) {
        searchQuery.value = q
        if (q.trim().isEmpty()) {
            searchResults.value = emptyList()
            return
        }
        viewModelScope.launch {
            searchResults.value = repo.searchMembers(q)
        }
    }

    fun pickMember(member: MemberEntity) {
        activeMemberId.value = member.id
        if (activeTab.value == MainNavTab.MEMBERS) {
            memberListSelectedId.value = member.id
        }
        searchQuery.value = ""
        searchResults.value = emptyList()
        keypadOpen.value = false
        passUseCount.value = 1
        val tailHint = if (member.phoneTail4.isNotBlank()) "（尾号 ${member.phoneTail4}）" else ""
        showToast("已切换会员：${SalonRepository.displayName(member)}$tailHint")
    }

    /** 进入「会员」页面时默认选中列表中的第一位会员 */
    fun openMembersTab() {
        activeTab.value = MainNavTab.MEMBERS
        memberListSelectedId.value = allMembers.value.firstOrNull()?.id
    }

    fun selectMemberInList(memberId: Long) {
        memberListSelectedId.value = memberId
    }

    fun openMemberInCashier(member: MemberEntity) {
        activeMemberId.value = member.id
        passUseCount.value = 1
        activeTab.value = MainNavTab.CASHIER
        showToast("已切换到收银台：${member.name}")
    }

    /** 点击左侧任一永久次卡卡片，均直接跳转该次卡对应的核销扣次界面 */
    fun selectPassTemplate(templateId: Long) {
        selectedTemplateId.value = templateId
        actionMode.value = CashierActionMode.PASS_USE
        passUseCount.value = 1
    }

    fun resetCashierAction() {
        actionMode.value = CashierActionMode.PASS_USE
        passUseCount.value = 1
        selectedTemplateId.value = cardTemplates.value.firstOrNull()?.id
    }

    // ===== 会员建档与账务执行 =====
    fun createMember(
        name: String,
        phone: String,
        initialBalanceYuan: Double,
        initialPasses: Map<Long, Int> = emptyMap(),
        onError: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            val cents = (initialBalanceYuan * 100.0).roundToLong().coerceAtLeast(0L)
            repo.createMember(name, phone, cents, initialPasses)
                .onSuccess { m ->
                    activeMemberId.value = m.id
                    memberListSelectedId.value = m.id
                    showNewMemberDialog.value = false
                    searchQuery.value = ""
                    searchResults.value = emptyList()
                    val passTotal = initialPasses.values.sum()
                    val passHint = if (passTotal > 0) "，初始次卡共 $passTotal 次" else ""
                    showToast("已成功建档会员：${SalonRepository.displayName(m)}$passHint")
                    scheduleAutoCloudSync()
                }
                .onFailure {
                    val msg = it.message ?: "建档失败"
                    onError(msg)
                    showToast(msg)
                }
        }
    }

    fun updateMemberProfile(
        memberId: Long,
        name: String,
        phone: String,
        onDone: (Result<MemberEntity>) -> Unit
    ) {
        viewModelScope.launch {
            val res = repo.updateMemberProfile(memberId, name, phone)
            res.onSuccess { updated ->
                showToast("已更新会员资料：${SalonRepository.displayName(updated)}（${SalonRepository.displayPhone(updated.phone)}）")
                scheduleAutoCloudSync()
            }
            onDone(res)
        }
    }

    /** 彻底从本地 SQLite 数据库删除会员，并自动切换选中下一位会员 */
    fun deleteMember(memberId: Long) {
        viewModelScope.launch {
            repo.deleteMemberCascade(memberId)
                .onSuccess { msg ->
                    val remaining = repo.getAllMembersOnce()
                    val fallbackId = remaining.firstOrNull()?.id
                    if (activeMemberId.value == memberId) {
                        activeMemberId.value = fallbackId
                    }
                    if (memberListSelectedId.value == memberId) {
                        memberListSelectedId.value = fallbackId
                    }
                    showToast(msg)
                    scheduleAutoCloudSync()
                }
                .onFailure { showToast(it.message ?: "删除会员失败") }
        }
    }

    fun commitCashierAction() {
        val m = activeMember.value ?: return
        viewModelScope.launch {
            val res: Result<CustomerReceiptSummary> = when (actionMode.value) {
                CashierActionMode.PASS_USE -> {
                    val tplId = selectedTemplateId.value ?: cardTemplates.value.firstOrNull()?.id ?: return@launch
                    repo.usePass(m.id, tplId, passUseCount.value)
                }
                CashierActionMode.RECHARGE_300 -> {
                    val cents = rechargeRules.value.getOrNull(0)?.minAmountCents ?: 30000L
                    repo.rechargeBalance(m.id, cents, autoMatchGift = true)
                }
                CashierActionMode.RECHARGE_500 -> {
                    val cents = rechargeRules.value.getOrNull(1)?.minAmountCents ?: 50000L
                    repo.rechargeBalance(m.id, cents, autoMatchGift = true)
                }
                CashierActionMode.CUSTOM_RECHARGE -> {
                    val cents = ((customRechargeText.value.toDoubleOrNull() ?: 0.0) * 100.0).roundToLong()
                    repo.rechargeBalance(m.id, cents, autoMatchGift = true, customNote = "自定义储值充值")
                }
                CashierActionMode.CUSTOM_DEDUCT -> {
                    val cents = ((deductAmountText.value.toDoubleOrNull() ?: 0.0) * 100.0).roundToLong()
                    repo.deductBalance(m.id, cents, deductNote.value)
                }
                CashierActionMode.BUY_CARD -> {
                    val tplId = selectedTemplateId.value ?: cardTemplates.value.firstOrNull()?.id ?: return@launch
                    repo.buyPassCard(m.id, tplId, buyPayWithBalance.value)
                }
            }
            res.onSuccess { summary ->
                lastReceiptSummary.value = summary
                showToast("记账成功：${summary.subject}（${summary.rightLabel} ${summary.rightVal}）")
                scheduleAutoCloudSync()
            }.onFailure {
                showToast(it.message ?: "操作失败")
            }
        }
    }

    fun claimGift(giftId: Long) {
        viewModelScope.launch {
            repo.claimGift(giftId)
                .onSuccess {
                    showToast(it)
                    scheduleAutoCloudSync()
                }
                .onFailure { showToast(it.message ?: "核销失败") }
        }
    }

    fun reverseTx(txId: Long) {
        viewModelScope.launch {
            repo.reverseTransaction(txId)
                .onSuccess {
                    showToast(it)
                    scheduleAutoCloudSync()
                }
                .onFailure { showToast(it.message ?: "冲正失败") }
        }
    }

    // ===== 离线语音助手交互 =====
    fun openVoiceAssistantManual() {
        if (isVoiceWakeBlocked()) return
        voiceTranscript.value = ""
        parsedVoiceCommand.value = null
        llmReplyText.value = null
        ragSourceSummary.value = null
        showVoiceDialog.value = true
        voiceEngine.enterCommandListeningMode()
    }

    /** 用户点击「说完了」按钮：立刻停止录音进入识别与本地数据库 RAG 检索 */
    fun finishVoiceSpeaking() {
        if (isVoiceWakeBlocked()) return
        voiceEngine.finishSpeakingAndRecognize()
    }

    fun retryVoiceListen() {
        if (voiceEngine.isRecordingCommand.value) {
            voiceEngine.cancelCommandListeningMode()
            showVoiceDialog.value = false
        } else {
            voiceTranscript.value = ""
            parsedVoiceCommand.value = null
            llmReplyText.value = null
            ragSourceSummary.value = null
            voiceEngine.enterCommandListeningMode()
        }
    }

    fun closeVoiceDialog() {
        voiceEngine.cancelCommandListeningMode()
        showVoiceDialog.value = false
    }

    private fun handleRecognizedSpeech(text: String) {
        if (isVoiceWakeBlocked()) return
        voiceTranscript.value = text
        parsedVoiceCommand.value = null
        llmReplyText.value = null
        ragSourceSummary.value = null
        if (text.isBlank()) return

        viewModelScope.launch {
            // 每次提问直接从本地 Room SQLite 实时读取全库最新状态（零过期缓存）
            val members = repo.getAllMembersOnce()
            val allPasses = repo.getAllMemberPassesOnce()
            val passesMap = allPasses.groupBy { it.memberId }
            val giftsMap = repo.getAllPendingGiftsOnce().groupBy { it.memberId }
            val latestTemplates = repo.getAllCardTemplatesOnce()
            val latestRules = repo.getAllRechargeRulesOnce()
            val latestAnnouncements = repo.getAllAnnouncementsOnce()
            val latestTransactions = repo.getAllTransactionsOnce()

            // 1. 优先识别明确收银写入指令（充值/扣费/核销/办卡/领赠品）及单会员基础余额查询
            val parsed = CommandParser.parse(
                rawSpeech = text,
                wakeWord = settings.value.wakeWord,
                activeMember = activeMember.value,
                allMembers = members,
                templates = latestTemplates,
                rechargeRules = latestRules,
                passesByMember = passesMap,
                pendingGiftsByMember = giftsMap
            )

            if (parsed != null) {
                parsedVoiceCommand.value = parsed
                if (parsed.payload is VoiceActionPayload.QueryMember) {
                    activeMemberId.value = parsed.memberId
                    tts.speak(parsed.payload.spokenSummary)
                } else if (!settings.value.voiceConfirmEnabled) {
                    executeParsedVoiceCommand()
                }
                return@launch
            }

            // 2. 其余全部查询、活动/价目/统计/流水与自由口语问答 -> 本地离线 RAG 实时查库检索 + Qwen2.5-1.5B 生成
            val snapshot = SalonRagSnapshot(
                members = members,
                passesByMember = passesMap,
                pendingGiftsByMember = giftsMap,
                templates = latestTemplates,
                rechargeRules = latestRules,
                announcements = latestAnnouncements,
                allTransactions = latestTransactions
            )
            val ragResult = LocalSalonRagEngine.retrieve(
                rawQuery = text,
                wakeWord = settings.value.wakeWord,
                snapshot = snapshot
            )
            ragSourceSummary.value = ragResult.sourceSummary

            if (settings.value.llmEnabled && LlamaBridge.isModelLoaded()) {
                llmReplyText.value = "已检索本地数据库，正在生成口语回复..."
                val answer = runCatching {
                    LlamaBridge.askSalonAssistant(text, ragResult.contextForLlm)
                }.getOrDefault("")
                val finalAnswer = answer.ifBlank { ragResult.fallbackDirectAnswer }
                llmReplyText.value = finalAnswer
                if (finalAnswer.isNotBlank()) tts.speak(finalAnswer)
            } else {
                // 未加载 Qwen 大模型时，同样基于本地数据库 RAG 检索结果直接精准回答并播报
                llmReplyText.value = ragResult.fallbackDirectAnswer
                if (ragResult.fallbackDirectAnswer.isNotBlank()) {
                    tts.speak(ragResult.fallbackDirectAnswer.replace("\n", " "))
                }
            }
        }
    }

    fun executeParsedVoiceCommand() {
        val cmd = parsedVoiceCommand.value ?: return
        viewModelScope.launch {
            when (val p = cmd.payload) {
                is VoiceActionPayload.QueryMember -> {
                    activeMemberId.value = p.memberId
                    showVoiceDialog.value = false
                }
                is VoiceActionPayload.Recharge -> {
                    activeMemberId.value = p.memberId
                    repo.rechargeBalance(p.memberId, p.amountCents, autoMatchGift = true)
                        .onSuccess {
                            lastReceiptSummary.value = it
                            showVoiceDialog.value = false
                            showToast("语音充值成功：${it.rightVal}")
                            tts.speak("充值成功，当前余额${it.rightVal}")
                            scheduleAutoCloudSync()
                        }
                        .onFailure { showToast(it.message ?: "充值失败") }
                }
                is VoiceActionPayload.Deduct -> {
                    activeMemberId.value = p.memberId
                    repo.deductBalance(p.memberId, p.amountCents, p.note)
                        .onSuccess {
                            lastReceiptSummary.value = it
                            showVoiceDialog.value = false
                            showToast("语音扣费成功：结余 ${it.rightVal}")
                            tts.speak("扣费成功，剩余余额${it.rightVal}")
                            scheduleAutoCloudSync()
                        }
                        .onFailure { showToast(it.message ?: "扣费失败") }
                }
                is VoiceActionPayload.UsePass -> {
                    activeMemberId.value = p.memberId
                    repo.usePass(p.memberId, p.templateId, p.count)
                        .onSuccess {
                            lastReceiptSummary.value = it
                            showVoiceDialog.value = false
                            showToast("语音核销成功：${it.subject}，结余 ${it.rightVal}")
                            tts.speak("核销成功，剩余${it.rightVal}")
                            scheduleAutoCloudSync()
                        }
                        .onFailure { showToast(it.message ?: "核销失败") }
                }
                is VoiceActionPayload.BuyPass -> {
                    activeMemberId.value = p.memberId
                    repo.buyPassCard(p.memberId, p.templateId, p.payWithBalance)
                        .onSuccess {
                            lastReceiptSummary.value = it
                            showVoiceDialog.value = false
                            showToast("语音办卡成功：${it.subject}")
                            tts.speak("办卡成功")
                            scheduleAutoCloudSync()
                        }
                        .onFailure { showToast(it.message ?: "办卡失败") }
                }
                is VoiceActionPayload.ClaimGift -> {
                    repo.claimGift(p.giftId)
                        .onSuccess {
                            showVoiceDialog.value = false
                            showToast(it)
                            tts.speak(it)
                            scheduleAutoCloudSync()
                        }
                        .onFailure { showToast(it.message ?: "核销失败") }
                }
            }
        }
    }

    // ===== Qwen2.5-1.5B GGUF 本地加载（自动探测 + 手动导入） =====
    private suspend fun tryAutoLoadLocalLlm() {
        val candidates = listOfNotNull(
            settings.value.llmModelPath.takeIf { it.isNotBlank() },
            File(appContext.getExternalFilesDir(null), "models/qwen2.5-1.5b-instruct-q4_k_m.gguf").absolutePath,
            File(appContext.filesDir, "models/qwen2.5-1.5b-instruct-q4_k_m.gguf").absolutePath,
            "/sdcard/Download/qwen2.5-1.5b-instruct-q4_k_m.gguf"
        )
        val found = candidates.firstOrNull { File(it).exists() }
        if (found != null && settings.value.llmEnabled) {
            loadLlmFromPath(found)
        }
    }

    fun importAndLoadLlmUri(uri: Uri) {
        viewModelScope.launch {
            llmStatusText.value = "正在复制模型到平板应用目录（约 1GB，请稍候）..."
            showToast("正在导入 Qwen2.5-1.5B 本地模型，请稍候...")
            val copied = withContext(Dispatchers.IO) {
                runCatching {
                    val dir = File(appContext.getExternalFilesDir(null) ?: appContext.filesDir, "models").apply { mkdirs() }
                    val dst = File(dir, "qwen2.5-1.5b-instruct-q4_k_m.gguf")
                    appContext.contentResolver.openInputStream(uri)?.use { input ->
                        dst.outputStream().use { out -> input.copyTo(out, bufferSize = 256 * 1024) }
                    } ?: throw IllegalStateException("无法读取所选 GGUF 文件")
                    dst.absolutePath
                }
            }
            copied.onSuccess { path ->
                settingsStore.setLlmModelPath(path)
                loadLlmFromPath(path)
            }.onFailure {
                llmStatusText.value = "导入失败：${it.message}"
                showToast("导入模型失败：${it.message}")
            }
        }
    }

    private suspend fun loadLlmFromPath(path: String) {
        llmStatusText.value = "正在加载 Qwen2.5-1.5B 本地模型..."
        LlamaBridge.loadModel(path, nThreads = 4, nCtx = 2048)
            .onSuccess {
                llmLoaded.value = true
                llmStatusText.value = "已加载本地大模型（离线推理就绪）"
                voiceEngine.ensureListeningActive()
                showToast("Qwen2.5-1.5B 本地大模型已就绪")
            }
            .onFailure {
                llmLoaded.value = false
                llmStatusText.value = it.message ?: "模型加载失败"
                voiceEngine.ensureListeningActive()
            }
    }

    fun toggleLlm(enabled: Boolean) {
        viewModelScope.launch {
            settingsStore.setLlmEnabled(enabled)
            if (!enabled) {
                LlamaBridge.unload()
                llmLoaded.value = false
                llmStatusText.value = "已关闭端侧大模型（释放内存）"
            } else {
                tryAutoLoadLocalLlm()
            }
        }
    }

    // ===== 备份、恢复、Excel、凭条分享 =====
    private suspend fun autoBackupIfNeeded() {
        val last = settings.value.lastAutoBackupMillis
        if (System.currentTimeMillis() - last > 12 * 3600_000L) {
            runCatching {
                backupManager.createLocalBackupFile()
                settingsStore.setLastAutoBackup(System.currentTimeMillis())
            }
        }
    }

    fun shareBackupToWeChat(onStartIntent: (Intent) -> Unit) {
        viewModelScope.launch {
            runCatching {
                val file = backupManager.createLocalBackupFile()
                settingsStore.setLastAutoBackup(System.currentTimeMillis())
                backupManager.buildShareIntent(file, "application/octet-stream", "志芳发艺数据备份（可发微信文件传输助手）")
            }.onSuccess { intent ->
                onStartIntent(intent)
                showToast("已生成本地快照并打开分享面板")
            }.onFailure { showToast("备份失败：${it.message}") }
        }
    }

    fun restoreBackupFromUri(uri: Uri) {
        viewModelScope.launch {
            backupManager.restoreFromUri(uri)
                .onSuccess { cnt ->
                    val first = repo.getAllMembersOnce().firstOrNull()
                    activeMemberId.value = first?.id
                    memberListSelectedId.value = first?.id
                    showToast("数据已完整恢复（共 $cnt 位会员）")
                    scheduleAutoCloudSync()
                }
                .onFailure { showToast("恢复失败：${it.message}") }
        }
    }

    fun exportExcelAndShare(onStartIntent: (Intent) -> Unit) {
        viewModelScope.launch {
            runCatching {
                val file = backupManager.exportMembersAndLedgerCsv()
                backupManager.buildShareIntent(file, "text/csv", "志芳发艺 Excel 会员与对账表")
            }.onSuccess { onStartIntent(it) }
                .onFailure { showToast("导出失败：${it.message}") }
        }
    }

    fun importOldMembersCsv(uri: Uri) {
        viewModelScope.launch {
            backupManager.importOldMembersFromCsv(uri)
                .onSuccess { count ->
                    if (activeMemberId.value == null) {
                        activeMemberId.value = repo.getAllMembersOnce().firstOrNull()?.id
                    }
                    showToast("成功导入 $count 位老会员")
                    scheduleAutoCloudSync()
                }
                .onFailure { showToast("导入失败：${it.message}") }
        }
    }

    fun shareReceiptImage(onStartIntent: (Intent) -> Unit) {
        val m = activeMember.value ?: return
        viewModelScope.launch {
            runCatching {
                val file = withContext(Dispatchers.IO) {
                    ReceiptImageRenderer.renderToPng(
                        context = appContext,
                        member = m,
                        templates = cardTemplates.value,
                        memberPasses = activeMemberPasses.value,
                        pendingGifts = activeMemberPendingGifts.value,
                        summary = lastReceiptSummary.value
                    )
                }
                backupManager.buildShareIntent(file, "image/png", "分享「志芳发艺」消费确认凭条")
            }.onSuccess { onStartIntent(it) }
                .onFailure { showToast("生成凭条失败：${it.message}") }
        }
    }

    // ===== 设置项保存 =====
    fun updateWakeWord(word: String) {
        viewModelScope.launch {
            val clean = word.trim().ifEmpty { "小芳小芳" }
            settingsStore.setWakeWord(clean)
            voiceEngine.updateWakeWord(clean)
            showToast("离线语音唤醒词已更新为「$clean」")
        }
    }

    fun isCurrentPinCorrect(pin4: String): Boolean {
        return AppSettingsStore.sha256(pin4) == settings.value.pinHash
    }

    fun verifyPin(pin4: String): Boolean {
        val ok = isCurrentPinCorrect(pin4)
        if (ok) {
            if (showPinDialogPurpose.value == "board") {
                showDisplayBoard.value = false
                activeTab.value = MainNavTab.CASHIER
            }
            showPinDialogPurpose.value = null
            showToast("验证通过，已解锁管理端")
        }
        return ok
    }

    fun setPinEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setPinEnabled(enabled) }
    }

    fun changePinWithVerify(oldPin4: String, newPin4: String): Result<Unit> {
        if (oldPin4.length != 4 || !isCurrentPinCorrect(oldPin4)) {
            return Result.failure(IllegalArgumentException("原始密码错误，请重新输入"))
        }
        if (newPin4.length != 4 || !newPin4.all { it.isDigit() }) {
            return Result.failure(IllegalArgumentException("新密码必须为 4 位数字"))
        }
        viewModelScope.launch {
            settingsStore.setPinCode(newPin4)
            showToast("已更新 4 位管理密码")
        }
        return Result.success(Unit)
    }

    fun setVoiceConfirmEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setVoiceConfirmEnabled(enabled) }
    }

    fun saveCardTemplate(tpl: CardTemplateEntity) {
        viewModelScope.launch {
            repo.saveCardTemplate(tpl)
            showToast("已保存次卡套餐：${tpl.name}")
            scheduleAutoCloudSync()
        }
    }

    fun saveAnnouncement(ann: AnnouncementEntity) {
        viewModelScope.launch {
            repo.saveAnnouncement(ann)
            showToast("已更新门店活动展板")
            scheduleAutoCloudSync()
        }
    }

    fun deleteAnnouncement(id: Long) {
        viewModelScope.launch {
            repo.deleteAnnouncement(id)
            showToast("已删除该活动公告")
            scheduleAutoCloudSync()
        }
    }

    // ===== 坚果云 WebDAV 免费多设备同步 =====
    fun scheduleAutoCloudSync(delayMs: Long = 1500L) {
        val s = settings.value
        if (!s.webDavEnabled || !s.isWebDavConfigured) return
        autoSyncJob?.cancel()
        autoSyncJob = viewModelScope.launch {
            delay(delayMs)
            syncCloudNow(silent = true)
        }
    }

    fun saveWebDavConfig(
        enabled: Boolean,
        url: String,
        username: String,
        password: String,
        syncImmediately: Boolean = true
    ) {
        viewModelScope.launch {
            settingsStore.saveWebDavConfig(enabled, url, username, password)
            if (enabled && username.isNotBlank() && password.isNotBlank() && syncImmediately) {
                syncCloudNow(
                    silent = false,
                    overrideConfig = WebDavConfig(url, username, password)
                )
            } else {
                cloudSyncStatusText.value = if (enabled) "配置已保存" else "已暂停自动云同步"
                showToast(if (enabled) "已保存坚果云配置" else "已暂停多设备自动同步")
            }
        }
    }

    fun testWebDavConnection(url: String, username: String, password: String) {
        viewModelScope.launch {
            cloudSyncing.value = true
            cloudSyncStatusText.value = "正在测试连接坚果云..."
            webDavSyncManager.testConnection(WebDavConfig(url, username, password))
                .onSuccess { msg ->
                    cloudSyncStatusText.value = msg
                    showToast(msg)
                }
                .onFailure { err ->
                    val msg = err.message ?: "连接坚果云失败"
                    cloudSyncStatusText.value = "连接失败：$msg"
                    showToast(msg)
                }
            cloudSyncing.value = false
        }
    }

    fun syncCloudNow(silent: Boolean = false, overrideConfig: WebDavConfig? = null) {
        viewModelScope.launch {
            val curSettings = settings.value
            val cfg = overrideConfig ?: WebDavConfig(
                serverUrl = curSettings.webDavUrl,
                username = curSettings.webDavUsername,
                password = curSettings.webDavPassword
            )
            if (!cfg.isValid) {
                if (!silent) showToast("请先填写坚果云账号与应用密码")
                return@launch
            }
            if (cloudSyncing.value) return@launch

            // 记录同步前选中的会员与次卡 syncUuid，同步合并重建本地主键后自动无缝恢复选中
            val prevActiveUuid = activeMember.value?.syncUuid
            val prevListUuid = allMembers.value.firstOrNull { it.id == memberListSelectedId.value }?.syncUuid
            val prevTplUuid = cardTemplates.value.firstOrNull { it.id == selectedTemplateId.value }?.syncUuid

            cloudSyncing.value = true
            cloudSyncStatusText.value = "正在与坚果云双向同步..."
            webDavSyncManager.syncNow(cfg)
                .onSuccess { summary ->
                    settingsStore.setLastCloudSync(summary.syncMillis)
                    val latestMembers = repo.getAllMembersOnce()
                    val latestTpls = repo.getAllCardTemplatesOnce()
                    activeMemberId.value = latestMembers.firstOrNull { it.syncUuid == prevActiveUuid }?.id
                        ?: latestMembers.firstOrNull()?.id
                    memberListSelectedId.value = latestMembers.firstOrNull { it.syncUuid == prevListUuid }?.id
                        ?: latestMembers.firstOrNull()?.id
                    selectedTemplateId.value = latestTpls.firstOrNull { it.syncUuid == prevTplUuid }?.id
                        ?: latestTpls.firstOrNull()?.id

                    val ts = formatShortTime(summary.syncMillis)
                    cloudSyncStatusText.value = "已同步 ($ts) · ${summary.memberCount}位会员 · ${summary.announcementCount}条活动"
                    if (!silent) {
                        showToast("坚果云同步成功（共 ${summary.memberCount} 位会员）")
                    }
                }
                .onFailure { err ->
                    val msg = err.message ?: "网络未连接"
                    cloudSyncStatusText.value = "待联网同步（$msg）"
                    if (!silent) showToast("同步失败：$msg")
                }
            cloudSyncing.value = false
        }
    }

    fun generateBindCode(): String? {
        val s = settings.value
        if (!s.isWebDavConfigured) return null
        return SyncMergeEngine.encodeBindCode(WebDavConfig(s.webDavUrl, s.webDavUsername, s.webDavPassword))
    }

    fun applyBindCodeAndSync(rawCode: String) {
        SyncMergeEngine.decodeBindCode(rawCode)
            .onSuccess { cfg ->
                saveWebDavConfig(
                    enabled = true,
                    url = cfg.serverUrl,
                    username = cfg.username,
                    password = cfg.password,
                    syncImmediately = true
                )
            }
            .onFailure { err ->
                showToast(err.message ?: "绑定口令无效")
            }
    }

    private fun formatShortTime(millis: Long): String =
        SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(Date(millis))

    override fun onCleared() {
        super.onCleared()
        voiceEngine.release()
        tts.shutdown()
    }
}
