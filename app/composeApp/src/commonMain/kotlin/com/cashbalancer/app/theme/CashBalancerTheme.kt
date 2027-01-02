package com.cashbalancer.app.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Color tokens aligned directly with `spec/branding/palette.json` and the UI screen specs.
 */
object CBColors {
    // Official palette.json tokens
    val Canvas = Color(0xFFFDFBF6)      // Warm ivory receipt paper
    val Ink = Color(0xFF061D13)         // Primary deep forest ink
    val Secondary = Color(0xFF676565)   // Secondary neutral copy
    val Action = Color(0xFF016B3F)      // Primary emerald action
    val OnAction = Color(0xFFFFFFFF)    // Text/icons on primary action
    val Field = Color(0xFFFDFDFE)       // Crisp text field fill
    val Outline = Color(0xFF6B7B7B)     // Brand outline reference
    val Placeholder = Color(0xFF7D7F81) // Input placeholder copy
    val Logo = Color(0xFF077246)        // Scale logo green
    val BrandMint = Color(0xFFA0D7AB)   // Brand mint accent
    val Gold = Color(0xFFEF9C24)        // Brand gold accent

    // Screen mint backdrop & receipt surface nuances matching spec/screens PNGs
    val MintTop = Color(0xFFD9F7E6)
    val MintBottom = Color(0xFFCEF3DD)
    val Cream = Canvas
    val CreamInset = Color(0xFFF4F1E8)
    val ThermalPaper = Color(0xFFFAF7F0)
    val ThermalTop = Color(0xFFEBE6DA)
    val ThermalBottom = Color(0xFFE5E0D3)
    val ThermalBorder = Color(0xFFD4CEC0)
    val ThermalText = Color(0xFF474239)
    val White = Color(0xFFFFFFFF)
    val PrinterSlot = Color(0xFF0B120E)

    val CameraBgTop = Color(0xFF0C1B13)
    val CameraBgMid = Color(0xFF12241A)
    val CameraBgBottom = Color(0xFF08120C)
    val CameraPreviewBg = Color(0xFF0A140E)
    val CameraAccent = Color(0xFF47E28F)
    val CameraAccentSoft = Color(0xFF8BE8B5)
    val CameraAccentTint = Color(0xFFDDFCE9)
    val CameraCaption = Color(0xFFD5ECE0)
    val CameraSubtitle = Color(0xFFBBD3C5)
    val CameraPreviewInk = Color(0xFF33302A)
    val CameraPreviewLine = Color(0xFF39362F)
    val CameraPreviewDash = Color(0xFFBEB7A9)
    val CameraPreviewMuted = Color(0xFF7B7569)

    val Forest = Ink
    val Emerald = Action
    val EmeraldBright = Color(0xFF0A8550)
    val MintTint = Color(0xFFECF8F0)
    val MintBanner = Color(0xFFE3F5EA)
    val MintBorder = Color(0xFFC5E2D0)
    val MintPillBorder = Color(0xFFB3DFC5)

    val CardBorder = Color(0xFFE3DED3)
    val InputBorder = Color(0xFFC6CECA)
    val DashedLine = Color(0xFFD6D1C6)
    val SegTrack = Color(0xFFE3EEE7)
    val SegBorder = Color(0xFFCCE0D3)

    val TextMuted = Color(0xFF55635C)
    val TextSubtle = Color(0xFF68746E)
    val TextDisabled = Color(0xFF939C97)

    val AmberBg = Color(0xFFFEF1DA)
    val AmberFieldBg = Color(0xFFFFFAF0)
    val AmberFieldBorder = Color(0xFFE6C687)
    val AmberBorder = Color(0xFFF0D29B)
    val AmberText = Color(0xFF965E06)
    val AmberCardBorder = Color(0xFFECCA93)

    val Red = Color(0xFFB83232)
    val RedBg = Color(0xFFFDECEC)
    val RedSoftBg = Color(0xFFFDF5F5)
    val RedBorder = Color(0xFFE5B7B7)

    val Scrim = Color(0x5E061D13)
    val AvatarGreen = Color(0xFF214D37)
    val AvatarBrown = Color(0xFF6E594E)
    val AvatarSage = Color(0xFF3C6E4D)
    val AvatarTan = Color(0xFF8B6A4A)
    val AvatarSlate = Color(0xFF495B66)
    val AvatarDark = Color(0xFF193828)
    val AvatarGreyBg = Color(0xFFE2EAE5)
}

private val LightColors = lightColorScheme(
    primary = CBColors.Action,
    onPrimary = CBColors.OnAction,
    secondary = CBColors.Ink,
    onSecondary = CBColors.White,
    background = CBColors.MintTop,
    onBackground = CBColors.Ink,
    surface = CBColors.Canvas,
    onSurface = CBColors.Ink,
    surfaceVariant = CBColors.CreamInset,
    onSurfaceVariant = CBColors.TextMuted,
    error = CBColors.Red,
    onError = CBColors.White,
    outline = CBColors.CardBorder,
)

private val CBTypography = Typography(
    displaySmall = TextStyle(
        fontSize = 30.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.6).sp,
    ),
    headlineMedium = TextStyle(
        fontSize = 26.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.5).sp,
    ),
    headlineSmall = TextStyle(
        fontSize = 21.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.3).sp,
    ),
    titleMedium = TextStyle(
        fontSize = 15.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        fontWeight = FontWeight.Normal,
        lineHeight = 19.sp,
    ),
    bodySmall = TextStyle(
        fontSize = 12.sp,
        fontWeight = FontWeight.Normal,
        lineHeight = 16.sp,
    ),
    labelLarge = TextStyle(
        fontSize = 15.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    labelMedium = TextStyle(
        fontSize = 12.5.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    labelSmall = TextStyle(
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
    ),
)

/**
 * Clean sans-serif for prices and balances (avoids Menlo slashed-zero '0'),
 * while [ReceiptMonoFamily] is reserved for raw OCR thermal lines and URLs.
 */
val MonoFamily: FontFamily = FontFamily.Default
val ReceiptMonoFamily: FontFamily = FontFamily.Monospace

@Composable
fun CashBalancerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightColors,
        typography = CBTypography,
        content = content,
    )
}
