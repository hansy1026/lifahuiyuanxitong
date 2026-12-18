package com.zhifang.salon.ui.components

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.zhifang.salon.data.db.CardTemplateEntity
import com.zhifang.salon.data.db.MemberEntity
import com.zhifang.salon.data.repo.SalonRepository
import com.zhifang.salon.ui.theme.SalonColors
import com.zhifang.salon.ui.theme.frostedGlass
import com.zhifang.salon.ui.theme.frostedGlassGold
import com.zhifang.salon.ui.theme.frostedGlassSlate
import java.io.File

enum class MainNavTab(val label: String, val icon: ImageVector) {
    CASHIER("收银", Icons.Outlined.PointOfSale),
    MEMBERS("会员", Icons.Outlined.People),
    BOARD("展板", Icons.Outlined.Tv),
    STATS("统计", Icons.Outlined.PieChart),
    SETTINGS("设置", Icons.Outlined.Settings)
}

/** 左侧极窄深石板蓝导航轨（含语音/备份状态指示灯与锁屏按钮） */
@Composable
fun LeftNavRail(
    activeTab: MainNavTab,
    voiceReady: Boolean,
    backupReady: Boolean,
    onSelectTab: (MainNavTab) -> Unit,
    onLockClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(84.dp)
            .fillMaxHeight()
            .background(
                Brush.verticalGradient(listOf(Color(0xFF2D4860), Color(0xFF22384C)))
            )
            .padding(vertical = 22.dp, horizontal = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 品牌剪刀图标
        Box(
            modifier = Modifier.size(48.dp),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.ContentCut,
                contentDescription = "志芳发艺",
                tint = Color.White,
                modifier = Modifier.size(32.dp)
            )
        }

        Spacer(Modifier.height(28.dp))

        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            MainNavTab.entries.forEach { tab ->
                val selected = tab == activeTab
                val bgMod = if (selected) {
                    Modifier
                        .clip(RoundedCornerShape(15.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0x38FFFFFF), Color(0x18FFFFFF))
                            )
                        )
                        .border(1.dp, Color(0x3DFFFFFF), RoundedCornerShape(15.dp))
                } else {
                    Modifier.clip(RoundedCornerShape(15.dp))
                }
                Column(
                    modifier = Modifier
                        .size(width = 64.dp, height = 62.dp)
                        .then(bgMod)
                        .clickable { onSelectTab(tab) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = tab.label,
                        tint = if (selected) Color.White else Color(0xB3FFFFFF),
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = tab.label,
                        fontSize = 12.5.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) Color.White else Color(0xB3FFFFFF)
                    )
                }
            }
        }

        Spacer(Modifier.weight(1f))

        // 双态指示灯（绿灯：离线语音就绪 · 金灯：本地已备份）
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(Color(0x1AFFFFFF))
                .border(1.dp, Color(0x24FFFFFF), RoundedCornerShape(999.dp))
                .padding(horizontal = 11.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(if (voiceReady) SalonColors.GreenDot else Color(0x88FFFFFF))
            )
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(if (backupReady) SalonColors.Gold else Color(0x88FFFFFF))
            )
        }

        Spacer(Modifier.height(16.dp))

        // 锁屏防误触按钮
        Column(
            modifier = Modifier
                .size(width = 64.dp, height = 54.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0x10FFFFFF))
                .border(1.dp, Color(0x20FFFFFF), RoundedCornerShape(14.dp))
                .clickable { onLockClick() },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.Lock,
                contentDescription = "锁屏",
                tint = Color(0xCCFFFFFF),
                modifier = Modifier.size(19.dp)
            )
            Spacer(Modifier.height(3.dp))
            Text("锁屏", fontSize = 11.5.sp, color = Color(0xCCFFFFFF))
        }
    }
}

/** 顶栏：品牌名 + 搜索框（支持数字尾号小键盘，输入后弹出下拉匹配列表） + 语音唤醒按钮 */
@Composable
fun TopBarHeader(
    searchQuery: String,
    keypadOpen: Boolean,
    wakeWord: String,
    onSearchChange: (String) -> Unit,
    onToggleKeypad: () -> Unit,
    onOpenVoice: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(78.dp)
            .background(Color(0xADF3EFE6))
            .padding(horizontal = 26.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.width(170.dp)) {
            Text(
                text = "志芳发艺",
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
                color = SalonColors.TextMain
            )
            Text(
                text = "BESPOKE BARBERSHOP",
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 2.sp,
                color = SalonColors.TextMuted
            )
        }

        // 中间磨砂搜索框
        Row(
            modifier = Modifier
                .weight(1f)
                .widthIn(max = 470.dp)
                .height(46.dp)
                .frostedGlass(
                    shape = RoundedCornerShape(999.dp),
                    elevation = if (searchQuery.isNotEmpty()) 10.dp else 5.dp,
                    borderColor = if (searchQuery.isNotEmpty()) SalonColors.Slate.copy(alpha = 0.45f) else Color(0xEBFFFFFF)
                )
                .padding(start = 18.dp, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Search,
                contentDescription = null,
                tint = SalonColors.TextSub,
                modifier = Modifier.size(19.dp)
            )
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (searchQuery.isEmpty()) {
                    Text(
                        text = "输入顾客姓名或手机号码数字搜索会员",
                        fontSize = 14.5.sp,
                        color = Color(0xFF8A857C),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = searchQuery,
                    onValueChange = onSearchChange,
                    singleLine = true,
                    textStyle = TextStyle(
                        fontSize = 15.sp,
                        color = SalonColors.TextMain,
                        fontWeight = FontWeight.Medium
                    ),
                    cursorBrush = SolidColor(SalonColors.Slate),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (searchQuery.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(SalonColors.SlateSoft)
                        .clickable { onSearchChange("") },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "清空",
                        tint = SalonColors.Slate,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(if (keypadOpen) SalonColors.Slate else SalonColors.SlateSoft)
                    .clickable { onToggleKeypad() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Dialpad,
                    contentDescription = "尾号数字键盘",
                    tint = if (keypadOpen) Color.White else SalonColors.Slate,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        Spacer(Modifier.width(16.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 语音唤醒按钮（香槟金磨砂玻璃）
            Row(
                modifier = Modifier
                    .height(44.dp)
                    .frostedGlassGold()
                    .clickable { onOpenVoice() }
                    .padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Mic,
                    contentDescription = null,
                    tint = SalonColors.GoldDark,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "喊“$wakeWord”",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = SalonColors.TextMain
                )
            }
        }
    }
}

/** 仅当输入了文字或号码数字后才显示的下拉式会员菜单（高遮蔽磨砂悬浮卡片） */
@Composable
fun SearchDropdownOverlay(
    query: String,
    results: List<MemberEntity>,
    activeMemberId: Long?,
    pendingGiftMemberIds: Set<Long>,
    onPickMember: (MemberEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .width(470.dp)
            .shadow(22.dp, RoundedCornerShape(20.dp), ambientColor = Color(0x38182938), spotColor = Color(0x38182938))
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xFAFCFAF5))
            .border(1.dp, Color.White, RoundedCornerShape(20.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (results.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 18.dp, horizontal = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "未找到姓名或手机号包含「$query」的会员",
                    fontSize = 14.sp,
                    color = SalonColors.TextSub
                )
                Text(
                    text = "可在左侧「会员」页面新建会员档案",
                    fontSize = 12.5.sp,
                    color = SalonColors.TextMuted
                )
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("包含“$query”的匹配结果（共 ${results.size} 位）", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = SalonColors.TextMuted)
                Text("点击切换", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = SalonColors.TextMuted)
            }
            results.take(6).forEach { m ->
                val selected = m.id == activeMemberId
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (selected) Color(0x1A2A4359) else Color(0xCCFFFFFF))
                        .border(
                            1.dp,
                            if (selected) SalonColors.Slate.copy(alpha = 0.35f) else SalonColors.BorderSoft,
                            RoundedCornerShape(14.dp)
                        )
                        .clickable { onPickMember(m) }
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(SalonColors.Slate),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(SalonRepository.avatarChar(m), color = SalonColors.GoldBright, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        }
                        Column {
                            Text(
                                text = highlightKeyword(SalonRepository.displayName(m), query),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = SalonColors.TextMain
                            )
                            Text(
                                text = highlightKeyword(SalonRepository.maskPhone(m.phone), query),
                                fontSize = 13.sp,
                                color = SalonColors.TextSub
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (pendingGiftMemberIds.contains(m.id)) {
                            Text(
                                text = "待领洗发水",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF7D5B1E),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(SalonColors.GoldBg)
                                    .border(1.dp, SalonColors.GoldBorder, RoundedCornerShape(999.dp))
                                    .padding(horizontal = 9.dp, vertical = 3.dp)
                            )
                        }
                        Text(
                            text = SalonRepository.formatYuanFixed(m.balanceCents),
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = SalonColors.Slate
                        )
                    }
                }
            }
        }
    }
}

private fun highlightKeyword(text: String, keyword: String) = buildAnnotatedString {
    if (keyword.isBlank()) {
        append(text)
        return@buildAnnotatedString
    }
    val lower = text.lowercase()
    val kwLower = keyword.lowercase()
    var start = 0
    while (true) {
        val idx = lower.indexOf(kwLower, start)
        if (idx < 0) {
            append(text.substring(start))
            break
        }
        append(text.substring(start, idx))
        withStyle(SpanStyle(background = SalonColors.GoldBg, color = Color(0xFF7A5617), fontWeight = FontWeight.ExtraBold)) {
            append(text.substring(idx, idx + keyword.length))
        }
        start = idx + keyword.length
    }
}

/** 尾号数字快输键盘浮层 */
@Composable
fun NumericTailKeypad(
    onDigit: (String) -> Unit,
    onClear: () -> Unit,
    onBackspace: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .width(264.dp)
            .shadow(20.dp, RoundedCornerShape(20.dp))
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xFAFCFAF5))
            .border(1.dp, Color.White, RoundedCornerShape(20.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        val rows = listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9"),
            listOf("清空", "0", "退格")
        )
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { label ->
                    val isFn = label == "清空" || label == "退格"
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                            .frostedGlass(shape = RoundedCornerShape(12.dp), elevation = 3.dp)
                            .clickable {
                                when (label) {
                                    "清空" -> onClear()
                                    "退格" -> onBackspace()
                                    else -> onDigit(label)
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            fontSize = if (isFn) 13.5.sp else 19.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isFn) SalonColors.Slate else SalonColors.TextMain
                        )
                    }
                }
            }
        }
    }
}

/** 加载 assets 或本地文件路径的二维码图片 */
@Composable
fun rememberQrBitmap(customPath: String, assetFallback: String): ImageBitmap? {
    val context = LocalContext.current
    return remember(customPath, assetFallback) {
        runCatching {
            val bmp = if (customPath.isNotBlank() && File(customPath).exists()) {
                BitmapFactory.decodeFile(customPath)
            } else {
                context.assets.open(assetFallback).use { BitmapFactory.decodeStream(it) }
            }
            bmp?.asImageBitmap()
        }.getOrNull()
    }
}

/** 二维码全屏点击放大弹窗 */
@Composable
fun QrZoomDialog(
    title: String,
    bitmap: ImageBitmap,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .clip(RoundedCornerShape(26.dp))
                .background(Color.White)
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(title, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, color = SalonColors.TextMain)
            Image(
                bitmap = bitmap,
                contentDescription = title,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .sizeIn(maxWidth = 480.dp, maxHeight = 520.dp)
                    .clip(RoundedCornerShape(16.dp))
            )
            Box(
                modifier = Modifier
                    .height(44.dp)
                    .frostedGlass()
                    .clickable { onDismiss() }
                    .padding(horizontal = 32.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("关闭预览", fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = SalonColors.TextMain)
            }
        }
    }
}

/** 4 位店主管理密码锁弹窗 */
@Composable
fun PinLockDialog(
    title: String,
    subtitle: String = "请输入 4 位管理员密码",
    allowCancel: Boolean = true,
    onVerify: (String) -> Boolean,
    onDismiss: () -> Unit
) {
    var buffer by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = { if (allowCancel) onDismiss() },
        properties = DialogProperties(dismissOnBackPress = allowCancel, dismissOnClickOutside = allowCancel)
    ) {
        Column(
            modifier = Modifier
                .width(380.dp)
                .clip(RoundedCornerShape(26.dp))
                .background(Color(0xFAFCFAF5))
                .border(1.dp, Color.White, RoundedCornerShape(26.dp))
        ) {
            Box(modifier = Modifier.fillMaxWidth().height(5.dp).background(SalonColors.Gold))
            Column(
                modifier = Modifier.padding(26.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(title, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, color = SalonColors.TextMain)
                Spacer(Modifier.height(6.dp))
                Text(
                    text = errorMsg ?: subtitle,
                    fontSize = 13.sp,
                    color = if (errorMsg != null) SalonColors.Coral else SalonColors.TextSub
                )

                Row(
                    modifier = Modifier.padding(vertical = 22.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    repeat(4) { idx ->
                        val filled = idx < buffer.length
                        Box(
                            modifier = Modifier
                                .size(16.dp)
                                .clip(CircleShape)
                                .background(if (filled) SalonColors.Slate else Color.Transparent)
                                .border(2.dp, SalonColors.Slate, CircleShape)
                        )
                    }
                }

                val rows = listOf(
                    listOf("1", "2", "3"),
                    listOf("4", "5", "6"),
                    listOf("7", "8", "9"),
                    listOf(if (allowCancel) "取消" else "", "0", "退格")
                )
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    rows.forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            row.forEach { key ->
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(54.dp)
                                        .then(
                                            if (key.isNotEmpty()) Modifier.frostedGlass(RoundedCornerShape(14.dp), 4.dp)
                                                .clickable {
                                                    when (key) {
                                                        "取消" -> onDismiss()
                                                        "退格" -> if (buffer.isNotEmpty()) buffer = buffer.dropLast(1)
                                                        else -> if (buffer.length < 4) {
                                                            errorMsg = null
                                                            buffer += key
                                                            if (buffer.length == 4) {
                                                                if (onVerify(buffer)) {
                                                                    onDismiss()
                                                                } else {
                                                                    buffer = ""
                                                                    errorMsg = "密码错误，请重新输入"
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            else Modifier
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (key.isNotEmpty()) {
                                        Text(
                                            text = key,
                                            fontSize = if (key.length > 1) 14.sp else 22.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (key == "取消") SalonColors.TextSub else SalonColors.TextMain
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 新建会员弹窗（仅存姓名或仅存手机号均可建档，支持自定义初始余额与各次卡初始剩余次数） */
@Composable
fun NewMemberDialog(
    initialQuery: String = "",
    templates: List<CardTemplateEntity>,
    onDismiss: () -> Unit,
    onCreate: (
        name: String,
        phone: String,
        initialBalanceYuan: Double,
        initialPasses: Map<Long, Int>,
        onError: (String) -> Unit
    ) -> Unit
) {
    val defaultPhone = if (initialQuery.isNotEmpty() && initialQuery.all { it.isDigit() }) initialQuery else ""
    val defaultName = if (defaultPhone.isEmpty()) initialQuery else ""
    var name by remember { mutableStateOf(defaultName) }
    var phone by remember { mutableStateOf(defaultPhone) }
    var balanceText by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    // 记录每个次卡模板对应的初始剩余次数（字符串方便直接手输或点 +/- 按钮调整）
    val passCounts = remember(templates) {
        mutableStateMapOf<Long, String>().apply {
            templates.forEach { put(it.id, "0") }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 540.dp)
                .heightIn(max = 680.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xFAFCFAF5))
                .border(1.dp, Color.White, RoundedCornerShape(24.dp))
        ) {
            Box(modifier = Modifier.fillMaxWidth().height(5.dp).background(SalonColors.Gold))

            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 26.dp, vertical = 22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("新建会员档案", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = SalonColors.TextMain)
                    Text(
                        text = "姓名和手机号至少填写一项即可建档，支持直接录入老客户余额与次卡余次",
                        fontSize = 12.5.sp,
                        color = SalonColors.TextSub
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = {
                            name = it
                            errorMsg = null
                        },
                        label = { Text("顾客姓名（选填）") },
                        placeholder = { Text("例如：王强") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = phone,
                        onValueChange = {
                            phone = it.filter { ch -> ch.isDigit() }.take(11)
                            errorMsg = null
                        },
                        label = { Text("手机号（选填）") },
                        placeholder = { Text("13812348832") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = balanceText,
                    onValueChange = { balanceText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                    label = { Text("初始储值余额（选填，元）") },
                    placeholder = { Text("0") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                // 自定义各永久次卡初始剩余次数
                if (templates.isNotEmpty()) {
                    Column(
                        modifier = Modifier.padding(top = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "初始永久次卡余次（选填）",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = SalonColors.TextMain
                            )
                            Text(
                                text = "未办理保持 0 次即可",
                                fontSize = 12.sp,
                                color = SalonColors.TextMuted
                            )
                        }

                        templates.forEach { tpl ->
                            val rawVal = passCounts[tpl.id] ?: "0"
                            val numVal = rawVal.toIntOrNull()?.coerceAtLeast(0) ?: 0
                            val active = numVal > 0

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (active) SalonColors.GoldBg else SalonColors.BgWarmTint)
                                    .border(
                                        1.dp,
                                        if (active) SalonColors.GoldBorder else SalonColors.BorderSoft,
                                        RoundedCornerShape(14.dp)
                                    )
                                    .padding(horizontal = 14.dp, vertical = 9.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = tpl.name,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = SalonColors.TextMain,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "默认 ${SalonRepository.formatYuan(tpl.priceCents)} / ${tpl.totalCount} 次 · 永久有效",
                                        fontSize = 11.5.sp,
                                        color = SalonColors.TextMuted
                                    )
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .frostedGlass(RoundedCornerShape(10.dp), 2.dp)
                                            .clickable {
                                                val next = (numVal - 1).coerceAtLeast(0)
                                                passCounts[tpl.id] = next.toString()
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("−", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = SalonColors.Slate)
                                    }

                                    Box(
                                        modifier = Modifier
                                            .width(54.dp)
                                            .height(34.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color.White)
                                            .border(
                                                1.dp,
                                                if (active) SalonColors.Gold else SalonColors.BorderWarm,
                                                RoundedCornerShape(10.dp)
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        BasicTextField(
                                            value = rawVal,
                                            onValueChange = { input ->
                                                val digits = input.filter { it.isDigit() }.take(3)
                                                passCounts[tpl.id] = digits
                                            },
                                            singleLine = true,
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            textStyle = TextStyle(
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = if (active) Color(0xFF7B571A) else SalonColors.TextMain,
                                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                            ),
                                            cursorBrush = SolidColor(SalonColors.Slate),
                                            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)
                                        )
                                    }

                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .frostedGlass(RoundedCornerShape(10.dp), 2.dp)
                                            .clickable {
                                                val next = (numVal + 1).coerceAtMost(999)
                                                passCounts[tpl.id] = next.toString()
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("＋", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = SalonColors.Slate)
                                    }

                                    Text("次", fontSize = 13.sp, color = SalonColors.TextSub)
                                }
                            }
                        }
                    }
                }

                errorMsg?.let { msg ->
                    Text(
                        text = msg,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = SalonColors.Coral
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                            .frostedGlass(RoundedCornerShape(13.dp))
                            .clickable { onDismiss() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("取消", fontWeight = FontWeight.Bold, color = SalonColors.TextMain)
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                            .frostedGlassSlate(RoundedCornerShape(13.dp))
                            .clickable {
                                val passesMap = passCounts
                                    .mapValues { it.value.toIntOrNull()?.coerceAtLeast(0) ?: 0 }
                                    .filterValues { it > 0 }
                                onCreate(
                                    name,
                                    phone,
                                    balanceText.toDoubleOrNull() ?: 0.0,
                                    passesMap
                                ) { err -> errorMsg = err }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("确认建档", fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            }
        }
    }
}
