package com.cashbalancer.app.screens

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cashbalancer.app.components.AvatarColorSwatchRow
import com.cashbalancer.app.components.BalanceScaleLogo
import com.cashbalancer.app.components.CBTextField
import com.cashbalancer.app.components.DashedDivider
import com.cashbalancer.app.components.MintScreenContainer
import com.cashbalancer.app.components.PrimaryButton
import com.cashbalancer.app.components.ReceiptFeedDirection
import com.cashbalancer.app.components.ReceiptPrinterController
import com.cashbalancer.app.components.ReceiptPrinterSlotBar
import com.cashbalancer.app.components.ReceiptPrinterSlotMouthOverlay
import com.cashbalancer.app.components.SerratedReceiptShape
import com.cashbalancer.app.components.ZigzagPerforationDivider
import com.cashbalancer.app.components.commitAndRipReceipt
import com.cashbalancer.app.components.receiptRollerJitterPx
import com.cashbalancer.app.components.rememberReceiptPrinterController
import com.cashbalancer.app.model.OnboardingStep
import com.cashbalancer.app.model.Screen
import com.cashbalancer.app.model.avatarPaletteColor
import com.cashbalancer.app.model.computeInitials
import com.cashbalancer.app.state.AppStateHolder
import com.cashbalancer.app.theme.CBColors
import kotlinx.coroutines.delay

private data class CountryDialOption(
    val flag: String,
    val code: String,
    val label: String,
)

private val DialOptions = listOf(
    CountryDialOption("\uD83C\uDDFA\uD83C\uDDF8", "+1", "United States (+1)"),
    CountryDialOption("\uD83C\uDDE8\uD83C\uDDE6", "+1", "Canada (+1)"),
    CountryDialOption("\uD83C\uDDEC\uD83C\uDDE7", "+44", "United Kingdom (+44)"),
    CountryDialOption("\uD83C\uDDEA\uD83C\uDDFA", "+33", "Europe (+33)"),
    CountryDialOption("\uD83C\uDDE6\uD83C\uDDFA", "+61", "Australia (+61)"),
    CountryDialOption("\uD83C\uDDEF\uD83C\uDDF5", "+81", "Japan (+81)"),
)

/**
 * Continuous physical receipt-printer onboarding implementing:
 * - `welcome/README.md`: ivory receipt prints upward from a fixed black slot, jagged edge first.
 * - `phone-verification/README.md`: feeds upward on the SAME continuous strip — pushing the real
 *   Welcome section up off the top of the screen until only its faded non-interactive tail button
 *   sits above a dashed zigzag perforation, while Verify emerges from the black slot below.
 *   Back rips the receipt off (keeping the slot anchored) and prints Welcome fresh with state intact.
 * - `registration/README.md`: feeds upward on the same strip with a dashed zigzag perforation;
 *   Back rips the receipt off (keeping the slot anchored) and prints the previous screen fresh
 *   (Welcome when skipped, or Verify after OTP); Continue (from either `Set up later` or OTP) and
 *   existing-account Verify rip the receipt off and slide the slot off screen.
 */
@Composable
fun OnboardingPrinterScreen(
    state: AppStateHolder,
    onboarding: Screen.Onboarding,
    printerOverride: ReceiptPrinterController? = null,
) {
    val printer = printerOverride ?: rememberReceiptPrinterController()

    // Derive the full stack of printed sections currently attached to this receipt strip
    val sections: List<OnboardingStep> = remember(onboarding.step, onboarding.previousStep) {
        when (onboarding.step) {
            OnboardingStep.WELCOME -> listOf(OnboardingStep.WELCOME)
            OnboardingStep.VERIFY_PHONE -> listOf(OnboardingStep.WELCOME, OnboardingStep.VERIFY_PHONE)
            OnboardingStep.REGISTRATION -> {
                if (onboarding.previousStep == OnboardingStep.VERIFY_PHONE) {
                    listOf(OnboardingStep.WELCOME, OnboardingStep.VERIFY_PHONE, OnboardingStep.REGISTRATION)
                } else {
                    listOf(OnboardingStep.WELCOME, OnboardingStep.REGISTRATION)
                }
            }
        }
    }

    // Track exact step transition synchronously during composition so Frame 0 starts at 1f
    // (newly printing section 100% tucked below the black slot, whether advancing forward
    // or reprinting the previous screen after a Back rip-off).
    val stepKey = onboarding.step to state.onboardingTearCounter
    var activeKey by remember { mutableStateOf(stepKey) }
    val effectiveFeedFraction = if (activeKey != stepKey) 1f else printer.feedAnim.value

    // Exact measured pixel height of each printed block in `sections` (recorded during Layout, read in Draw)
    val measuredBlockHeightsPx = remember { IntArray(4) }
    val isTransitioningStep = activeKey != stepKey

    LaunchedEffect(stepKey) {
        printer.resetForStepTransition(
            onPrepared = { activeKey = stepKey },
        )
    }

    fun runRipBackToPrevious() {
        if (onboarding.step == OnboardingStep.WELCOME || effectiveFeedFraction > 0.15f) return
        printer.ripOffAndComplete(exitSlot = false) {
            state.scrollBackOnboarding()
        }
    }

    fun runRipAndFinishToDashboard() {
        printer.ripOffAndComplete(exitSlot = true) {
            state.finishOnboardingToDashboard()
        }
    }

    val activeDirection = when {
        printer.feedDirection != ReceiptFeedDirection.IDLE -> printer.feedDirection
        activeKey != stepKey -> ReceiptFeedDirection.PRINTING
        else -> ReceiptFeedDirection.IDLE
    }

    MintScreenContainer {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = 56.dp),
                verticalArrangement = Arrangement.Bottom,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Viewport strictly above the fixed black printer slot (reaches y = 0 at the very top of screen).
                // Clips top (y = 0) and bottom (printer slot mouth) while leaving generous horizontal margin
                // so paper drop shadows and subtle tear-off tilt are never side-clipped.
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp)
                        .drawWithContent {
                            clipRect(
                                left = -120f,
                                top = 0f,
                                right = size.width + 120f,
                                bottom = size.height,
                            ) {
                                this@drawWithContent.drawContent()
                            }
                        },
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    val viewportHeightDp = maxHeight
                    val viewportHeightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)

                    // Target height for follow-up sections so each subsequent print pushes the previous
                    // section upward until only its faded bottom button sits in the ~104.dp header region
                    // above the dashed zigzag perforation. Welcome uses its cohesive natural receipt height.
                    val followUpBodyMinHeight: Dp = (viewportHeightDp - 115.dp).coerceIn(480.dp, 665.dp)

                    val paperShape = remember(printer.isTearingOff) {
                        SerratedReceiptShape(
                            toothCount = 15,
                            toothHeight = 10.dp,
                            bottomRadius = 0.dp,
                            bottomSerrated = printer.isTearingOff,
                        )
                    }

                    // Single continuous ivory receipt paper holding ALL printed sections stacked vertically.
                    // `unbounded = true` allows the 2- or 3-section paper strip to exceed viewportHeight
                    // while anchoring its bottom edge flush inside the black printer slot.
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .wrapContentHeight(align = Alignment.Bottom, unbounded = true),
                    ) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .graphicsLayer {
                                    val lastIdx = sections.lastIndex
                                    val activeBlockPx = measuredBlockHeightsPx[lastIdx]
                                        .takeIf { it > 0 }
                                        ?.toFloat()
                                        ?: (viewportHeightPx * 0.85f)
                                    // During the single composition frame before LaunchedEffect resets tear/feed state,
                                    // suppress stale tear offsets: stay hidden after a Back rip-off (no flash of the
                                    // previous screen), and hold the prior section steady on forward prints (no blink).
                                    if (isTransitioningStep) {
                                        alpha = if (printer.isTearingOff) 0f else 1f
                                        translationX = 0f
                                        translationY = if (printer.isTearingOff) viewportHeightPx else activeBlockPx
                                        rotationZ = 0f
                                        return@graphicsLayer
                                    }
                                    alpha = 1f
                                    val feedTranslateY = effectiveFeedFraction * activeBlockPx
                                    // Explicit rip-off: snap 28dp upward off cutter bar to expose serrated bottom,
                                    // then peel diagonally upward clear of the viewport.
                                    val detachLiftPx = -printer.detachProgress.value * 28.dp.toPx()
                                    val flightY = -printer.tearFlightProgress.value * (viewportHeightPx * 1.18f)
                                    val flightX = printer.tearFlightProgress.value * 22.dp.toPx()
                                    val jitterX = receiptRollerJitterPx(
                                        feedDirection = activeDirection,
                                        effectiveFeedFraction = effectiveFeedFraction,
                                        maxAmplitudePx = 0.55.dp.toPx(),
                                    )
                                    val liftScale = 1f + 0.02f * printer.detachProgress.value

                                    translationX = flightX + jitterX
                                    translationY = feedTranslateY + detachLiftPx + flightY
                                    scaleX = liftScale
                                    scaleY = liftScale
                                    transformOrigin = TransformOrigin(0.28f, 0.85f)
                                    rotationZ = if (printer.isTearingOff) {
                                        1.2f * printer.detachProgress.value + 7.5f * printer.tearFlightProgress.value
                                    } else {
                                        0f
                                    }
                                },
                            shape = paperShape,
                            color = CBColors.Canvas,
                            border = BorderStroke(1.dp, CBColors.CardBorder),
                            shadowElevation = if (printer.isTearingOff) (3f + 10f * printer.detachProgress.value).dp else 3.dp,
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                sections.forEachIndexed { idx, step ->
                                    key(step, state.onboardingTearCounter) {
                                        val isCurrent = idx == sections.lastIndex
                                        val stepsBehind = sections.lastIndex - idx

                                        // During paper feed (effectiveFeedFraction: 1f -> 0f), the section
                                        // directly above the newly printing one starts at 100% opacity and
                                        // smoothly fades its upper body out while its bottom button settles
                                        // into the faded non-interactive tail above the zigzag perforation.
                                        val upperBodyAlpha = when {
                                            isCurrent -> 1f
                                            stepsBehind == 1 -> effectiveFeedFraction.coerceIn(0f, 1f)
                                            else -> 0f
                                        }
                                        val tailFadeProgress = when {
                                            isCurrent -> 0f
                                            stepsBehind == 1 -> (1f - effectiveFeedFraction).coerceIn(0f, 1f)
                                            else -> 1f
                                        }

                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .layout { measurable, incomingConstraints ->
                                                    val placeable = measurable.measure(incomingConstraints)
                                                    if (idx < measuredBlockHeightsPx.size) {
                                                        measuredBlockHeightsPx[idx] = placeable.height
                                                    }
                                                    layout(placeable.width, placeable.height) {
                                                        placeable.placeRelative(0, 0)
                                                    }
                                                }
                                                .then(
                                                    if (!isCurrent) Modifier.clearAndSetSemantics {}
                                                    else Modifier
                                                ),
                                        ) {
                                            if (idx > 0) {
                                                ZigzagPerforationDivider(
                                                    modifier = Modifier.padding(horizontal = 8.dp)
                                                )
                                            }

                                            val canAct = isCurrent && !printer.isActionLocked && effectiveFeedFraction < 0.08f
                                            when (step) {
                                                OnboardingStep.WELCOME -> WelcomeStripSection(
                                                    state = state,
                                                    isCurrentSection = isCurrent,
                                                    canAct = canAct,
                                                    upperBodyAlpha = upperBodyAlpha,
                                                    tailFadeProgress = tailFadeProgress,
                                                )
                                                OnboardingStep.VERIFY_PHONE -> VerifyPhoneStripSection(
                                                    state = state,
                                                    phoneDisplay = onboarding.phoneDisplay,
                                                    phoneE164 = onboarding.phoneE164,
                                                    minSectionHeight = followUpBodyMinHeight,
                                                    isCurrentSection = isCurrent,
                                                    canAct = canAct,
                                                    upperBodyAlpha = upperBodyAlpha,
                                                    tailFadeProgress = tailFadeProgress,
                                                    onBackTear = ::runRipBackToPrevious,
                                                    onSignedInTearExit = ::runRipAndFinishToDashboard,
                                                )
                                                OnboardingStep.REGISTRATION -> RegistrationStripSection(
                                                    state = state,
                                                    minSectionHeight = followUpBodyMinHeight,
                                                    isCurrentSection = isCurrent,
                                                    canAct = canAct,
                                                    upperBodyAlpha = upperBodyAlpha,
                                                    tailFadeProgress = tailFadeProgress,
                                                    onBackTear = ::runRipBackToPrevious,
                                                    onRegisteredTearExit = ::runRipAndFinishToDashboard,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    ReceiptPrinterSlotMouthOverlay(
                        feedDirection = activeDirection,
                        isTearingOff = printer.isTearingOff,
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }

                ReceiptPrinterSlotBar(
                    feedDirection = activeDirection,
                    effectiveFeedFraction = effectiveFeedFraction,
                    printHeadPos = printer.printHeadPos.value,
                    printSettlePulse = printer.printSettlePulse.value,
                    cutterFlash = printer.cutterFlash.value,
                    slotExitProgress = printer.slotExitProgress.value,
                )
            }
        }
    }
}

/**
 * Bottom outline button on each receipt section (`Set up later` / `Back`) that smoothly transitions
 * into the faded non-interactive receipt tail visible above the zigzag perforation when pushed upward.
 */
@Composable
private fun ReceiptTailOutlineButton(
    text: String,
    enabled: Boolean,
    fadeProgress: Float,
    onClick: () -> Unit,
) {
    val borderColor = lerp(CBColors.Action, Color(0xFFD2D6D3), fadeProgress)
    val textColor = lerp(CBColors.Action, Color(0xFFB5BCB8), fadeProgress)
    val borderWidth = (1.5f - 0.3f * fadeProgress).dp

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .then(
                if (enabled) Modifier.clickable(onClick = onClick)
                else Modifier
            ),
        shape = RoundedCornerShape(12.dp),
        color = CBColors.Canvas,
        border = BorderStroke(borderWidth, borderColor),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = text,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = textColor,
            )
        }
    }
}

@Composable
private fun WelcomeStripSection(
    state: AppStateHolder,
    isCurrentSection: Boolean,
    canAct: Boolean,
    upperBodyAlpha: Float,
    tailFadeProgress: Float,
) {
    val selectedDial = DialOptions[state.onboardingDialIndex.coerceIn(0, DialOptions.lastIndex)]
    var dialMenuExpanded by remember { mutableStateOf(false) }
    val phoneInput = state.onboardingPhoneInput
    var errorText by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 22.dp, end = 22.dp, top = 34.dp, bottom = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Branding header + form group
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .alpha(upperBodyAlpha),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BalanceScaleLogo(size = 84.dp)
            Spacer(Modifier.height(12.dp))
            Text(
                text = "Cash Balancer",
                fontSize = 32.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.8).sp,
                color = CBColors.Ink,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Scan receipts, split every item,\nand settle up with friends.",
                fontSize = 14.5.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Medium,
                color = CBColors.Secondary,
                textAlign = TextAlign.Center,
            )

            Spacer(Modifier.height(14.dp))
            DashedDivider(verticalPadding = 8.dp)
            Spacer(Modifier.height(8.dp))

            CBTextField(
                value = phoneInput,
                onValueChange = {
                    if (canAct) {
                        state.onboardingPhoneInput = it
                        errorText = null
                    }
                },
                label = "Phone number",
                placeholder = "(555) 123-4567",
                helperText = "Used so friends can find you easily.",
                errorText = errorText,
                enabled = isCurrentSection,
                minHeight = 50.dp,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                leading = {
                    Box {
                        Row(
                            modifier = Modifier
                                .then(
                                    if (canAct) Modifier.clickable { dialMenuExpanded = true }
                                    else Modifier
                                )
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(text = selectedDial.flag, fontSize = 16.sp)
                            Text(
                                text = selectedDial.code,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = CBColors.Ink,
                            )
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = "Country code",
                                tint = CBColors.Ink,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .height(20.dp)
                                    .background(CBColors.InputBorder),
                            )
                        }
                        DropdownMenu(
                            expanded = dialMenuExpanded && canAct,
                            onDismissRequest = { dialMenuExpanded = false },
                        ) {
                            DialOptions.forEachIndexed { idx, opt ->
                                DropdownMenuItem(
                                    text = { Text("${opt.flag}  ${opt.label}") },
                                    onClick = {
                                        state.onboardingDialIndex = idx
                                        dialMenuExpanded = false
                                    },
                                )
                            }
                        }
                    }
                },
            )

            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Start,
            ) {
                Surface(
                    modifier = Modifier
                        .then(
                            if (canAct) {
                                Modifier.clickable {
                                    state.onboardingDialIndex = 0
                                    state.onboardingPhoneInput = "(555) 123-4567"
                                    errorText = null
                                }
                            } else Modifier
                        ),
                    shape = CircleShape,
                    color = CBColors.MintTint,
                    border = BorderStroke(1.dp, CBColors.MintBorder),
                ) {
                    Text(
                        text = "Demo: fill Alice\u2019s number",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = CBColors.Action,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            PrimaryButton(
                text = "Send verification code",
                enabled = isCurrentSection,
                onClick = {
                    if (!canAct) return@PrimaryButton
                    val err = state.requestOnboardingCode(selectedDial.code, phoneInput)
                    if (err != null) errorText = err
                },
            )
        }

        Spacer(Modifier.height(10.dp))
        ReceiptTailOutlineButton(
            text = "Set up later",
            enabled = canAct,
            fadeProgress = tailFadeProgress,
            onClick = { state.skipPhoneSetupOnWelcome() },
        )
    }
}

@Composable
private fun VerifyPhoneStripSection(
    state: AppStateHolder,
    phoneDisplay: String,
    phoneE164: String,
    minSectionHeight: Dp,
    isCurrentSection: Boolean,
    canAct: Boolean,
    upperBodyAlpha: Float,
    tailFadeProgress: Float,
    onBackTear: () -> Unit,
    onSignedInTearExit: () -> Unit,
) {
    var code by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }
    var resendCooldown by remember { mutableStateOf(0) }

    val focusRequester = remember { FocusRequester() }
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()

    val cursorBlink by rememberInfiniteTransition(label = "cursor").animateFloat(
        initialValue = 1f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(tween(520), RepeatMode.Reverse),
        label = "cursorAlpha",
    )

    LaunchedEffect(isCurrentSection) {
        if (isCurrentSection) {
            delay(220)
            runCatching { focusRequester.requestFocus() }
        }
    }

    LaunchedEffect(resendCooldown) {
        if (resendCooldown > 0) {
            delay(1000)
            resendCooldown--
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = minSectionHeight)
            .padding(start = 22.dp, end = 22.dp, top = 22.dp, bottom = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        // Header group
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .alpha(upperBodyAlpha),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BalanceScaleLogo(size = 66.dp)
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Verify your number",
                fontSize = 27.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.6).sp,
                color = CBColors.Ink,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Enter the 6-digit code we sent to",
                fontSize = 14.5.sp,
                color = CBColors.Secondary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = phoneDisplay.ifBlank { phoneE164 },
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Bold,
                color = CBColors.Ink,
                textAlign = TextAlign.Center,
            )
        }

        // 6-digit code boxes + Resend group
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .alpha(upperBodyAlpha),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BasicTextField(
                value = code,
                onValueChange = { raw ->
                    if (canAct) {
                        val digits = raw.filter { it.isDigit() }.take(6)
                        code = digits
                        errorText = null
                    }
                },
                enabled = isCurrentSection,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                interactionSource = interactionSource,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
                decorationBox = {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (canAct) {
                                    Modifier.clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                    ) {
                                        runCatching { focusRequester.requestFocus() }
                                    }
                                } else Modifier
                            ),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        val activeIndex = code.length.coerceAtMost(5)
                        repeat(6) { idx ->
                            val ch = code.getOrNull(idx)?.toString()
                            val isNextTarget = isCurrentSection && idx == activeIndex && code.length < 6
                            val isActiveBox = isCurrentSection && (isNextTarget || (isFocused && code.length == 6 && idx == 5))
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(56.dp),
                                shape = RoundedCornerShape(11.dp),
                                color = CBColors.Field,
                                border = BorderStroke(
                                    width = if (isActiveBox || ch != null) 1.8.dp else 1.dp,
                                    color = when {
                                        errorText != null -> CBColors.Red
                                        isActiveBox || ch != null -> CBColors.Action
                                        else -> CBColors.InputBorder
                                    },
                                ),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    if (ch != null) {
                                        Text(
                                            text = ch,
                                            fontSize = 21.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = CBColors.Ink,
                                        )
                                    } else if (isNextTarget) {
                                        Box(
                                            modifier = Modifier
                                                .width(2.dp)
                                                .height(22.dp)
                                                .alpha(if (isFocused) cursorBlink else 0.85f)
                                                .background(CBColors.Action),
                                        )
                                    }
                                }
                            }
                        }
                    }
                },
            )

            if (errorText != null) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = errorText!!,
                    fontSize = 12.5.sp,
                    color = CBColors.Red,
                    textAlign = TextAlign.Center,
                )
            }

            Spacer(Modifier.height(12.dp))
            Surface(
                modifier = Modifier.then(
                    if (canAct) {
                        Modifier.clickable {
                            code = "482190"
                            errorText = null
                        }
                    } else Modifier
                ),
                shape = CircleShape,
                color = CBColors.MintTint,
                border = BorderStroke(1.dp, CBColors.MintBorder),
            ) {
                Text(
                    text = "Demo: enter any 6 digits \u00b7 Tap to fill 482190",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = CBColors.Action,
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 4.dp),
                )
            }

            Spacer(Modifier.height(14.dp))
            Row(
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Didn\u2019t get a code? ",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = CBColors.Ink.copy(alpha = 0.78f),
                )
                if (resendCooldown > 0) {
                    Text(
                        text = "Resend in ${resendCooldown}s",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = CBColors.TextSubtle,
                    )
                } else {
                    Text(
                        text = "Resend code",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = CBColors.Action,
                        modifier = Modifier.then(
                            if (canAct) {
                                Modifier.clickable {
                                    state.resendOnboardingCode(phoneE164).onSuccess {
                                        resendCooldown = it.resendAfterSeconds
                                        state.showToast("Sent a new verification code")
                                    }
                                }
                            } else Modifier
                        ),
                    )
                }
            }
        }

        // Actions + bottom tail button
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(modifier = Modifier.alpha(upperBodyAlpha)) {
                PrimaryButton(
                    text = "Verify",
                    enabled = isCurrentSection,
                    onClick = {
                        commitAndRipReceipt(
                            canAct = canAct,
                            commit = { state.submitOnboardingCode(code, navigateImmediately = false) },
                            shouldRip = {
                                (state.currentScreen as? Screen.Onboarding)?.step == OnboardingStep.VERIFY_PHONE
                            },
                            onError = { errorText = it },
                            onRipOut = onSignedInTearExit,
                        )
                    },
                )
            }
            Spacer(Modifier.height(10.dp))
            ReceiptTailOutlineButton(
                text = "Back",
                enabled = canAct,
                fadeProgress = tailFadeProgress,
                onClick = onBackTear,
            )
        }
    }
}

@Composable
private fun RegistrationStripSection(
    state: AppStateHolder,
    minSectionHeight: Dp,
    isCurrentSection: Boolean,
    canAct: Boolean,
    upperBodyAlpha: Float,
    tailFadeProgress: Float,
    onBackTear: () -> Unit,
    onRegisteredTearExit: () -> Unit,
) {
    val fullName = state.onboardingFullName
    val username = state.onboardingUsername
    val hasPhoto = state.onboardingHasPhoto
    val avatarColorIdx = state.onboardingAvatarColorIdx
    var errorText by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = minSectionHeight)
            .padding(start = 22.dp, end = 22.dp, top = 18.dp, bottom = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        // Header + Avatar group
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .alpha(upperBodyAlpha),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BalanceScaleLogo(size = 60.dp)
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Set up your profile",
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.6).sp,
                color = CBColors.Ink,
            )

            Spacer(Modifier.height(12.dp))

            Box(
                modifier = Modifier
                    .size(76.dp)
                    .then(
                        if (canAct) {
                            Modifier.clickable {
                                state.onboardingHasPhoto = true
                                state.onboardingAvatarColorIdx = (avatarColorIdx + 1) % 6
                            }
                        } else Modifier
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    modifier = Modifier.size(72.dp),
                    shape = CircleShape,
                    color = if (hasPhoto) avatarPaletteColor(avatarColorIdx) else Color(0xFFDDF7E6),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (hasPhoto) {
                            Text(
                                text = computeInitials(fullName.ifBlank { "You" }),
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                                color = CBColors.White,
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.PersonOutline,
                                contentDescription = "Profile photo",
                                tint = CBColors.Ink,
                                modifier = Modifier.size(38.dp),
                            )
                        }
                    }
                }
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(27.dp),
                    shape = CircleShape,
                    color = CBColors.Action,
                    border = BorderStroke(2.dp, CBColors.Canvas),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.CameraAlt,
                            contentDescription = "Choose avatar color",
                            tint = CBColors.White,
                            modifier = Modifier.size(13.5.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            AvatarColorSwatchRow(
                selectedColorIndex = avatarColorIdx,
                hasCustomColor = hasPhoto,
                onSelectColor = { idx ->
                    if (canAct) {
                        state.onboardingHasPhoto = true
                        state.onboardingAvatarColorIdx = idx
                    }
                },
                onClearCustom = {
                    if (canAct) {
                        state.onboardingHasPhoto = false
                    }
                },
            )
        }

        // Inputs group
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .alpha(upperBodyAlpha),
        ) {
            CBTextField(
                value = fullName,
                onValueChange = {
                    if (canAct) {
                        state.onboardingFullName = it
                        errorText = null
                    }
                },
                label = "Full name",
                placeholder = "Your real name",
                enabled = isCurrentSection,
                minHeight = 48.dp,
            )

            Spacer(Modifier.height(12.dp))
            CBTextField(
                value = username,
                onValueChange = {
                    if (canAct) {
                        state.onboardingUsername = it.removePrefix("@").lowercase()
                        errorText = null
                    }
                },
                label = "Username",
                placeholder = "username",
                errorText = errorText,
                enabled = isCurrentSection,
                minHeight = 48.dp,
                leading = {
                    Text(
                        text = "@",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = CBColors.Ink,
                    )
                },
            )
        }

        // Actions + bottom tail button
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(modifier = Modifier.alpha(upperBodyAlpha)) {
                PrimaryButton(
                    text = "Continue",
                    enabled = isCurrentSection,
                    onClick = {
                        commitAndRipReceipt(
                            canAct = canAct,
                            commit = {
                                state.completeRegistration(
                                    name = fullName,
                                    username = username,
                                    hasPhoto = hasPhoto,
                                    avatarColorIndex = avatarColorIdx,
                                    navigateImmediately = false,
                                )
                            },
                            shouldRip = { true },
                            onError = { errorText = it },
                            onRipOut = onRegisteredTearExit,
                        )
                    },
                )
            }
            Spacer(Modifier.height(10.dp))
            ReceiptTailOutlineButton(
                text = "Back",
                enabled = canAct,
                fadeProgress = tailFadeProgress,
                onClick = onBackTear,
            )
        }
    }
}
