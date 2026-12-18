package com.zhifang.salon.ui.board

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhifang.salon.data.db.AnnouncementEntity
import com.zhifang.salon.data.db.CardTemplateEntity
import com.zhifang.salon.data.db.RechargeRuleEntity
import com.zhifang.salon.data.repo.SalonRepository
import com.zhifang.salon.ui.theme.SalonColors
import com.zhifang.salon.ui.theme.frostedGlass
import com.zhifang.salon.ui.theme.salonCardSurface
import kotlinx.coroutines.delay

/** 04 门店活动与价目全屏展板（自动轮播活动 + 左下磨砂玻璃店主微信二维码 + 密码返回管理台） */
@Composable
fun DisplayBoardScreen(
    announcements: List<AnnouncementEntity>,
    rechargeRules: List<RechargeRuleEntity>,
    cardTemplates: List<CardTemplateEntity>,
    ownerQrBitmap: ImageBitmap?,
    pinEnabled: Boolean,
    onRequestExitBoard: () -> Unit,
    onZoomOwnerQr: () -> Unit
) {
    var posterIndex by remember { mutableIntStateOf(0) }
    val safeList = announcements.ifEmpty {
        listOf(
            AnnouncementEntity(
                badge = "门店主推活动",
                title = "储值满充",
                highlightTitle = "立赠精选洗发水",
                description = "一次性充值 300 元赠价值 58 元洗发水 1 瓶，一次性充值 500 元赠价值 128 元洗发水 1 瓶。储值余额全店通用。",
                bulletPoints = "充 300 元 → 实到 ¥300 + 赠 58 元洗发水\n充 500 元 → 实到 ¥500 + 赠 128 元洗发水\n储值余额可直接抵扣办理店内全部永久次卡"
            )
        )
    }

    LaunchedEffect(safeList.size) {
        if (safeList.size > 1) {
            while (true) {
                delay(8000L)
                posterIndex = (posterIndex + 1) % safeList.size
            }
        }
    }

    val currentPoster = safeList[posterIndex.coerceIn(0, safeList.lastIndex)]

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SalonColors.BgLinen)
            .padding(horizontal = 34.dp, vertical = 22.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // 顶部品牌展示抬头
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Brush.linearGradient(listOf(Color(0xFF2E4A62), Color(0xFF1D3143)))),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Outlined.ContentCut, contentDescription = null, tint = SalonColors.GoldBright, modifier = Modifier.size(28.dp))
                }
                Column {
                    Text("志芳发艺 · 门店活动与会员价目", fontSize = 29.sp, fontWeight = FontWeight.ExtraBold, color = SalonColors.TextMain)
                    Text("BESPOKE BARBERSHOP · 储值全店通用 · 次卡永久有效", fontSize = 13.5.sp, color = SalonColors.TextSub)
                }
            }

            Row(
                modifier = Modifier
                    .height(44.dp)
                    .frostedGlass()
                    .clickable { onRequestExitBoard() }
                    .padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Icon(Icons.Outlined.Lock, contentDescription = null, tint = SalonColors.Slate, modifier = Modifier.size(16.dp))
                Text(
                    text = if (pinEnabled) "店主管理（需密码）" else "返回管理台",
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = SalonColors.Slate
                )
            }
        }

        // 左右双区主展板
        Row(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            // 左侧 45%：深石板蓝活动海报轮播 + 左下磨砂玻璃「扫码添加店主微信」名片卡
            Column(
                modifier = Modifier
                    .weight(0.45f)
                    .fillMaxHeight()
                    .shadow(20.dp, RoundedCornerShape(26.dp), ambientColor = Color(0x38182938))
                    .clip(RoundedCornerShape(26.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF243B4E), Color(0xFF172937), Color(0xFF293C4C))))
                    .padding(horizontal = 28.dp, vertical = 26.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "✦ ${currentPoster.badge}",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFF2D7A4),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color(0x38C4A265))
                            .border(1.dp, Color(0x8CC4A265), RoundedCornerShape(999.dp))
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(currentPoster.title, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, color = Color.White, lineHeight = 42.sp)
                    Text(currentPoster.highlightTitle, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, color = SalonColors.GoldBright, lineHeight = 42.sp)
                    Spacer(Modifier.height(10.dp))
                    Text(currentPoster.description, fontSize = 14.5.sp, color = Color(0xD6FFFFFF), lineHeight = 23.sp)
                    Spacer(Modifier.height(14.dp))

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        currentPoster.bulletPoints.lines().filter { it.isNotBlank() }.take(3).forEach { line ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(13.dp))
                                    .background(Color(0x18FFFFFF))
                                    .border(1.dp, Color(0x28FFFFFF), RoundedCornerShape(13.dp))
                                    .padding(horizontal = 14.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text("◆", color = SalonColors.GoldBright, fontSize = 12.sp)
                                Text(line.trim(), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    // 磨砂玻璃「扫码添加店主微信」名片卡
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(Brush.linearGradient(listOf(Color(0x29FFFFFF), Color(0x12FFFFFF))))
                            .border(1.dp, Color(0x3DFFFFFF), RoundedCornerShape(18.dp))
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text("OWNER WECHAT · 店主微信", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = SalonColors.GoldBright, letterSpacing = 1.sp)
                            Text("扫码添加店主微信", fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                            Text("提前预约剪发/染烫免排队\n咨询店内最新福利与半永久项目", fontSize = 12.5.sp, color = Color(0xC7FFFFFF), lineHeight = 19.sp)
                        }
                        Spacer(Modifier.width(12.dp))
                        Box(
                            modifier = Modifier
                                .size(116.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color.White)
                                .clickable { onZoomOwnerQr() }
                                .padding(5.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (ownerQrBitmap != null) {
                                Image(
                                    bitmap = ownerQrBitmap,
                                    contentDescription = "店主微信二维码",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(9.dp))
                                        .graphicsLayer(scaleX = 1.24f, scaleY = 1.24f, translationY = -10f)
                                )
                            }
                        }
                    }

                    // 轮播指示点
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            safeList.indices.forEach { idx ->
                                val active = idx == posterIndex
                                Box(
                                    modifier = Modifier
                                        .height(8.dp)
                                        .width(if (active) 30.dp else 8.dp)
                                        .clip(CircleShape)
                                        .background(if (active) SalonColors.Gold else Color(0x4DFFFFFF))
                                        .clickable { posterIndex = idx }
                                )
                            }
                        }
                        Text(
                            text = "点击切换店内活动 (${posterIndex + 1}/${safeList.size})",
                            fontSize = 12.sp,
                            color = Color(0xA6FFFFFF)
                        )
                    }
                }
            }

            // 右侧 55%：充送豪礼 + 3 种永久次卡
            Column(
                modifier = Modifier.weight(0.55f).fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                // 上：储值满充赠礼
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .salonCardSurface(RoundedCornerShape(24.dp))
                        .padding(horizontal = 24.dp, vertical = 22.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("储值满充赠礼", fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, color = SalonColors.TextMain)
                        Text(
                            text = "余额店内所有产品与服务通用 · 可买次卡",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = SalonColors.GoldDark,
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(SalonColors.GoldBg)
                                .border(1.dp, SalonColors.GoldBorder, RoundedCornerShape(999.dp))
                                .padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    }

                    Spacer(Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        val rule1 = rechargeRules.getOrNull(0)
                        val rule2 = rechargeRules.getOrNull(1)
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(18.dp))
                                .background(Brush.linearGradient(listOf(Color(0xEBFBF4E5), Color(0xB8F6EAD0))))
                                .border(1.5.dp, SalonColors.GoldBorder, RoundedCornerShape(18.dp))
                                .padding(20.dp),
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text("一次性储值", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF876527))
                            Spacer(Modifier.height(6.dp))
                            Text(SalonRepository.formatYuan(rule1?.minAmountCents ?: 30000L), fontSize = 36.sp, fontWeight = FontWeight.ExtraBold, color = SalonColors.Slate)
                            Spacer(Modifier.height(6.dp))
                            Text("赠 价值 ${rule1?.giftValueYuan ?: 58} 元洗发水 1 瓶", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color(0xFF6F4F18))
                            Spacer(Modifier.height(4.dp))
                            Text("本金全额到账，无消费门槛限制", fontSize = 12.5.sp, color = Color(0xCC6F4F18))
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(18.dp))
                                .background(Brush.linearGradient(listOf(Color(0xFF2D475F), Color(0xFF1F3447))))
                                .padding(20.dp),
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text("一次性尊享储值 · 店长推荐", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = SalonColors.GoldBright)
                            Spacer(Modifier.height(6.dp))
                            Text(SalonRepository.formatYuan(rule2?.minAmountCents ?: 50000L), fontSize = 36.sp, fontWeight = FontWeight.ExtraBold, color = SalonColors.GoldBright)
                            Spacer(Modifier.height(6.dp))
                            Text("赠 价值 ${rule2?.giftValueYuan ?: 128} 元洗发水 1 瓶", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            Spacer(Modifier.height(4.dp))
                            Text("本金全额到账，可抵剪发/染烫/买次卡", fontSize = 12.5.sp, color = Color(0xC7FFFFFF))
                        }
                    }
                }

                // 下：超值永久次卡
                Column(
                    modifier = Modifier
                        .weight(1.12f)
                        .fillMaxWidth()
                        .salonCardSurface(RoundedCornerShape(24.dp))
                        .padding(horizontal = 24.dp, vertical = 22.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("超值永久次卡", fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, color = SalonColors.TextMain)
                        Text(
                            text = "永不过期 · 支持储值余额直接购买",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = SalonColors.GoldDark,
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(SalonColors.GoldBg)
                                .border(1.dp, SalonColors.GoldBorder, RoundedCornerShape(999.dp))
                                .padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    }

                    Spacer(Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        cardTemplates.take(3).forEachIndexed { idx, tpl ->
                            val highlight = idx == 1
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(if (highlight) SalonColors.GoldBg else Color(0xD9F8F4EC))
                                    .border(1.5.dp, if (highlight) SalonColors.Gold else SalonColors.BorderWarm, RoundedCornerShape(18.dp))
                                    .padding(18.dp),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(tpl.name, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = SalonColors.TextMain)
                                Text(
                                    text = SalonRepository.formatYuan(tpl.priceCents),
                                    fontSize = 32.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (highlight) Color(0xFF78571D) else SalonColors.Slate
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("共 ${tpl.totalCount} 次 · 永久有效", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = SalonColors.GoldDark)
                                    Text(tpl.subtitle.ifBlank { "永久有效 · 随时核销" }, fontSize = 12.sp, color = SalonColors.TextSub, lineHeight = 17.sp)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 底部温馨标语条
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .frostedGlass()
                .padding(vertical = 11.dp, horizontal = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "储值卡内余额适用于「志芳发艺」店内所有产品与服务（含直接购买次卡） · 所有次卡均永久有效 · 办理请咨询前台",
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = SalonColors.Slate,
                textAlign = TextAlign.Center
            )
        }
    }
}
