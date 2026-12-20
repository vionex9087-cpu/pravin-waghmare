package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import com.example.ui.icons.CalendarMonth
import com.example.ui.icons.PictureAsPdf
import com.example.ui.icons.FileDownload
import com.example.ui.icons.PhotoCamera
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import com.example.ui.icons.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.testTag
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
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

val FormSheetBorder = Color(0xFF0F172A)
val FormSheetDarkText = Color(0xFF090D16)
val FormSheetMutedHint = Color(0xFF334155)
val FormSheetEditableBg = Color(0xFFFAFCFF)
val FormSheetActiveBg = Color(0xFFFFF5F5)
val FormSheetNavy = Color(0xFF0F172A)

/**
 * Shared complete company letterhead matching Target Sheet across all forms/sheets
 * (Price List, Schemes, etc.): logo on left, bold company name, CIN/GST, full address,
 * and email/mobile contact line, followed by a crisp divider line.
 */
@Composable
fun CompanyLetterheadHeader(
    scale: Float,
    modifier: Modifier = Modifier,
    logoPathOverride: String? = null,
    companyNameColor: Color = BrandCrimsonDark,
    dividerColor: Color = BrandCrimson,
    showTagline: Boolean = false
) {
    val companyProfile = LocalCompanyProfile.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Color.White)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = (6f * scale).dp, vertical = (6f * scale).dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy((10f * scale).dp)
        ) {
            BlackwormLogoMark(
                logoPathOverride = logoPathOverride,
                scale = scale,
                maxWidth = 76.dp,
                maxHeight = 52.dp
            )
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy((1.5f * scale).dp)
            ) {
                AutoFitSingleLineText(
                    text = companyProfile.displayCompanyName,
                    color = companyNameColor,
                    maxFontSize = (17.9f * scale).sp,
                    minFontSize = (12.0f * scale).sp,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                if (showTagline && companyProfile.displayTagline.isNotBlank()) {
                    Text(
                        text = companyProfile.displayTagline,
                        color = BrandSproutOrange,
                        fontSize = (9.6f * scale).sp,
                        lineHeight = (12.4f * scale).sp,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (companyProfile.cinGstDisplayLine.isNotBlank()) {
                    Text(
                        text = companyProfile.cinGstDisplayLine,
                        color = FormSheetDarkText,
                        fontSize = (9.6f * scale).sp,
                        lineHeight = (12.5f * scale).sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (companyProfile.displayAddress.isNotBlank()) {
                    Text(
                        text = "Address: ${companyProfile.displayAddress}",
                        color = FormSheetDarkText,
                        fontSize = (9.8f * scale).sp,
                        lineHeight = (12.7f * scale).sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (companyProfile.contactDisplayLine.isNotBlank()) {
                    Text(
                        text = companyProfile.contactDisplayLine,
                        color = FormSheetDarkText,
                        fontSize = (9.1f * scale).sp,
                        lineHeight = (12.0f * scale).sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
        HorizontalDivider(
            thickness = (1.2f * scale).coerceAtLeast(1f).dp,
            color = dividerColor
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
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
        PhotoStorageHelper.decodeScaledBitmap(photoPath, 768)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = (6f * scale).dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BlackwormLogoMark(
            scale = scale,
            maxWidth = 114.dp,
            maxHeight = 72.dp
        )
        Spacer(modifier = Modifier.width((10f * scale).dp))
        val companyProfile = LocalCompanyProfile.current
        Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = companyProfile.displayCompanyName,
                color = BrandCrimsonDark,
                fontSize = (21.5f * scale).sp,
                lineHeight = (26f * scale).sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center
            )
            if (showTaglineOrange) {
                Text(
                    text = companyProfile.displayTagline,
                    color = BrandSproutOrange,
                    fontSize = (12.4f * scale).sp,
                    lineHeight = (15.6f * scale).sp,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center
                )
            }
            if (companyProfile.cinGstDisplayLine.isNotBlank()) {
                Text(
                    text = companyProfile.cinGstDisplayLine,
                    color = FormSheetDarkText,
                    fontSize = (12.7f * scale).sp,
                    lineHeight = (16.5f * scale).sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
            }
            if (companyProfile.displayAddress.isNotBlank()) {
                Text(
                    text = "Address - ${companyProfile.displayAddress}",
                    color = FormSheetDarkText,
                    fontSize = (12.7f * scale).sp,
                    lineHeight = (16.5f * scale).sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
            }
            if (companyProfile.contactDisplayLine.isNotBlank()) {
                Text(
                    text = companyProfile.contactDisplayLine,
                    color = BrandCrimsonDark,
                    fontSize = (12.7f * scale).sp,
                    lineHeight = (16.5f * scale).sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
            }
        }
        Spacer(modifier = Modifier.width((10f * scale).dp))
        Column(
            modifier = Modifier.width((76f * scale).dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .width((76f * scale).dp)
                    .height((98f * scale).dp)
                    .border((1.4f * scale).coerceAtLeast(0.8f).dp, FormSheetBorder)
                    .background(if (bitmap != null) Color.White else if (enabled) FormSheetEditableBg else Color(0xFFF8FAFC))
                    .then(
                        when {
                            !enabled -> Modifier
                            bitmap != null -> Modifier.combinedClickable(
                                onClick = {},
                                onDoubleClick = onPickPhoto
                            )
                            else -> Modifier.clickable(onClick = onPickPhoto)
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = "$photoHintText (Double-tap to change)",
                        contentScale = ContentScale.Crop,
                        alignment = Alignment.TopCenter,
                        filterQuality = FilterQuality.High,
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
                            text = "CAMERA / GALLERY",
                            fontSize = (8.0f * scale).sp,
                            fontWeight = FontWeight.Bold,
                            color = FormSheetMutedHint,
                            textAlign = TextAlign.Center,
                            lineHeight = (10f * scale).sp
                        )
                    }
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
            fontSize = (15.6f * scale).sp,
            lineHeight = (19.5f * scale).sp,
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
    scale: Float = 1f,
    labelMaxFontSize: Float = 13.3f,
    labelMinFontSize: Float = 8.3f,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .width(width)
            .heightIn(min = height)
            .border((0.8f * scale).coerceAtLeast(0.5f).dp, FormSheetBorder)
            .background(Color.White)
            .padding(horizontal = (6f * scale).dp, vertical = (4f * scale).dp),
        contentAlignment = Alignment.CenterStart
    ) {
        AutoFitSingleLineText(
            text = label,
            maxFontSize = (labelMaxFontSize * scale).sp,
            minFontSize = (labelMinFontSize * scale).sp,
            fontWeight = FontWeight.ExtraBold,
            color = FormSheetDarkText,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

private fun parseSheetDateToUtcMillis(raw: String): Long? {
    val clean = raw.trim()
    if (clean.isEmpty()) return null
    val patterns = listOf(
        "dd / MMM / yyyy . hh:mm a",
        "dd / MMM / yyyy",
        "dd/MM/yyyy, hh:mm a",
        "dd/MM/yyyy, h:mm a",
        "dd/MM/yyyy",
        "yyyy-MM-dd",
        "dd-MM-yyyy",
        "d/M/yyyy",
        "yyyy/MM/dd"
    )
    for (pattern in patterns) {
        val parsed = runCatching {
            SimpleDateFormat(pattern, Locale.US).apply {
                isLenient = false
                timeZone = TimeZone.getTimeZone("UTC")
            }.parse(clean)
        }.getOrNull()
        if (parsed != null) return parsed.time
    }
    return null
}

private fun formatUtcMillisToSheetDate(millis: Long): String {
    val fmt = SimpleDateFormat("dd/MM/yyyy", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }
    return fmt.format(Date(millis))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TapToSelectDateSheetCell(
    value: String,
    placeholder: String,
    onDateSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 44.dp,
    valueColor: Color = FormSheetDarkText,
    scale: Float = 1f,
    isError: Boolean = false,
    enabled: Boolean = true,
    includeCurrentTime: Boolean = false,
    showBorderBox: Boolean = true,
    showCalendarIcon: Boolean = true,
    backgroundColor: Color? = null,
    maxFontSize: Float = 15.0f,
    minFontSize: Float = 8.5f
) {
    var showDatePicker by remember { mutableStateOf(false) }
    val borderColor = when {
        showDatePicker && enabled -> BrandCrimson
        isError && enabled -> Color(0xFFDC2626)
        else -> FormSheetBorder
    }
    val bgColor = backgroundColor ?: when {
        !enabled -> Color(0xFFF8FAFC)
        showDatePicker -> FormSheetActiveBg
        isError -> Color(0xFFFEF2F2)
        showBorderBox -> FormSheetEditableBg
        else -> Color.Transparent
    }

    Row(
        modifier = modifier
            .heightIn(min = height)
            .then(
                if (showBorderBox) {
                    Modifier.border(
                        width = if ((showDatePicker || isError) && enabled) (1.6f * scale).coerceAtLeast(1.1f).dp else (0.8f * scale).coerceAtLeast(0.5f).dp,
                        color = borderColor
                    )
                } else {
                    Modifier
                }
            )
            .background(bgColor)
            .then(if (enabled) Modifier.clickable { showDatePicker = true } else Modifier)
            .padding(
                horizontal = if (showBorderBox) (7f * scale).dp else (2f * scale).dp,
                vertical = (4f * scale).dp
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AutoFitSingleLineText(
            text = value.ifBlank { placeholder },
            color = if (value.isBlank()) FormSheetMutedHint else if (isError && enabled && !showBorderBox) Color(0xFFDC2626) else valueColor,
            maxFontSize = (maxFontSize * scale).sp,
            minFontSize = (minFontSize * scale).sp,
            fontWeight = if (value.isBlank()) FontWeight.SemiBold else FontWeight.ExtraBold,
            modifier = Modifier.weight(1f)
        )
        if (enabled && showCalendarIcon) {
            Spacer(modifier = Modifier.width((4f * scale).dp))
            Icon(
                imageVector = Icons.Outlined.CalendarMonth,
                contentDescription = "Pick date",
                tint = BrandCrimson,
                modifier = Modifier.size((16f * scale).dp)
            )
        }
    }

    if (showDatePicker && enabled) {
        val initialMillis = remember(value) {
            parseSheetDateToUtcMillis(value) ?: System.currentTimeMillis()
        }
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val picked = datePickerState.selectedDateMillis
                        if (picked != null) {
                            val formatted = if (includeCurrentTime) {
                                com.example.data.formatPickedDateWithCurrentTime(picked)
                            } else {
                                formatUtcMillisToSheetDate(picked)
                            }
                            onDateSelected(formatted)
                        }
                        showDatePicker = false
                    }
                ) {
                    Text("OK", fontWeight = FontWeight.ExtraBold, color = BrandCrimson)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancel")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

@Composable
fun TopBarFormActions(
    onPdfClick: () -> Unit,
    onSaveClick: (() -> Unit)? = null,
    isSaving: Boolean = false,
    saveLabel: String = "Save",
    pdfTestTag: String = "form_pdf_button",
    saveTestTag: String = "form_save_button",
    iconOnlyPdf: Boolean = false,
    iconOnlySave: Boolean = false,
    animateSaveIcon: Boolean = false
) {
    val pulseTransition = rememberInfiniteTransition(label = "saveIconPulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "savePulseScale"
    )
    val activeScale by animateFloatAsState(
        targetValue = if (isSaving) 0.9f else if (animateSaveIcon) pulseScale else 1f,
        animationSpec = spring(dampingRatio = 0.6f),
        label = "saveActiveScale"
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (iconOnlyPdf || iconOnlySave) 0.dp else 5.dp)
    ) {
        if (iconOnlyPdf) {
            IconButton(
                onClick = onPdfClick,
                modifier = Modifier.testTag(pdfTestTag)
            ) {
                Icon(
                    imageVector = Icons.Outlined.PictureAsPdf,
                    contentDescription = "PDF",
                    tint = TargetBlue,
                    modifier = Modifier.size(21.dp)
                )
            }
        } else {
            OutlinedButton(
                onClick = onPdfClick,
                shape = RoundedCornerShape(9.dp),
                border = BorderStroke(1.2.dp, TargetBlue),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                modifier = Modifier
                    .height(34.dp)
                    .testTag(pdfTestTag)
            ) {
                Icon(
                    imageVector = Icons.Outlined.PictureAsPdf,
                    contentDescription = "PDF",
                    tint = TargetBlue,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(3.dp))
                Text(
                    text = "PDF",
                    color = TargetBlue,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        if (onSaveClick != null) {
            if (iconOnlySave) {
                IconButton(
                    onClick = onSaveClick,
                    enabled = !isSaving,
                    modifier = Modifier.testTag(saveTestTag)
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            color = BrandCrimson,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(19.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Save,
                            contentDescription = saveLabel,
                            tint = BrandCrimson,
                            modifier = Modifier
                                .size(22.dp)
                                .graphicsLayer {
                                    scaleX = activeScale
                                    scaleY = activeScale
                                }
                        )
                    }
                }
            } else {
                Button(
                    onClick = onSaveClick,
                    enabled = !isSaving,
                    colors = ButtonDefaults.buttonColors(containerColor = BrandCrimson),
                    shape = RoundedCornerShape(9.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier
                        .height(34.dp)
                        .testTag(saveTestTag)
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(14.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Save,
                            contentDescription = saveLabel,
                            tint = Color.White,
                            modifier = Modifier
                                .size(14.dp)
                                .graphicsLayer {
                                    if (animateSaveIcon) {
                                        scaleX = activeScale
                                        scaleY = activeScale
                                    }
                                }
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = saveLabel,
                            color = Color.White,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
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
    maxFontSize: Float = 15.3f,
    minFontSize: Float = 8.6f,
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
                    singleLine = maxLines == 1,
                    maxLines = maxLines.coerceAtLeast(1),
                    visualTransformation = visualTransformation,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = keyboardType,
                        capitalization = capitalization,
                        imeAction = if (maxLines == 1) ImeAction.Next else ImeAction.Default
                    ),
                    keyboardActions = KeyboardActions(onNext = { onNext() }),
                    textStyle = TextStyle(
                        color = valueColor,
                        fontSize = (maxFontSize * scale).sp,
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
                if (maxLines == 1) {
                    AutoFitSingleLineText(
                        text = displayText,
                        color = if (value.isEmpty()) FormSheetMutedHint else valueColor,
                        maxFontSize = (maxFontSize * scale).sp,
                        minFontSize = (minFontSize * scale).sp,
                        fontWeight = if (value.isEmpty()) FontWeight.SemiBold else FontWeight.ExtraBold,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Text(
                        text = displayText,
                        color = if (value.isEmpty()) FormSheetMutedHint else valueColor,
                        fontSize = (maxFontSize * scale).sp,
                        lineHeight = ((maxFontSize + 3f) * scale).sp,
                        fontWeight = if (value.isEmpty()) FontWeight.SemiBold else FontWeight.ExtraBold,
                        maxLines = maxLines,
                        overflow = TextOverflow.Clip
                    )
                }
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
    singleLine: Boolean = false,
    maxFontSize: Float = 14.3f,
    minFontSize: Float = 8.8f,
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
            val annotatedLabel = buildCompactBilingualLabel(
                text = displayText,
                mainFontSize = (maxFontSize * scale).sp,
                marathiFontSize = ((maxFontSize - 2.6f).coerceAtLeast(7f) * scale).sp,
                mainFontWeight = if (value.isBlank()) FontWeight.SemiBold else FontWeight.ExtraBold,
                marathiColor = displayColor.copy(alpha = 0.78f)
            )
            if (singleLine) {
                AutoFitSingleLineAnnotatedText(
                    text = annotatedLabel,
                    color = displayColor,
                    maxFontSize = (maxFontSize * scale).sp,
                    minFontSize = (minFontSize * scale).sp,
                    fontWeight = if (value.isBlank()) FontWeight.SemiBold else FontWeight.ExtraBold,
                    modifier = Modifier.weight(1f)
                )
            } else {
                Text(
                    text = annotatedLabel,
                    color = displayColor,
                    lineHeight = ((maxFontSize + 2f) * scale).sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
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
    scale: Float = 1f,
    maxFontSize: Float = 14.6f,
    minFontSize: Float = 10.1f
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
            AutoFitSingleLineText(
                text = summaryText,
                color = if (effectiveSelection.isEmpty()) FormSheetMutedHint else FormSheetDarkText,
                maxFontSize = (maxFontSize * scale).sp,
                minFontSize = (minFontSize * scale).sp,
                fontWeight = if (effectiveSelection.isEmpty()) FontWeight.SemiBold else FontWeight.ExtraBold,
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
            onDismissRequest = { expanded = false },
            modifier = Modifier.heightIn(max = 340.dp)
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
            fontSize = (11.7f * scale).sp,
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
    fontSize: TextUnit = (15.0f * scale).sp,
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
            AutoFitSingleLineText(
                text = value.ifEmpty { placeholder },
                color = if (value.isEmpty()) FormSheetMutedHint else valueColor,
                maxFontSize = fontSize,
                minFontSize = (fontSize.value * 0.6f).coerceAtLeast(6f).sp,
                fontWeight = if (value.isEmpty()) FontWeight.SemiBold else FontWeight.ExtraBold,
                textAlign = textAlign,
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
    enabled: Boolean = true,
    singleLine: Boolean = false,
    maxFontSize: Float = 14.3f,
    minFontSize: Float = 8.8f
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
        val annotatedLabel = buildCompactBilingualLabel(
            text = displayText,
            mainFontSize = (maxFontSize * scale).sp,
            marathiFontSize = ((maxFontSize - 2.6f).coerceAtLeast(7f) * scale).sp,
            mainFontWeight = if (value.isBlank()) FontWeight.SemiBold else FontWeight.ExtraBold,
            marathiColor = displayColor.copy(alpha = 0.78f)
        )
        if (singleLine) {
            AutoFitSingleLineAnnotatedText(
                text = annotatedLabel,
                color = displayColor,
                maxFontSize = (maxFontSize * scale).sp,
                minFontSize = (minFontSize * scale).sp,
                fontWeight = if (value.isBlank()) FontWeight.SemiBold else FontWeight.ExtraBold,
                modifier = Modifier.weight(1f)
            )
        } else {
            Text(
                text = annotatedLabel,
                color = displayColor,
                lineHeight = ((maxFontSize + 2f) * scale).sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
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
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(40.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = FormSheetMutedHint,
                            modifier = Modifier.size(18.dp)
                        )
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (query.isEmpty()) {
                                Text(
                                    text = "Search or type name...",
                                    color = FormSheetMutedHint,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            BasicTextField(
                                value = query,
                                onValueChange = { query = it },
                                singleLine = true,
                                textStyle = TextStyle(
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                cursorBrush = SolidColor(BrandCrimson),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(focusRequester)
                            )
                        }
                        if (query.isNotEmpty()) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Clear search",
                                tint = FormSheetMutedHint,
                                modifier = Modifier
                                    .size(20.dp)
                                    .clickable { query = "" }
                            )
                        }
                    }
                }

                if (cleanQuery.isNotEmpty() && !hasExactMatch) {
                    Surface(
                        color = BrandCrimson.copy(alpha = 0.08f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, BrandCrimson.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(cleanQuery) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = BrandCrimson,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Use \"$cleanQuery\"",
                                color = BrandCrimson,
                                fontSize = 13.sp,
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
                        .heightIn(min = 100.dp, max = 260.dp)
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
