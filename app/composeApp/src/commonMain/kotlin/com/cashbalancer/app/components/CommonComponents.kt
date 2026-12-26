package com.cashbalancer.app.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cashbalancer.app.model.GroupArtworkPreset
import com.cashbalancer.app.model.Participant
import com.cashbalancer.app.theme.CBColors
import com.cashbalancer.app.theme.MonoFamily

@Composable
fun MintScreenContainer(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(CBColors.MintTop, CBColors.MintBottom)))
    ) {
        Column(modifier = Modifier.fillMaxSize(), content = content)
    }
}

/**
 * Custom [Shape] whose top edge is a continuous sawtooth receipt tear and whose bottom
 * has rounded corners (or a flat 0.dp edge when emerging from the onboarding printer slot).
 * Using a unified [Shape] eliminates any seam between the serrated teeth and card body.
 */
class SerratedReceiptShape(
    private val toothCount: Int = 15,
    private val toothHeight: Dp = 9.dp,
    private val bottomRadius: Dp = 18.dp,
    private val bottomSerrated: Boolean = false,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val toothH = with(density) { toothHeight.toPx() }.coerceAtMost(size.height * 0.25f)
        val r = with(density) { bottomRadius.toPx() }.coerceAtMost((size.height - toothH) * 0.5f).coerceAtLeast(0f)
        val count = toothCount.coerceAtLeast(4)
        val toothW = size.width / count.toFloat()

        val path = Path().apply {
            moveTo(0f, toothH)
            for (i in 0 until count) {
                val x0 = i * toothW
                lineTo(x0 + toothW * 0.5f, 0f)
                lineTo(x0 + toothW, toothH)
            }
            if (bottomSerrated) {
                val botBaseY = size.height - toothH
                lineTo(size.width, botBaseY)
                for (i in count - 1 downTo 0) {
                    val x0 = i * toothW
                    lineTo(x0 + toothW * 0.5f, size.height)
                    lineTo(x0, botBaseY)
                }
            } else if (r > 0.5f) {
                lineTo(size.width, size.height - r)
                arcTo(
                    rect = Rect(size.width - 2f * r, size.height - 2f * r, size.width, size.height),
                    startAngleDegrees = 0f,
                    sweepAngleDegrees = 90f,
                    forceMoveTo = false,
                )
                lineTo(r, size.height)
                arcTo(
                    rect = Rect(0f, size.height - 2f * r, 2f * r, size.height),
                    startAngleDegrees = 90f,
                    sweepAngleDegrees = 90f,
                    forceMoveTo = false,
                )
            } else {
                lineTo(size.width, size.height)
                lineTo(0f, size.height)
            }
            close()
        }
        return Outline.Generic(path)
    }
}

@Composable
fun CreamCard(
    modifier: Modifier = Modifier,
    borderColor: Color = CBColors.CardBorder,
    contentPadding: Dp = 15.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        shape = RoundedCornerShape(18.dp),
        color = CBColors.Canvas,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = 2.dp,
    ) {
        Column(
            modifier = Modifier.padding(contentPadding),
            content = content,
        )
    }
}

@Composable
fun SerratedReceiptCard(
    modifier: Modifier = Modifier,
    toothCount: Int = 15,
    toothHeight: Dp = 9.dp,
    bottomRadius: Dp = 18.dp,
    contentPadding: Dp = 16.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = remember(toothCount, toothHeight, bottomRadius) {
        SerratedReceiptShape(toothCount = toothCount, toothHeight = toothHeight, bottomRadius = bottomRadius)
    }
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        shape = shape,
        color = CBColors.Canvas,
        border = BorderStroke(1.dp, CBColors.CardBorder),
        shadowElevation = 3.dp,
    ) {
        Column(
            modifier = Modifier.padding(
                start = contentPadding,
                end = contentPadding,
                top = contentPadding + toothHeight,
                bottom = contentPadding,
            ),
            content = content,
        )
    }
}

@Composable
fun DashedDivider(
    modifier: Modifier = Modifier,
    color: Color = CBColors.DashedLine,
    verticalPadding: Dp = 10.dp,
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = verticalPadding)
            .height(1.5.dp)
    ) {
        drawLine(
            color = color,
            start = Offset(0f, size.height / 2f),
            end = Offset(size.width, size.height / 2f),
            strokeWidth = 1.3.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(7f, 5f), 0f),
            cap = StrokeCap.Round,
        )
    }
}

/**
 * Dashed zigzag perforation line separating sections on a continuous printed receipt strip.
 */
@Composable
fun ZigzagPerforationDivider(
    modifier: Modifier = Modifier,
    toothCount: Int = 15,
    color: Color = Color(0xFFB3B9B5),
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(11.dp)
    ) {
        val toothW = size.width / toothCount.toFloat()
        val path = Path().apply {
            moveTo(0f, size.height * 0.85f)
            for (i in 0 until toothCount) {
                val x0 = i * toothW
                lineTo(x0 + toothW * 0.5f, size.height * 0.15f)
                lineTo(x0 + toothW, size.height * 0.85f)
            }
        }
        drawPath(
            path = path,
            color = color,
            style = Stroke(
                width = 1.3.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 4f), 0f),
            ),
        )
    }
}

/**
 * Clean native-feeling single-line or multi-line input field matching the mockup PNGs
 * (static label above a sleek `#FDFDFE` rounded box, avoiding clunky floating-label cutouts).
 */
@Composable
fun CBTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String = "",
    helperText: String? = null,
    errorText: String? = null,
    singleLine: Boolean = true,
    enabled: Boolean = true,
    minHeight: Dp = 46.dp,
    fontFamily: FontFamily? = null,
    fontWeight: FontWeight = FontWeight.Normal,
    fontSizeSp: Float = 14.5f,
    containerColor: Color = CBColors.Field,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val borderColor = when {
        errorText != null -> CBColors.Red
        focused -> CBColors.Action
        else -> CBColors.InputBorder
    }
    val borderWidth = if (focused || errorText != null) 1.7.dp else 1.dp

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        if (!label.isNullOrBlank()) {
            Text(
                text = label,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = CBColors.Ink,
            )
        }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(11.dp),
            color = if (enabled) containerColor else CBColors.CreamInset,
            border = BorderStroke(borderWidth, borderColor),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(minHeight)
                    .padding(horizontal = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (leading != null) {
                    leading()
                    Spacer(Modifier.width(8.dp))
                }
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (value.isEmpty() && placeholder.isNotEmpty()) {
                        Text(
                            text = placeholder,
                            fontSize = fontSizeSp.sp,
                            fontFamily = fontFamily,
                            color = CBColors.Placeholder,
                            maxLines = if (singleLine) 1 else 3,
                        )
                    }
                    BasicTextField(
                        value = value,
                        onValueChange = onValueChange,
                        enabled = enabled,
                        singleLine = singleLine,
                        interactionSource = interactionSource,
                        keyboardOptions = keyboardOptions,
                        keyboardActions = keyboardActions,
                        cursorBrush = SolidColor(CBColors.Action),
                        textStyle = TextStyle(
                            fontSize = fontSizeSp.sp,
                            fontFamily = fontFamily,
                            fontWeight = fontWeight,
                            color = CBColors.Ink,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (trailing != null) {
                    Spacer(Modifier.width(8.dp))
                    trailing()
                }
            }
        }
        if (errorText != null) {
            Text(text = errorText, fontSize = 12.sp, color = CBColors.Red)
        } else if (helperText != null) {
            Text(text = helperText, fontSize = 12.sp, color = CBColors.TextSubtle)
        }
    }
}

/**
 * Compact monospace currency input field for amounts.
 */
@Composable
fun CBCurrencyField(
    value: String,
    onValueChange: (String) -> Unit,
    currencySymbol: String = "$",
    modifier: Modifier = Modifier,
    label: String? = null,
    large: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
) {
    CBTextField(
        value = value,
        onValueChange = { raw ->
            if (raw.all { it.isDigit() || it == '.' }) {
                onValueChange(raw)
            }
        },
        modifier = modifier,
        label = label,
        placeholder = "0.00",
        minHeight = if (large) 54.dp else 44.dp,
        fontFamily = MonoFamily,
        fontWeight = FontWeight.Bold,
        fontSizeSp = if (large) 21f else 14f,
        leading = {
            Text(
                text = currencySymbol,
                fontFamily = MonoFamily,
                fontWeight = FontWeight.Bold,
                fontSize = (if (large) 21 else 14).sp,
                color = CBColors.Ink,
            )
        },
        trailing = trailing,
    )
}

/**
 * Vector scale logo matching `spec/branding/Icon/CashBalancer.png` and the receipt header mockups:
 * - 3 stacked coins on the left pan
 * - 3D bullion bar trapezoid on the right pan
 * - Horizontal rounded balance beam
 * - Folded dollar-bill tent fulcrum underneath
 */
@Composable
fun BalanceScaleLogo(
    modifier: Modifier = Modifier,
    size: Dp = 66.dp,
    tint: Color = CBColors.Logo,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = (w * 0.044f).coerceAtLeast(2.2f)
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)

        // 1. Horizontal capsule beam
        val beamTop = h * 0.48f
        val beamH = h * 0.075f
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.11f, beamTop),
            size = Size(w * 0.78f, beamH),
            cornerRadius = CornerRadius(beamH * 0.5f, beamH * 0.5f),
            style = stroke,
        )

        // 2. Left coin stack (3 stacked discs)
        val coinLeft = w * 0.17f
        val coinW = w * 0.25f
        val coinOvalH = h * 0.085f
        val topY = h * 0.13f
        val stepY = h * 0.095f

        drawOval(
            color = tint,
            topLeft = Offset(coinLeft, topY),
            size = Size(coinW, coinOvalH),
            style = stroke,
        )
        for (i in 0..2) {
            val yTop = topY + coinOvalH * 0.5f + i * stepY
            val yBot = yTop + stepY * 0.78f
            drawLine(tint, Offset(coinLeft, yTop), Offset(coinLeft, yBot), strokeWidth = sw, cap = StrokeCap.Round)
            drawLine(tint, Offset(coinLeft + coinW, yTop), Offset(coinLeft + coinW, yBot), strokeWidth = sw, cap = StrokeCap.Round)
            drawArc(
                color = tint,
                startAngle = 0f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = Offset(coinLeft, yBot - coinOvalH * 0.5f),
                size = Size(coinW, coinOvalH),
                style = stroke,
            )
        }

        // 3. Right trapezoid gold bar
        val barPath = Path().apply {
            moveTo(w * 0.53f, h * 0.42f)
            lineTo(w * 0.59f, h * 0.25f)
            lineTo(w * 0.81f, h * 0.25f)
            lineTo(w * 0.87f, h * 0.42f)
            close()
        }
        drawPath(barPath, color = tint, style = stroke)

        // 4. Folded dollar bill A-frame base under beam
        val baseTopY = beamTop + beamH + h * 0.035f
        val baseBotY = h * 0.88f
        // Front face parallelogram of folded bill
        val frontBill = Path().apply {
            moveTo(w * 0.37f, baseTopY)
            lineTo(w * 0.57f, baseTopY)
            lineTo(w * 0.48f, baseBotY)
            lineTo(w * 0.25f, baseBotY)
            close()
        }
        drawPath(frontBill, color = tint, style = stroke)
        // Right tent flap of folded bill
        val backFlap = Path().apply {
            moveTo(w * 0.57f, baseTopY)
            lineTo(w * 0.73f, baseBotY)
            lineTo(w * 0.48f, baseBotY)
        }
        drawPath(backFlap, color = tint, style = stroke)
        // Center bill seal circle
        drawCircle(
            color = tint,
            radius = w * 0.045f,
            center = Offset(w * 0.415f, (baseTopY + baseBotY) * 0.5f),
            style = stroke,
        )
        // Small corner accents inside bill
        drawCircle(tint, radius = sw * 0.55f, center = Offset(w * 0.395f, baseTopY + h * 0.06f))
        drawCircle(tint, radius = sw * 0.55f, center = Offset(w * 0.51f, baseTopY + h * 0.06f))
        drawCircle(tint, radius = sw * 0.55f, center = Offset(w * 0.315f, baseBotY - h * 0.06f))
        drawCircle(tint, radius = sw * 0.55f, center = Offset(w * 0.44f, baseBotY - h * 0.06f))
    }
}

/**
 * Rich circular vector illustration matching `01 Group settings.png` (Lake weekend camping scene)
 * plus distinct presets so changing group artwork feels lively and genuine.
 */
@Composable
fun GroupArtworkAvatar(
    preset: GroupArtworkPreset,
    size: Dp = 104.dp,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.size(size),
        shape = CircleShape,
        border = BorderStroke(3.dp, CBColors.Canvas),
        shadowElevation = 4.dp,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            when (preset) {
                GroupArtworkPreset.LAKE_CAMP -> {
                    // Warm peach sunset sky
                    drawRect(Color(0xFFFAD5B3))
                    // Rising/setting sun
                    drawCircle(
                        color = Color(0xFFF28F27),
                        radius = w * 0.17f,
                        center = Offset(w * 0.57f, h * 0.33f),
                    )
                    // Distant sage mountain ridge
                    val farRidge = Path().apply {
                        moveTo(0f, h * 0.48f)
                        quadraticTo(w * 0.25f, h * 0.36f, w * 0.50f, h * 0.44f)
                        quadraticTo(w * 0.78f, h * 0.34f, w, h * 0.45f)
                        lineTo(w, h)
                        lineTo(0f, h)
                        close()
                    }
                    drawPath(farRidge, Color(0xFF4D9E6D))
                    // Shimmering lake band
                    drawRect(
                        color = Color(0xFF8CC5BA),
                        topLeft = Offset(0f, h * 0.47f),
                        size = Size(w, h * 0.24f),
                    )
                    // Water reflection lines
                    drawLine(Color(0xFFD8EFEA), Offset(w * 0.46f, h * 0.53f), Offset(w * 0.70f, h * 0.53f), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
                    drawLine(Color(0xFFD8EFEA), Offset(w * 0.50f, h * 0.59f), Offset(w * 0.66f, h * 0.59f), strokeWidth = 1.6.dp.toPx(), cap = StrokeCap.Round)

                    // Foreground green hills
                    val foreHill = Path().apply {
                        moveTo(0f, h * 0.68f)
                        quadraticTo(w * 0.38f, h * 0.59f, w, h * 0.70f)
                        lineTo(w, h)
                        lineTo(0f, h)
                        close()
                    }
                    drawPath(foreHill, Color(0xFF287C48))

                    // Pine trees (left & right)
                    fun drawPine(cx: Float, topY: Float, baseW: Float, treeH: Float, color: Color) {
                        for (tier in 0..2) {
                            val ty = topY + tier * (treeH * 0.24f)
                            val tw = baseW * (0.58f + tier * 0.21f)
                            val th = treeH * 0.44f
                            val p = Path().apply {
                                moveTo(cx, ty)
                                lineTo(cx - tw * 0.5f, ty + th)
                                lineTo(cx + tw * 0.5f, ty + th)
                                close()
                            }
                            drawPath(p, color)
                        }
                    }
                    drawPine(w * 0.20f, h * 0.24f, w * 0.28f, h * 0.50f, Color(0xFF0C5F34))
                    drawPine(w * 0.34f, h * 0.36f, w * 0.19f, h * 0.36f, Color(0xFF146E3E))
                    drawPine(w * 0.81f, h * 0.27f, w * 0.26f, h * 0.48f, Color(0xFF0C5F34))

                    // Golden yellow camping tent
                    val tentSide = Path().apply {
                        moveTo(w * 0.41f, h * 0.52f)
                        lineTo(w * 0.62f, h * 0.54f)
                        lineTo(w * 0.72f, h * 0.79f)
                        lineTo(w * 0.52f, h * 0.81f)
                        close()
                    }
                    drawPath(tentSide, Color(0xFFF6C63C))
                    val tentFront = Path().apply {
                        moveTo(w * 0.41f, h * 0.52f)
                        lineTo(w * 0.52f, h * 0.81f)
                        lineTo(w * 0.27f, h * 0.79f)
                        close()
                    }
                    drawPath(tentFront, Color(0xFFE5A823))
                    val tentDoor = Path().apply {
                        moveTo(w * 0.41f, h * 0.59f)
                        lineTo(w * 0.46f, h * 0.80f)
                        lineTo(w * 0.35f, h * 0.795f)
                        close()
                    }
                    drawPath(tentDoor, Color(0xFF133C24))
                }

                GroupArtworkPreset.CITY_DINING -> {
                    drawRect(Color(0xFFF5E6CF))
                    drawRect(Color(0xFF216E45), topLeft = Offset(0f, h * 0.65f), size = Size(w, h * 0.35f))
                    // Bistro striped awning
                    val stripes = 5
                    val sw = w / stripes
                    for (i in 0 until stripes) {
                        drawRect(
                            color = if (i % 2 == 0) Color(0xFF0B6B3F) else Color(0xFFFDFBF6),
                            topLeft = Offset(i * sw, 0f),
                            size = Size(sw, h * 0.30f),
                        )
                    }
                    // Cloche dome & platter
                    drawArc(
                        color = Color(0xFFEF9C24),
                        startAngle = 180f,
                        sweepAngle = 180f,
                        useCenter = true,
                        topLeft = Offset(w * 0.24f, h * 0.42f),
                        size = Size(w * 0.52f, h * 0.44f),
                    )
                    drawCircle(Color(0xFFEF9C24), radius = w * 0.045f, center = Offset(w * 0.5f, h * 0.40f))
                    drawRoundRect(
                        color = Color(0xFFFDFBF6),
                        topLeft = Offset(w * 0.18f, h * 0.63f),
                        size = Size(w * 0.64f, h * 0.06f),
                        cornerRadius = CornerRadius(8f, 8f),
                    )
                }

                GroupArtworkPreset.HOME_ROOMMATES -> {
                    drawRect(Color(0xFFD7F2E1))
                    drawRect(Color(0xFF39885A), topLeft = Offset(0f, h * 0.68f), size = Size(w, h * 0.32f))
                    // House body
                    drawRoundRect(
                        color = Color(0xFFFDFBF6),
                        topLeft = Offset(w * 0.26f, h * 0.44f),
                        size = Size(w * 0.48f, h * 0.32f),
                        cornerRadius = CornerRadius(6f, 6f),
                    )
                    val roof = Path().apply {
                        moveTo(w * 0.50f, h * 0.22f)
                        lineTo(w * 0.20f, h * 0.46f)
                        lineTo(w * 0.80f, h * 0.46f)
                        close()
                    }
                    drawPath(roof, Color(0xFF0A693E))
                    drawRoundRect(
                        color = Color(0xFFEF9C24),
                        topLeft = Offset(w * 0.44f, h * 0.56f),
                        size = Size(w * 0.12f, h * 0.20f),
                        cornerRadius = CornerRadius(5f, 5f),
                    )
                }

                GroupArtworkPreset.MOUNTAIN_TRIP -> {
                    drawRect(Color(0xFFCDE9F6))
                    drawCircle(Color(0xFFF7C948), radius = w * 0.13f, center = Offset(w * 0.74f, h * 0.26f))
                    val peak1 = Path().apply {
                        moveTo(w * 0.36f, h * 0.24f)
                        lineTo(w * 0.05f, h * 0.82f)
                        lineTo(w * 0.68f, h * 0.82f)
                        close()
                    }
                    drawPath(peak1, Color(0xFF28664B))
                    val snow1 = Path().apply {
                        moveTo(w * 0.36f, h * 0.24f)
                        lineTo(w * 0.25f, h * 0.44f)
                        lineTo(w * 0.36f, h * 0.40f)
                        lineTo(w * 0.47f, h * 0.44f)
                        close()
                    }
                    drawPath(snow1, Color(0xFFFDFBF6))
                    val peak2 = Path().apply {
                        moveTo(w * 0.68f, h * 0.34f)
                        lineTo(w * 0.40f, h * 0.85f)
                        lineTo(w * 0.96f, h * 0.85f)
                        close()
                    }
                    drawPath(peak2, Color(0xFF174D36))
                    drawRect(Color(0xFF398559), topLeft = Offset(0f, h * 0.75f), size = Size(w, h * 0.25f))
                }
            }
        }
    }
}

@Composable
fun PillBackButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .clip(CircleShape)
            .clickable(onClick = onClick),
        shape = CircleShape,
        color = CBColors.Canvas,
        border = BorderStroke(1.dp, CBColors.CardBorder),
        shadowElevation = 1.5.dp,
    ) {
        Row(
            modifier = Modifier
                .height(34.dp)
                .padding(start = 6.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.ChevronLeft,
                contentDescription = "Back",
                tint = CBColors.Action,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = label,
                fontSize = 13.5.sp,
                lineHeight = 14.sp,
                maxLines = 1,
                softWrap = false,
                fontWeight = FontWeight.SemiBold,
                color = CBColors.Ink,
            )
        }
    }
}

@Composable
fun CircleIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = CBColors.Ink,
    size: Dp = 36.dp,
) {
    Surface(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        shape = CircleShape,
        color = CBColors.Canvas,
        border = BorderStroke(1.dp, CBColors.CardBorder),
        shadowElevation = 1.5.dp,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(18.dp))
        }
    }
}

enum class PillTone { GREEN, AMBER, RED, MUTED }

@Composable
fun StatusPill(
    text: String,
    tone: PillTone,
    modifier: Modifier = Modifier,
) {
    val (bg, border, fg) = when (tone) {
        PillTone.GREEN -> Triple(CBColors.MintBanner, CBColors.MintPillBorder, CBColors.Action)
        PillTone.AMBER -> Triple(CBColors.AmberBg, CBColors.AmberBorder, CBColors.AmberText)
        PillTone.RED -> Triple(CBColors.RedBg, CBColors.RedBorder, CBColors.Red)
        PillTone.MUTED -> Triple(CBColors.AvatarGreyBg, CBColors.CardBorder, CBColors.TextMuted)
    }
    Surface(
        modifier = modifier.heightIn(min = 22.dp),
        shape = CircleShape,
        color = bg,
        border = BorderStroke(1.dp, border),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                fontSize = 11.sp,
                lineHeight = 12.sp,
                maxLines = 1,
                softWrap = false,
                fontWeight = FontWeight.SemiBold,
                color = fg,
            )
        }
    }
}

/**
 * Action text link paired with a crisp chevron icon (`See all ›`, `Review ›`, `Edit ›`).
 */
@Composable
fun ActionChevronLink(
    text: String,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    color: Color = CBColors.Action,
    fontSizeSp: Float = 13f,
    fontWeight: FontWeight = FontWeight.Bold,
    iconSize: Dp = 15.dp,
) {
    Row(
        modifier = modifier.then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        Text(
            text = text,
            fontSize = fontSizeSp.sp,
            lineHeight = (fontSizeSp + 1f).sp,
            maxLines = 1,
            softWrap = false,
            fontWeight = fontWeight,
            color = color,
        )
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(iconSize),
        )
    }
}

/**
 * Crisp inline `· Reviewed ✓` status label using a vector checkmark instead of uneven Unicode glyph.
 */
@Composable
fun InlineReviewedLabel(
    fontSizeSp: Float = 11.5f,
    prefixDot: Boolean = true,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = if (prefixDot) "\u00b7 Reviewed" else "Reviewed",
            fontSize = fontSizeSp.sp,
            lineHeight = (fontSizeSp + 1f).sp,
            maxLines = 1,
            softWrap = false,
            fontWeight = FontWeight.Bold,
            color = CBColors.Action,
        )
        Icon(
            imageVector = Icons.Rounded.Check,
            contentDescription = null,
            tint = CBColors.Action,
            modifier = Modifier.size((fontSizeSp + 1.5f).dp),
        )
    }
}

@Composable
fun PersonAvatar(
    initials: String,
    color: Color,
    size: Dp = 34.dp,
    ringColor: Color = CBColors.Canvas,
    fontScale: Float = 0.34f,
    ringWidth: Dp = 2.dp,
) {
    val fontSizeSp = size.value * fontScale
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(color)
            .border(ringWidth, ringColor, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initials,
            fontSize = fontSizeSp.sp,
            lineHeight = fontSizeSp.sp,
            letterSpacing = (-0.3).sp,
            maxLines = 1,
            softWrap = false,
            fontWeight = FontWeight.Bold,
            color = CBColors.Canvas,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun AvatarStack(
    participants: List<Participant>,
    size: Dp = 32.dp,
    ringColor: Color = CBColors.Canvas,
) {
    val visible = participants.take(2)
    val overflow = (participants.size - 2).coerceAtLeast(0)
    val count = visible.size + if (overflow > 0) 1 else 0
    // Use 0.80f stride + slightly smaller initials so two-letter initials (BM, JJ, MJ, SH) stay unclipped
    val stride = size * 0.80f
    Box(
        modifier = Modifier
            .width(size + stride * (count - 1).coerceAtLeast(0))
            .height(size)
    ) {
        visible.forEachIndexed { idx, p ->
            Box(modifier = Modifier.offset(x = stride * idx)) {
                PersonAvatar(
                    initials = p.initials,
                    color = p.avatarColor,
                    size = size,
                    ringColor = ringColor,
                    fontScale = 0.28f,
                    ringWidth = 1.6.dp,
                )
            }
        }
        if (overflow > 0) {
            val plusSizeSp = size.value * 0.31f
            Box(
                modifier = Modifier
                    .offset(x = stride * visible.size)
                    .size(size)
                    .clip(CircleShape)
                    .background(CBColors.AvatarGreyBg)
                    .border(1.6.dp, ringColor, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "+$overflow",
                    fontSize = plusSizeSp.sp,
                    lineHeight = plusSizeSp.sp,
                    maxLines = 1,
                    softWrap = false,
                    fontWeight = FontWeight.Bold,
                    color = CBColors.AvatarGreen,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .fillMaxWidth()
            .height(50.dp),
        shape = RoundedCornerShape(12.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = CBColors.Action,
            contentColor = CBColors.OnAction,
            disabledContainerColor = CBColors.Action.copy(alpha = 0.42f),
            disabledContentColor = CBColors.OnAction.copy(alpha = 0.85f),
        ),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 1.5.dp),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = CBColors.OnAction, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(7.dp))
        }
        Text(
            text = text,
            fontSize = 15.sp,
            lineHeight = 16.sp,
            maxLines = 1,
            softWrap = false,
            fontWeight = FontWeight.SemiBold,
            color = CBColors.OnAction,
        )
    }
}

@Composable
fun SecondaryOutlineButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp),
        shape = RoundedCornerShape(12.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
        border = BorderStroke(1.5.dp, if (enabled) CBColors.Action else CBColors.InputBorder),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = CBColors.Canvas,
            contentColor = CBColors.Action,
            disabledContentColor = CBColors.TextDisabled,
        ),
    ) {
        Text(
            text = text,
            fontSize = 14.5.sp,
            lineHeight = 16.sp,
            maxLines = 1,
            softWrap = false,
            fontWeight = FontWeight.Bold,
            color = if (enabled) CBColors.Action else CBColors.TextDisabled,
        )
    }
}

@Composable
fun DangerOutlineButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .height(47.dp),
        shape = RoundedCornerShape(12.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
        border = BorderStroke(1.3.dp, CBColors.RedBorder),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = CBColors.RedSoftBg,
            contentColor = CBColors.Red,
        ),
    ) {
        Text(
            text = text,
            fontSize = 14.5.sp,
            lineHeight = 16.sp,
            maxLines = 1,
            softWrap = false,
            fontWeight = FontWeight.Bold,
            color = CBColors.Red,
        )
    }
}

@Composable
fun BottomDock(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = CBColors.Canvas,
        border = BorderStroke(1.dp, CBColors.CardBorder),
        shadowElevation = 6.dp,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content,
        )
    }
}

@Composable
fun InfoBanner(
    text: String,
    modifier: Modifier = Modifier,
    center: Boolean = false,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = CBColors.MintBanner,
        border = BorderStroke(1.dp, CBColors.MintBorder),
    ) {
        Text(
            text = text,
            fontSize = 12.sp,
            lineHeight = 16.5.sp,
            color = Color(0xFF1D4F35),
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
            textAlign = if (center) TextAlign.Center else TextAlign.Start,
        )
    }
}

@Composable
fun SegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(CBColors.SegTrack)
            .border(1.dp, CBColors.SegBorder, RoundedCornerShape(12.dp))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        options.forEachIndexed { idx, label ->
            val active = idx == selectedIndex
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(9.dp))
                    .clickable { onSelect(idx) },
                shape = RoundedCornerShape(9.dp),
                color = if (active) CBColors.Canvas else Color.Transparent,
                shadowElevation = if (active) 2.dp else 0.dp,
            ) {
                Box(
                    modifier = Modifier.padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        fontSize = 13.5.sp,
                        lineHeight = 15.sp,
                        maxLines = 1,
                        softWrap = false,
                        fontWeight = FontWeight.SemiBold,
                        color = if (active) CBColors.Ink else CBColors.TextMuted,
                    )
                }
            }
        }
    }
}

/**
 * Translucent iOS 26-inspired Liquid Glass pill button.
 */
@Composable
fun LiquidGlassPill(
    label: String? = null,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tinted: Boolean = true,
    iconSize: Dp = 19.dp,
) {
    val bgBrush = if (tinted) {
        Brush.linearGradient(
            listOf(
                CBColors.EmeraldBright.copy(alpha = 0.88f),
                CBColors.Action.copy(alpha = 0.80f),
            )
        )
    } else {
        Brush.linearGradient(
            listOf(
                Color.White.copy(alpha = 0.86f),
                Color(0xFFECF6F0).copy(alpha = 0.78f),
            )
        )
    }
    val rimColor = if (tinted) Color.White.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.85f)
    val contentColor = if (tinted) CBColors.OnAction else CBColors.Ink

    Box(
        modifier = modifier
            .heightIn(min = 44.dp)
            .shadow(10.dp, CircleShape, ambientColor = CBColors.Ink.copy(alpha = 0.25f))
            .clip(CircleShape)
            .background(bgBrush)
            .border(1.dp, rimColor, CircleShape)
            .clickable(onClick = onClick)
            .padding(
                horizontal = if (label != null) 16.dp else 12.dp,
                vertical = 11.dp,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Box(
                modifier = Modifier.size(20.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = label, tint = contentColor, modifier = Modifier.size(iconSize))
            }
            if (label != null) {
                Text(
                    text = label,
                    fontSize = 14.5.sp,
                    lineHeight = 16.sp,
                    maxLines = 1,
                    softWrap = false,
                    fontWeight = FontWeight.SemiBold,
                    color = contentColor,
                )
            }
        }
    }
}

@Composable
fun BottomSheetOverlay(
    visible: Boolean,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    AnimatedVisibility(visible = visible, enter = fadeIn(), exit = fadeOut()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(CBColors.Scrim)
                .clickable(onClick = onDismiss),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = false) {},
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                color = CBColors.Canvas,
                shadowElevation = 14.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .width(38.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(CBColors.DashedLine),
                    )
                    content()
                    Spacer(Modifier.height(4.dp))
                }
            }
        }
    }
}

/**
 * Standard header shown at the top of every modal bottom sheet:
 * bold title, optional muted subtitle, and a circular close (`X`) button on the right.
 */
@Composable
fun SheetHeader(
    title: String,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    titleSizeSp: Float = 20f,
    closeButtonSize: Dp = 30.dp,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = if (subtitle != null) Alignment.Top else Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(
                text = title,
                fontSize = titleSizeSp.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.4).sp,
                color = CBColors.Ink,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    fontSize = 12.5.sp,
                    color = CBColors.TextMuted,
                )
            }
        }
        CircleIconButton(
            icon = Icons.Rounded.Close,
            contentDescription = "Close",
            onClick = onClose,
            size = closeButtonSize,
        )
    }
}

/**
 * Top navigation bar for multi-step flows (for example, `Receipt` steps 1–3):
 * a pill back button on the left and an optional step indicator (`Step 2 of 3`) on the right.
 */
@Composable
fun StepHeaderBar(
    backLabel: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    stepLabel: String? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PillBackButton(label = backLabel, onClick = onBack)
        if (!stepLabel.isNullOrBlank()) {
            Text(
                text = stepLabel,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = CBColors.TextMuted,
            )
        }
    }
}

/**
 * Top navigation bar with a pill back button on the left and a truly centered page title.
 * Uses a `Box` instead of a `Row` so the title stays centered regardless of the back label's width.
 */
@Composable
fun CenteredNavBar(
    backLabel: String,
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 36.dp),
    ) {
        PillBackButton(
            label = backLabel,
            onClick = onBack,
            modifier = Modifier.align(Alignment.CenterStart),
        )
        Text(
            text = title,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            color = CBColors.Ink,
            modifier = Modifier.align(Alignment.Center),
        )
    }
}

/**
 * Standard large screen title with an optional muted description line underneath.
 */
@Composable
fun ScreenTitleHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = title,
            fontSize = 26.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = (-0.5).sp,
            color = CBColors.Ink,
        )
        if (!subtitle.isNullOrBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                fontSize = 13.5.sp,
                lineHeight = 19.sp,
                color = CBColors.TextMuted,
            )
        }
    }
}

/**
 * Single receipt summary row pairing a label on the left with a right-aligned money value
 * (used for Sales Tax, Tip, Discount, etc.).
 */
@Composable
fun AmountSummaryRow(
    label: String,
    amountText: String,
    modifier: Modifier = Modifier,
    labelColor: Color = CBColors.TextMuted,
    amountColor: Color = CBColors.Ink,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, fontSize = 13.5.sp, color = labelColor)
        Text(
            text = amountText,
            fontFamily = MonoFamily,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Bold,
            color = amountColor,
        )
    }
}
