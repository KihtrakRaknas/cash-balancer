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
import com.cashbalancer.app.model.avatarPaletteColor
import com.cashbalancer.app.theme.CBColors
import com.cashbalancer.app.theme.MonoFamily

/** Brand logo, illustrated group artwork, person avatars, avatar stacks, and status pills. */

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

/**
 * Shared avatar color swatch selector used in profile onboarding and Edit Profile.
 */
@Composable
fun AvatarColorSwatchRow(
    selectedColorIndex: Int,
    hasCustomColor: Boolean,
    onSelectColor: (Int) -> Unit,
    onClearCustom: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (idx in 0 until 6) {
            val active = hasCustomColor && selectedColorIndex == idx
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(avatarPaletteColor(idx))
                    .border(
                        width = if (active) 2.2.dp else 1.dp,
                        color = if (active) CBColors.Ink else CBColors.Canvas,
                        shape = CircleShape,
                    )
                    .clickable { onSelectColor(idx) },
                contentAlignment = Alignment.Center,
            ) {
                if (active) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Selected color",
                        tint = CBColors.White,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
        if (onClearCustom != null && hasCustomColor) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(CBColors.CreamInset)
                    .border(1.dp, CBColors.CardBorder, CircleShape)
                    .clickable(onClick = onClearCustom),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Clear avatar",
                    tint = CBColors.TextMuted,
                    modifier = Modifier.size(13.dp),
                )
            }
        }
    }
}

/**
 * Shared visual picker for [GroupArtworkPreset] scenes used in `EditGroupDetailsScreen` and `CreateGroupModal`.
 */
@Composable
fun GroupArtworkPickerRow(
    selectedPreset: GroupArtworkPreset,
    onSelectPreset: (GroupArtworkPreset) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        GroupArtworkPreset.entries.forEach { preset ->
            val selected = preset == selectedPreset
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onSelectPreset(preset) },
                shape = RoundedCornerShape(12.dp),
                color = if (selected) CBColors.MintTint else CBColors.Field,
                border = BorderStroke(
                    width = if (selected) 1.6.dp else 1.dp,
                    color = if (selected) CBColors.Action else CBColors.CardBorder,
                ),
            ) {
                Column(
                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    GroupArtworkAvatar(preset = preset, size = 38.dp)
                    Text(
                        text = preset.label.substringBefore(" "),
                        fontSize = 11.sp,
                        lineHeight = 12.sp,
                        maxLines = 1,
                        softWrap = false,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) CBColors.Action else CBColors.TextMuted,
                    )
                }
            }
        }
    }
}

