package com.zhifang.salon.ui.cashier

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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhifang.salon.data.db.*
import com.zhifang.salon.data.repo.SalonRepository
import com.zhifang.salon.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToLong

enum class CashierActionMode {
    PASS_USE,
    RECHARGE_300,
    RECHARGE_500,
    CUSTOM_RECHARGE,
    CUSTOM_DEDUCT,
    BUY_CARD
}

@Composable
fun CashierScreen(
    member: MemberEntity?,
    templates: List<CardTemplateEntity>,
    rechargeRules: List<RechargeRuleEntity>,
    memberPasses: List<MemberPassEntity>,
    pendingGifts: List<GiftRecordEntity>,
    transactions: List<TransactionEntity>,
    payQrBitmap: ImageBitmap?,
    actionMode: CashierActionMode,
    selectedTemplateId: Long?,
    passUseCount: Int,
    customRechargeText: String,
    deductAmountText: String,
    deductNote: String,
    buyPayWithBalance: Boolean,
    onSelectActionMode: (CashierActionMode) -> Unit,
    onSelectPassTemplate: (Long) -> Unit,
    onPassCountChange: (Int) -> Unit,
    onCustomRechargeChange: (String) -> Unit,
    onDeductAmountChange: (String) -> Unit,
    onDeductNoteChange: (String) -> Unit,
    onBuyPayModeChange: (Boolean) -> Unit,
    onClaimGift: (Long) -> Unit,
    onReverseTx: (Long) -> Unit,
    onCommitAction: () -> Unit,
    onResetAction: () -> Unit,
    onOpenCustomerConfirm: () -> Unit,
    onZoomPayQr: (String) -> Unit
) {
    if (member == null) {
        Box(
            modifier = Modifier.fillMaxSize().padding(32.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .width(460.dp)
                    .salonCardSurface()
                    .padding(36.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Icon(Icons.Outlined.PersonSearch, contentDescription = null, tint = SalonColors.Gold, modifier = Modifier.size(54.dp))
                Text("暂无选中会员", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = SalonColors.TextMain)
                Text(
                    text = "请在上方搜索框输入顾客姓名或手机尾号查找会员，或前往左侧「会员」页面新建会员档案。",
                    fontSize = 14.5.sp,
                    color = SalonColors.TextSub
                )
            }
        }
        return
    }

    val passMap = remember(memberPasses) { memberPasses.associateBy { it.templateId } }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 26.dp, end = 26.dp, top = 20.dp, bottom = 22.dp),
        horizontalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        // ===== 左主区 =====
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // 1. 当前会员档案与待领赠品卡
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .salonCardSurface()
                    .padding(horizontal = 24.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(SalonRepository.displayName(member), fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = SalonColors.TextMain)
                        Text(SalonRepository.maskPhone(member.phone), fontSize = 18.sp, color = SalonColors.TextSub)
                        Text(
                            text = "全店通用储值",
                            fontSize = 12.sp,
                            color = SalonColors.TextSub,
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(SalonColors.BgWarmTint)
                                .border(1.dp, SalonColors.BorderWarm, RoundedCornerShape(999.dp))
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("储值余额", fontSize = 13.5.sp, color = SalonColors.TextSub, modifier = Modifier.padding(bottom = 4.dp))
                        Text(
                            text = SalonRepository.formatYuanFixed(member.balanceCents),
                            fontSize = 28.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = SalonColors.TextMain
                        )
                    }
                }

                pendingGifts.forEach { gift ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Brush.horizontalGradient(listOf(Color(0xE8F9F2E4), Color(0xC2F6E9CE))))
                            .border(1.dp, SalonColors.GoldBorder, RoundedCornerShape(14.dp))
                            .padding(horizontal = 16.dp, vertical = 11.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Outlined.CardGiftcard, contentDescription = null, tint = SalonColors.GoldDark, modifier = Modifier.size(19.dp))
                            Text(
                                text = "待领赠品：${gift.giftName} × ${gift.count}",
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF6B5326)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .frostedGlass()
                                .clickable { onClaimGift(gift.id) }
                                .padding(horizontal = 16.dp, vertical = 7.dp)
                        ) {
                            Text("确认已领", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF78581F))
                        }
                    }
                }
            }

            // 2. 永久次卡核销三卡片
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("永久次卡核销", fontSize = 15.5.sp, fontWeight = FontWeight.Bold, color = SalonColors.TextMain)
                    Text("全部永久有效 · 点击卡片即在右侧核销扣次", fontSize = 12.sp, color = SalonColors.TextMuted)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(13.dp)
                ) {
                    templates.take(3).forEach { tpl ->
                        val pass = passMap[tpl.id]
                        val remain = pass?.remainCount ?: 0
                        val total = pass?.totalCount ?: 0
                        val selected = actionMode == CashierActionMode.PASS_USE && selectedTemplateId == tpl.id
                        val empty = remain <= 0

                        val cardMod = if (selected) {
                            Modifier
                                .shadow(12.dp, RoundedCornerShape(16.dp), ambientColor = Color(0x382A4359))
                                .clip(RoundedCornerShape(16.dp))
                                .background(Brush.linearGradient(listOf(Color(0xF52E4A62), Color(0xEB203548))))
                                .border(1.5.dp, Color(0x8CC4A265), RoundedCornerShape(16.dp))
                        } else {
                            Modifier
                                .salonCardSurface(RoundedCornerShape(16.dp), elevation = 5.dp)
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .height(122.dp)
                                .then(cardMod)
                                .clickable { onSelectPassTemplate(tpl.id) }
                                .padding(horizontal = 16.dp, vertical = 15.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = tpl.name,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (selected) Color.White else SalonColors.TextMain,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (selected) {
                                    Box(
                                        modifier = Modifier
                                            .size(21.dp)
                                            .clip(CircleShape)
                                            .background(SalonColors.Gold),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Outlined.Check, contentDescription = null, tint = SalonColors.Slate, modifier = Modifier.size(14.dp))
                                    }
                                }
                            }

                            if (total > 0) {
                                Row(verticalAlignment = Alignment.Bottom) {
                                    Text("剩 ", fontSize = 13.5.sp, color = if (selected) Color(0xD9FFFFFF) else SalonColors.TextSub)
                                    Text(
                                        text = "$remain",
                                        fontSize = 26.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (selected) Color.White else SalonColors.TextMain
                                    )
                                    Text(" / $total 次", fontSize = 13.5.sp, color = if (selected) Color(0xD9FFFFFF) else SalonColors.TextSub)
                                }
                            } else {
                                Text("暂未办理", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = SalonColors.TextMuted)
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (total > 0) "永久有效" else "${SalonRepository.formatYuan(tpl.priceCents)} / ${tpl.totalCount}次",
                                    fontSize = 12.sp,
                                    color = if (selected) Color(0xB3FFFFFF) else SalonColors.TextMuted
                                )
                                Text(
                                    text = "点击核销",
                                    fontSize = 12.sp,
                                    color = if (selected) SalonColors.GoldBright else SalonColors.TextMuted
                                )
                            }
                        }
                    }
                }
            }

            // 3. 快捷充值与办卡（5 键并排磨砂玻璃胶囊）
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("快捷充值与办卡", fontSize = 15.5.sp, fontWeight = FontWeight.Bold, color = SalonColors.TextMain)
                    Text("储值余额全店产品服务通用，可直接购买次卡", fontSize = 12.sp, color = SalonColors.TextMuted)
                }

                val r300Label = rechargeRules.getOrNull(0)?.shortLabel ?: "充300送58洗发水"
                val r500Label = rechargeRules.getOrNull(1)?.shortLabel ?: "充500送128洗发水"
                val quickButtons = listOf(
                    CashierActionMode.RECHARGE_300 to r300Label,
                    CashierActionMode.RECHARGE_500 to r500Label,
                    CashierActionMode.CUSTOM_RECHARGE to "自定义储值",
                    CashierActionMode.CUSTOM_DEDUCT to "自定义扣费",
                    CashierActionMode.BUY_CARD to "余额 / 线下办次卡"
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    quickButtons.forEach { (mode, label) ->
                        val active = actionMode == mode
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .then(if (active) Modifier.frostedGlassSlate() else Modifier.frostedGlass())
                                .clickable { onSelectActionMode(mode) }
                                .padding(horizontal = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (active) Color.White else SalonColors.TextMain,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // 4. 近期交易记录
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("近期交易记录", fontSize = 15.5.sp, fontWeight = FontWeight.Bold, color = SalonColors.TextMain)
                    Text("支持误操作一键冲正退回", fontSize = 12.sp, color = SalonColors.TextMuted)
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .salonCardSurface(RoundedCornerShape(16.dp), elevation = 5.dp)
                ) {
                    if (transactions.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("该会员暂无消费与充值记录", fontSize = 13.5.sp, color = SalonColors.TextMuted)
                        }
                    } else {
                        val fmt = remember { SimpleDateFormat("MM-dd HH:mm", Locale.CHINA) }
                        transactions.take(8).forEachIndexed { idx, tx ->
                            val deltaStr = when {
                                tx.type == "PASS_USE" -> "扣减 ${-tx.passDelta} 次"
                                tx.type == "BUY_CARD_OFFLINE" -> "+${tx.passDelta} 次"
                                tx.type == "GIFT_CLAIM" -> "赠品已领"
                                tx.type == "REVERSE" -> "已退回"
                                tx.amountCents > 0 -> "+${SalonRepository.formatYuanFixed(tx.amountCents)}"
                                tx.amountCents < 0 -> SalonRepository.formatYuanFixed(tx.amountCents)
                                else -> "-"
                            }
                            val deltaColor = when {
                                tx.type == "REVERSE" || tx.type == "GIFT_CLAIM" -> SalonColors.GoldDark
                                tx.amountCents > 0 || tx.type == "BUY_CARD_OFFLINE" -> SalonColors.Green
                                else -> SalonColors.TextMain
                            }
                            val canReverse = !tx.reversed && tx.type != "REVERSE" && tx.type != "GIFT_CLAIM"

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(fmt.format(Date(tx.createdAt)), fontSize = 12.5.sp, color = SalonColors.TextMuted, modifier = Modifier.width(96.dp))
                                Text(tx.typeLabel, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = SalonColors.TextMain, modifier = Modifier.width(116.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(deltaStr, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = deltaColor, modifier = Modifier.width(102.dp))
                                Text(tx.note, fontSize = 13.sp, color = SalonColors.TextSub, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Box(
                                    modifier = Modifier
                                        .then(if (canReverse) Modifier.frostedGlass() else Modifier.clip(RoundedCornerShape(999.dp)).background(Color(0x55EAE3D5)))
                                        .clickable(enabled = canReverse) { onReverseTx(tx.id) }
                                        .padding(horizontal = 12.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        text = if (tx.reversed) "已冲正" else "冲正",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (canReverse) SalonColors.TextSub else SalonColors.TextMuted
                                    )
                                }
                            }
                            if (idx < minOf(transactions.size, 8) - 1) {
                                HorizontalDivider(color = Color(0xB3EBE5D9), thickness = 0.8.dp)
                            }
                        }
                    }
                }
            }
        }

        // ===== 右侧常驻悬浮「本次记账预览」算式确认浮卡 =====
        Column(
            modifier = Modifier
                .width(380.dp)
                .fillMaxHeight()
                .shadow(18.dp, RoundedCornerShape(22.dp), ambientColor = Color(0x262A4359), spotColor = Color(0x262A4359))
                .clip(RoundedCornerShape(22.dp))
                .background(Brush.linearGradient(listOf(Color(0xF5FFFFFF), Color(0xE0FCFAF6))))
                .border(1.dp, Color.White, RoundedCornerShape(22.dp))
        ) {
            // 香槟金顶饰条
            Box(modifier = Modifier.fillMaxWidth().height(5.dp).background(SalonColors.Gold))

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("本次记账预览", fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = SalonColors.TextMain)
                    Box(
                        modifier = Modifier
                            .frostedGlass()
                            .clickable { onOpenCustomerConfirm() }
                            .padding(horizontal = 15.dp, vertical = 7.dp)
                    ) {
                        Text("给顾客看", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = SalonColors.Slate)
                    }
                }

                // 中间可变内容区（可滚动防小屏溢出）
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    when (actionMode) {
                        CashierActionMode.PASS_USE -> {
                            // 固定次卡核销：无快速备注
                            val tpl = templates.find { it.id == selectedTemplateId } ?: templates.firstOrNull()
                            val pass = tpl?.let { passMap[it.id] }
                            val before = pass?.remainCount ?: 0
                            val after = (before - passUseCount).coerceAtLeast(0)

                            EquationCard(
                                subject = "${tpl?.name ?: "永久次卡"} · 核销扣次",
                                leftLabel = "原剩余", leftVal = "${before}次",
                                op = "−",
                                midLabel = "本次", midVal = "${passUseCount}次",
                                rightLabel = "结余", rightVal = "${after}次",
                                subText = if (before <= 0) {
                                    "该次卡当前剩余 0 次，如需开卡请点击「余额 / 线下办次卡」"
                                } else {
                                    "储值余额不变：${SalonRepository.formatYuanFixed(member.balanceCents)}"
                                },
                                isGiftHighlight = before <= 0
                            )

                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("核销次数", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = SalonColors.TextSub)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        modifier = Modifier.frostedGlass(RoundedCornerShape(14.dp), 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier.size(44.dp).clickable {
                                                if (passUseCount > 1) onPassCountChange(passUseCount - 1)
                                            },
                                            contentAlignment = Alignment.Center
                                        ) { Text("−", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = SalonColors.TextMain) }
                                        Text(
                                            text = "$passUseCount",
                                            fontSize = 19.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = SalonColors.TextMain,
                                            modifier = Modifier.widthIn(min = 48.dp).wrapContentWidth(Alignment.CenterHorizontally)
                                        )
                                        Box(
                                            modifier = Modifier.size(44.dp).clickable {
                                                if (passUseCount < before) onPassCountChange(passUseCount + 1)
                                            },
                                            contentAlignment = Alignment.Center
                                        ) { Text("＋", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = SalonColors.TextMain) }
                                    }
                                    Text("固定次卡项目 · 永久有效", fontSize = 12.5.sp, color = SalonColors.TextMuted)
                                }
                            }
                        }

                        CashierActionMode.RECHARGE_300, CashierActionMode.RECHARGE_500 -> {
                            val rule = if (actionMode == CashierActionMode.RECHARGE_500) {
                                rechargeRules.getOrNull(1)
                            } else {
                                rechargeRules.getOrNull(0)
                            }
                            val amtCents = rule?.minAmountCents ?: if (actionMode == CashierActionMode.RECHARGE_500) 50000L else 30000L
                            val giftName = rule?.giftName ?: if (actionMode == CashierActionMode.RECHARGE_500) "128元洗发水" else "58元洗发水"
                            val afterCents = member.balanceCents + amtCents

                            EquationCard(
                                subject = "会员储值充值（满充赠礼）",
                                leftLabel = "原余额", leftVal = SalonRepository.formatYuan(member.balanceCents),
                                op = "+",
                                midLabel = "本次充", midVal = SalonRepository.formatYuan(amtCents),
                                rightLabel = "结余", rightVal = SalonRepository.formatYuan(afterCents),
                                subText = "自动登记待领：$giftName × 1",
                                isGiftHighlight = true
                            )

                            PayQrBox(
                                bitmap = payQrBitmap,
                                tip = "微信扫码支付 ${SalonRepository.formatYuan(amtCents)}（点击放大）",
                                onClick = { onZoomPayQr("志芳发艺 · 微信收款码（充值 ${SalonRepository.formatYuan(amtCents)}）") }
                            )
                        }

                        CashierActionMode.CUSTOM_RECHARGE -> {
                            val amtYuan = customRechargeText.toDoubleOrNull() ?: 0.0
                            val amtCents = (amtYuan * 100).roundToLong().coerceAtLeast(0L)
                            val afterCents = member.balanceCents + amtCents
                            val matchedGift = rechargeRules
                                .filter { it.enabled && amtCents >= it.minAmountCents }
                                .maxByOrNull { it.minAmountCents }

                            EquationCard(
                                subject = "自定义金额储值充值",
                                leftLabel = "原余额", leftVal = SalonRepository.formatYuan(member.balanceCents),
                                op = "+",
                                midLabel = "本次充", midVal = SalonRepository.formatYuan(amtCents),
                                rightLabel = "结余", rightVal = SalonRepository.formatYuan(afterCents),
                                subText = if (matchedGift != null) "达到满充标准 · 自动登记待领：${matchedGift.giftName} × 1" else "全店所有产品与服务通用（可买次卡）",
                                isGiftHighlight = matchedGift != null
                            )

                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("输入或点选储值金额（元）", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = SalonColors.TextSub)
                                OutlinedTextField(
                                    value = customRechargeText,
                                    onValueChange = { onCustomRechargeChange(it.filter { ch -> ch.isDigit() || ch == '.' }) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                    listOf(100, 200, 300, 500, 1000).forEach { v ->
                                        val isCur = amtYuan.toInt() == v && amtCents % 100 == 0L
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(36.dp)
                                                .then(if (isCur) Modifier.frostedGlassSlate() else Modifier.frostedGlass())
                                                .clickable { onCustomRechargeChange(v.toString()) },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text("¥$v", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = if (isCur) Color.White else SalonColors.TextMain)
                                        }
                                    }
                                }
                            }

                            PayQrBox(
                                bitmap = payQrBitmap,
                                tip = "微信扫码支付 ${SalonRepository.formatYuan(amtCents)}（点击放大）",
                                compact = true,
                                onClick = { onZoomPayQr("志芳发艺 · 微信收款码（自定义储值 ${SalonRepository.formatYuan(amtCents)}）") }
                            )
                        }

                        CashierActionMode.CUSTOM_DEDUCT -> {
                            val amtYuan = deductAmountText.toDoubleOrNull() ?: 0.0
                            val amtCents = (amtYuan * 100).roundToLong().coerceAtLeast(0L)
                            val afterCents = (member.balanceCents - amtCents).coerceAtLeast(0L)
                            val insufficient = amtCents > member.balanceCents

                            EquationCard(
                                subject = "储值余额扣费",
                                leftLabel = "原余额", leftVal = SalonRepository.formatYuan(member.balanceCents),
                                op = "−",
                                midLabel = "本次扣", midVal = SalonRepository.formatYuan(amtCents),
                                rightLabel = "结余", rightVal = SalonRepository.formatYuan(afterCents),
                                subText = if (insufficient) "当前储值余额不足，请先充值" else "储值余额店内全项目通用",
                                isGiftHighlight = insufficient
                            )

                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("输入或点选快捷扣费金额（元）", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = SalonColors.TextSub)
                                OutlinedTextField(
                                    value = deductAmountText,
                                    onValueChange = { onDeductAmountChange(it.filter { ch -> ch.isDigit() || ch == '.' }) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                // 精确快捷金额：20、30、40、50、100
                                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                    listOf(20, 30, 40, 50, 100).forEach { v ->
                                        val isCur = amtYuan.toInt() == v && amtCents % 100 == 0L
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(38.dp)
                                                .then(if (isCur) Modifier.frostedGlassSlate() else Modifier.frostedGlass())
                                                .clickable { onDeductAmountChange(v.toString()) },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text("¥$v", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (isCur) Color.White else SalonColors.TextMain)
                                        }
                                    }
                                }
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("消费备注", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = SalonColors.TextSub)
                                OutlinedTextField(
                                    value = deductNote,
                                    onValueChange = onDeductNoteChange,
                                    placeholder = { Text("如：剪发 / 烫染 / 洗护产品") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        CashierActionMode.BUY_CARD -> {
                            val tpl = templates.find { it.id == selectedTemplateId } ?: templates.firstOrNull()
                            val curRemain = tpl?.let { passMap[it.id]?.remainCount } ?: 0
                            val addCnt = tpl?.totalCount ?: 0
                            val priceCents = tpl?.priceCents ?: 0L
                            val afterBal = member.balanceCents - priceCents

                            EquationCard(
                                subject = "办理永久次卡 · ${tpl?.name ?: ""}",
                                leftLabel = "原余次", leftVal = "${curRemain}次",
                                op = "+",
                                midLabel = "新办", midVal = "${addCnt}次",
                                rightLabel = "办后", rightVal = "${curRemain + addCnt}次",
                                subText = if (buyPayWithBalance) {
                                    if (afterBal < 0) "储值余额不足，可切换「线下收款开卡」"
                                    else "储值扣减：${SalonRepository.formatYuan(member.balanceCents)} − ${SalonRepository.formatYuan(priceCents)} = ${SalonRepository.formatYuan(afterBal)}"
                                } else {
                                    "线下微信收款 ${SalonRepository.formatYuan(priceCents)}（储值余额不变）"
                                },
                                isGiftHighlight = buyPayWithBalance && afterBal < 0
                            )

                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("选择永久次卡", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = SalonColors.TextSub)
                                templates.forEach { c ->
                                    val sel = c.id == tpl?.id
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (sel) SalonColors.SlateSoft else Color(0xCCFFFFFF))
                                            .border(1.5.dp, if (sel) SalonColors.Slate else SalonColors.BorderWarm, RoundedCornerShape(12.dp))
                                            .clickable { onSelectPassTemplate(c.id) }
                                            .padding(horizontal = 13.dp, vertical = 9.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(c.name, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = if (sel) SalonColors.Slate else SalonColors.TextMain)
                                        Text("${SalonRepository.formatYuan(c.priceCents)} / ${c.totalCount}次", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = if (sel) SalonColors.Slate else SalonColors.TextSub)
                                    }
                                }
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("付款方式", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = SalonColors.TextSub)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(40.dp)
                                            .then(if (buyPayWithBalance) Modifier.frostedGlassGold(RoundedCornerShape(11.dp)) else Modifier.frostedGlass(RoundedCornerShape(11.dp)))
                                            .clickable { onBuyPayModeChange(true) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("储值余额扣款", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (buyPayWithBalance) Color(0xFF6E501B) else SalonColors.TextSub)
                                    }
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(40.dp)
                                            .then(if (!buyPayWithBalance) Modifier.frostedGlassGold(RoundedCornerShape(11.dp)) else Modifier.frostedGlass(RoundedCornerShape(11.dp)))
                                            .clickable { onBuyPayModeChange(false) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("线下收款开卡", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (!buyPayWithBalance) Color(0xFF6E501B) else SalonColors.TextSub)
                                    }
                                }
                            }

                            // 线下收款开卡下方空白区域嵌入微信收款码
                            if (!buyPayWithBalance) {
                                PayQrBox(
                                    bitmap = payQrBitmap,
                                    tip = "顾客扫码付 ${SalonRepository.formatYuan(priceCents)} 后确认开卡（点击放大）",
                                    compact = true,
                                    onClick = { onZoomPayQr("微信收款码 · 办理${tpl?.name ?: ""} ${SalonRepository.formatYuan(priceCents)}") }
                                )
                            }
                        }
                    }
                }

                // 底部主确认按钮 + 清空重置
                val ctaLabel = when (actionMode) {
                    CashierActionMode.PASS_USE -> "确认核销入账"
                    CashierActionMode.RECHARGE_300 -> "已收款 · 确认充值 ¥300"
                    CashierActionMode.RECHARGE_500 -> "已收款 · 确认充值 ¥500"
                    CashierActionMode.CUSTOM_RECHARGE -> "已收款 · 确认储值"
                    CashierActionMode.CUSTOM_DEDUCT -> "确认储值扣费"
                    CashierActionMode.BUY_CARD -> if (buyPayWithBalance) "余额扣款并开卡" else "已收款 · 确认开卡"
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .frostedGlassSlate()
                            .clickable { onCommitAction() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(ctaLabel, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                    Text(
                        text = "清空重置",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = SalonColors.TextSub,
                        modifier = Modifier
                            .clickable { onResetAction() }
                            .padding(vertical = 4.dp, horizontal = 14.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun EquationCard(
    subject: String,
    leftLabel: String,
    leftVal: String,
    op: String,
    midLabel: String,
    midVal: String,
    rightLabel: String,
    rightVal: String,
    subText: String,
    isGiftHighlight: Boolean
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(15.dp))
            .background(Brush.linearGradient(listOf(Color(0xE8F8F4EC), Color(0xC2F2ECE0))))
            .border(1.dp, Color(0xB8E8D7B6), RoundedCornerShape(15.dp))
            .padding(horizontal = 12.dp, vertical = 15.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(subject, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = SalonColors.Slate)

        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(leftLabel, fontSize = 11.5.sp, color = SalonColors.TextMuted)
                Text(leftVal, fontSize = 23.sp, fontWeight = FontWeight.ExtraBold, color = SalonColors.TextMain)
            }
            Text(op, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = SalonColors.TextSub, modifier = Modifier.padding(bottom = 2.dp))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(midLabel, fontSize = 11.5.sp, color = SalonColors.TextMuted)
                Text(midVal, fontSize = 23.sp, fontWeight = FontWeight.ExtraBold, color = SalonColors.TextMain)
            }
            Text("=", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = SalonColors.TextSub, modifier = Modifier.padding(bottom = 2.dp))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(rightLabel, fontSize = 11.5.sp, color = SalonColors.TextMuted)
                Text(rightVal, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold, color = SalonColors.GoldDark)
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(if (isGiftHighlight) SalonColors.GoldBg else Color(0xDBFFFFFF))
                .border(1.dp, if (isGiftHighlight) SalonColors.GoldBorder else SalonColors.BorderWarm, RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = subText,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
                color = if (isGiftHighlight) Color(0xFF7A591D) else SalonColors.TextMain,
                maxLines = 2
            )
        }
    }
}

@Composable
private fun PayQrBox(
    bitmap: ImageBitmap?,
    tip: String,
    compact: Boolean = false,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Brush.linearGradient(listOf(Color(0xD9FFFFFF), Color(0xCCF5FBF7))))
            .border(1.5.dp, Color(0x402F855A), RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = "微信收款码",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .width(if (compact) 136.dp else 156.dp)
                    .height(if (compact) 180.dp else 208.dp)
                    .clip(RoundedCornerShape(12.dp))
            )
        }
        Text(tip, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = SalonColors.Green)
    }
}
