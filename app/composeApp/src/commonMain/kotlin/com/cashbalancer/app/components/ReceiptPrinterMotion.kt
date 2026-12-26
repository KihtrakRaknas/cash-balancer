package com.cashbalancer.app.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.cashbalancer.app.theme.CBColors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

enum class ReceiptFeedDirection {
    IDLE,
    PRINTING,
}

/**
 * Stepped thermal-printer paper feed curve: starts slowly as the rollers engage, accelerates
 * modestly through the body, and keeps a realistic capped max speed with subtle stepper pulses.
 */
val ThermalPaperFeedEasing: Easing = Easing { raw ->
    val t = raw.coerceIn(0f, 1f)
    if (t <= 0f || t >= 1f) return@Easing t
    val base = CubicBezierEasing(0.42f, 0.04f, 0.62f, 0.88f).transform(t)
    // 5 tactile micro-steps that taper out gently as the paper locks at the perforation line
    val pulseEnvelope = sin(t * PI).toFloat() * (1f - t * 0.55f)
    val microStep = sin(t * PI * 10.0).toFloat() * 0.014f * pulseEnvelope
    (base + microStep).coerceIn(0f, 1f)
}

// Gentle, deliberate detach off the cutter bar (no abrupt snap).
private val PaperDetachSnapEasing = CubicBezierEasing(0.42f, 0.0f, 0.58f, 1.0f)

// Realistic upward receipt pull: slow at first, modestly faster midway through, capped peak speed.
private val PaperTearFlightEasing = CubicBezierEasing(0.48f, 0.0f, 0.78f, 0.62f)

/**
 * Shared state and choreography controller for a physical receipt-printer strip:
 * - Stepped thermal printing forward (`feedAnim`: 1f -> 0f) with sweeping print head & click-stop settle
 * - Explicit 4-beat rip-out off the cutter bar (detach snap + serrated teeth reveal +
 *   slot recoil + diagonal tear-away flight + optional printer slot exit).
 *
 * Reused for both final onboarding completion (`exitSlot = true`) and navigating back
 * (`exitSlot = false`, keeping the printer slot anchored so the previous screen prints fresh).
 */
@Stable
class ReceiptPrinterController(
    private val scope: CoroutineScope,
) {
    val feedAnim = Animatable(1f)

    // Horizontal print-head carriage position (0f = left edge, 1f = right edge) while actively printing
    val printHeadPos = Animatable(0f)

    // Subtle mechanical click-stop pulse when printing lands cleanly at the perforation line
    val printSettlePulse = Animatable(0f)

    // Detach lift progress: 0f = seated inside slot, 1f = popped ~28dp above cutter bar showing jagged bottom teeth
    val detachProgress = Animatable(0f)

    // Cutter-bar recoil & snip flash progress: 0f -> 1f peak -> 0f
    val cutterFlash = Animatable(0f)

    // Diagonal tear-away flight progress: 0f = floating above slot, 1f = ripped off top of screen
    val tearFlightProgress = Animatable(0f)

    // Printer slot exit progress: 0f = fixed in place, 1f = slid off bottom of screen
    val slotExitProgress = Animatable(0f)

    var feedDirection by mutableStateOf(ReceiptFeedDirection.IDLE)
        private set

    var isTearingOff by mutableStateOf(false)
        private set

    var isActionLocked by mutableStateOf(false)
        private set

    private var sweepJob: Job? = null

    private fun startPrintHeadSweep() {
        sweepJob?.cancel()
        sweepJob = scope.launch {
            var forward = true
            while (isActive && feedDirection == ReceiptFeedDirection.PRINTING) {
                printHeadPos.animateTo(
                    targetValue = if (forward) 1f else 0f,
                    animationSpec = tween(durationMillis = 190, easing = LinearEasing),
                )
                forward = !forward
            }
        }
    }

    private fun stopPrintHeadSweep() {
        sweepJob?.cancel()
        sweepJob = null
    }

    suspend fun resetForStepTransition(onPrepared: () -> Unit = {}) {
        stopPrintHeadSweep()
        isTearingOff = false
        detachProgress.snapTo(0f)
        cutterFlash.snapTo(0f)
        tearFlightProgress.snapTo(0f)
        slotExitProgress.snapTo(0f)
        printSettlePulse.snapTo(0f)

        feedDirection = ReceiptFeedDirection.PRINTING
        printHeadPos.snapTo(0f)
        feedAnim.snapTo(1f)
        onPrepared()

        startPrintHeadSweep()
        feedAnim.animateTo(
            targetValue = 0f,
            animationSpec = tween(durationMillis = 1150, easing = ThermalPaperFeedEasing),
        )
        stopPrintHeadSweep()
        feedDirection = ReceiptFeedDirection.IDLE
        // Crisp mechanical stop-click on the slot bar as the perforation locks into place
        printSettlePulse.animateTo(1f, tween(durationMillis = 55, easing = FastOutSlowInEasing))
        printSettlePulse.animateTo(0f, tween(durationMillis = 110, easing = FastOutSlowInEasing))
    }

    /**
     * Plays the explicit receipt rip-out sequence and invokes [onFinished] once the paper
     * clears the screen. When [exitSlot] is `true`, the black printer slot also slides off
     * screen (used when finishing onboarding); when `false`, the slot stays anchored so the
     * next/previous receipt can immediately print fresh (used on Back).
     */
    fun ripOffAndComplete(
        exitSlot: Boolean = true,
        onFinished: () -> Unit,
    ) {
        if (isActionLocked) return
        isActionLocked = true
        stopPrintHeadSweep()
        feedDirection = ReceiptFeedDirection.IDLE
        isTearingOff = true
        scope.launch {
            // Beat 1: deliberate lift off cutter bar revealing serrated bottom edge + snip flash
            launch {
                cutterFlash.animateTo(1f, tween(durationMillis = 110, easing = FastOutSlowInEasing))
                cutterFlash.animateTo(0f, tween(durationMillis = 220, easing = FastOutSlowInEasing))
            }
            detachProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 200, easing = PaperDetachSnapEasing),
            )

            // Beat 2: brief 110ms pause so the torn jagged gap above the black slot clearly registers
            delay(110)

            // Beat 3 (& optional Beat 4): balanced slow-to-faster upward exit
            val slotJob = if (exitSlot) {
                launch {
                    delay(420)
                    slotExitProgress.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
                    )
                }
            } else {
                null
            }
            tearFlightProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 680, easing = PaperTearFlightEasing),
            )
            slotJob?.join()

            onFinished()
            isActionLocked = false
        }
    }
}

@Composable
fun rememberReceiptPrinterController(): ReceiptPrinterController {
    val scope = rememberCoroutineScope()
    return remember(scope) { ReceiptPrinterController(scope) }
}

/**
 * Shared commit helper for onboarding final steps (`Verify` and `Continue` from either
 * `Set up later` or OTP -> `Registration`): validates/saves first, and only triggers the
 * explicit rip-out animation when [shouldRip] is true.
 */
fun commitAndRipReceipt(
    canAct: Boolean,
    commit: () -> String?,
    shouldRip: () -> Boolean,
    onError: (String) -> Unit,
    onRipOut: () -> Unit,
) {
    if (!canAct) return
    val err = commit()
    if (err != null) {
        onError(err)
    } else if (shouldRip()) {
        onRipOut()
    }
}

/**
 * Computes subtle mechanical roller micro-jitter applied horizontally to paper while feeding.
 */
fun receiptRollerJitterPx(
    feedDirection: ReceiptFeedDirection,
    effectiveFeedFraction: Float,
    maxAmplitudePx: Float,
): Float {
    if (feedDirection == ReceiptFeedDirection.IDLE) return 0f
    if (effectiveFeedFraction <= 0.01f || effectiveFeedFraction >= 0.99f) return 0f
    return (sin(effectiveFeedFraction * PI * 20.0) * maxAmplitudePx).toFloat()
}

/**
 * Shared slot-mouth overlay positioned immediately above the black printer bar:
 * - While printing forward: subtle warm thermal-ink sheen fading cleanly into the paper edge
 * - At rest: soft ambient contact shadow anchoring paper to the slot.
 */
@Composable
fun ReceiptPrinterSlotMouthOverlay(
    feedDirection: ReceiptFeedDirection,
    isTearingOff: Boolean,
    modifier: Modifier = Modifier,
) {
    if (isTearingOff) return
    val overlayHeight: Dp = if (feedDirection == ReceiptFeedDirection.PRINTING) 30.dp else 10.dp
    val gradientColors = if (feedDirection == ReceiptFeedDirection.PRINTING) {
        listOf(
            Color.Transparent,
            Color(0x14FDFBF6),
            Color(0x30FDFBF6),
            Color(0x28061D13),
        )
    } else {
        listOf(
            Color.Transparent,
            Color(0x18061D13),
        )
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(overlayHeight)
            .background(Brush.verticalGradient(gradientColors)),
    )
}

/**
 * Fixed black thermal printer slot bar with:
 * - subtle stepper hum while feeding
 * - sweeping emerald thermal print-head glint while actively printing forward
 * - crisp click-stop recoil when forward printing finishes
 * - cutter-bar recoil + dashed tear-line flash on rip-off
 * - optional downward slide-out on completion.
 */
@Composable
fun ReceiptPrinterSlotBar(
    feedDirection: ReceiptFeedDirection,
    effectiveFeedFraction: Float,
    printHeadPos: Float,
    printSettlePulse: Float,
    cutterFlash: Float,
    slotExitProgress: Float,
    modifier: Modifier = Modifier,
) {
    val isMoving = feedDirection == ReceiptFeedDirection.PRINTING &&
        effectiveFeedFraction > 0.01f && effectiveFeedFraction < 0.99f

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(9.dp)
            .offset {
                val humPx = if (isMoving) {
                    (sin(effectiveFeedFraction * PI * 18.0) * 0.9.dp.toPx()).roundToInt()
                } else {
                    0
                }
                val settlePx = (printSettlePulse * 1.8.dp.toPx()).roundToInt()
                val recoilPx = (cutterFlash * 3.5.dp.toPx()).roundToInt()
                val exitPx = (slotExitProgress * 150.dp.toPx()).roundToInt()
                IntOffset(0, humPx + settlePx + recoilPx + exitPx)
            }
    ) {
        val slotH = 5.5.dp.toPx()
        val y = size.height - slotH

        // Subtle dashed snip flash right along the cutter edge as the paper rips free
        if (cutterFlash > 0.02f) {
            drawLine(
                color = CBColors.Action.copy(alpha = (cutterFlash * 0.85f).coerceIn(0f, 1f)),
                start = Offset(10.dp.toPx(), -3.dp.toPx()),
                end = Offset(size.width - 10.dp.toPx(), -3.dp.toPx()),
                strokeWidth = 1.6.dp.toPx(),
                cap = StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f),
            )
        }

        drawRoundRect(
            color = CBColors.PrinterSlot,
            topLeft = Offset(0f, y),
            size = Size(size.width, slotH),
            cornerRadius = CornerRadius(slotH * 0.5f, slotH * 0.5f),
        )
        // Upward slot housing lips at left and right ends
        val lipW = 5.5.dp.toPx()
        drawRoundRect(
            color = CBColors.PrinterSlot,
            topLeft = Offset(0f, 0f),
            size = Size(lipW, size.height),
            cornerRadius = CornerRadius(lipW * 0.5f, lipW * 0.5f),
        )
        drawRoundRect(
            color = CBColors.PrinterSlot,
            topLeft = Offset(size.width - lipW, 0f),
            size = Size(lipW, size.height),
            cornerRadius = CornerRadius(lipW * 0.5f, lipW * 0.5f),
        )

        if (isMoving) {
            val inset = 12.dp.toPx()
            val trackW = (size.width - inset * 2f).coerceAtLeast(10f)
            // Soft emerald roller track glow
            drawLine(
                color = CBColors.Action.copy(alpha = 0.28f),
                start = Offset(inset, y + 1.0.dp.toPx()),
                end = Offset(inset + trackW, y + 1.0.dp.toPx()),
                strokeWidth = 1.4.dp.toPx(),
                cap = StrokeCap.Round,
            )
            // Moving thermal print-head carriage glint sweeping across the slot mouth
            val headW = 46.dp.toPx().coerceAtMost(trackW * 0.35f)
            val headX = inset + (trackW - headW) * printHeadPos.coerceIn(0f, 1f)
            drawLine(
                color = CBColors.EmeraldBright.copy(alpha = 0.92f),
                start = Offset(headX, y + 0.9.dp.toPx()),
                end = Offset(headX + headW, y + 0.9.dp.toPx()),
                strokeWidth = 2.0.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
    }
}
