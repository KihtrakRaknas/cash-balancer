package com.cashbalancer.app.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cashbalancer.app.scanner.BoundingRegion
import com.cashbalancer.app.scanner.extractRowCropBitmap
import com.cashbalancer.app.theme.CBColors
import com.cashbalancer.app.theme.ReceiptMonoFamily

/** Core mint canvas, cream/serrated receipt cards, and dashed perforation dividers. */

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
 * Shows a zoomed horizontal crop strip from the captured receipt photo for a parsed line item,
 * falling back to a thermal monospace text snippet when no image crop is available.
 * Returns whether anything was rendered so callers can omit trailing spacing if desired.
 */
@Composable
fun ReceiptRowCropStrip(
    imageBytes: ByteArray?,
    cropRegion: BoundingRegion?,
    rawOcrLine: String?,
    rawOcrPrice: String?,
    contentDescription: String,
    modifier: Modifier = Modifier,
    maxHeight: Dp = 72.dp,
    cornerRadius: Dp = 8.dp,
    horizontalPadding: Dp = 11.dp,
    verticalPadding: Dp = 7.dp,
) {
    val cropBitmap = remember(imageBytes, cropRegion) {
        if (imageBytes != null && cropRegion != null) {
            extractRowCropBitmap(imageBytes, cropRegion)
        } else {
            null
        }
    }
    if (cropBitmap != null) {
        Image(
            bitmap = cropBitmap,
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            modifier = modifier
                .fillMaxWidth()
                .heightIn(max = maxHeight)
                .clip(RoundedCornerShape(cornerRadius))
                .border(1.dp, CBColors.ThermalBorder, RoundedCornerShape(cornerRadius)),
        )
    } else if (rawOcrLine != null) {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = RoundedCornerShape(cornerRadius),
            color = CBColors.ThermalBottom,
            border = BorderStroke(1.dp, CBColors.ThermalBorder),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = horizontalPadding, vertical = verticalPadding),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = rawOcrLine,
                    fontFamily = ReceiptMonoFamily,
                    fontSize = 12.sp,
                    color = CBColors.ThermalText,
                )
                Text(
                    text = rawOcrPrice.orEmpty(),
                    fontFamily = ReceiptMonoFamily,
                    fontSize = 12.sp,
                    color = CBColors.ThermalText,
                )
            }
        }
    }
}

