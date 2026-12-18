package com.zhifang.salon.ui.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhifang.salon.data.db.GiftRecordEntity
import com.zhifang.salon.data.db.MemberEntity
import com.zhifang.salon.data.db.TransactionEntity
import com.zhifang.salon.data.repo.SalonRepository
import com.zhifang.salon.ui.theme.SalonColors
import com.zhifang.salon.ui.theme.frostedGlass
import com.zhifang.salon.ui.theme.salonCardSurface
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class StatsRange(val label: String) { TODAY("今日"), WEEK("本周"), MONTH("本月") }

/** 05 经营统计与全店流水对账页 */
@Composable
fun StatsScreen(
    allMembers: List<MemberEntity>,
    pendingGifts: List<GiftRecordEntity>,
    allTransactions: List<TransactionEntity>,
    onExportExcel: () -> Unit
) {
    var range by remember { mutableStateOf(StatsRange.TODAY) }

    val startMillis = remember(range) {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        when (range) {
            StatsRange.TODAY -> cal.timeInMillis
            StatsRange.WEEK -> { cal.add(Calendar.DAY_OF_YEAR, -6); cal.timeInMillis }
            StatsRange.MONTH -> { cal.set(Calendar.DAY_OF_MONTH, 1); cal.timeInMillis }
        }
    }

    val rangeTxs = remember(allTransactions, startMillis) {
        allTransactions.filter { it.createdAt >= startMillis && !it.reversed }
    }

    val realIncomeCents = remember(rangeTxs) {
        rangeTxs.filter { it.type == "RECHARGE" || it.type == "BUY_CARD_OFFLINE" }.sumOf { it.amountCents }
    }
    val balanceUsedCents = remember(rangeTxs) {
        rangeTxs.filter { it.type == "DEDUCT" || it.type == "BUY_CARD_BAL" }.sumOf { -it.amountCents }
    }
    val passUsedTimes = remember(rangeTxs) {
        rangeTxs.filter { it.type == "PASS_USE" }.sumOf { -it.passDelta }
    }
    val totalLiabilityCents = remember(allMembers) { allMembers.sumOf { it.balanceCents } }
    val pendingGiftCount = remember(pendingGifts) { pendingGifts.sumOf { it.count } }

    // 近 7 天实收趋势
    val sevenDays = remember(allTransactions) {
        val dayFmt = SimpleDateFormat("MM-dd", Locale.CHINA)
        (6 downTo 0).map { ago ->
            val c = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                add(Calendar.DAY_OF_YEAR, -ago)
            }
            val start = c.timeInMillis
            val end = start + 86_400_000L
            val sumYuan = allTransactions
                .filter { !it.reversed && it.createdAt in start until end && (it.type == "RECHARGE" || it.type == "BUY_CARD_OFFLINE") }
                .sumOf { it.amountCents } / 100L
            Triple(if (ago == 0) "今天" else dayFmt.format(Date(start)), sumYuan, ago == 0)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 26.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // 顶部切换条 + 导出按钮
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0xB8EAE3D5))
                    .border(1.dp, Color(0xD1FFFFFF), RoundedCornerShape(999.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                StatsRange.entries.forEach { r ->
                    val sel = r == range
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (sel) Color.White else Color.Transparent)
                            .clickable { range = r }
                            .padding(horizontal = 22.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = r.label,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (sel) SalonColors.Slate else SalonColors.TextSub
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .height(40.dp)
                    .frostedGlass(RoundedCornerShape(13.dp))
                    .clickable { onExportExcel() }
                    .padding(horizontal = 18.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("导出 Excel 对账表", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = SalonColors.TextMain)
            }
        }

        // 4 张核心 KPI 卡片
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            KpiCard(
                modifier = Modifier.weight(1f),
                label = "${range.label}实收总额（储值+线下开卡）",
                value = SalonRepository.formatYuan(realIncomeCents),
                sub = "直接进您个人收款账户 · 0 手续费"
            )
            KpiCard(
                modifier = Modifier.weight(1f),
                label = "${range.label}储值余额消耗",
                value = SalonRepository.formatYuan(balanceUsedCents),
                sub = "含剪发、染烫、余额买次卡"
            )
            KpiCard(
                modifier = Modifier.weight(1f),
                label = "${range.label}永久次卡核销总次",
                value = "$passUsedTimes 次",
                sub = "全店所有次卡累计扣次"
            )
            KpiCard(
                modifier = Modifier.weight(1f),
                label = "全店未消费储值总余额（待兑付）",
                value = SalonRepository.formatYuanFixed(totalLiabilityCents),
                sub = "待发洗发水：$pendingGiftCount 瓶 · 会员 ${allMembers.size} 人",
                accent = true
            )
        }

        // 7 日柱状图 + 实收结构占比
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Column(
                modifier = Modifier
                    .weight(1.45f)
                    .salonCardSurface()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("近 7 天门店实收趋势（元）", fontSize = 15.5.sp, fontWeight = FontWeight.Bold, color = SalonColors.TextMain)
                    Text("含线下储值充值 + 线下直接开次卡", fontSize = 12.sp, color = SalonColors.TextMuted)
                }
                val maxVal = (sevenDays.maxOfOrNull { it.second } ?: 1L).coerceAtLeast(100L)
                Row(
                    modifier = Modifier.fillMaxWidth().height(155.dp),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    sevenDays.forEach { (dayLabel, amt, isToday) ->
                        val ratio = (amt.toFloat() / maxVal.toFloat()).coerceIn(0.08f, 1f)
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Bottom,
                            modifier = Modifier.fillMaxHeight()
                        ) {
                            Text("¥$amt", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = SalonColors.Slate)
                            Spacer(Modifier.height(6.dp))
                            Box(
                                modifier = Modifier
                                    .width(34.dp)
                                    .height((ratio * 105f).dp)
                                    .clip(RoundedCornerShape(topStart = 9.dp, topEnd = 9.dp, bottomStart = 4.dp, bottomEnd = 4.dp))
                                    .background(
                                        if (isToday) Brush.verticalGradient(listOf(SalonColors.Gold, Color(0xFFDEC088)))
                                        else Brush.verticalGradient(listOf(SalonColors.Slate, Color(0xFF486782)))
                                    )
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(dayLabel, fontSize = 12.sp, color = SalonColors.TextMuted)
                        }
                    }
                }
            }

            // 实收结构占比
            val rechargeSum = rangeTxs.filter { it.type == "RECHARGE" }.sumOf { it.amountCents }.coerceAtLeast(0L)
            val cardOfflineSum = rangeTxs.filter { it.type == "BUY_CARD_OFFLINE" }.sumOf { it.amountCents }.coerceAtLeast(0L)
            val totalMix = (rechargeSum + cardOfflineSum).coerceAtLeast(1L)
            val rPct = ((rechargeSum * 100) / totalMix).toInt()
            val cPct = ((cardOfflineSum * 100) / totalMix).toInt()

            Column(
                modifier = Modifier
                    .weight(1f)
                    .salonCardSurface()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("${range.label}实收结构占比", fontSize = 15.5.sp, fontWeight = FontWeight.Bold, color = SalonColors.TextMain)
                    Text("实时本地账本汇总", fontSize = 12.sp, color = SalonColors.TextMuted)
                }
                MixProgressRow("会员储值充值（含充300/500）", rPct, SalonRepository.formatYuan(rechargeSum), SalonColors.Slate)
                MixProgressRow("永久次卡线下直接开卡", cPct, SalonRepository.formatYuan(cardOfflineSum), SalonColors.Gold)
                MixProgressRow("储值消耗（内部抵扣不计重复实收）", 100, SalonRepository.formatYuan(balanceUsedCents), Color(0xFF5F849E))
            }
        }

        // 全店最新流水总表
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .salonCardSurface()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("全店最新流水总表", fontSize = 15.5.sp, fontWeight = FontWeight.Bold, color = SalonColors.TextMain)
                Text("共 ${allTransactions.size} 条本地记录", fontSize = 12.sp, color = SalonColors.TextMuted)
            }

            if (allTransactions.isEmpty()) {
                Text("暂无门店流水记录", fontSize = 13.5.sp, color = SalonColors.TextMuted, modifier = Modifier.padding(16.dp))
            } else {
                val fmt = remember { SimpleDateFormat("MM-dd HH:mm", Locale.CHINA) }
                allTransactions.take(20).forEachIndexed { idx, tx ->
                    val deltaStr = when {
                        tx.type == "PASS_USE" -> "扣减 ${-tx.passDelta} 次"
                        tx.type == "BUY_CARD_OFFLINE" -> "+${tx.passDelta} 次"
                        tx.type == "GIFT_CLAIM" -> "赠品已领"
                        tx.type == "REVERSE" -> "已退回"
                        tx.amountCents > 0 -> "+${SalonRepository.formatYuanFixed(tx.amountCents)}"
                        tx.amountCents < 0 -> SalonRepository.formatYuanFixed(tx.amountCents)
                        else -> "-"
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(fmt.format(Date(tx.createdAt)), fontSize = 12.5.sp, color = SalonColors.TextMuted, modifier = Modifier.width(96.dp))
                        Text("${tx.memberNameSnapshot} (${tx.memberTailSnapshot})", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = SalonColors.TextMain, modifier = Modifier.width(130.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(tx.typeLabel, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = SalonColors.Slate, modifier = Modifier.width(120.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            text = deltaStr,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (tx.amountCents > 0) SalonColors.Green else SalonColors.TextMain,
                            modifier = Modifier.width(108.dp)
                        )
                        Text(tx.note, fontSize = 13.sp, color = SalonColors.TextSub, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (idx < minOf(allTransactions.size, 20) - 1) {
                        HorizontalDivider(color = Color(0xB3EBE5D9), thickness = 0.8.dp)
                    }
                }
            }
        }
    }
}

@Composable
private fun KpiCard(
    modifier: Modifier,
    label: String,
    value: String,
    sub: String,
    accent: Boolean = false
) {
    val bgMod = if (accent) {
        Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF2D475F), Color(0xFF1F3447))))
            .border(1.dp, Color(0x73C4A265), RoundedCornerShape(16.dp))
    } else {
        Modifier.salonCardSurface(RoundedCornerShape(16.dp), 5.dp)
    }
    Column(
        modifier = modifier.then(bgMod).padding(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Text(label, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = if (accent) Color(0xC7FFFFFF) else SalonColors.TextSub, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(value, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = if (accent) SalonColors.GoldBright else SalonColors.TextMain)
        Text(sub, fontSize = 11.5.sp, color = if (accent) Color(0xA6FFFFFF) else SalonColors.TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun MixProgressRow(label: String, pct: Int, valueText: String, color: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = SalonColors.TextMain)
            Text("$valueText ($pct%)", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = SalonColors.Slate)
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(9.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(SalonColors.BgLinenDeep)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth((pct / 100f).coerceIn(0.04f, 1f))
                    .clip(RoundedCornerShape(999.dp))
                    .background(color)
            )
        }
    }
}
