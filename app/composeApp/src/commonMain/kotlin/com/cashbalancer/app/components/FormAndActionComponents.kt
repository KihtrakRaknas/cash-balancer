package com.cashbalancer.app.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cashbalancer.app.theme.CBColors
import com.cashbalancer.app.theme.MonoFamily

/** Inputs, buttons, bottom dock, banners, segmented toggles, glass pills, and action rows. */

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

data class CountryDialOption(
    val flag: String,
    val code: String,
    val label: String,
)

val CountryDialOptions = listOf(
    CountryDialOption("\uD83C\uDDFA\uD83C\uDDF8", "+1", "United States (+1)"),
    CountryDialOption("\uD83C\uDDE8\uD83C\uDDE6", "+1", "Canada (+1)"),
    CountryDialOption("\uD83C\uDDEC\uD83C\uDDE7", "+44", "United Kingdom (+44)"),
    CountryDialOption("\uD83C\uDDEB\uD83C\uDDF7", "+33", "France (+33)"),
    CountryDialOption("\uD83C\uDDE6\uD83C\uDDFA", "+61", "Australia (+61)"),
    CountryDialOption("\uD83C\uDDEF\uD83C\uDDF5", "+81", "Japan (+81)"),
)

/**
 * Shared flag + country dial code prefix picker used inside phone number `CBTextField`s.
 */
@Composable
fun CountryDialPicker(
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit,
    enabled: Boolean = true,
) {
    val selectedDial = CountryDialOptions[selectedIndex.coerceIn(0, CountryDialOptions.lastIndex)]
    var menuExpanded by remember { mutableStateOf(false) }

    Box {
        Row(
            modifier = Modifier
                .then(if (enabled) Modifier.clickable { menuExpanded = true } else Modifier)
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
            expanded = menuExpanded && enabled,
            onDismissRequest = { menuExpanded = false },
            modifier = Modifier.background(CBColors.Canvas),
        ) {
            CountryDialOptions.forEachIndexed { idx, opt ->
                DropdownMenuItem(
                    text = { Text("${opt.flag}  ${opt.label}", color = CBColors.Ink) },
                    onClick = {
                        onSelectIndex(idx)
                        menuExpanded = false
                    },
                )
            }
        }
    }
}

