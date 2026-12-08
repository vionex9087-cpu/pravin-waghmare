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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import com.example.ui.icons.FileDownload
import com.example.ui.icons.PhotoCamera
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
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
    scale: Float = 1f,
    enabled: Boolean = true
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
            maxWidth = 114.dp,
            maxHeight = 72.dp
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
                .background(if (enabled) FormSheetEditableBg else Color(0xFFF8FAFC))
                .then(if (enabled) Modifier.clickable(onClick = onPickPhoto) else Modifier),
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
    maxLines: Int = 2,
    isError: Boolean = false,
    enabled: Boolean = true,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    leadingBadge: (@Composable () -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null
) {
    val activeState = isActive && enabled
    val borderColor = when {
        activeState -> BrandCrimson
        isError && enabled -> Color(0xFFDC2626)
        else -> FormSheetBorder
    }
    val bgColor = when {
        !enabled -> Color(0xFFF8FAFC)
        activeState -> FormSheetActiveBg
        isError -> Color(0xFFFEF2F2)
        else -> FormSheetEditableBg
    }
    Row(
        modifier = modifier
            .heightIn(min = height)
            .border(
                width = if (activeState || (isError && enabled)) (1.7f * scale).coerceAtLeast(1.2f).dp else (0.8f * scale).coerceAtLeast(0.5f).dp,
                color = borderColor
            )
            .background(bgColor)
            .then(if (enabled) Modifier.clickable(onClick = onActivate) else Modifier)
            .padding(horizontal = (7f * scale).dp, vertical = (4f * scale).dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (activeState) {
                val focusRequester = remember { FocusRequester() }
                LaunchedEffect(Unit) { focusRequester.requestFocus() }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    visualTransformation = visualTransformation,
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
                val displayText = remember(value, placeholder, visualTransformation) {
                    if (value.isEmpty()) placeholder
                    else visualTransformation.filter(AnnotatedString(value)).text.text
                }
                Text(
                    text = displayText,
                    color = if (value.isEmpty()) FormSheetMutedHint else valueColor,
                    fontSize = (11.5f * scale).sp,
                    lineHeight = (14.5f * scale).sp,
                    fontWeight = if (value.isEmpty()) FontWeight.SemiBold else FontWeight.ExtraBold,
                    maxLines = maxLines,
                    overflow = if (maxLines == 1) TextOverflow.Ellipsis else TextOverflow.Clip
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

private val devanagariRegex = Regex("[\\u0900-\\u097F]")

private fun buildCompactBilingualLabel(
    text: String,
    mainFontSize: TextUnit,
    marathiFontSize: TextUnit,
    mainFontWeight: FontWeight,
    marathiColor: Color
): AnnotatedString {
    val openIdx = text.lastIndexOf('(')
    val closeIdx = text.lastIndexOf(')')
    val hasDevanagariSuffix = openIdx > 0 && closeIdx == text.length - 1 &&
        devanagariRegex.containsMatchIn(text.substring(openIdx, closeIdx))
    return buildAnnotatedString {
        if (hasDevanagariSuffix) {
            val mainPart = text.substring(0, openIdx).trimEnd()
            val marathiPart = text.substring(openIdx)
            withStyle(SpanStyle(fontSize = mainFontSize, fontWeight = mainFontWeight)) {
                append(mainPart)
            }
            withStyle(
                SpanStyle(
                    fontSize = marathiFontSize,
                    fontWeight = FontWeight.Medium,
                    color = marathiColor
                )
            ) {
                append(" ")
                append(marathiPart)
            }
        } else {
            withStyle(SpanStyle(fontSize = mainFontSize, fontWeight = mainFontWeight)) {
                append(text)
            }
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
    isError: Boolean = false,
    enabled: Boolean = true,
    onCustomSelected: (() -> Unit)? = null
) {
    var expanded by remember { mutableStateOf(false) }
    val activeExpanded = expanded && enabled
    val borderColor = when {
        activeExpanded -> BrandCrimson
        isError && enabled -> Color(0xFFDC2626)
        else -> FormSheetBorder
    }
    val bgColor = when {
        !enabled -> Color(0xFFF8FAFC)
        activeExpanded -> FormSheetActiveBg
        isError -> Color(0xFFFEF2F2)
        else -> FormSheetEditableBg
    }
    val displayText = value.ifBlank { placeholder }
    val displayColor = if (value.isBlank()) FormSheetMutedHint else valueColor

    Box(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = height)
                .border(
                    width = if (activeExpanded || (isError && enabled)) (1.6f * scale).coerceAtLeast(1.1f).dp else (0.8f * scale).coerceAtLeast(0.5f).dp,
                    color = borderColor
                )
                .background(bgColor)
                .then(if (enabled) Modifier.clickable { expanded = true } else Modifier)
                .padding(horizontal = (6f * scale).dp, vertical = (3f * scale).dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = buildCompactBilingualLabel(
                    text = displayText,
                    mainFontSize = (11f * scale).sp,
                    marathiFontSize = (8.2f * scale).sp,
                    mainFontWeight = if (value.isBlank()) FontWeight.SemiBold else FontWeight.ExtraBold,
                    marathiColor = displayColor.copy(alpha = 0.78f)
                ),
                color = displayColor,
                lineHeight = (13f * scale).sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (enabled) {
                Icon(
                    imageVector = Icons.Rounded.ArrowDropDown,
                    contentDescription = null,
                    tint = FormSheetDarkText,
                    modifier = Modifier.size((18f * scale).dp)
                )
            }
        }

        DropdownMenu(
            expanded = activeExpanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.heightIn(max = 360.dp)
        ) {
            options.forEach { option ->
                val isSelected = value.equals(option, ignoreCase = true) ||
                    (value.isNotBlank() && option.startsWith("${value.trim()} (", ignoreCase = true))
                val itemColor = if (isSelected) BrandCrimson else MaterialTheme.colorScheme.onSurface
                DropdownMenuItem(
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                    text = {
                        Text(
                            text = buildCompactBilingualLabel(
                                text = option,
                                mainFontSize = 13.sp,
                                marathiFontSize = 9.5.sp,
                                mainFontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                marathiColor = itemColor.copy(alpha = 0.78f)
                            ),
                            color = itemColor,
                            lineHeight = 16.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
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

@Composable
fun InlineBorderlessSheetInput(
    isActive: Boolean,
    value: String,
    placeholder: String,
    onActivate: () -> Unit,
    onValueChange: (String) -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
    valueColor: Color = FormSheetDarkText,
    keyboardType: KeyboardType = KeyboardType.Text,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.None,
    scale: Float = 1f,
    fontSize: TextUnit = (11.5f * scale).sp,
    textAlign: TextAlign = TextAlign.Start,
    showSubtleUnderline: Boolean = true,
    enabled: Boolean = true
) {
    val activeState = isActive && enabled
    val lineColor = if (activeState) BrandCrimson else Color(0xFF94A3B8).copy(alpha = 0.65f)
    Box(
        modifier = modifier
            .then(
                if (showSubtleUnderline) {
                    Modifier.drawBehind {
                        drawLine(
                            color = lineColor,
                            start = Offset(0f, size.height - 1f),
                            end = Offset(size.width, size.height - 1f),
                            strokeWidth = if (activeState) 2f else 1f
                        )
                    }
                } else {
                    Modifier
                }
            )
            .then(if (enabled) Modifier.clickable(onClick = onActivate) else Modifier)
            .padding(horizontal = (3f * scale).dp, vertical = (2f * scale).dp),
        contentAlignment = if (textAlign == TextAlign.Center) Alignment.Center else Alignment.CenterStart
    ) {
        if (activeState) {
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
                    fontSize = fontSize,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = textAlign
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
                fontSize = fontSize,
                fontWeight = if (value.isEmpty()) FontWeight.Medium else FontWeight.ExtraBold,
                textAlign = textAlign,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
fun TapToSelectSearchPickerCell(
    value: String,
    placeholder: String,
    pickerTitle: String,
    options: List<String>,
    onSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 44.dp,
    valueColor: Color = FormSheetDarkText,
    scale: Float = 1f,
    isError: Boolean = false,
    enabled: Boolean = true
) {
    var showPicker by remember { mutableStateOf(false) }
    val borderColor = when {
        showPicker && enabled -> BrandCrimson
        isError && enabled -> Color(0xFFDC2626)
        else -> FormSheetBorder
    }
    val bgColor = when {
        !enabled -> Color(0xFFF8FAFC)
        showPicker -> FormSheetActiveBg
        isError -> Color(0xFFFEF2F2)
        else -> FormSheetEditableBg
    }
    val displayText = value.ifBlank { placeholder }
    val displayColor = if (value.isBlank()) FormSheetMutedHint else valueColor

    Row(
        modifier = modifier
            .heightIn(min = height)
            .border(
                width = if ((showPicker || isError) && enabled) (1.6f * scale).coerceAtLeast(1.1f).dp else (0.8f * scale).coerceAtLeast(0.5f).dp,
                color = borderColor
            )
            .background(bgColor)
            .then(if (enabled) Modifier.clickable { showPicker = true } else Modifier)
            .padding(horizontal = (6f * scale).dp, vertical = (3f * scale).dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = buildCompactBilingualLabel(
                text = displayText,
                mainFontSize = (11f * scale).sp,
                marathiFontSize = (8.2f * scale).sp,
                mainFontWeight = if (value.isBlank()) FontWeight.SemiBold else FontWeight.ExtraBold,
                marathiColor = displayColor.copy(alpha = 0.78f)
            ),
            color = displayColor,
            lineHeight = (13f * scale).sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (enabled) {
            Icon(
                imageVector = Icons.Rounded.ArrowDropDown,
                contentDescription = null,
                tint = FormSheetDarkText,
                modifier = Modifier.size((18f * scale).dp)
            )
        }
    }

    if (showPicker && enabled) {
        LocationSearchPickerDialog(
            title = pickerTitle,
            currentValue = value,
            options = options,
            onDismiss = { showPicker = false },
            onSelect = { chosen ->
                showPicker = false
                onSelected(chosen)
            }
        )
    }
}

@Composable
fun LocationSearchPickerDialog(
    title: String,
    currentValue: String,
    options: List<String>,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    val cleanQuery = query.trim()
    val filteredOptions = remember(cleanQuery, options) {
        if (cleanQuery.isEmpty()) {
            options
        } else {
            options.filter { it.contains(cleanQuery, ignoreCase = true) }
        }
    }
    val hasExactMatch = remember(cleanQuery, filteredOptions) {
        cleanQuery.isNotEmpty() && filteredOptions.any { it.equals(cleanQuery, ignoreCase = true) }
    }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = title,
                fontWeight = FontWeight.ExtraBold,
                style = MaterialTheme.typography.titleMedium
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    placeholder = { Text("Search or type name...") },
                    leadingIcon = {
                        Icon(Icons.Rounded.Search, contentDescription = null)
                    },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                )

                if (cleanQuery.isNotEmpty() && !hasExactMatch) {
                    Surface(
                        color = BrandCrimson.copy(alpha = 0.08f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, BrandCrimson.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(cleanQuery) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = BrandCrimson,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Use \"$cleanQuery\"",
                                color = BrandCrimson,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 120.dp, max = 300.dp)
                ) {
                    if (filteredOptions.isEmpty() && cleanQuery.isEmpty()) {
                        item {
                            Text(
                                text = "Type name above to add",
                                color = FormSheetMutedHint,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(vertical = 12.dp, horizontal = 4.dp)
                            )
                        }
                    }
                    items(filteredOptions, key = { it }) { option ->
                        val isSelected = currentValue.equals(option, ignoreCase = true) ||
                            (currentValue.isNotBlank() && option.startsWith("${currentValue.trim()} (", ignoreCase = true))
                        val itemColor = if (isSelected) BrandCrimson else MaterialTheme.colorScheme.onSurface
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 44.dp)
                                .clickable { onSelect(option) }
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = buildCompactBilingualLabel(
                                    text = option,
                                    mainFontSize = 14.sp,
                                    marathiFontSize = 10.sp,
                                    mainFontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                    marathiColor = itemColor.copy(alpha = 0.78f)
                                ),
                                color = itemColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Selected",
                                    tint = BrandCrimson,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}

@Composable
fun PdfActionChooserDialog(
    title: String = "PDF Options",
    onDownloadPdf: () -> Unit,
    onSharePdf: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = title,
                fontWeight = FontWeight.ExtraBold
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilledTonalButton(
                    onClick = {
                        onDismiss()
                        onDownloadPdf()
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.FileDownload,
                        contentDescription = null,
                        tint = TargetBlue,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Download PDF",
                        fontWeight = FontWeight.ExtraBold,
                        color = TargetBlue
                    )
                }
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onSharePdf()
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = null,
                        tint = BrandCrimson,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Share PDF",
                        fontWeight = FontWeight.ExtraBold,
                        color = BrandCrimson
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
