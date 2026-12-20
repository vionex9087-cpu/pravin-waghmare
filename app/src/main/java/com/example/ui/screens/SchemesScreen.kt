package com.example.ui.screens

import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.PriceListItemRecord
import com.example.ui.components.CompanyLetterheadHeader
import com.example.ui.components.LocalCompanyLogoPath
import com.example.ui.components.LocalCompanyProfile
import com.example.ui.components.ModuleIcon
import com.example.ui.components.ScaledFormPaperViewport
import com.example.ui.model.DashboardModule
import com.example.ui.theme.BrandCrimson
import com.example.ui.theme.BrandCrimsonDark
import com.example.ui.theme.SchemesMagenta
import com.example.ui.theme.SchemesMagentaBg
import com.example.ui.viewmodel.UiState
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.Locale

private const val SCHEMES_PREFS_NAME = "blackworm_schemes_prefs"
private const val SCHEMES_DISCOUNTS_KEY = "group_discounts_json"

private val SchemeTableBorder = Color(0xFF000000)
private val SchemePackDivider = Color(0xFF9CA3AF)
private val SchemeGroupTeal = Color(0xFF0F766E)
private val SchemeGradeBlue = Color(0xFF1D4ED8)
private val SchemeBrandAmber = Color(0xFFB45309)
private val SchemeRateHeaderBg = Color(0xFFE6F7F5)
private val SchemeRateText = Color(0xFF0F766E)
private val SchemeCompanyRed = Color(0xFFC62828)

internal fun computeSchemeRate(withGstRate: Double, discountPercent: Double): Double {
    if (withGstRate <= 0.0) return 0.0
    val clamped = discountPercent.coerceIn(0.0, 100.0)
    return withGstRate * (1.0 - clamped / 100.0)
}

internal fun sanitizeDiscountInput(raw: String): String {
    val filtered = raw.filter { it.isDigit() || it == '.' }
    val parts = filtered.split('.')
    val normalized = if (parts.size > 2) "${parts[0]}.${parts.drop(1).joinToString("")}" else filtered
    val num = normalized.toDoubleOrNull() ?: return normalized.take(5)
    return if (num > 100.0) "100" else normalized.take(6)
}

private fun loadSavedSchemeDiscounts(context: Context): Map<String, String> {
    val prefs = context.getSharedPreferences(SCHEMES_PREFS_NAME, Context.MODE_PRIVATE)
    val raw = prefs.getString(SCHEMES_DISCOUNTS_KEY, "").orEmpty()
    if (raw.isBlank()) return emptyMap()
    return runCatching {
        val obj = JSONObject(raw)
        buildMap {
            val keys = obj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                put(key, obj.optString(key, "0"))
            }
        }
    }.getOrDefault(emptyMap())
}

private fun persistSchemeDiscounts(context: Context, discounts: Map<String, String>) {
    val obj = JSONObject()
    discounts.forEach { (k, v) ->
        obj.put(k, v.trim().ifBlank { "0" })
    }
    context.getSharedPreferences(SCHEMES_PREFS_NAME, Context.MODE_PRIVATE)
        .edit()
        .putString(SCHEMES_DISCOUNTS_KEY, obj.toString())
        .apply()
}

@Composable
fun SchemesScreen(
    priceListState: UiState<List<PriceListItemRecord>>,
    onBack: () -> Unit,
    onOpenPriceList: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val companyProfile = LocalCompanyProfile.current
    val companyLogoPath = LocalCompanyLogoPath.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    BackHandler(onBack = onBack)

    var searchQuery by remember { mutableStateOf("") }
    var selectedGroup by remember { mutableStateOf("All Groups") }
    var showGroupMenu by remember { mutableStateOf(false) }
    var sheetZoom by rememberSaveable { mutableFloatStateOf(1f) }
    var hasUnsavedChanges by remember { mutableStateOf(false) }

    val discountTexts = remember {
        mutableStateMapOf<String, String>().apply {
            putAll(loadSavedSchemeDiscounts(context))
        }
    }

    val allItems = (priceListState as? UiState.Success)?.data.orEmpty()
    val allGroups = remember(allItems) {
        buildPriceListSheetGroups(allItems).map { it.categoryName }
    }

    LaunchedEffect(allGroups) {
        if (selectedGroup != "All Groups" && selectedGroup !in allGroups) {
            selectedGroup = "All Groups"
        }
    }

    val filteredItems = remember(allItems, searchQuery, selectedGroup) {
        val q = searchQuery.trim().lowercase(Locale.US)
        allItems.filter { item ->
            val catName = item.category.trim().ifBlank { "General Products" }
            val matchesGroup = selectedGroup == "All Groups" || catName.equals(selectedGroup, ignoreCase = true)
            val matchesSearch = q.isEmpty() ||
                item.productName.lowercase(Locale.US).contains(q) ||
                item.productGrade.lowercase(Locale.US).contains(q) ||
                item.packSize.lowercase(Locale.US).contains(q) ||
                catName.lowercase(Locale.US).contains(q) ||
                item.srNo.lowercase(Locale.US).contains(q)
            matchesGroup && matchesSearch
        }
    }

    val groupedSheet = remember(filteredItems) {
        buildPriceListSheetGroups(filteredItems)
    }

    fun discountKey(categoryName: String): String =
        categoryName.trim().lowercase(Locale.US)

    fun discountPercentFor(categoryName: String): Double =
        discountTexts[discountKey(categoryName)]?.toDoubleOrNull()?.coerceIn(0.0, 100.0) ?: 0.0

    fun buildShareText(): String = buildString {
        appendLine(companyProfile.displayCompanyName)
        appendLine("SCHEMES LIST (Derived from Price List)")
        appendLine()
        groupedSheet.forEach { group ->
            val disc = discountPercentFor(group.categoryName)
            appendLine("${group.categoryName} (${group.products.size} Products) — Discount: ${formatDecimalShort(disc)}%")
            group.products.forEach { block ->
                appendLine("  ${block.srLabel} ${block.productName}${block.productGrade.takeIf { it.isNotBlank() }?.let { " [$it]" }.orEmpty()}")
                block.packs.forEach { pack ->
                    val withGst = resolveDisplayWithGstRate(pack)
                    val schemeRate = computeSchemeRate(withGst, disc)
                    appendLine("     • ${pack.packSize}: With GST ${formatRupeePrice(withGst)} → Scheme ${formatRupeePrice(schemeRate)}")
                }
            }
            appendLine()
        }
    }.trim()

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag("schemes_screen"),
        containerColor = Color.White,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = Color.White,
                shadowElevation = 0.dp
            ) {
                Column(modifier = Modifier.statusBarsPadding()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("schemes_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(SchemesMagentaBg),
                            contentAlignment = Alignment.Center
                        ) {
                            ModuleIcon(
                                module = DashboardModule.SCHEMES,
                                tint = SchemesMagenta,
                                size = 19.dp
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.module_schemes),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF0F172A),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Button(
                            onClick = {
                                persistSchemeDiscounts(context, discountTexts.toMap())
                                hasUnsavedChanges = false
                                scope.launch {
                                    snackbarHostState.showSnackbar("Schemes discounts saved cleanly.")
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = SchemesMagenta),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier
                                .height(40.dp)
                                .testTag("schemes_save_button")
                        ) {
                            Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (hasUnsavedChanges) "Save *" else "Save",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 12.sp
                            )
                        }
                        IconButton(
                            onClick = {
                                discountTexts.clear()
                                persistSchemeDiscounts(context, emptyMap())
                                hasUnsavedChanges = false
                                scope.launch {
                                    snackbarHostState.showSnackbar("All group discounts reset to 0%.")
                                }
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("schemes_reset_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Reset discounts",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            enabled = groupedSheet.isNotEmpty(),
                            onClick = {
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "${companyProfile.displayCompanyName} Schemes")
                                    putExtra(Intent.EXTRA_TEXT, buildShareText())
                                }
                                runCatching {
                                    context.startActivity(Intent.createChooser(shareIntent, "Share Schemes"))
                                }
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("schemes_share_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = "Share schemes",
                                tint = SchemesMagenta
                            )
                        }
                    }

                    // Compact pure-white Search + Group Filter + Save / Reset / Share bar
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color.White,
                                border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                                modifier = Modifier
                                    .weight(1.25f)
                                    .height(36.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Search,
                                        contentDescription = null,
                                        tint = Color(0xFF64748B),
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Box(
                                        modifier = Modifier.weight(1f),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        if (searchQuery.isEmpty()) {
                                            Text(
                                                text = "Search product…",
                                                fontSize = 12.sp,
                                                color = Color(0xFF94A3B8),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        BasicTextField(
                                            value = searchQuery,
                                            onValueChange = { searchQuery = it },
                                            singleLine = true,
                                            textStyle = TextStyle(
                                                color = Color(0xFF0F172A),
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.SemiBold
                                            ),
                                            cursorBrush = SolidColor(SchemeGroupTeal),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("schemes_search_input")
                                        )
                                    }
                                }
                            }
                            Box(modifier = Modifier.weight(0.9f)) {
                                OutlinedButton(
                                    onClick = { showGroupMenu = true },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(36.dp)
                                        .testTag("schemes_group_dropdown")
                                ) {
                                    Text(
                                        text = selectedGroup,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF0F172A),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Icon(Icons.Rounded.ArrowDropDown, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                                DropdownMenu(
                                    expanded = showGroupMenu,
                                    onDismissRequest = { showGroupMenu = false }
                                ) {
                                    (listOf("All Groups") + allGroups).forEach { groupName ->
                                        val isSelected = groupName == selectedGroup
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = groupName,
                                                    fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                                                    color = if (isSelected) SchemesMagenta else MaterialTheme.colorScheme.onSurface
                                                )
                                            },
                                            trailingIcon = if (isSelected) {
                                                { Icon(Icons.Rounded.Check, contentDescription = null, tint = SchemesMagenta, modifier = Modifier.size(16.dp)) }
                                            } else null,
                                            onClick = {
                                                selectedGroup = groupName
                                                showGroupMenu = false
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            when (priceListState) {
                is UiState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = SchemesMagenta)
                    }
                }
                is UiState.Error -> {
                    Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Text(priceListState.message, color = BrandCrimson, fontWeight = FontWeight.SemiBold)
                    }
                }
                is UiState.Success -> {
                    if (groupedSheet.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.widthIn(max = 420.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(56.dp)
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(SchemesMagentaBg),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        ModuleIcon(DashboardModule.SCHEMES, tint = SchemesMagenta, size = 28.dp)
                                    }
                                    Text(
                                        text = if (allItems.isEmpty()) "No Price List Products Yet" else "No Matching Products",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        textAlign = TextAlign.Center
                                    )
                                    Text(
                                        text = if (allItems.isEmpty()) {
                                            "Schemes are automatically generated from your Price List. Upload or add products in Price List first."
                                        } else {
                                            "Try clearing your search or selecting All Groups."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                    if (allItems.isEmpty() && onOpenPriceList != null) {
                                        Button(
                                            onClick = onOpenPriceList,
                                            colors = ButtonDefaults.buttonColors(containerColor = BrandCrimson),
                                            modifier = Modifier.height(48.dp)
                                        ) {
                                            Text("Open Price List", fontWeight = FontWeight.Bold)
                                        }
                                    } else if (allItems.isNotEmpty()) {
                                        OutlinedButton(
                                            onClick = {
                                                searchQuery = ""
                                                selectedGroup = "All Groups"
                                            },
                                            modifier = Modifier.height(48.dp)
                                        ) {
                                            Text("Show All Groups", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        ScaledFormPaperViewport(
                            baseWidthDp = 436f,
                            fitWidthDp = 436f,
                            userZoom = sheetZoom,
                            minZoom = 0.85f,
                            maxZoom = 2.50f,
                            onZoomChange = { sheetZoom = it },
                            deskBackgroundColor = Color.White,
                            fillViewportHeight = true,
                            showOuterFormBorder = false,
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 920.dp)
                                .testTag("schemes_sheet_viewport")
                        ) { s, sdp, ssp ->
                            val borderW = (1.25f * s).coerceAtLeast(1.0f).dp
                            val outerBorderW = (1.5f * s).coerceAtLeast(1.15f).dp
                            val colSrW = sdp(32f)
                            val colPackW = sdp(56f)
                            val colWithGstW = sdp(74f)
                            val colSchemeW = sdp(96f)

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Color.White)
                                    .border(outerBorderW, SchemeTableBorder)
                                    .padding(horizontal = sdp(6f), vertical = sdp(6f)),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                // Complete Target-Sheet-style company letterhead inside closed box (same structure as Price List)
                                CompanyLetterheadHeader(
                                    scale = s,
                                    logoPathOverride = companyLogoPath,
                                    companyNameColor = SchemeCompanyRed,
                                    dividerColor = SchemeTableBorder
                                )

                                Spacer(modifier = Modifier.height(sdp(6f)))

                                // Group sections driven live from Price List — matching Price List visual structure, keeping only Schemes' 5 columns & discount input
                                groupedSheet.forEachIndexed { gIdx, group ->
                                    val key = discountKey(group.categoryName)
                                    val storedDisc = discountTexts[key].orEmpty()
                                    val rawDisc = if (storedDisc == "0" || storedDisc == "0.0") "" else storedDisc
                                    val discPct = storedDisc.toDoubleOrNull()?.coerceIn(0.0, 100.0) ?: 0.0

                                    // Clean white group title row matching Price List: Teal bold name left, count + inline DISCOUNT % input right
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = sdp(4f), bottom = sdp(4f), start = sdp(2f), end = sdp(2f)),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = group.categoryName,
                                                color = SchemeGroupTeal,
                                                fontSize = ssp(13.0f),
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                            val prodCount = group.products.size
                                            Text(
                                                text = "$prodCount ${if (prodCount == 1) "Product" else "Products"}",
                                                color = Color(0xFF475569),
                                                fontSize = ssp(9.8f),
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(sdp(4f))
                                        ) {
                                            Text(
                                                text = "DISCOUNT",
                                                color = SchemeGroupTeal,
                                                fontSize = ssp(8.0f),
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                            Surface(
                                                shape = RoundedCornerShape(sdp(4f)),
                                                color = Color.White,
                                                border = BorderStroke(borderW, SchemeTableBorder)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .width(sdp(38f))
                                                        .padding(horizontal = sdp(4f), vertical = sdp(2.5f)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    BasicTextField(
                                                        value = rawDisc,
                                                        onValueChange = { incoming ->
                                                            discountTexts[key] = sanitizeDiscountInput(incoming)
                                                            hasUnsavedChanges = true
                                                        },
                                                        singleLine = true,
                                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                                        textStyle = TextStyle(
                                                            color = SchemeTableBorder,
                                                            fontSize = ssp(9.2f),
                                                            fontWeight = FontWeight.ExtraBold,
                                                            textAlign = TextAlign.Center
                                                        ),
                                                        cursorBrush = SolidColor(SchemeGroupTeal),
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .testTag("scheme_discount_input_$gIdx")
                                                    )
                                                }
                                            }
                                            Text(
                                                text = "%",
                                                color = SchemeGroupTeal,
                                                fontSize = ssp(9.0f),
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                        }
                                    }

                                    // 5-Column Header — drawWithContent draws crisp black box lines ON TOP of #E6F7F5 mint background so NO line is EVER cut!
                                    val rightWidth = colPackW + colWithGstW + colSchemeW
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(IntrinsicSize.Min)
                                            .background(Color.White)
                                            .drawWithContent {
                                                drawContent()
                                                val stroke = borderW.toPx().coerceAtLeast(1.1f)
                                                val half = stroke / 2f
                                                val w = size.width
                                                val h = size.height
                                                drawLine(SchemeTableBorder, Offset(0f, half), Offset(w, half), stroke)
                                                drawLine(SchemeTableBorder, Offset(0f, h - half), Offset(w, h - half), stroke)
                                                drawLine(SchemeTableBorder, Offset(half, 0f), Offset(half, h), stroke)
                                                drawLine(SchemeTableBorder, Offset(w - half, 0f), Offset(w - half, h), stroke)
                                                val xSr = colSrW.toPx()
                                                val xRightStart = w - rightWidth.toPx()
                                                val xPack = xRightStart + colPackW.toPx()
                                                val xWithGst = xPack + colWithGstW.toPx()
                                                drawLine(SchemeTableBorder, Offset(xSr, 0f), Offset(xSr, h), stroke)
                                                drawLine(SchemeTableBorder, Offset(xRightStart, 0f), Offset(xRightStart, h), stroke)
                                                drawLine(SchemeTableBorder, Offset(xPack, 0f), Offset(xPack, h), stroke)
                                                drawLine(SchemeTableBorder, Offset(xWithGst, 0f), Offset(xWithGst, h), stroke)
                                            },
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        SchemeHeaderCell("Sr.\nNo.", colSrW, ssp, sdp, TextAlign.Center)
                                        SchemeHeaderCell("Product Name & Grade", null, ssp, sdp, TextAlign.Center, Modifier.weight(1f))
                                        SchemeHeaderCell("Packing Size", colPackW, ssp, sdp, TextAlign.Center)
                                        SchemeHeaderCell("With GST Rate", colWithGstW, ssp, sdp, TextAlign.Center)
                                        SchemeHeaderCell(
                                            "Scheme Rate (With GST)",
                                            colSchemeW,
                                            ssp,
                                            sdp,
                                            TextAlign.Center,
                                            Modifier.background(SchemeRateHeaderBg)
                                        )
                                    }

                                    // Product blocks — single-level IntrinsicSize.Min + drawWithContent bold black borders ON TOP of every cell (zero cut lines, fast!)
                                    group.products.forEach { block ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(IntrinsicSize.Min)
                                                .background(Color.White)
                                                .drawWithContent {
                                                    drawContent()
                                                    val stroke = borderW.toPx().coerceAtLeast(1.1f)
                                                    val half = stroke / 2f
                                                    val w = size.width
                                                    val h = size.height
                                                    val xSr = colSrW.toPx()
                                                    val xRightStart = w - rightWidth.toPx()
                                                    val xPack = xRightStart + colPackW.toPx()
                                                    val xWithGst = xPack + colWithGstW.toPx()
                                                    drawLine(SchemeTableBorder, Offset(half, 0f), Offset(half, h), stroke)
                                                    drawLine(SchemeTableBorder, Offset(w - half, 0f), Offset(w - half, h), stroke)
                                                    drawLine(SchemeTableBorder, Offset(0f, h - half), Offset(w, h - half), stroke)
                                                    drawLine(SchemeTableBorder, Offset(xSr, 0f), Offset(xSr, h), stroke)
                                                    drawLine(SchemeTableBorder, Offset(xRightStart, 0f), Offset(xRightStart, h), stroke)
                                                    drawLine(SchemeTableBorder, Offset(xPack, 0f), Offset(xPack, h), stroke)
                                                    drawLine(SchemeTableBorder, Offset(xWithGst, 0f), Offset(xWithGst, h), stroke)
                                                },
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .width(colSrW)
                                                    .fillMaxHeight()
                                                    .padding(horizontal = sdp(2f), vertical = sdp(4f)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = block.srLabel,
                                                    color = SchemeTableBorder,
                                                    fontSize = ssp(8.8f),
                                                    fontWeight = FontWeight.ExtraBold,
                                                    textAlign = TextAlign.Center,
                                                    maxLines = 2
                                                )
                                            }

                                            Column(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxHeight()
                                                    .padding(horizontal = sdp(4f), vertical = sdp(5f)),
                                                verticalArrangement = Arrangement.spacedBy(sdp(1f), Alignment.CenterVertically),
                                                horizontalAlignment = Alignment.CenterHorizontally
                                            ) {
                                                Text(
                                                    text = block.productName,
                                                    color = SchemeBrandAmber,
                                                    fontSize = ssp(8.8f),
                                                    fontWeight = FontWeight.ExtraBold,
                                                    textAlign = TextAlign.Center,
                                                    lineHeight = ssp(10.5f)
                                                )
                                                if (block.productGrade.isNotBlank()) {
                                                    Text(
                                                        text = block.productGrade,
                                                        color = SchemeGradeBlue,
                                                        fontSize = ssp(8.6f),
                                                        fontWeight = FontWeight.Bold,
                                                        textAlign = TextAlign.Center,
                                                        lineHeight = ssp(10.2f)
                                                    )
                                                }
                                            }

                                            Column(
                                                modifier = Modifier
                                                    .width(rightWidth)
                                                    .fillMaxHeight(),
                                                verticalArrangement = Arrangement.Center
                                            ) {
                                                block.packs.forEachIndexed { packIdx, pack ->
                                                    val withGst = resolveDisplayWithGstRate(pack)
                                                    val schemeRate = computeSchemeRate(withGst, discPct)
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .drawWithContent {
                                                                drawContent()
                                                                if (packIdx > 0) {
                                                                    val innerStroke = (0.8f * s).coerceAtLeast(0.75f).dp.toPx()
                                                                    drawLine(SchemePackDivider, Offset(0f, innerStroke / 2f), Offset(size.width, innerStroke / 2f), innerStroke)
                                                                }
                                                            }
                                                            .testTag("scheme_item_${pack.id}"),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        SchemePackCell(
                                                            text = pack.packSize.ifBlank { "—" },
                                                            width = colPackW,
                                                            ssp = ssp,
                                                            sdp = sdp,
                                                            textColor = SchemeTableBorder,
                                                            fontWeight = FontWeight.Bold
                                                        )
                                                        SchemePackCell(
                                                            text = formatRupeePrice(withGst),
                                                            width = colWithGstW,
                                                            ssp = ssp,
                                                            sdp = sdp,
                                                            textColor = SchemeTableBorder,
                                                            fontWeight = FontWeight.Bold
                                                        )
                                                        Box(
                                                            modifier = Modifier
                                                                .width(colSchemeW)
                                                                .padding(horizontal = sdp(3f), vertical = sdp(6f)),
                                                            contentAlignment = Alignment.Center
                                                        ) {
                                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                                Text(
                                                                    text = formatRupeePrice(schemeRate),
                                                                    fontSize = ssp(8.8f),
                                                                    fontWeight = FontWeight.ExtraBold,
                                                                    color = SchemeRateText,
                                                                    textAlign = TextAlign.Center,
                                                                    maxLines = 1,
                                                                    softWrap = false,
                                                                    modifier = Modifier.fillMaxWidth()
                                                                )
                                                                if (discPct > 0.0) {
                                                                    Text(
                                                                        text = "Discount: -${formatDecimalShort(discPct)}%",
                                                                        color = BrandCrimsonDark,
                                                                        fontSize = ssp(7.0f),
                                                                        fontWeight = FontWeight.Bold,
                                                                        textAlign = TextAlign.Center
                                                                    )
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(sdp(12f)))
                                }

                                // Signatures footer inside complete outer sheet border
                                Spacer(modifier = Modifier.height(sdp(24f)))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = sdp(10f), vertical = sdp(8f)),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    SchemeSignatureBlock("SALES MANAGER SIGNATURE", borderW, sdp, ssp)
                                    SchemeSignatureBlock("AUTHORIZED SIGNATORY", borderW, sdp, ssp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SchemeHeaderCell(
    text: String,
    width: Dp?,
    ssp: (Float) -> TextUnit,
    sdp: (Float) -> Dp,
    align: TextAlign,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .then(if (width != null) Modifier.width(width) else Modifier)
            .fillMaxHeight()
            .padding(horizontal = sdp(2.5f), vertical = sdp(5.5f)),
        contentAlignment = when (align) {
            TextAlign.Start -> Alignment.CenterStart
            TextAlign.End -> Alignment.CenterEnd
            else -> Alignment.Center
        }
    ) {
        Text(
            text = text,
            fontSize = ssp(8.1f),
            lineHeight = ssp(9.8f),
            fontWeight = FontWeight.Bold,
            color = SchemeTableBorder,
            textAlign = align,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun SchemePackCell(
    text: String,
    width: Dp,
    ssp: (Float) -> TextUnit,
    sdp: (Float) -> Dp,
    textColor: Color,
    fontWeight: FontWeight
) {
    Box(
        modifier = Modifier
            .width(width)
            .padding(horizontal = sdp(2.5f), vertical = sdp(6f)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontSize = ssp(8.4f),
            fontWeight = fontWeight,
            color = textColor,
            textAlign = TextAlign.Center,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun SchemeSignatureBlock(
    label: String,
    borderW: Dp,
    sdp: (Float) -> Dp,
    ssp: (Float) -> TextUnit
) {
    Column(
        modifier = Modifier.width(sdp(152f)),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        HorizontalDivider(thickness = borderW, color = SchemeTableBorder)
        Spacer(modifier = Modifier.height(sdp(3f)))
        Text(
            text = label,
            color = Color(0xFF334155),
            fontSize = ssp(7.4f),
            fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center
        )
    }
}
