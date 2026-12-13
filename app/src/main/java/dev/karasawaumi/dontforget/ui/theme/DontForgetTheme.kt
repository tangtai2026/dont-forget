package dev.karasawaumi.dontforget.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 设计稿里配色方案（ColorScheme）放不下的几个颜色：第三级文字、关闭状态的卡片、虚线框。 */
data class ExtraColors(val text3: Color, val offCard: Color, val dash: Color, val offTrack: Color)

val LocalExtraColors = staticCompositionLocalOf {
    ExtraColors(text3 = Color.Unspecified, offCard = Color.Unspecified, dash = Color.Unspecified, offTrack = Color.Unspecified)
}

private val LightScheme = lightColorScheme(
    background = Color(0xFFFAF8F3),
    onBackground = Color(0xFF1F2522),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1F2522),
    surfaceVariant = Color(0xFFF2F0EA),
    onSurfaceVariant = Color(0xFF6B7570),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF5F2EC),
    surfaceContainer = Color(0xFFF0EDE6),
    surfaceContainerHigh = Color(0xFFF2F0EA),
    surfaceContainerHighest = Color(0xFFECE8E0),
    primary = Color(0xFF2F5D50),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE6EFEA),
    onPrimaryContainer = Color(0xFF2F5D50),
    secondary = Color(0xFF2F5D50),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE6EFEA),
    onSecondaryContainer = Color(0xFF2F5D50),
    tertiary = Color(0xFFB5543B),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFF7ECE7),
    onTertiaryContainer = Color(0xFFB5543B),
    error = Color(0xFFB5543B),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF7ECE7),
    onErrorContainer = Color(0xFFB5543B),
    outline = Color(0xFFC5C9C4),
    outlineVariant = Color(0xFFECE8E0),
)

private val LightExtra = ExtraColors(
    text3 = Color(0xFF9AA39E),
    offCard = Color(0xFFF2F0EA),
    dash = Color(0xFFD5D1C8),
    offTrack = Color(0xFFC9CCC8),
)

private val DarkScheme = darkColorScheme(
    background = Color(0xFF151816),
    onBackground = Color(0xFFE4E8E4),
    surface = Color(0xFF1F2522),
    onSurface = Color(0xFFE4E8E4),
    surfaceVariant = Color(0xFF2A302D),
    onSurfaceVariant = Color(0xFFA3ACA6),
    surfaceContainerLowest = Color(0xFF0F1210),
    surfaceContainerLow = Color(0xFF1B201D),
    surfaceContainer = Color(0xFF1F2522),
    surfaceContainerHigh = Color(0xFF2A302D),
    surfaceContainerHighest = Color(0xFF343B37),
    primary = Color(0xFF8FBDAF),
    onPrimary = Color(0xFF0B1F1A),
    primaryContainer = Color(0xFF2A4A40),
    onPrimaryContainer = Color(0xFFB5D9CD),
    secondary = Color(0xFF8FBDAF),
    onSecondary = Color(0xFF0B1F1A),
    secondaryContainer = Color(0xFF2A4A40),
    onSecondaryContainer = Color(0xFFB5D9CD),
    tertiary = Color(0xFFE09A82),
    onTertiary = Color(0xFF3B1710),
    tertiaryContainer = Color(0xFF4A281F),
    onTertiaryContainer = Color(0xFFE8B4A3),
    error = Color(0xFFE09A82),
    onError = Color(0xFF3B1710),
    errorContainer = Color(0xFF4A281F),
    onErrorContainer = Color(0xFFE8B4A3),
    outline = Color(0xFF5C645F),
    outlineVariant = Color(0xFF343B37),
)

private val DarkExtra = ExtraColors(
    text3 = Color(0xFF7C847F),
    offCard = Color(0xFF1B201D),
    dash = Color(0xFF4A514C),
    offTrack = Color(0xFF4A514C),
)

/** 字号按设计稿：页面标题 22（首页标题 26），卡片标题 17，正文 15，说明 13。 */
private val AppTypography = Typography(
    displaySmall = TextStyle(fontSize = 32.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold),
    headlineMedium = TextStyle(fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold),
    titleLarge = TextStyle(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontSize = 15.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontSize = 13.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold),
    labelSmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold),
)

/** 圆角：卡片 20，行和按钮 12，底部面板和对话框 28。 */
private val AppShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

/** 应用的主题：暖白配墨绿。深色模式用一套加深的配色。 */
@Composable
fun DontForgetTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val scheme: ColorScheme = if (dark) DarkScheme else LightScheme
    MaterialTheme(colorScheme = scheme, typography = AppTypography, shapes = AppShapes) {
        CompositionLocalProvider(LocalExtraColors provides if (dark) DarkExtra else LightExtra, content = content)
    }
}
