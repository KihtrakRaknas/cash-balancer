package com.cashbalancer.app.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cashbalancer.app.model.SupportedCurrency
import com.cashbalancer.app.theme.CBColors

enum class CurrencyPickerStyle {
    /** Compact rounded pill (`USD ▾`) for inline currency selectors inside amount fields or headers. */
    PILL,

    /** Full-width form dropdown (`$  USD · US Dollar  ▾`) matching `CBTextField` aesthetics. */
    FIELD,
}

/**
 * Shared ISO 4217 currency selector used everywhere the user chooses a currency (defaults to `USD`).
 * Always renders as a collapsed dropdown so currencies are never dumped inline all at once.
 */
@Composable
fun CurrencyPicker(
    selectedCurrency: String = SupportedCurrency.USD.code,
    onSelectCurrency: (String) -> Unit,
    modifier: Modifier = Modifier,
    style: CurrencyPickerStyle = CurrencyPickerStyle.PILL,
    label: String? = null,
    tinted: Boolean = true,
    containerColor: Color = CBColors.Field,
    enabled: Boolean = true,
) {
    var expanded by remember { mutableStateOf(false) }
    val current = SupportedCurrency.fromCode(selectedCurrency)

    Column(
        modifier = if (style == CurrencyPickerStyle.FIELD) modifier.fillMaxWidth() else modifier,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (!label.isNullOrBlank()) {
            Text(
                text = label,
                fontSize = 13.sp,
                lineHeight = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = CBColors.Ink,
            )
        }

        Box(modifier = if (style == CurrencyPickerStyle.FIELD) Modifier.fillMaxWidth() else Modifier) {
            when (style) {
                CurrencyPickerStyle.PILL -> {
                    Surface(
                        modifier = Modifier
                            .height(30.dp)
                            .clip(CircleShape)
                            .then(if (enabled) Modifier.clickable { expanded = true } else Modifier),
                        shape = CircleShape,
                        color = if (tinted) CBColors.MintTint else CBColors.Canvas,
                        border = BorderStroke(1.dp, if (tinted) CBColors.MintBorder else CBColors.CardBorder),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = current.code,
                                fontSize = 12.sp,
                                lineHeight = 13.sp,
                                maxLines = 1,
                                softWrap = false,
                                fontWeight = FontWeight.Bold,
                                color = if (tinted) CBColors.Action else CBColors.Ink,
                            )
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = "Select currency",
                                tint = CBColors.Action,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                }

                CurrencyPickerStyle.FIELD -> {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .then(if (enabled) Modifier.clickable { expanded = true } else Modifier),
                        shape = RoundedCornerShape(11.dp),
                        color = if (enabled) containerColor else CBColors.CreamInset,
                        border = BorderStroke(
                            width = if (expanded) 1.7.dp else 1.dp,
                            color = if (expanded) CBColors.Action else CBColors.InputBorder,
                        ),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 13.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Surface(
                                    modifier = Modifier.size(26.dp),
                                    shape = RoundedCornerShape(7.dp),
                                    color = CBColors.MintTint,
                                    border = BorderStroke(1.dp, CBColors.MintBorder),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = current.symbol,
                                            fontSize = if (current.symbol.length > 1) 10.5.sp else 13.sp,
                                            lineHeight = 14.sp,
                                            maxLines = 1,
                                            softWrap = false,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = CBColors.Action,
                                        )
                                    }
                                }
                                Text(
                                    text = current.code,
                                    fontSize = 14.5.sp,
                                    lineHeight = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = CBColors.Ink,
                                )
                                Text(
                                    text = "\u00b7 ${current.label}",
                                    fontSize = 13.5.sp,
                                    lineHeight = 16.sp,
                                    color = CBColors.TextMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = "Select currency",
                                tint = CBColors.Action,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                }
            }

            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                modifier = Modifier.background(CBColors.Canvas),
            ) {
                SupportedCurrency.entries.forEach { option ->
                    val isSelected = option.code == current.code
                    DropdownMenuItem(
                        text = {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = option.symbol,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSelected) CBColors.Action else CBColors.TextMuted,
                                        modifier = Modifier.width(28.dp),
                                    )
                                    Text(
                                        text = option.code,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSelected) CBColors.Action else CBColors.Ink,
                                    )
                                    Text(
                                        text = option.label,
                                        fontSize = 13.sp,
                                        color = CBColors.TextMuted,
                                    )
                                }
                                if (isSelected) {
                                    Spacer(Modifier.width(12.dp))
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = "Selected",
                                        tint = CBColors.Action,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        },
                        onClick = {
                            onSelectCurrency(option.code)
                            expanded = false
                        },
                    )
                }
            }
        }
    }
}
