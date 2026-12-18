package com.zhifang.salon.ui.voice

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.zhifang.salon.ui.theme.SalonColors
import com.zhifang.salon.ui.theme.frostedGlass
import com.zhifang.salon.ui.theme.frostedGlassSlate
import com.zhifang.salon.voice.ParsedVoiceCommand

/** 02 离线语音助手唤醒与二次确认浮卡（按要求精简顶部标签，仅显示「离线语音助手已唤醒」） */
@Composable
fun VoiceAssistantDialog(
    isListening: Boolean,
    isProcessing: Boolean,
    transcript: String,
    parsedCommand: ParsedVoiceCommand?,
    llmReplyText: String?,
    ragSourceSummary: String?,
    onFinishSpeaking: () -> Unit,
    onRetryListen: () -> Unit,
    onConfirmCommand: () -> Unit,
    onDismiss: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "voice_wave")
    val heights = List(8) { idx ->
        infiniteTransition.animateFloat(
            initialValue = 10f,
            targetValue = if (isListening) 34f else 16f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 520 + (idx % 3) * 140, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
                initialStartOffset = StartOffset(idx * 90)
            ),
            label = "bar_$idx"
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .width(740.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(Brush.linearGradient(listOf(Color(0xF5FFFFFF), Color(0xECFAF7F0))))
                .border(1.dp, Color.White, RoundedCornerShape(28.dp))
        ) {
            Box(modifier = Modifier.fillMaxWidth().height(6.dp).background(SalonColors.Gold))

            Column(
                modifier = Modifier.padding(horizontal = 32.dp, vertical = 26.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                // 双色声波
                Row(
                    modifier = Modifier.height(38.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    heights.forEachIndexed { idx, anim ->
                        Box(
                            modifier = Modifier
                                .width(5.dp)
                                .height(anim.value.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (idx % 2 == 0) SalonColors.Gold else SalonColors.Slate)
                        )
                    }
                }

                // 严格按用户要求：仅保留纯净的「离线语音助手已唤醒」
                Text(
                    text = "离线语音助手已唤醒",
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = SalonColors.Slate,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(SalonColors.SlateSoft)
                        .border(1.dp, Color(0x242A4359), RoundedCornerShape(999.dp))
                        .padding(horizontal = 18.dp, vertical = 6.dp)
                )

                // 实时语音识别大字气泡
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(SalonColors.BgWarmTint)
                        .border(1.dp, SalonColors.BorderWarm, RoundedCornerShape(16.dp))
                        .padding(horizontal = 24.dp, vertical = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = when {
                            isProcessing -> "正在离线识别语音并检索本地数据库..."
                            transcript.isBlank() && isListening -> "正在持续聆听，请从容说完指令后点击下方「说完了」按钮"
                            transcript.isBlank() -> "未听到有效指令，请点击下方重新说话"
                            else -> "“$transcript”"
                        },
                        fontSize = if (transcript.isBlank() || isProcessing) 15.5.sp else 21.sp,
                        fontWeight = if (transcript.isBlank() || isProcessing) FontWeight.Medium else FontWeight.ExtraBold,
                        color = if (transcript.isBlank() || isProcessing) SalonColors.TextSub else SalonColors.TextMain,
                        textAlign = TextAlign.Center
                    )
                }

                // 智能解析确认卡片 / Qwen 本地大模型回答卡片
                if (parsedCommand != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(SalonColors.BgWarmTint)
                            .border(1.5.dp, SalonColors.GoldBorder, RoundedCornerShape(18.dp))
                            .padding(horizontal = 22.dp, vertical = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(parsedCommand.memberHeader, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = SalonColors.Slate)
                            Text(parsedCommand.actionTitle, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = SalonColors.GoldDark)
                        }

                        if (parsedCommand.equationLeft != null && parsedCommand.equationRight != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.Bottom
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(parsedCommand.leftLabel, fontSize = 12.sp, color = SalonColors.TextMuted)
                                    Text(parsedCommand.equationLeft, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = SalonColors.TextMain)
                                }
                                Text("  ${parsedCommand.operator}  ", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = SalonColors.TextSub, modifier = Modifier.padding(bottom = 3.dp))
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(parsedCommand.midLabel, fontSize = 12.sp, color = SalonColors.TextMuted)
                                    Text(parsedCommand.equationMid ?: "", fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = SalonColors.TextMain)
                                }
                                Text("  =  ", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = SalonColors.TextSub, modifier = Modifier.padding(bottom = 3.dp))
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(parsedCommand.rightLabel, fontSize = 12.sp, color = SalonColors.TextMuted)
                                    Text(parsedCommand.equationRight, fontSize = 32.sp, fontWeight = FontWeight.ExtraBold, color = SalonColors.GoldDark)
                                }
                            }
                        }

                        if (parsedCommand.detailBanner.isNotBlank()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (parsedCommand.highlightBanner) SalonColors.GoldBg else Color.White)
                                    .border(1.dp, if (parsedCommand.highlightBanner) SalonColors.GoldBorder else SalonColors.BorderWarm, RoundedCornerShape(10.dp))
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = parsedCommand.detailBanner,
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (parsedCommand.highlightBanner) Color(0xFF7A591D) else SalonColors.Slate,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                } else if (!llmReplyText.isNullOrBlank()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(SalonColors.BgWarmTint)
                            .border(1.5.dp, SalonColors.GoldBorder, RoundedCornerShape(18.dp))
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (!ragSourceSummary.isNullOrBlank()) {
                            Text(
                                text = ragSourceSummary,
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
                        Text(llmReplyText, fontSize = 15.5.sp, color = SalonColors.TextMain, lineHeight = 24.sp)
                    }
                }

                // 底部按钮区
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .frostedGlass()
                            .clickable(enabled = !isProcessing) { onRetryListen() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (isListening) "取消聆听" else "重新说话",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = SalonColors.TextMain
                        )
                    }
                    when {
                        isListening -> {
                            Box(
                                modifier = Modifier
                                    .weight(2f)
                                    .height(50.dp)
                                    .frostedGlassSlate()
                                    .clickable { onFinishSpeaking() },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "说完了，开始识别",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White
                                )
                            }
                        }
                        parsedCommand != null -> {
                            Box(
                                modifier = Modifier
                                    .weight(2f)
                                    .height(50.dp)
                                    .frostedGlassSlate()
                                    .clickable { onConfirmCommand() },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (parsedCommand.isReadOnlyQuery) "跳转到该会员详情页" else "确认执行入账",
                                    fontSize = 15.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }
                        else -> {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .frostedGlassSlate()
                                    .clickable { onDismiss() },
                                contentAlignment = Alignment.Center
                            ) {
                                Text("关闭", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            }
                        }
                    }
                }
            }
        }
    }
}
