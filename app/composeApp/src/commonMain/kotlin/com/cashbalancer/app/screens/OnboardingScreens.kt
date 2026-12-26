package com.cashbalancer.app.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cashbalancer.app.components.BalanceScaleLogo
import com.cashbalancer.app.components.CBTextField
import com.cashbalancer.app.components.DashedDivider
import com.cashbalancer.app.components.MintScreenContainer
import com.cashbalancer.app.components.PrimaryButton
import com.cashbalancer.app.components.SecondaryOutlineButton
import com.cashbalancer.app.components.SerratedReceiptShape
import com.cashbalancer.app.components.ZigzagPerforationDivider
import com.cashbalancer.app.model.OnboardingStep
import com.cashbalancer.app.model.Screen
import com.cashbalancer.app.model.avatarPaletteColor
import com.cashbalancer.app.model.computeInitials
import com.cashbalancer.app.state.AppStateHolder
import com.cashbalancer.app.theme.CBColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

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
 * Continuous receipt-printer strip onboarding implementing:
 * - `welcome/README.md`: ivory receipt emerges upward from a fixed black slot, jagged edge first.
 * - `phone-verification/README.md`: feeds upward on the same strip with a dashed zigzag perforation
 *   and faded non-interactive tail of the previous section above; 6 interactive digit boxes.
 * - `registration/README.md`: feeds upward with dashed zigzag perforation; Back tears off at the slot
 *   and prints a fresh Welcome receipt; Continue tears the receipt off and slides the slot off screen.
 */
@Composable
fun OnboardingPrinterScreen(
    state: AppStateHolder,
    onboarding: Screen.Onboarding,
) {
    val scope = rememberCoroutineScope()

    // Feed-up animation (1f = recessed inside slot, 0f = printed position)
    val printProgress = remember { Animatable(0f) }
    // Tear-off upward exit animation (0f = attached, -1f = torn upward off screen)
    val tearOffset = remember { Animatable(0f) }
    // Printer slot exit offset when finishing onboarding
    val slotExit = remember { Animatable(0f) }

    var isAnimating by remember { mutableStateOf(false) }

    LaunchedEffect(onboarding.step, state.onboardingTearCounter) {
        tearOffset.snapTo(0f)
        slotExit.snapTo(0f)
        printProgress.snapTo(0.22f)
        printProgress.animateTo(
            targetValue = 0f,
            animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
        )
    }

    fun runTearToWelcome() {
        if (isAnimating) return
        isAnimating = true
        scope.launch {
            tearOffset.animateTo(
                targetValue = -1f,
                animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
            )
            state.tearBackToWelcome()
            isAnimating = false
        }
    }

    fun runCompleteTearAndFinish(onCommit: () -> String?, onError: (String) -> Unit) {
        if (isAnimating) return
        val err = onCommit()
        if (err != null) {
            onError(err)
            return
        }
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
                    .padding(top = 10.dp, bottom = 34.dp),
                verticalArrangement = Arrangement.Bottom,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Clipping region strictly above the fixed black printer slot
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp)
                        .clipToBounds(),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    val isFirstReceipt = onboarding.step == OnboardingStep.WELCOME
                    val paperShape = remember(isFirstReceipt) {
                        if (isFirstReceipt) {
                            SerratedReceiptShape(toothCount = 15, toothHeight = 10.dp, bottomRadius = 0.dp)
                        } else {
                            RoundedCornerShape(0.dp)
                        }
                    }

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                translationY = (printProgress.value * 160f) + (tearOffset.value * 650f)
                                alpha = (1f + tearOffset.value * 0.85f).coerceIn(0f, 1f)
                            },
                        shape = paperShape,
                        color = CBColors.Canvas,
                        border = BorderStroke(1.dp, CBColors.CardBorder),
                        shadowElevation = 3.dp,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    top = if (isFirstReceipt) 26.dp else 10.dp,
                                    bottom = 20.dp,
                                ),
                        ) {
                            // Faded tail of the previous receipt section + zigzag perforation when fed upward
                            if (!isFirstReceipt) {
                                val fadedButtonLabel = when (onboarding.previousStep) {
                                    OnboardingStep.VERIFY_PHONE -> "Back"
                                    else -> "Set up later"
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp, vertical = 6.dp)
                                        .alpha(0.28f),
                                ) {
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(44.dp),
                                        shape = RoundedCornerShape(11.dp),
                                        color = CBColors.Canvas,
                                        border = BorderStroke(1.4.dp, CBColors.TextDisabled),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = fadedButtonLabel,
                                                fontSize = 14.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = CBColors.Ink,
                                            )
                                        }
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                ZigzagPerforationDivider(modifier = Modifier.padding(horizontal = 8.dp))
                                Spacer(Modifier.height(14.dp))
                            }

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                when (onboarding.step) {
                                    OnboardingStep.WELCOME -> WelcomeStripSection(state)
                                    OnboardingStep.VERIFY_PHONE -> VerifyPhoneStripSection(
                                        state = state,
                                        phoneDisplay = onboarding.phoneDisplay,
                                        phoneE164 = onboarding.phoneE164,
                                        onBackTear = ::runTearToWelcome,
                                    )
                                    OnboardingStep.REGISTRATION -> RegistrationStripSection(
                                        state = state,
                                        onBackTear = ::runTearToWelcome,
                                        onAnimateExit = { commitBlock, onErr ->
                                            runCompleteTearAndFinish(commitBlock, onErr)
                                        },
                                    )
                                }
                            }
                        }
                    }
                }

                // Fixed black printer slot bar with subtle curved end caps matching the PNG specs
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .offset { IntOffset(0, (slotExit.value * 120f).roundToInt()) }
                ) {
                    val slotH = 5.dp.toPx()
                    val y = size.height - slotH
                    drawRoundRect(
                        color = CBColors.PrinterSlot,
                        topLeft = Offset(0f, y),
                        size = Size(size.width, slotH),
                        cornerRadius = CornerRadius(slotH * 0.5f, slotH * 0.5f),
                    )
                    // Subtle upward slot lip at left and right ends
                    val lipW = 5.dp.toPx()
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
                }
            }
        }
    }
}

@Composable
private fun WelcomeStripSection(state: AppStateHolder) {
    var selectedDial by remember { mutableStateOf(DialOptions.first()) }
    var dialMenuExpanded by remember { mutableStateOf(false) }
    var phoneInput by remember { mutableStateOf("(555) 123-4567") }
    var errorText by remember { mutableStateOf<String?>(null) }

    BalanceScaleLogo(size = 72.dp)
    Spacer(Modifier.height(10.dp))
    Text(
        text = "Cash Balancer",
        fontSize = 31.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = (-0.7).sp,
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

    Spacer(Modifier.height(10.dp))
    DashedDivider(verticalPadding = 8.dp)
    Spacer(Modifier.height(6.dp))

    CBTextField(
        value = phoneInput,
        onValueChange = {
            phoneInput = it
            errorText = null
        },
        label = "Phone number",
        placeholder = "(555) 123-4567",
        helperText = "Used so friends can find you easily.",
        errorText = errorText,
        minHeight = 48.dp,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
        leading = {
            Box {
                Row(
                    modifier = Modifier
                        .clickable { dialMenuExpanded = true }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(text = selectedDial.flag, fontSize = 16.sp)
                    Text(
                        text = selectedDial.code,
                        fontSize = 14.5.sp,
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
                    expanded = dialMenuExpanded,
                    onDismissRequest = { dialMenuExpanded = false },
                ) {
                    DialOptions.forEach { opt ->
                        DropdownMenuItem(
                            text = { Text("${opt.flag}  ${opt.label}") },
                            onClick = {
                                selectedDial = opt
                                dialMenuExpanded = false
                            },
                        )
                    }
                }
            }
        },
    )

    Spacer(Modifier.height(18.dp))
    PrimaryButton(
        text = "Send verification code",
        onClick = {
            val err = state.requestOnboardingCode(selectedDial.code, phoneInput)
            if (err != null) errorText = err
        },
    )
    Spacer(Modifier.height(10.dp))
    SecondaryOutlineButton(
        text = "Set up later",
        onClick = { state.skipPhoneSetupOnWelcome() },
    )
}

@Composable
private fun VerifyPhoneStripSection(
    state: AppStateHolder,
    phoneDisplay: String,
    phoneE164: String,
    onBackTear: () -> Unit,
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

    LaunchedEffect(Unit) {
        delay(120)
        runCatching { focusRequester.requestFocus() }
    }

    LaunchedEffect(resendCooldown) {
        if (resendCooldown > 0) {
            delay(1000)
            resendCooldown--
        }
    }

    BalanceScaleLogo(size = 56.dp)
    Spacer(Modifier.height(8.dp))
    Text(
        text = "Verify your number",
        fontSize = 26.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = (-0.5).sp,
        color = CBColors.Ink,
    )
    Spacer(Modifier.height(6.dp))
    Text(
        text = "Enter the 6-digit code we sent to",
        fontSize = 14.sp,
        color = CBColors.Secondary,
        textAlign = TextAlign.Center,
    )
    Text(
        text = phoneDisplay.ifBlank { phoneE164 },
        fontSize = 15.sp,
        fontWeight = FontWeight.Bold,
        color = CBColors.Ink,
        textAlign = TextAlign.Center,
    )

    Spacer(Modifier.height(22.dp))

    // Single hidden backing BasicTextField driving 6 crisp interactive digit boxes
    BasicTextField(
        value = code,
        onValueChange = { raw ->
            val digits = raw.filter { it.isDigit() }.take(6)
            code = digits
            errorText = null
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        interactionSource = interactionSource,
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focusRequester),
        decorationBox = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {
                        runCatching { focusRequester.requestFocus() }
                    },
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                val activeIndex = code.length.coerceAtMost(5)
                repeat(6) { idx ->
                    val ch = code.getOrNull(idx)?.toString()
                    val isNextTarget = idx == activeIndex && code.length < 6
                    val isActiveBox = isNextTarget || (isFocused && code.length == 6 && idx == 5)
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp),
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
        Spacer(Modifier.height(8.dp))
        Text(
            text = errorText!!,
            fontSize = 12.5.sp,
            color = CBColors.Red,
            textAlign = TextAlign.Center,
        )
    }

    Spacer(Modifier.height(22.dp))
    Row(
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Didn\u2019t get a code? ",
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Medium,
            color = CBColors.Ink.copy(alpha = 0.78f),
        )
        if (resendCooldown > 0) {
            Text(
                text = "Resend in ${resendCooldown}s",
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = CBColors.TextSubtle,
            )
        } else {
            Text(
                text = "Resend code",
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                color = CBColors.Action,
                modifier = Modifier.clickable {
                    state.resendOnboardingCode(phoneE164).onSuccess {
                        resendCooldown = it.resendAfterSeconds
                        state.showToast("Sent a new verification code")
                    }
                },
            )
        }
    }

    Spacer(Modifier.height(24.dp))
    PrimaryButton(
        text = "Verify",
        onClick = {
            val err = state.submitOnboardingCode(code)
            if (err != null) errorText = err
        },
    )
    Spacer(Modifier.height(10.dp))
    SecondaryOutlineButton(
        text = "Back",
        onClick = onBackTear,
    )
}

@Composable
private fun RegistrationStripSection(
    state: AppStateHolder,
    onBackTear: () -> Unit,
    onAnimateExit: (onCommit: () -> String?, onError: (String) -> Unit) -> Unit,
) {
    var fullName by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var hasPhoto by remember { mutableStateOf(false) }
    var avatarColorIdx by remember { mutableStateOf(0) }
    var errorText by remember { mutableStateOf<String?>(null) }

    BalanceScaleLogo(size = 56.dp)
    Spacer(Modifier.height(6.dp))
    Text(
        text = "Set up your profile",
        fontSize = 26.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = (-0.5).sp,
        color = CBColors.Ink,
    )

    Spacer(Modifier.height(16.dp))

    // Circular profile avatar with bottom-right camera badge matching `Registration.png`
    Box(
        modifier = Modifier
            .size(80.dp)
            .clickable {
                if (!hasPhoto) {
                    hasPhoto = true
                    avatarColorIdx = 0
                } else if (avatarColorIdx < 3) {
                    avatarColorIdx++
                } else {
                    hasPhoto = false
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier.size(74.dp),
            shape = CircleShape,
            color = if (hasPhoto) avatarPaletteColor(avatarColorIdx) else Color(0xFFDDF7E6),
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (hasPhoto) {
                    Text(
                        text = computeInitials(fullName.ifBlank { "You" }),
                        fontSize = 23.sp,
                        fontWeight = FontWeight.Bold,
                        color = CBColors.White,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.PersonOutline,
                        contentDescription = "Profile photo",
                        tint = CBColors.Ink,
                        modifier = Modifier.size(40.dp),
                    )
                }
            }
        }
        Surface(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .size(28.dp),
            shape = CircleShape,
            color = CBColors.Action,
            border = BorderStroke(2.dp, CBColors.Canvas),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.CameraAlt,
                    contentDescription = "Choose photo",
                    tint = CBColors.White,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }

    Spacer(Modifier.height(6.dp))
    Text(
        text = buildAnnotatedString {
            withStyle(SpanStyle(color = CBColors.Action, fontWeight = FontWeight.Bold)) {
                append(if (hasPhoto) "Change photo" else "Add photo")
            }
            withStyle(SpanStyle(color = CBColors.Placeholder, fontWeight = FontWeight.Medium)) {
                append(" (optional)")
            }
        },
        fontSize = 13.sp,
        modifier = Modifier.clickable {
            hasPhoto = !hasPhoto
        },
    )

    Spacer(Modifier.height(14.dp))
    CBTextField(
        value = fullName,
        onValueChange = {
            fullName = it
            if (username.isEmpty() && it.isNotBlank()) {
                // Keep username untouched unless user types, or leave clean
            }
            errorText = null
        },
        label = "Full name",
        placeholder = "Your real name",
        minHeight = 46.dp,
    )

    Spacer(Modifier.height(12.dp))
    CBTextField(
        value = username,
        onValueChange = {
            username = it.removePrefix("@").lowercase()
            errorText = null
        },
        label = "Username",
        placeholder = "username",
        errorText = errorText,
        minHeight = 46.dp,
        leading = {
            Text(
                text = "@",
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = CBColors.Ink,
            )
        },
    )

    Spacer(Modifier.height(18.dp))
    PrimaryButton(
        text = "Continue",
        onClick = {
            onAnimateExit(
                { state.completeRegistration(fullName, username, hasPhoto, avatarColorIdx) },
                { err -> errorText = err },
            )
        },
    )
    Spacer(Modifier.height(10.dp))
    SecondaryOutlineButton(
        text = "Back",
        onClick = onBackTear,
    )
}
