package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AccessPermissionResolver
import com.example.ui.theme.BrandCrimson
import com.example.ui.theme.BrandCrimsonDark
import com.example.ui.theme.BrandSproutOrange
import com.example.ui.theme.TargetBlue
import com.example.util.PhotoStorageHelper

val FormSheetBorder = Color(0xFF1E293B)
val FormSheetDarkText = Color(0xFF0B0F17)
val FormSheetMutedHint = Color(0xFF64748B)
val FormSheetEditableBg = Color(0xFFFAFCFF)
val FormSheetActiveBg = Color(0xFFFFF5F5)
val FormSheetNavy = Color(0xFF0F172A)

@Composable
fun SheetHeaderWithPhoto(
    showTaglineOrange: Boolean,
    photoPath: String,
    photoHintText: String,
    onPickPhoto: () -> Unit,
    scale: Float = 1f
) {
    val bitmap: Bitmap? = remember(photoPath) {
        PhotoStorageHelper.decodeScaledBitmap(photoPath, 256)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = (10f * scale).dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BlackwormLogoMark(
            scale = scale,
            maxWidth = 76.dp,
            maxHeight = 60.dp
        )
        Spacer(modifier = Modifier.width((10f * scale).dp))
        Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "BLACKWORM AGRITECH PVT LTD",
                color = BrandCrimsonDark,
                fontSize = (16.5f * scale).sp,
                lineHeight = (20f * scale).sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center
            )
            if (showTaglineOrange) {
                Text(
                    text = "AGRICULTURE WITH NEW PERSPECTIVE",
                    color = BrandSproutOrange,
                    fontSize = (9.5f * scale).sp,
                    lineHeight = (12f * scale).sp,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center
                )
            }
            Text(
                text = "CIN : U01409PN2022PTC217246, GST No. 27AALCB3069J1ZC",
                color = FormSheetDarkText,
                fontSize = (9.8f * scale).sp,
                lineHeight = (13f * scale).sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Text(
                text = "Address - Gat No 17 Vijaynagar (Mhaisal), Tal - Miraj, Dist - Sangli. 416409.",
                color = FormSheetDarkText,
                fontSize = (9.8f * scale).sp,
                lineHeight = (13f * scale).sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Text(
                text = "+91 7798716201   •   blackwormagritechpvtltd@gmail.com",
                color = BrandCrimsonDark,
                fontSize = (9.8f * scale).sp,
                lineHeight = (13f * scale).sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
        }
        Spacer(modifier = Modifier.width((10f * scale).dp))
        Box(
            modifier = Modifier
                .size((84f * scale).dp)
                .border((1.4f * scale).coerceAtLeast(0.8f).dp, FormSheetBorder)
                .background(FormSheetEditableBg)
                .clickable(onClick = onPickPhoto),
            contentAlignment = Alignment.Center
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = photoHintText,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.padding((5f * scale).dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PhotoCamera,
                        contentDescription = null,
                        tint = FormSheetMutedHint,
                        modifier = Modifier.size((24f * scale).dp)
                    )
                    Spacer(modifier = Modifier.height((3f * scale).dp))
                    Text(
                        text = photoHintText,
                        fontSize = (8.5f * scale).sp,
                        fontWeight = FontWeight.Bold,
                        color = FormSheetMutedHint,
                        textAlign = TextAlign.Center,
                        lineHeight = (10.5f * scale).sp
                    )
                }
            }
        }
    }
}

@Composable
fun SheetSectionBanner(
    title: String,
    backgroundColor: Color,
    textColor: Color = Color.White,
    scale: Float = 1f
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(backgroundColor)
            .border((0.8f * scale).coerceAtLeast(0.6f).dp, FormSheetBorder)
            .padding(vertical = (7f * scale).dp, horizontal = (6f * scale).dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = title,
            color = textColor,
            fontSize = (12f * scale).sp,
            lineHeight = (15f * scale).sp,
            fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun SheetFieldLabelCell(
    label: String,
    width: Dp,
    height: Dp = 44.dp,
    scale: Float = 1f
) {
    Box(
        modifier = Modifier
            .width(width)
            .height(height)
            .border((0.8f * scale).coerceAtLeast(0.5f).dp, FormSheetBorder)
            .background(Color.White)
            .padding(horizontal = (7f * scale).dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Text(
            text = label,
            fontSize = (10.2f * scale).sp,
            lineHeight = (12.5f * scale).sp,
            fontWeight = FontWeight.ExtraBold,
            color = FormSheetDarkText,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun TapToEditSheetValueCell(
    isActive: Boolean,
    value: String,
    placeholder: String,
    onActivate: () -> Unit,
    onValueChange: (String) -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 44.dp,
    valueColor: Color = FormSheetDarkText,
    keyboardType: KeyboardType = KeyboardType.Text,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.None,
    scale: Float = 1f,
    leadingBadge: (@Composable () -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier
            .heightIn(min = height)
            .border(
                width = if (isActive) (1.7f * scale).coerceAtLeast(1.2f).dp else (0.8f * scale).coerceAtLeast(0.5f).dp,
                color = if (isActive) BrandCrimson else FormSheetBorder
            )
            .background(if (isActive) FormSheetActiveBg else FormSheetEditableBg)
            .clickable(onClick = onActivate)
            .padding(horizontal = (7f * scale).dp, vertical = (4f * scale).dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (isActive) {
                val focusRequester = remember { FocusRequester() }
                LaunchedEffect(Unit) { focusRequester.requestFocus() }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = keyboardType,
                        capitalization = capitalization,
                        imeAction = ImeAction.Next
                    ),
                    keyboardActions = KeyboardActions(onNext = { onNext() }),
                    textStyle = TextStyle(
                        color = valueColor,
                        fontSize = (11.8f * scale).sp,
                        fontWeight = FontWeight.ExtraBold
                    ),
                    cursorBrush = SolidColor(BrandCrimson),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                )
            } else {
                Text(
                    text = value.ifEmpty { placeholder },
                    color = if (value.isEmpty()) FormSheetMutedHint else valueColor,
                    fontSize = (11.5f * scale).sp,
                    lineHeight = (14.5f * scale).sp,
                    fontWeight = if (value.isEmpty()) FontWeight.SemiBold else FontWeight.ExtraBold,
                    maxLines = 2
                )
            }
        }
        if (leadingBadge != null) {
            Spacer(modifier = Modifier.width((5f * scale).dp))
            leadingBadge()
        }
        if (trailingContent != null) {
            Spacer(modifier = Modifier.width((5f * scale).dp))
            trailingContent()
        }
    }
}

@Composable
fun TapToSelectSheetDropdownCell(
    value: String,
    placeholder: String,
    options: List<String>,
    onOptionSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 44.dp,
    valueColor: Color = FormSheetDarkText,
    scale: Float = 1f,
    onCustomSelected: (() -> Unit)? = null
) {
    var expanded by remember { mutableStateOf(false) }

    Box(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = height)
                .border(
                    width = if (expanded) (1.6f * scale).coerceAtLeast(1.1f).dp else (0.8f * scale).coerceAtLeast(0.5f).dp,
                    color = if (expanded) BrandCrimson else FormSheetBorder
                )
                .background(if (expanded) FormSheetActiveBg else FormSheetEditableBg)
                .clickable { expanded = true }
                .padding(horizontal = (7f * scale).dp, vertical = (4f * scale).dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = value.ifBlank { placeholder },
                color = if (value.isBlank()) FormSheetMutedHint else valueColor,
                fontSize = (11.5f * scale).sp,
                lineHeight = (14.5f * scale).sp,
                fontWeight = if (value.isBlank()) FontWeight.SemiBold else FontWeight.ExtraBold,
                maxLines = 2,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = Icons.Rounded.ArrowDropDown,
                contentDescription = null,
                tint = FormSheetDarkText,
                modifier = Modifier.size((18f * scale).dp)
            )
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            options.forEach { option ->
                val isSelected = value.equals(option, ignoreCase = true)
                DropdownMenuItem(
                    text = {
                        Text(
                            text = option,
                            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                            color = if (isSelected) BrandCrimson else MaterialTheme.colorScheme.onSurface
                        )
                    },
                    onClick = {
                        expanded = false
                        if ((option.contains("Custom", ignoreCase = true) || option.equals("Other", ignoreCase = true)) && onCustomSelected != null) {
                            onCustomSelected()
                        } else {
                            onOptionSelected(option)
                        }
                    }
                )
            }
        }
    }
}

@Composable
fun TapToSelectMultiModuleDropdownCell(
    selectedModuleIds: Set<String>,
    isOwnerAdmin: Boolean,
    onSelectionChange: (Set<String>) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 44.dp,
    scale: Float = 1f
) {
    var expanded by remember { mutableStateOf(false) }
    val allModules = remember { AccessPermissionResolver.allAvailableModules() }
    val allIds = remember(allModules) { allModules.map { it.id }.toSet() }
    val effectiveSelection = if (isOwnerAdmin) allIds else selectedModuleIds.intersect(allIds)

    val summaryText = when {
        isOwnerAdmin -> "All Modules (Owner)"
        effectiveSelection.isEmpty() -> "Select Modules (0)"
        effectiveSelection.size == allModules.size -> "All Modules (${allModules.size})"
        else -> {
            val labels = allModules.filter { it.id in effectiveSelection }.map { mod ->
                androidx.compose.ui.res.stringResource(mod.titleRes)
            }
            "${effectiveSelection.size}/${allModules.size}: ${labels.joinToString(", ")}"
        }
    }

    Box(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .border(
                    width = if (expanded) (1.6f * scale).coerceAtLeast(1.1f).dp else (0.8f * scale).coerceAtLeast(0.5f).dp,
                    color = if (expanded) BrandCrimson else FormSheetBorder
                )
                .background(if (expanded) FormSheetActiveBg else FormSheetEditableBg)
                .clickable { expanded = true }
                .padding(horizontal = (7f * scale).dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = summaryText,
                color = if (effectiveSelection.isEmpty()) FormSheetMutedHint else FormSheetDarkText,
                fontSize = (11.2f * scale).sp,
                fontWeight = if (effectiveSelection.isEmpty()) FontWeight.SemiBold else FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = Icons.Rounded.ArrowDropDown,
                contentDescription = null,
                tint = FormSheetDarkText,
                modifier = Modifier.size((18f * scale).dp)
            )
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            if (!isOwnerAdmin) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TextButton(onClick = { onSelectionChange(allIds) }) {
                        Text("Select All", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TargetBlue)
                    }
                    TextButton(onClick = { onSelectionChange(emptySet()) }) {
                        Text("Clear", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = BrandCrimson)
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            allModules.forEach { module ->
                val checked = module.id in effectiveSelection
                val title = androidx.compose.ui.res.stringResource(module.titleRes)
                DropdownMenuItem(
                    text = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = null,
                                enabled = !isOwnerAdmin,
                                colors = CheckboxDefaults.colors(
                                    checkedColor = TargetBlue,
                                    checkmarkColor = Color.White
                                )
                            )
                            ModuleIcon(
                                module = module,
                                tint = module.iconColor,
                                size = 18.dp
                            )
                            Text(
                                text = title,
                                fontWeight = if (checked) FontWeight.ExtraBold else FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    },
                    onClick = {
                        if (!isOwnerAdmin) {
                            val updated = if (checked) {
                                effectiveSelection - module.id
                            } else {
                                effectiveSelection + module.id
                            }
                            onSelectionChange(updated)
                        }
                    }
                )
            }
        }
    }
}

@Composable
fun AutoChipBadge(
    text: String,
    borderColor: Color = Color(0xFF94A3B8),
    textColor: Color = Color(0xFF334155),
    scale: Float = 1f
) {
    Surface(
        shape = RoundedCornerShape(99.dp),
        color = Color(0xFFF1F5F9),
        border = BorderStroke(1.dp, borderColor)
    ) {
        Text(
            text = text,
            color = textColor,
            fontSize = (9f * scale).sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = (7f * scale).dp, vertical = (2f * scale).dp)
        )
    }
}
