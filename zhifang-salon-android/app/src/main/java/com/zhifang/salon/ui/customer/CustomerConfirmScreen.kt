package com.zhifang.salon.ui.customer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhifang.salon.data.db.CardTemplateEntity
import com.zhifang.salon.data.db.GiftRecordEntity
import com.zhifang.salon.data.db.MemberEntity
import com.zhifang.salon.data.db.MemberPassEntity
import com.zhifang.salon.data.repo.CustomerReceiptSummary
import com.zhifang.salon.data.repo.SalonRepository
import com.zhifang.salon.ui.theme.SalonColors
import com.zhifang.salon.ui.theme.frostedGlass
import com.zhifang.salon.ui.theme.frostedGlassSlate
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 03 「给顾客看」大字号消费确认屏 + 一键生成高清凭条图片发微信 */
@Composable
fun CustomerConfirmScreen(
    member: MemberEntity,
    templates: List<CardTemplateEntity>,
    memberPasses: List<MemberPassEntity>,
    pendingGifts: List<GiftRecordEntity>,
    summary: CustomerReceiptSummary?,
    onShareReceiptImage: () -> Unit,
    onClose: () -> Unit
) {
    val passMap = remember(memberPasses) { memberPasses.associateBy { it.templateId } }
    val timeStr = remember(summary) {
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA).format(Date(summary?.timestampMillis ?: System.currentTimeMillis()))
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SalonColors.BgLinen)
            .padding(horizontal = 40.dp, vertical = 26.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // 顶部抬头
        Row(
            modifier = Modifier.fillMaxWidth().widthIn(max = 1060.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(SalonColors.Slate),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Outlined.ContentCut, contentDescription = null, tint = SalonColors.GoldBright, modifier = Modifier.size(22.dp))
                }
                Column {
                    Text("志芳发艺 · 会员消费确认单", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = SalonColors.TextMain)
                    Text("请核对本次变动及当前账户剩余权益", fontSize = 13.sp, color = SalonColors.TextSub)
                }
            }
            Box(
                modifier = Modifier
                    .height(42.dp)
                    .frostedGlass()
                    .clickable { onClose() }
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("返回收银台", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = SalonColors.TextMain)
            }
        }

        // 中央大字凭条卡片
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 1060.dp)
                .shadow(18.dp, RoundedCornerShape(28.dp), ambientColor = Color(0x262A4359))
                .clip(RoundedCornerShape(28.dp))
                .background(Brush.linearGradient(listOf(Color(0xFAFFFFFF), Color(0xEBFFFFFF))))
                .border(1.dp, Color.White, RoundedCornerShape(28.dp))
        ) {
            Box(modifier = Modifier.fillMaxWidth().height(7.dp).background(SalonColors.Gold))
            Column(
                modifier = Modifier.padding(horizontal = 36.dp, vertical = 30.dp),
                verticalArrangement = Arrangement.spacedBy(22.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text(member.name, fontSize = 32.sp, fontWeight = FontWeight.ExtraBold, color = SalonColors.TextMain)
                        Text(SalonRepository.maskPhone(member.phone), fontSize = 20.sp, color = SalonColors.TextSub, modifier = Modifier.padding(bottom = 3.dp))
                    }
                    Text(
                        text = "✓ 账单核对 · $timeStr",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = SalonColors.Green,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(SalonColors.GreenBg)
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }

                HorizontalDivider(color = Color(0xFFEFEAE0))

                // 核心大字变动算式
                if (summary != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(SalonColors.BgWarmTint)
                            .border(1.5.dp, SalonColors.GoldBorder, RoundedCornerShape(20.dp))
                            .padding(vertical = 22.dp, horizontal = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(summary.subject, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = SalonColors.Slate)
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(22.dp)
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(summary.leftLabel, fontSize = 14.sp, color = SalonColors.TextMuted)
                                Text(summary.leftVal, fontSize = 38.sp, fontWeight = FontWeight.ExtraBold, color = SalonColors.TextMain)
                            }
                            Text(summary.operator, fontSize = 32.sp, fontWeight = FontWeight.Bold, color = SalonColors.TextSub, modifier = Modifier.padding(bottom = 4.dp))
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(summary.midLabel, fontSize = 14.sp, color = SalonColors.TextMuted)
                                Text(summary.midVal, fontSize = 38.sp, fontWeight = FontWeight.ExtraBold, color = SalonColors.TextMain)
                            }
                            Text("=", fontSize = 32.sp, fontWeight = FontWeight.Bold, color = SalonColors.TextSub, modifier = Modifier.padding(bottom = 4.dp))
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(summary.rightLabel, fontSize = 14.sp, color = SalonColors.TextMuted)
                                Text(summary.rightVal, fontSize = 44.sp, fontWeight = FontWeight.ExtraBold, color = SalonColors.GoldDark)
                            }
                        }
                    }
                }

                // 三栏总家底
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFFFAF8F4))
                            .border(1.dp, SalonColors.BorderSoft, RoundedCornerShape(16.dp))
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("当前储值余额", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = SalonColors.TextSub)
                        Text(SalonRepository.formatYuanFixed(member.balanceCents), fontSize = 32.sp, fontWeight = FontWeight.ExtraBold, color = SalonColors.Slate)
                        Text("店内所有产品服务通用", fontSize = 12.5.sp, color = SalonColors.TextMuted)
                    }

                    Column(
                        modifier = Modifier
                            .weight(1.35f)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFFFAF8F4))
                            .border(1.dp, SalonColors.BorderSoft, RoundedCornerShape(16.dp))
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Text("名下永久次卡剩余", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = SalonColors.TextSub)
                        templates.take(3).forEach { c ->
                            val p = passMap[c.id]
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(c.name, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = SalonColors.TextMain)
                                Text(
                                    text = if (p != null && p.totalCount > 0) "剩 ${p.remainCount} / ${p.totalCount} 次" else "未办理",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = SalonColors.Slate
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .background(SalonColors.GoldBg)
                            .border(1.dp, SalonColors.GoldBorder, RoundedCornerShape(16.dp))
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("待领取赠品", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color(0xFF7D5E24))
                        Text(
                            text = if (pendingGifts.isEmpty()) "暂无待领赠品" else pendingGifts.joinToString("\n") { "${it.giftName} × ${it.count}" },
                            fontSize = 19.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF6E4F16)
                        )
                        Text(
                            text = if (pendingGifts.isEmpty()) "感谢您的光临与信任" else "随时可向店主领取",
                            fontSize = 12.5.sp,
                            color = Color(0xFF8D6E33)
                        )
                    }
                }
            }
        }

        // 底部双按钮
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Box(
                modifier = Modifier
                    .height(50.dp)
                    .frostedGlass()
                    .clickable { onShareReceiptImage() }
                    .padding(horizontal = 28.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("生成凭条图片发微信", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = SalonColors.TextMain)
            }
            Box(
                modifier = Modifier
                    .height(50.dp)
                    .frostedGlassSlate()
                    .clickable { onClose() }
                    .padding(horizontal = 36.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("顾客已确认 · 返回工作台", fontSize = 15.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
        }
    }
}

/** 离线渲染高清消费确认凭条 PNG（可直接发微信给顾客留底） */
object ReceiptImageRenderer {
    fun renderToPng(
        context: Context,
        member: MemberEntity,
        templates: List<CardTemplateEntity>,
        memberPasses: List<MemberPassEntity>,
        pendingGifts: List<GiftRecordEntity>,
        summary: CustomerReceiptSummary?
    ): File {
        val w = 1080
        val h = 1120
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(0xFFF3EFE6.toInt())

        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() }
        c.drawRoundRect(RectF(60f, 150f, w - 60f, h - 80f), 36f, 36f, cardPaint)
        val goldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFC4A265.toInt() }
        c.drawRoundRect(RectF(60f, 150f, w - 60f, 164f), 12f, 12f, goldPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF222E3A.toInt()
            textSize = 48f
            typeface = Typeface.DEFAULT_BOLD
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF6C7680.toInt()
            textSize = 30f
        }
        val goldNumPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFA68447.toInt()
            textSize = 56f
            typeface = Typeface.DEFAULT_BOLD
        }

        c.drawText("志芳发艺 · 会员消费凭条", 70f, 108f, titlePaint)
        val timeText = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA).format(Date())
        c.drawText("${member.name}  ${SalonRepository.maskPhone(member.phone)}", 110f, 250f, titlePaint)
        c.drawText("核对时间：$timeText", 110f, 305f, subPaint)

        var y = 380f
        if (summary != null) {
            val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF8F4EC.toInt() }
            c.drawRoundRect(RectF(100f, y, w - 100f, y + 190f), 24f, 24f, boxPaint)
            c.drawText(summary.subject, 140f, y + 66f, titlePaint.apply { textSize = 36f })
            c.drawText("${summary.leftVal}  ${summary.operator}  ${summary.midVal}  =  ${summary.rightVal}", 140f, y + 145f, goldNumPaint)
            y += 235f
        }

        titlePaint.textSize = 36f
        c.drawText("当前储值余额：${SalonRepository.formatYuanFixed(member.balanceCents)}", 110f, y + 40f, titlePaint)
        y += 95f

        val passMap = memberPasses.associateBy { it.templateId }
        c.drawText("名下永久次卡：", 110f, y + 20f, subPaint)
        y += 65f
        templates.forEach { t ->
            val p = passMap[t.id]
            val txt = if (p != null && p.totalCount > 0) "${t.name}：剩 ${p.remainCount} / ${p.totalCount} 次（永久有效）" else "${t.name}：未办理"
            c.drawText(txt, 130f, y, titlePaint.apply { textSize = 32f })
            y += 54f
        }

        if (pendingGifts.isNotEmpty()) {
            y += 20f
            val giftText = "待领赠品：" + pendingGifts.joinToString("、") { "${it.giftName} ×${it.count}" }
            c.drawText(giftText, 110f, y, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF7D5E24.toInt()
                textSize = 32f
                typeface = Typeface.DEFAULT_BOLD
            })
        }

        val dir = File(context.cacheDir, "receipts").apply { mkdirs() }
        val file = File(dir, "志芳发艺凭条_${member.name}_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()
        return file
    }
}
