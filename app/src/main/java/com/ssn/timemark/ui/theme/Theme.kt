package com.ssn.timemark.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// ——— 暖调宣纸手账设计体系 ———

/** 宣纸暖白：页面底色 */
val PaperBg = Color(0xFFFAF9F6)
/** 略深一档的暖米色：浅色块 / 次级背景 */
val PaperWarm = Color(0xFFF4F0E9)
/** 卡片纯白 */
val CardWhite = Color(0xFFFFFFFF)
/** 主文字：炭灰 */
val Ink = Color(0xFF2C2C2A)
/** 次要文案：暖灰 */
val InkSecondary = Color(0xFF8A8882)
/** 更浅的提示文案 */
val InkTertiary = Color(0xFFB8B3AB)
/** 浅灰分隔线 */
val HairLine = Color(0xFFF1EEE8)
/** 主按钮 / 选中态：暖杏色 */
val Apricot = Color(0xFFD98A63)
val ApricotLight = Color(0xFFE6A17C)
val ApricotDeep = Color(0xFFC27550)
/** 浅杏底色（进度徽标、选中项底色） */
val ApricotSoft = Color(0xFFFBEEE5)
/** 大号数字的暖棕墨色 */
val NumberInk = Color(0xFF956F59)
/** 抽屉遮罩 */
val ScrimColor = Color(0xFF26251F)

private val TimeMarkColors = lightColorScheme(
    primary = Apricot,
    onPrimary = Color.White,
    primaryContainer = ApricotSoft,
    onPrimaryContainer = Ink,
    secondary = ApricotLight,
    onSecondary = Color.White,
    background = PaperBg,
    onBackground = Ink,
    surface = CardWhite,
    onSurface = Ink,
    surfaceVariant = PaperWarm,
    onSurfaceVariant = InkSecondary,
    outline = HairLine,
    outlineVariant = HairLine,
    error = Color(0xFFC2604F),
    onError = Color.White,
)

private val TimeMarkTypography = Typography(
    bodyLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 15.sp, lineHeight = 23.sp, color = Ink),
    bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 14.sp, lineHeight = 22.sp, color = Ink),
    bodySmall = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 12.sp, lineHeight = 18.sp, color = InkSecondary),
    labelLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Ink),
)

@Composable
fun TimeMarkTheme(content: @Composable () -> Unit) {
    // 始终使用暖调宣纸浅色主题，不随系统深色模式切换，保证手账质感一致。
    MaterialTheme(
        colorScheme = TimeMarkColors,
        typography = TimeMarkTypography,
        content = content,
    )
}
