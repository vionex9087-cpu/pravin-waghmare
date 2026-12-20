package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.DealerFormRecord
import com.example.data.FormDropdownCatalogs
import com.example.data.IndependentLocationPinRecord
import com.example.data.IndiaLocationCatalog
import com.example.data.OperationsAccessHelper
import com.example.data.UserProfile
import com.example.ui.components.LocationSearchPickerDialog
import com.example.ui.components.rememberUniversalFilePicker
import com.example.ui.icons.LocationOn
import com.example.ui.icons.MyLocation
import com.example.ui.icons.PhotoCamera
import com.example.ui.icons.PinDrop
import com.example.ui.theme.BrandCrimson
import com.example.ui.theme.CollectionsEmerald
import com.example.ui.theme.LocationOrange
import com.example.ui.theme.LogoutRed
import com.example.ui.theme.TargetBlue
import com.example.ui.viewmodel.UiState
import com.example.util.LocationCaptureHelper
import com.example.util.PhotoStorageHelper
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun LocationMappingScreen(
    userProfile: UserProfile,
    pins: List<IndependentLocationPinRecord>,
    dealersState: UiState<List<DealerFormRecord>>,
    onBack: () -> Unit,
    onSavePin: (IndependentLocationPinRecord, (Result<IndependentLocationPinRecord>) -> Unit) -> Unit,
    onDeletePin: (String, (Result<Unit>) -> Unit) -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val existingDealers = (dealersState as? UiState.Success)?.data.orEmpty()

    // Read-only match check against dealer_forms; NEVER edits/creates dealer forms
    fun dealerFormExistsForPin(pin: IndependentLocationPinRecord): Boolean {
        val normShop = OperationsAccessHelper.normalizeNameForMatch(pin.shopName)
        val normMob = pin.mobileNumber.filter { it.isDigit() }.takeLast(10)
        return existingDealers.any { d ->
            val dName = OperationsAccessHelper.normalizeNameForMatch(d.firmName)
            val dMob = d.contact.filter { it.isDigit() }.takeLast(10)
            (normShop.isNotEmpty() && dName == normShop) ||
                (normMob.length >= 10 && dMob == normMob)
        }
    }

    var searchQuery by remember { mutableStateOf("") }
    var selectedVillage by remember { mutableStateOf("ALL") }
    var showAddPinDialog by remember { mutableStateOf(false) }
    var editingPin by remember { mutableStateOf<IndependentLocationPinRecord?>(null) }
    var deleteConfirmPin by remember { mutableStateOf<IndependentLocationPinRecord?>(null) }
    var showEnableGpsDialog by remember { mutableStateOf(false) }

    // Add Dealer pin form state
    var formShopName by remember { mutableStateOf("") }
    var formProprietor by remember { mutableStateOf("") }
    var formLicenseGstNo by remember { mutableStateOf("") }
    var formMobile by remember { mutableStateOf("") }
    val formExtraMobiles = remember { mutableStateListOf<String>() }
    var formResponsibleName by remember { mutableStateOf("") }
    var formResponsibleMobile by remember { mutableStateOf("") }
    var formEmployeeName by remember { mutableStateOf("") }
    var formEmployeeMobile by remember { mutableStateOf("") }
    var formIsSubBranch by remember { mutableStateOf(false) }
    var formMainDealerName by remember { mutableStateOf("") }
    var formCountry by remember { mutableStateOf("India") }
    var formState by remember { mutableStateOf("Maharashtra") }
    var formDistrict by remember { mutableStateOf("") }
    var formTaluka by remember { mutableStateOf("") }
    var formVillage by remember { mutableStateOf("") }
    var formPinCode by remember { mutableStateOf("") }
    var formNotes by remember { mutableStateOf("") }
    var formPhotoPath by remember { mutableStateOf("") }
    var formLat by remember { mutableStateOf(0.0) }
    var formLng by remember { mutableStateOf(0.0) }
    var formAccuracy by remember { mutableStateOf(0f) }
    var isCapturingGps by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var showShopNameError by remember { mutableStateOf(false) }

    // Dropdown picker states inside Add Dealer form
    var showMainDealerPicker by remember { mutableStateOf(false) }
    var showStatePicker by remember { mutableStateOf(false) }
    var showDistrictPicker by remember { mutableStateOf(false) }
    var showTalukaPicker by remember { mutableStateOf(false) }

    fun resetAddDealerForm() {
        editingPin = null
        formShopName = ""
        formProprietor = ""
        formLicenseGstNo = ""
        formMobile = ""
        formExtraMobiles.clear()
        formResponsibleName = ""
        formResponsibleMobile = ""
        formEmployeeName = ""
        formEmployeeMobile = ""
        formIsSubBranch = false
        formMainDealerName = ""
        formCountry = "India"
        formState = "Maharashtra"
        formDistrict = ""
        formTaluka = ""
        formVillage = ""
        formPinCode = ""
        formNotes = ""
        formPhotoPath = ""
        formLat = 0.0
        formLng = 0.0
        formAccuracy = 0f
        showShopNameError = false
    }

    fun openEditPin(pin: IndependentLocationPinRecord) {
        editingPin = pin
        formShopName = pin.shopName
        formProprietor = pin.proprietorName
        formLicenseGstNo = pin.licenseGstNo
        formMobile = pin.mobileNumber
        formExtraMobiles.clear()
        if (pin.extraMobileNumbers.isNotBlank()) {
            formExtraMobiles.addAll(pin.extraMobileNumbers.split(",").map { it.trim() }.filter { it.isNotEmpty() })
        }
        formResponsibleName = pin.responsibleName
        formResponsibleMobile = pin.responsibleMobile
        formEmployeeName = pin.employeeName
        formEmployeeMobile = pin.employeeMobile
        formIsSubBranch = pin.isSubBranch
        formMainDealerName = pin.mainDealerName
        formCountry = pin.country.ifBlank { "India" }
        formState = pin.state.ifBlank { "Maharashtra" }
        formDistrict = pin.district
        formTaluka = pin.taluka
        formVillage = pin.village
        formPinCode = pin.pinCode
        formNotes = pin.notes
        formPhotoPath = pin.photoPath
        formLat = pin.latitude
        formLng = pin.longitude
        formAccuracy = pin.accuracyMeters
        showShopNameError = false
        showAddPinDialog = true
    }

    val dealerPhotoPicker = rememberUniversalFilePicker(
        title = "Dealer Shop Photo",
        subtitle = "Capture via Camera or select a shop photo from Gallery / Files.",
        currentPhotoPath = formPhotoPath,
        onRemovePhoto = { formPhotoPath = "" }
    ) { uri ->
        scope.launch {
            runCatching {
                PhotoStorageHelper.savePickedPhoto(context, uri, "loc_pin")
            }.onSuccess { savedPath ->
                formPhotoPath = savedPath
            }.onFailure {
                snackbarHostState.showSnackbar("Could not attach photo")
            }
        }
    }

    fun captureGpsForPin() {
        if (!LocationCaptureHelper.isLocationEnabled(context)) {
            showEnableGpsDialog = true
            return
        }
        isCapturingGps = true
        scope.launch {
            val res = LocationCaptureHelper.captureCurrentLocation(context)
            isCapturingGps = false
            res.onSuccess { gps ->
                formLat = gps.latitude
                formLng = gps.longitude
                formAccuracy = gps.accuracyMeters
                if (gps.country.isNotBlank()) formCountry = gps.country
                if (gps.state.isNotBlank()) formState = gps.state
                if (gps.district.isNotBlank()) formDistrict = gps.district
                if (gps.taluka.isNotBlank()) formTaluka = gps.taluka
                if (gps.village.isNotBlank()) formVillage = gps.village
                if (gps.pinCode.isNotBlank()) formPinCode = gps.pinCode
                if (formVillage.isBlank() && gps.addressHint.isNotBlank()) {
                    val parts = gps.addressHint.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                    if (parts.isNotEmpty() && formVillage.isBlank()) formVillage = parts.first()
                    if (parts.size >= 2 && formDistrict.isBlank()) formDistrict = parts[1]
                }
            }.onFailure { err ->
                snackbarHostState.showSnackbar(err.localizedMessage ?: "Failed to detect GPS")
            }
        }
    }

    val gpsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants.values.any { it }) {
            captureGpsForPin()
        } else {
            scope.launch { snackbarHostState.showSnackbar("Location permission is required to pin shops.") }
        }
    }

    val villages = remember(pins) {
        listOf("ALL") + pins.mapNotNull { it.village.trim().takeIf { v -> v.isNotEmpty() } }.distinct().sorted()
    }

    val filteredPins = remember(pins, searchQuery, selectedVillage) {
        val q = searchQuery.trim().lowercase(Locale.ROOT)
        pins.filter { p ->
            val vOk = selectedVillage == "ALL" || p.village.trim().equals(selectedVillage, ignoreCase = true)
            val qOk = q.isEmpty() ||
                p.shopName.lowercase(Locale.ROOT).contains(q) ||
                p.village.lowercase(Locale.ROOT).contains(q) ||
                p.taluka.lowercase(Locale.ROOT).contains(q) ||
                p.mobileNumber.contains(q) ||
                p.capturedByName.lowercase(Locale.ROOT).contains(q)
            vOk && qOk
        }
    }

    if (showEnableGpsDialog) {
        AlertDialog(
            onDismissRequest = { showEnableGpsDialog = false },
            title = { Text("Turn On Location / GPS", fontWeight = FontWeight.Bold) },
            text = { Text("Enable device GPS in Phone Settings to capture live shop coordinates.") },
            confirmButton = {
                Button(
                    onClick = {
                        showEnableGpsDialog = false
                        runCatching { context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BrandCrimson)
                ) { Text("Open Settings") }
            },
            dismissButton = { TextButton(onClick = { showEnableGpsDialog = false }) { Text("Cancel") } }
        )
    }

    deleteConfirmPin?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteConfirmPin = null },
            title = { Text("Delete Location Pin?", fontWeight = FontWeight.ExtraBold, color = LogoutRed) },
            text = { Text("Are you sure you want to delete the pinned location for \"${target.shopName}\"?") },
            confirmButton = {
                Button(
                    onClick = {
                        val idToDelete = target.id
                        deleteConfirmPin = null
                        onDeletePin(idToDelete) { res ->
                            scope.launch {
                                snackbarHostState.showSnackbar(
                                    if (res.isSuccess) "Location deleted" else "Delete failed"
                                )
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = LogoutRed),
                    modifier = Modifier.testTag("loc_confirm_delete_button")
                ) { Text("Delete", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { deleteConfirmPin = null }) { Text("Cancel", fontWeight = FontWeight.Bold) }
            }
        )
    }

    if (showAddPinDialog) {
        val addDealerBlue = Color(0xFF2563EB)
        val mainDealerOptions = remember(existingDealers, pins) {
            (existingDealers.map { it.firmName.trim() } + pins.map { it.shopName.trim() })
                .filter { it.isNotBlank() }
                .distinctBy { it.lowercase(Locale.ROOT) }
                .sorted()
        }
        val stateOptions = remember {
            FormDropdownCatalogs.states.filterNot { it.equals("Other", ignoreCase = true) }
        }
        val districtOptions = remember(formState) {
            IndiaLocationCatalog.districtsFor(formState)
        }
        val talukaOptions = remember(formDistrict) {
            IndiaLocationCatalog.tehsilsFor(formDistrict)
        }
        val compactShape = RoundedCornerShape(12.dp)
        val photoBitmap = remember(formPhotoPath) {
            PhotoStorageHelper.decodeScaledBitmap(formPhotoPath, 256)
        }

        fun submitAddDealer() {
            if (formShopName.isBlank()) {
                showShopNameError = true
                scope.launch { snackbarHostState.showSnackbar("Dealer Full Name * (Required)") }
                return
            }
            if (formIsSubBranch && formMainDealerName.isBlank()) {
                scope.launch { snackbarHostState.showSnackbar("Select Main Dealer for Sub-Branch") }
                return
            }
            val existing = editingPin
            isSaving = true
            onSavePin(
                (existing ?: IndependentLocationPinRecord()).copy(
                    id = existing?.id.orEmpty(),
                    userId = existing?.userId.orEmpty(),
                    shopName = formShopName.trim(),
                    proprietorName = formProprietor.trim(),
                    licenseGstNo = formLicenseGstNo.trim().uppercase(),
                    mobileNumber = formMobile.trim(),
                    extraMobileNumbers = formExtraMobiles.map { it.trim() }.filter { it.isNotEmpty() }.joinToString(", "),
                    responsibleName = formResponsibleName.trim(),
                    responsibleMobile = formResponsibleMobile.trim(),
                    employeeName = formEmployeeName.trim(),
                    employeeMobile = formEmployeeMobile.trim(),
                    isSubBranch = formIsSubBranch,
                    mainDealerName = if (formIsSubBranch) formMainDealerName.trim() else "",
                    country = formCountry.trim().ifBlank { "India" },
                    state = formState.trim().ifBlank { "Maharashtra" },
                    district = formDistrict.trim(),
                    taluka = formTaluka.trim(),
                    village = formVillage.trim(),
                    pinCode = formPinCode.trim(),
                    notes = formNotes.trim(),
                    photoPath = formPhotoPath,
                    latitude = formLat,
                    longitude = formLng,
                    accuracyMeters = formAccuracy,
                    capturedByName = existing?.capturedByName?.ifBlank { userProfile.fullName } ?: userProfile.fullName,
                    capturedByDesignation = existing?.capturedByDesignation?.ifBlank { userProfile.role } ?: userProfile.role
                )
            ) { res ->
                isSaving = false
                res.onSuccess {
                    showAddPinDialog = false
                    resetAddDealerForm()
                    scope.launch {
                        snackbarHostState.showSnackbar(
                            if (existing != null) "Dealer location updated" else "Dealer location saved"
                        )
                    }
                }.onFailure { err ->
                    scope.launch { snackbarHostState.showSnackbar(err.localizedMessage ?: "Failed to save dealer location") }
                }
            }
        }

        Dialog(
            onDismissRequest = { if (!isSaving) showAddPinDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .imePadding(),
                color = MaterialTheme.colorScheme.background
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Header Bar matching "← Add Dealer   Cancel   [Save]"
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shadowElevation = 2.dp
                    ) {
                        Column(modifier = Modifier.statusBarsPadding()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(58.dp)
                                    .padding(horizontal = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = { if (!isSaving) showAddPinDialog = false },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                        contentDescription = stringResource(R.string.cd_back)
                                    )
                                }
                                Text(
                                    text = if (editingPin != null) "Edit Dealer Location" else "Add Dealer",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(
                                    onClick = { if (!isSaving) showAddPinDialog = false },
                                    enabled = !isSaving,
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Text(
                                        text = "Cancel",
                                        color = LogoutRed,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Spacer(modifier = Modifier.width(4.dp))
                                Button(
                                    onClick = { submitAddDealer() },
                                    enabled = !isSaving,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = addDealerBlue),
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                                    modifier = Modifier
                                        .height(40.dp)
                                        .testTag("loc_save_pin_button")
                                ) {
                                    Text("Save", fontWeight = FontWeight.ExtraBold, color = Color.White)
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }

                    // Form Body
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .navigationBarsPadding()
                            .padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Top Row: Camera Avatar Button + Dealer Name / Proprietor / License-GST
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                onClick = { dealerPhotoPicker.open() },
                                shape = CircleShape,
                                color = Color(0xFFEDE9FE),
                                border = BorderStroke(1.5.dp, Color(0xFF8B5CF6)),
                                modifier = Modifier
                                    .size(58.dp)
                                    .testTag("loc_photo_button")
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                    if (photoBitmap != null) {
                                        Image(
                                            bitmap = photoBitmap.asImageBitmap(),
                                            contentDescription = "Dealer Shop Photo",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .clip(CircleShape)
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Outlined.PhotoCamera,
                                            contentDescription = "Upload Shop Photo",
                                            tint = Color(0xFF5B21B6),
                                            modifier = Modifier.size(26.dp)
                                        )
                                    }
                                }
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = formShopName,
                                    onValueChange = {
                                        formShopName = it
                                        if (it.isNotBlank()) showShopNameError = false
                                    },
                                    placeholder = {
                                        Text(
                                            text = if (showShopNameError) "Dealer Full Name * (Required)" else "Dealer / Krushi Seva Kendra Name *",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (showShopNameError) LogoutRed else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    },
                                    isError = showShopNameError && formShopName.isBlank(),
                                    singleLine = true,
                                    shape = compactShape,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = Color.White,
                                        unfocusedContainerColor = Color.White,
                                        errorBorderColor = LogoutRed
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("loc_shop_name_input")
                                )
                                OutlinedTextField(
                                    value = formProprietor,
                                    onValueChange = { formProprietor = it },
                                    placeholder = { Text("Proprietor Name", fontSize = 13.sp) },
                                    singleLine = true,
                                    shape = compactShape,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = Color.White,
                                        unfocusedContainerColor = Color.White
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = formLicenseGstNo,
                                    onValueChange = { formLicenseGstNo = it.uppercase() },
                                    placeholder = { Text("License / GST No. (Optional)", fontSize = 13.sp) },
                                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                                    singleLine = true,
                                    shape = compactShape,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = Color.White,
                                        unfocusedContainerColor = Color.White
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        // Primary Mobile + "+ Add Number"
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = formMobile,
                                onValueChange = { formMobile = it.filter { c -> c.isDigit() }.take(10) },
                                placeholder = { Text("Mobile", fontSize = 13.sp) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                singleLine = true,
                                shape = compactShape,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = Color.White,
                                    unfocusedContainerColor = Color.White
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("loc_mobile_input")
                            )
                            OutlinedButton(
                                onClick = {
                                    if (formExtraMobiles.size < 3) {
                                        formExtraMobiles.add("")
                                    }
                                },
                                enabled = formExtraMobiles.size < 3,
                                shape = compactShape,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .height(50.dp)
                                    .testTag("loc_add_number_button")
                            ) {
                                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp), tint = addDealerBlue)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Add Number", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = addDealerBlue)
                            }
                        }

                        formExtraMobiles.forEachIndexed { idx, extraNum ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = extraNum,
                                    onValueChange = { txt -> formExtraMobiles[idx] = txt.filter { c -> c.isDigit() }.take(10) },
                                    placeholder = { Text("Extra Mobile ${idx + 2}", fontSize = 13.sp) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                    singleLine = true,
                                    shape = compactShape,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = Color.White,
                                        unfocusedContainerColor = Color.White
                                    ),
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = { formExtraMobiles.removeAt(idx) }) {
                                    Icon(Icons.Outlined.Close, contentDescription = "Remove Number", tint = LogoutRed)
                                }
                            }
                        }

                        // RESPONSIBLE PERSON & EMPLOYEE (2x2 Grid)
                        Text(
                            text = "RESPONSIBLE PERSON & EMPLOYEE",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = formResponsibleName,
                                onValueChange = { formResponsibleName = it },
                                placeholder = { Text("Responsible Name", fontSize = 13.sp) },
                                singleLine = true,
                                shape = compactShape,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = Color.White,
                                    unfocusedContainerColor = Color.White
                                ),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = formResponsibleMobile,
                                onValueChange = { formResponsibleMobile = it.filter { c -> c.isDigit() }.take(10) },
                                placeholder = { Text("Mobile", fontSize = 13.sp) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                singleLine = true,
                                shape = compactShape,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = Color.White,
                                    unfocusedContainerColor = Color.White
                                ),
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = formEmployeeName,
                                onValueChange = { formEmployeeName = it },
                                placeholder = { Text("Employee Name", fontSize = 13.sp) },
                                singleLine = true,
                                shape = compactShape,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = Color.White,
                                    unfocusedContainerColor = Color.White
                                ),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = formEmployeeMobile,
                                onValueChange = { formEmployeeMobile = it.filter { c -> c.isDigit() }.take(10) },
                                placeholder = { Text("Mobile", fontSize = 13.sp) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                singleLine = true,
                                shape = compactShape,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = Color.White,
                                    unfocusedContainerColor = Color.White
                                ),
                                modifier = Modifier.weight(1f)
                            )
                        }

                        // + Add Other Branch (Sub-Branch of Main Dealer) Card
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (formIsSubBranch) addDealerBlue.copy(alpha = 0.08f) else Color.White,
                            border = BorderStroke(
                                1.dp,
                                if (formIsSubBranch) addDealerBlue.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant
                            )
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { formIsSubBranch = !formIsSubBranch },
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "+ Add Other Branch (Sub-Branch of Main Dealer)",
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (formIsSubBranch) addDealerBlue else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Switch(
                                        checked = formIsSubBranch,
                                        onCheckedChange = { formIsSubBranch = it },
                                        modifier = Modifier.testTag("loc_sub_branch_switch")
                                    )
                                }

                                if (formIsSubBranch) {
                                    Surface(
                                        onClick = { showMainDealerPicker = true },
                                        shape = compactShape,
                                        color = Color.White,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("loc_main_dealer_picker")
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = formMainDealerName.ifBlank { "Select Main Dealer" },
                                                fontSize = 13.5.sp,
                                                fontWeight = if (formMainDealerName.isBlank()) FontWeight.Medium else FontWeight.Bold,
                                                color = if (formMainDealerName.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Icon(
                                                imageVector = Icons.Outlined.KeyboardArrowDown,
                                                contentDescription = "Select Main Dealer",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // ADDRESS Header + GPS Auto-Fill Icon Button
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "ADDRESS",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                when {
                                    isCapturingGps -> {
                                        Text(
                                            text = "Detecting GPS...",
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = addDealerBlue
                                        )
                                    }
                                    formLat != 0.0 || formLng != 0.0 -> {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = CollectionsEmerald.copy(alpha = 0.14f)
                                        ) {
                                            Text(
                                                text = String.format(Locale.US, "GPS %.4f, %.4f", formLat, formLng),
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = CollectionsEmerald,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                    else -> {
                                        Text(
                                            text = "Tap GPS icon to auto-fill",
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("loc_capture_gps_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    onClick = {
                                        if (!isCapturingGps) {
                                            if (LocationCaptureHelper.hasLocationPermission(context)) {
                                                captureGpsForPin()
                                            } else {
                                                gpsPermissionLauncher.launch(LocationCaptureHelper.LOCATION_PERMISSIONS)
                                            }
                                        }
                                    },
                                    shape = CircleShape,
                                    color = addDealerBlue,
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                        if (isCapturingGps) {
                                            CircularProgressIndicator(
                                                color = Color.White,
                                                strokeWidth = 2.2.dp,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Outlined.MyLocation,
                                                contentDescription = "Auto-fill GPS Address",
                                                tint = Color.White,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Address 2x3 Grid: Country | State, District | Taluka, Village | PIN Code
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = formCountry,
                                onValueChange = { formCountry = it },
                                placeholder = { Text("Country", fontSize = 13.sp) },
                                singleLine = true,
                                shape = compactShape,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = Color.White,
                                    unfocusedContainerColor = Color.White
                                ),
                                modifier = Modifier.weight(1f)
                            )
                            AddressPickerBox(
                                value = formState,
                                placeholder = "State",
                                onClick = { showStatePicker = true },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AddressPickerBox(
                                value = formDistrict,
                                placeholder = "District",
                                onClick = { showDistrictPicker = true },
                                modifier = Modifier.weight(1f)
                            )
                            AddressPickerBox(
                                value = formTaluka,
                                placeholder = "Taluka",
                                onClick = { showTalukaPicker = true },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = formVillage,
                                onValueChange = { formVillage = it },
                                placeholder = { Text("Village", fontSize = 13.sp) },
                                singleLine = true,
                                shape = compactShape,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = Color.White,
                                    unfocusedContainerColor = Color.White
                                ),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = formPinCode,
                                onValueChange = { formPinCode = it.filter { c -> c.isDigit() }.take(6) },
                                placeholder = { Text("PIN Code", fontSize = 13.sp) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                shape = compactShape,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = Color.White,
                                    unfocusedContainerColor = Color.White
                                ),
                                modifier = Modifier.weight(1f)
                            )
                        }

                        OutlinedTextField(
                            value = formNotes,
                            onValueChange = { formNotes = it },
                            placeholder = { Text("Visit / Shop Notes (Optional)", fontSize = 13.sp) },
                            singleLine = true,
                            shape = compactShape,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = Color.White,
                                unfocusedContainerColor = Color.White
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        if (showMainDealerPicker) {
            LocationSearchPickerDialog(
                title = "Select Main Dealer",
                currentValue = formMainDealerName,
                options = mainDealerOptions,
                onSelect = {
                    formMainDealerName = it
                    showMainDealerPicker = false
                },
                onDismiss = { showMainDealerPicker = false }
            )
        }
        if (showStatePicker) {
            LocationSearchPickerDialog(
                title = "Select State",
                currentValue = formState,
                options = stateOptions,
                onSelect = { selected ->
                    formState = FormDropdownCatalogs.toEnglishState(selected).ifBlank { selected }
                    showStatePicker = false
                },
                onDismiss = { showStatePicker = false }
            )
        }
        if (showDistrictPicker) {
            LocationSearchPickerDialog(
                title = "Select District",
                currentValue = formDistrict,
                options = districtOptions,
                onSelect = { selected ->
                    formDistrict = selected
                    showDistrictPicker = false
                },
                onDismiss = { showDistrictPicker = false }
            )
        }
        if (showTalukaPicker) {
            LocationSearchPickerDialog(
                title = "Select Taluka",
                currentValue = formTaluka,
                options = talukaOptions,
                onSelect = { selected ->
                    formTaluka = selected
                    showTalukaPicker = false
                },
                onDismiss = { showTalukaPicker = false }
            )
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 1.dp) {
                Column(modifier = Modifier.statusBarsPadding()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(58.dp)
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("loc_back_button")) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.loc_screen_title),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "${filteredPins.size} Shops Mapped (Independent from Dealer Form)",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    ) { innerPadding ->
        val infiniteTransition = rememberInfiniteTransition(label = "pin_cta_pulse")
        val ctaScale by infiniteTransition.animateFloat(
            initialValue = 1.0f,
            targetValue = 1.022f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1050, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "pin_cta_scale"
        )
        val pinBounceY by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = -5f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 850, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "pin_icon_bounce"
        )
        val glowAlpha by infiniteTransition.animateFloat(
            initialValue = 0.20f,
            targetValue = 0.45f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1050, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "pin_cta_glow"
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Prominent animated Pin Shop Location button at the top
            Surface(
                onClick = { showAddPinDialog = true },
                shape = RoundedCornerShape(14.dp),
                color = LocationOrange,
                shadowElevation = 4.dp,
                border = BorderStroke(1.5.dp, Color.White.copy(alpha = glowAlpha)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                    .height(50.dp)
                    .graphicsLayer {
                        scaleX = ctaScale
                        scaleY = ctaScale
                    }
                    .testTag("loc_add_fab")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PinDrop,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier
                            .size(22.dp)
                            .graphicsLayer { translationY = pinBounceY }
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.loc_add_shop),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        maxLines = 1
                    )
                }
            }

            if (filteredPins.isNotEmpty()) {
                CoordinateRadarPlotCard(
                    points = filteredPins.map { Triple(it.latitude, it.longitude, it.shopName) },
                    pinColor = LocationOrange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 8.dp)
                )
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                placeholder = { Text("Search shop, village, taluka, officer") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp)
            )

            LazyRow(
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(villages) { v ->
                    FilterChip(
                        selected = selectedVillage == v,
                        onClick = { selectedVillage = v },
                        label = { Text(v, fontSize = 11.5.sp, fontWeight = FontWeight.Bold) }
                    )
                }
            }

            if (filteredPins.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                        Icon(Icons.Rounded.PinDrop, contentDescription = null, tint = LocationOrange, modifier = Modifier.size(44.dp))
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(stringResource(R.string.loc_empty_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(stringResource(R.string.loc_empty_subtitle), fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    itemsIndexed(items = filteredPins, key = { _, item -> item.id }) { idx, pin ->
                        val hasDealerForm = dealerFormExistsForPin(pin)
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = LocationOrange.copy(alpha = 0.14f),
                                        border = BorderStroke(1.dp, LocationOrange.copy(alpha = 0.35f)),
                                        modifier = Modifier.testTag("loc_pin_sr_${idx + 1}")
                                    ) {
                                        Text(
                                            text = "${idx + 1}",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = LocationOrange,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Icon(Icons.Outlined.LocationOn, contentDescription = null, tint = LocationOrange, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = pin.shopName,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 14.5.sp,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        val locMeta = listOfNotNull(
                                            pin.village.takeIf { it.isNotBlank() },
                                            pin.taluka.takeIf { it.isNotBlank() },
                                            pin.district.takeIf { it.isNotBlank() },
                                            pin.pinCode.takeIf { it.isNotBlank() }
                                        ).joinToString(" • ")
                                        if (locMeta.isNotEmpty()) {
                                            Text(
                                                text = locMeta,
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (pin.isSubBranch && pin.mainDealerName.isNotBlank()) {
                                            Text(
                                                text = "Sub-Branch of ${pin.mainDealerName}",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = TargetBlue,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    if (userProfile.isAdmin || pin.userId == userProfile.loggedInUserId) {
                                        IconButton(
                                            onClick = { openEditPin(pin) },
                                            modifier = Modifier.testTag("loc_edit_pin_${pin.id}")
                                        ) {
                                            Icon(Icons.Outlined.Edit, contentDescription = "Edit Location Pin", tint = TargetBlue)
                                        }
                                        IconButton(
                                            onClick = { deleteConfirmPin = pin },
                                            modifier = Modifier.testTag("loc_delete_pin_${pin.id}")
                                        ) {
                                            Icon(Icons.Outlined.Delete, contentDescription = "Delete Pin", tint = LogoutRed)
                                        }
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = if (pin.latitude != 0.0 || pin.longitude != 0.0) {
                                            String.format(Locale.US, "%.4f, %.4f", pin.latitude, pin.longitude)
                                        } else {
                                            "GPS not pinned"
                                        },
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (pin.latitude != 0.0 || pin.longitude != 0.0) TargetBlue else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (hasDealerForm) {
                                        Surface(shape = RoundedCornerShape(6.dp), color = CollectionsEmerald.copy(alpha = 0.14f)) {
                                            Text(
                                                text = "Dealer Form Exists",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = CollectionsEmerald,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.weight(1f))
                                    if (pin.latitude != 0.0 || pin.longitude != 0.0) {
                                        TextButton(
                                            onClick = {
                                                val uri = Uri.parse(
                                                    "geo:${pin.latitude},${pin.longitude}?q=${pin.latitude},${pin.longitude}(${Uri.encode(pin.shopName)})"
                                                )
                                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                                            }
                                        ) {
                                            Text("Open Maps", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                                if (pin.capturedByName.isNotBlank() || pin.licenseGstNo.isNotBlank()) {
                                    val metaLine = listOfNotNull(
                                        pin.capturedByName.takeIf { it.isNotBlank() }?.let { "Pinned by $it" },
                                        pin.mobileNumber.takeIf { it.isNotBlank() }?.let { "Mob: $it" },
                                        pin.licenseGstNo.takeIf { it.isNotBlank() }?.let { "GST/Lic: $it" }
                                    ).joinToString(" • ")
                                    Text(
                                        text = metaLine,
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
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
private fun AddressPickerBox(
    value: String,
    placeholder: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = Color.White,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = modifier.height(54.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = value.ifBlank { placeholder },
                fontSize = 13.sp,
                fontWeight = if (value.isBlank()) FontWeight.Normal else FontWeight.Bold,
                color = if (value.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = Icons.Outlined.KeyboardArrowDown,
                contentDescription = "Choose $placeholder",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
internal fun CoordinateRadarPlotCard(
    points: List<Triple<Double, Double, String>>,
    pinColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, pinColor.copy(alpha = 0.25f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(110.dp)
                .padding(12.dp)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val gridColor = Color(0xFF94A3B8).copy(alpha = 0.25f)
                for (i in 1..3) {
                    val y = size.height * (i / 4f)
                    drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                    val x = size.width * (i / 4f)
                    drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                }

                val valid = points.filter { it.first != 0.0 || it.second != 0.0 }
                if (valid.isNotEmpty()) {
                    val minLat = valid.minOf { it.first }
                    val maxLat = valid.maxOf { it.first }
                    val minLng = valid.minOf { it.second }
                    val maxLng = valid.maxOf { it.second }
                    val latSpan = (maxLat - minLat).coerceAtLeast(0.01)
                    val lngSpan = (maxLng - minLng).coerceAtLeast(0.01)

                    valid.forEach { (lat, lng, _) ->
                        val nx = if (valid.size == 1) 0.5f else ((lng - minLng) / lngSpan).toFloat().coerceIn(0.08f, 0.92f)
                        val ny = if (valid.size == 1) 0.5f else (1f - ((lat - minLat) / latSpan).toFloat()).coerceIn(0.12f, 0.88f)
                        val cx = nx * size.width
                        val cy = ny * size.height
                        drawCircle(color = pinColor.copy(alpha = 0.24f), radius = 14f, center = Offset(cx, cy))
                        drawCircle(color = pinColor, radius = 6.5f, center = Offset(cx, cy))
                    }
                }
            }
            Text(
                text = "GPS Pin Overview (${points.size})",
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.TopStart)
            )
        }
    }
}
