package com.zhifang.salon.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** 风格 E：现代亚麻工坊极简风 + 磨砂玻璃色板（1:1 复刻定稿 prototype.html） */
object SalonColors {
    val BgLinen = Color(0xFFF3EFE6)
    val BgLinenDeep = Color(0xFFEAE3D5)
    val BgWarmTint = Color(0xFFF8F4EC)
    val CardWhite = Color(0xE8FFFFFF)
    val CardSolid = Color(0xFFFFFFFF)
    val BorderWarm = Color(0xFFE5DEC9)
    val BorderSoft = Color(0xFFECE6D8)

    val Slate = Color(0xFF2A4359)
    val SlateDark = Color(0xFF1E3345)
    val SlateLight = Color(0xFF3E5C76)
    val SlateSoft = Color(0x142A4359)

    val Gold = Color(0xFFC4A265)
    val GoldDark = Color(0xFFA68447)
    val GoldBright = Color(0xFFE8C582)
    val GoldBg = Color(0xFFF9F2E4)
    val GoldBorder = Color(0xFFE8D7B6)

    val Green = Color(0xFF2F855A)
    val GreenDot = Color(0xFF44C07C)
    val GreenBg = Color(0xFFEBF7F0)
    val Coral = Color(0xFFC25943)
    val CoralBg = Color(0xFFFDF0ED)

    val TextMain = Color(0xFF222E3A)
    val TextSub = Color(0xFF6C7680)
    val TextMuted = Color(0xFF98A0A8)
}

/** 暖白磨砂玻璃质感修饰器 */
fun Modifier.frostedGlass(
    shape: Shape = RoundedCornerShape(999.dp),
    elevation: Dp = 6.dp,
    borderColor: Color = Color(0xEBFFFFFF)
): Modifier = this
    .shadow(elevation = elevation, shape = shape, ambientColor = Color(0x1F2A4359), spotColor = Color(0x1F2A4359))
    .clip(shape)
    .background(
        Brush.linearGradient(
            colors = listOf(Color(0xDAFFFFFF), Color(0x9EFFFFFF))
        )
    )
    .border(1.dp, borderColor, shape)

/** 香槟金磨砂玻璃质感修饰器 */
fun Modifier.frostedGlassGold(
    shape: Shape = RoundedCornerShape(999.dp),
    elevation: Dp = 6.dp
): Modifier = this
    .shadow(elevation = elevation, shape = shape, ambientColor = Color(0x24A68447), spotColor = Color(0x24A68447))
    .clip(shape)
    .background(
        Brush.linearGradient(
            colors = listOf(Color(0xE8FCF4E2), Color(0xC2F5E5C2))
        )
    )
    .border(1.dp, Color(0xDBE2CA98), shape)

/** 深石板蓝磨砂立体主按钮修饰器 */
fun Modifier.frostedGlassSlate(
    shape: Shape = RoundedCornerShape(999.dp),
    elevation: Dp = 10.dp
): Modifier = this
    .shadow(elevation = elevation, shape = shape, ambientColor = Color(0x401E3345), spotColor = Color(0x401E3345))
    .clip(shape)
    .background(
        Brush.linearGradient(
            colors = listOf(Color(0xF5304C65), Color(0xEB21374A))
        )
    )
    .border(1.dp, Color(0x3DFFFFFF), shape)

/** 暖亚麻主卡片玻璃修饰器 */
fun Modifier.salonCardSurface(
    shape: Shape = RoundedCornerShape(22.dp),
    elevation: Dp = 8.dp
): Modifier = this
    .shadow(elevation = elevation, shape = shape, ambientColor = Color(0x1A2A4359), spotColor = Color(0x1A2A4359))
    .clip(shape)
    .background(
        Brush.linearGradient(
            colors = listOf(Color(0xF0FFFFFF), Color(0xCCFFFFFF))
        )
    )
    .border(1.dp, Color(0xF2FFFFFF), shape)

private val ZhifangColorScheme = lightColorScheme(
    primary = SalonColors.Slate,
    onPrimary = Color.White,
    secondary = SalonColors.Gold,
    onSecondary = Color.White,
    background = SalonColors.BgLinen,
    onBackground = SalonColors.TextMain,
    surface = SalonColors.CardSolid,
    onSurface = SalonColors.TextMain,
    outline = SalonColors.BorderWarm
)

@Composable
fun ZhifangSalonTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ZhifangColorScheme,
        content = content
    )
}
