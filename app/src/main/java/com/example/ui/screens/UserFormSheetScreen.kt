package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Casino
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AccessPermissionResolver
import com.example.data.DesignationCatalog
import com.example.data.EmployeeCodeGenerator
import com.example.data.FormDropdownCatalogs
import com.example.data.UserFormRecord
import com.example.ui.components.AutoChipBadge
import com.example.ui.components.LocalCompanyLogoPath
import com.example.ui.components.ScaledFormPaperViewport
import com.example.ui.components.SheetFieldLabelCell
import com.example.ui.components.SheetHeaderWithPhoto
import com.example.ui.components.SheetSectionBanner
import com.example.ui.components.TapToEditSheetValueCell
import com.example.ui.components.TapToSelectMultiModuleDropdownCell
import com.example.ui.components.TapToSelectSheetDropdownCell
import com.example.ui.theme.BrandCrimson
import com.example.ui.theme.LogoutRed
import com.example.ui.theme.TargetBlue
import com.example.ui.theme.UserFormGreen
import com.example.util.PasswordSecurity
import com.example.util.PhotoStorageHelper
import com.example.util.UserFormPdfGenerator
import kotlinx.coroutines.launch

private const val USER_BASE_WIDTH_DP = 620f
private const val USER_MIN_ZOOM = 0.75f
private const val USER_MAX_ZOOM = 2.60f

private sealed interface ActiveUserCell {
    data object EmpCode : ActiveUserCell
    data object JoiningDate : ActiveUserCell
    data object FullName : ActiveUserCell
    data object Designation : ActiveUserCell
    data object CenterHq : ActiveUserCell
    data object SystemRole : ActiveUserCell
    data object MobileNo : ActiveUserCell
    data object AltWhatsapp : ActiveUserCell
    data object EmailId : ActiveUserCell
    data object State : ActiveUserCell
    data object FullAddress : ActiveUserCell
    data object VillageCity : ActiveUserCell
    data object TalukaTehsil : ActiveUserCell
    data object District : ActiveUserCell
    data object PinCode : ActiveUserCell
    data object DateOfBirth : ActiveUserCell
    data object AadhaarNo : ActiveUserCell
    data object PanCardNo : ActiveUserCell
    data object BankName : ActiveUserCell
    data object BankAddress : ActiveUserCell
    data object AccountNo : ActiveUserCell
    data object IfscCode : ActiveUserCell
    data object ChequeNo : ActiveUserCell
    data object LoginId : ActiveUserCell
    data object Password : ActiveUserCell

    fun nextCell(): ActiveUserCell? = when (this) {
        EmpCode -> JoiningDate
        JoiningDate -> FullName
        FullName -> CenterHq
        Designation -> CenterHq
        CenterHq -> SystemRole
        SystemRole -> MobileNo
        MobileNo -> AltWhatsapp
        AltWhatsapp -> EmailId
        EmailId -> State
        State -> FullAddress
        FullAddress -> VillageCity
        VillageCity -> TalukaTehsil
        TalukaTehsil -> District
        District -> PinCode
        PinCode -> DateOfBirth
        DateOfBirth -> AadhaarNo
        AadhaarNo -> PanCardNo
        PanCardNo -> BankName
        BankName -> BankAddress
        BankAddress -> AccountNo
        AccountNo -> IfscCode
        IfscCode -> ChequeNo
        ChequeNo -> LoginId
        LoginId -> Password
        Password -> null
    }
}

@Composable
fun UserFormSheetScreen(
    initialRecord: UserFormRecord,
    existingUsers: List<UserFormRecord> = emptyList(),
    isAdmin: Boolean = true,
    onBack: () -> Unit,
    onDelete: (() -> Unit)? = null,
    onSave: (UserFormRecord, (Result<String>) -> Unit) -> Unit
) {
    val context = LocalContext.current
    val companyLogoPath = LocalCompanyLogoPath.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val savedMsg = stringResource(R.string.uf_saved_msg)

    val isNewUser = initialRecord.id.isBlank()
    val otherUsers = remember(existingUsers, initialRecord.id) {
        existingUsers.filter { it.id != initialRecord.id }
    }
    val generatedCodePair = remember(otherUsers) {
        EmployeeCodeGenerator.generateNextCodePair(otherUsers)
    }

    var activeId by rememberSaveable(initialRecord.id) { mutableStateOf(initialRecord.id) }
    var activeCell by remember { mutableStateOf<ActiveUserCell?>(null) }
    var isSaving by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var userZoom by rememberSaveable { mutableFloatStateOf(1.0f) }

    var empCode by rememberSaveable(initialRecord.id) {
        mutableStateOf(initialRecord.empCode.ifBlank { generatedCodePair.first })
    }
    val autoCodeLabel by rememberSaveable(initialRecord.id) {
        mutableStateOf(initialRecord.autoCodeLabel.ifBlank { generatedCodePair.second })
    }
    var joiningDate by rememberSaveable(initialRecord.id) { mutableStateOf(initialRecord.joiningDate) }
    var fullName by rememberSaveable(initialRecord.id) { mutableStateOf(initialRecord.fullName) }
    var designation by rememberSaveable(initialRecord.id) {
        mutableStateOf(initialRecord.designation.ifBlank { DesignationCatalog.options[1] })
    }
    var designationCustomMode by remember(initialRecord.id) {
        mutableStateOf(
            initialRecord.designation.isNotBlank() && !DesignationCatalog.isPreset(initialRecord.designation)
        )
    }
    var centerHq by rememberSaveable(initialRecord.id) { mutableStateOf(initialRecord.centerHq) }
    var systemRole by rememberSaveable(initialRecord.id) {
        mutableStateOf(
            initialRecord.systemRole.ifBlank { DesignationCatalog.defaultSystemRoleFor(designation) }
        )
    }
    var systemRoleCustomMode by remember(initialRecord.id) { mutableStateOf(false) }
    var stateCustomMode by remember(initialRecord.id) { mutableStateOf(false) }

    var mobileNo by rememberSaveable(initialRecord.id) { mutableStateOf(initialRecord.mobileNo) }
    var altWhatsapp by rememberSaveable(initialRecord.id) { mutableStateOf(initialRecord.altWhatsapp) }
    var emailId by rememberSaveable(initialRecord.id) { mutableStateOf(initialRecord.emailId) }
    var state by rememberSaveable(initialRecord.id) { mutableStateOf(initialRecord.state.ifBlank { "Maharashtra" }) }
    var fullAddress by rememberSaveable(initialRecord.id) { mutableStateOf(initialRecord.fullAddress) }
    var villageCity by rememberSaveable(initialRecord.id) { mutableStateOf(initialRecord.villageCity) }
    var talukaTehsil by rememberSaveable(initialRecord.id) { mutableStateOf(initialRecord.talukaTehsil) }
    var district by rememberSaveable(initialRecord.id) { mutableStateOf(initialRecord.district) }
    var pinCode by rememberSaveable(initialRecord.id) { mutableStateOf(initialRecord.pinCode) }
    var dateOfBirth by rememberSaveable(initialRecord.id) { mutableStateOf(initialRecord.dateOfBirth) }
    var aadhaarNo by rememberSaveable(initialRecord.id) { mutableStateOf(initialRecord.aadhaarNo) }
    var panCardNo by rememberSaveable(initialRecord.id) { mutableStateOf(initialRecord.panCardNo) }
    var bankName by rememberSaveable(initialRecord.id) { mutableStateOf(initialRecord.bankName) }
    var bankAddress by rememberSaveable(initialRecord.id) { mutableStateOf(initialRecord.bankAddress) }
    var accountNo by rememberSaveable(initialRecord.id) { mutableStateOf(initialRecord.accountNo) }
    var ifscCode by rememberSaveable(initialRecord.id) { mutableStateOf(initialRecord.ifscCode) }
    var securityCheque by rememberSaveable(initialRecord.id) { mutableStateOf(initialRecord.securityCheque) }
    var chequeNo by rememberSaveable(initialRecord.id) { mutableStateOf(initialRecord.chequeNo) }

    var loginId by rememberSaveable(initialRecord.id) {
        mutableStateOf(
            initialRecord.loginId.ifBlank {
                EmployeeCodeGenerator.generateSimpleLoginId(initialRecord.fullName, initialRecord.empCode, otherUsers)
            }
        )
    }
    var loginIdManuallyEdited by rememberSaveable(initialRecord.id) { mutableStateOf(!isNewUser) }
    var password by rememberSaveable(initialRecord.id) {
        mutableStateOf(
            if (isNewUser && initialRecord.password.isBlank()) {
                PasswordSecurity.generateSimplePassword()
            } else {
                initialRecord.password
            }
        )
    }
    var accountStatus by rememberSaveable(initialRecord.id) { mutableStateOf(initialRecord.accountStatus) }
    var selectedModuleIds by remember(initialRecord.id) {
        mutableStateOf(
            if (initialRecord.id.isBlank() && initialRecord.allowedModuleIds.isBlank()) {
                AccessPermissionResolver.defaultUserModuleIds()
            } else {
                AccessPermissionResolver.resolveAllowedModuleIds(initialRecord)
            }
        )
    }
    var photoPath by rememberSaveable(initialRecord.id) { mutableStateOf(initialRecord.photoPath) }

    val isOwnerAdmin = initialRecord.isOwnerAdmin || DesignationCatalog.isOwnerDesignation(designation)
    val computedAccessSummary = AccessPermissionResolver.formatAccessSummary(
        selectedIds = selectedModuleIds,
        isOwner = isOwnerAdmin
    )

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    photoPath = PhotoStorageHelper.savePickedPhoto(context, uri, "user")
                } catch (_: Exception) {
                    snackbarHostState.showSnackbar("Failed to load photo")
                }
            }
        }
    }

    fun buildRecord(): UserFormRecord {
        val serializedMods = if (isOwnerAdmin) {
            AccessPermissionResolver.ALL_MARKER
        } else {
            AccessPermissionResolver.serializeModuleIds(selectedModuleIds)
        }
        return initialRecord.copy(
            id = activeId,
            empCode = empCode.trim(),
            autoCodeLabel = autoCodeLabel,
            joiningDate = joiningDate.trim(),
            fullName = fullName.trim(),
            designation = designation.trim(),
            centerHq = centerHq.trim(),
            systemRole = systemRole.trim(),
            mobileNo = mobileNo.trim(),
            altWhatsapp = altWhatsapp.trim(),
            emailId = emailId.trim(),
            state = state.trim(),
            fullAddress = fullAddress.trim(),
            villageCity = villageCity.trim(),
            talukaTehsil = talukaTehsil.trim(),
            district = district.trim(),
            pinCode = pinCode.trim(),
            dateOfBirth = dateOfBirth.trim(),
            aadhaarNo = aadhaarNo.trim(),
            panCardNo = panCardNo.trim().uppercase(),
            bankName = bankName.trim(),
            bankAddress = bankAddress.trim(),
            accountNo = accountNo.trim(),
            ifscCode = ifscCode.trim().uppercase(),
            securityCheque = securityCheque,
            chequeNo = chequeNo.trim(),
            loginId = loginId.trim(),
            password = password.trim(),
            accountStatus = accountStatus,
            accessMode = computedAccessSummary,
            allowedModuleIds = serializedMods,
            isOwnerAdmin = isOwnerAdmin,
            photoPath = photoPath
        )
    }

    fun sharePdf() {
        activeCell = null
        scope.launch {
            try {
                UserFormPdfGenerator.generateAndSharePdf(
                    context = context,
                    record = buildRecord(),
                    logoPath = companyLogoPath
                )
            } catch (e: Exception) {
                snackbarHostState.showSnackbar(e.localizedMessage ?: "PDF export failed")
            }
        }
    }

    val horizontalScroll = rememberScrollState()

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Surface(color = MaterialTheme.colorScheme.surface) {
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
                            modifier = Modifier.testTag("uf_form_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back)
                            )
                        }
                        Text(
                            text = stringResource(R.string.module_user_form),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        AutoChipBadge(
                            text = empCode.ifBlank { autoCodeLabel },
                            borderColor = BrandCrimson,
                            textColor = BrandCrimson
                        )
                        if (onDelete != null && activeId.isNotBlank()) {
                            IconButton(
                                onClick = { showDeleteConfirm = true },
                                modifier = Modifier.testTag("uf_form_delete_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = stringResource(R.string.ts_delete),
                                    tint = LogoutRed
                                )
                            }
                        }
                        IconButton(
                            onClick = { sharePdf() },
                            modifier = Modifier.testTag("uf_form_share_pdf_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PictureAsPdf,
                                contentDescription = stringResource(R.string.uf_share_pdf),
                                tint = TargetBlue
                            )
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 3.dp,
                shadowElevation = 8.dp
            ) {
                Column(modifier = Modifier.navigationBarsPadding()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilledTonalButton(
                            onClick = { sharePdf() },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = TargetBlue.copy(alpha = 0.12f),
                                contentColor = TargetBlue
                            ),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(
                                Icons.Outlined.PictureAsPdf,
                                contentDescription = null,
                                tint = TargetBlue,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.uf_share_pdf),
                                color = TargetBlue,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        Button(
                            onClick = {
                                activeCell = null
                                val rec = buildRecord()
                                if (rec.fullName.isBlank()) {
                                    scope.launch { snackbarHostState.showSnackbar("Full Name is required") }
                                    return@Button
                                }
                                isSaving = true
                                onSave(rec) { result ->
                                    isSaving = false
                                    result.onSuccess { newId ->
                                        activeId = newId
                                        scope.launch { snackbarHostState.showSnackbar(savedMsg) }
                                    }.onFailure { err ->
                                        scope.launch {
                                            snackbarHostState.showSnackbar(err.localizedMessage ?: "Failed to save")
                                        }
                                    }
                                }
                            },
                            enabled = !isSaving,
                            colors = ButtonDefaults.buttonColors(containerColor = BrandCrimson),
                            elevation = ButtonDefaults.buttonElevation(defaultElevation = 3.dp),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("uf_save_button")
                        ) {
                            if (isSaving) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(20.dp)
                                )
                            } else {
                                Icon(Icons.Rounded.Save, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(text = stringResource(R.string.uf_save), fontWeight = FontWeight.ExtraBold)
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        ScaledFormPaperViewport(
            baseWidthDp = USER_BASE_WIDTH_DP,
            userZoom = userZoom,
            minZoom = USER_MIN_ZOOM,
            maxZoom = USER_MAX_ZOOM,
            onZoomChange = { userZoom = it },
            horizontalScroll = horizontalScroll,
            modifier = Modifier
                .padding(innerPadding)
                .imePadding()
        ) { s, sdp, ssp ->
            val labelW = sdp(132f)
            val rowH = sdp(42f)

            SheetHeaderWithPhoto(
                showTaglineOrange = false,
                photoPath = photoPath,
                photoHintText = "CLICK TO ADD PHOTO",
                onPickPhoto = {
                    photoPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                scale = s
            )

            SheetSectionBanner(
                title = "EMPLOYEE / USER REGISTRATION & PROFILE FORM",
                backgroundColor = com.example.ui.components.FormSheetNavy,
                scale = s
            )

            Row(modifier = Modifier.fillMaxWidth()) {
                SheetFieldLabelCell("USER / EMP CODE NO -", labelW, height = rowH, scale = s)
                if (isAdmin) {
                    TapToEditSheetValueCell(
                        isActive = activeCell == ActiveUserCell.EmpCode,
                        value = empCode,
                        placeholder = generatedCodePair.first,
                        height = rowH,
                        scale = s,
                        valueColor = BrandCrimson,
                        capitalization = KeyboardCapitalization.Characters,
                        onActivate = { activeCell = ActiveUserCell.EmpCode },
                        onValueChange = { empCode = it },
                        onNext = { activeCell = ActiveUserCell.EmpCode.nextCell() },
                        modifier = Modifier.weight(1f).testTag("uf_empcode_input")
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(rowH)
                            .border((0.8f * s).coerceAtLeast(0.5f).dp, com.example.ui.components.FormSheetBorder)
                            .background(Color(0xFFF8FAFC))
                            .padding(horizontal = sdp(6f)),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Text(
                            text = empCode.ifBlank { autoCodeLabel },
                            color = BrandCrimson,
                            fontSize = ssp(10.5f),
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
                SheetFieldLabelCell("JOINING DATE -", labelW, height = rowH, scale = s)
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveUserCell.JoiningDate,
                    value = joiningDate,
                    placeholder = "YYYY-MM-DD",
                    height = rowH,
                    scale = s,
                    onActivate = { activeCell = ActiveUserCell.JoiningDate },
                    onValueChange = { joiningDate = it },
                    onNext = { activeCell = ActiveUserCell.JoiningDate.nextCell() },
                    modifier = Modifier.weight(1f)
                )
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                SheetFieldLabelCell("FULL NAME -", labelW, height = rowH, scale = s)
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveUserCell.FullName,
                    value = fullName,
                    placeholder = "ENTER FULL NAME",
                    height = rowH,
                    scale = s,
                    capitalization = KeyboardCapitalization.Characters,
                    onActivate = { activeCell = ActiveUserCell.FullName },
                    onValueChange = { newName ->
                        fullName = newName
                        if (isNewUser && !loginIdManuallyEdited) {
                            loginId = EmployeeCodeGenerator.generateSimpleLoginId(newName, empCode, otherUsers)
                        }
                    },
                    onNext = { activeCell = ActiveUserCell.FullName.nextCell() },
                    modifier = Modifier.weight(1f).testTag("uf_fullname_input")
                )
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                SheetFieldLabelCell("DESIGNATION -", labelW, height = rowH, scale = s)
                if (!isAdmin) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(rowH)
                            .border((0.8f * s).coerceAtLeast(0.5f).dp, com.example.ui.components.FormSheetBorder)
                            .background(Color(0xFFF8FAFC))
                            .padding(horizontal = sdp(6f)),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Text(
                            text = designation,
                            color = com.example.ui.components.FormSheetDarkText,
                            fontSize = ssp(10.5f),
                            fontWeight = FontWeight.Bold
                        )
                    }
                } else if (designationCustomMode || activeCell == ActiveUserCell.Designation) {
                    TapToEditSheetValueCell(
                        isActive = activeCell == ActiveUserCell.Designation,
                        value = if (designation == DesignationCatalog.OTHER_OPTION) "" else designation,
                        placeholder = "Type Designation",
                        height = rowH,
                        scale = s,
                        capitalization = KeyboardCapitalization.Words,
                        onActivate = { activeCell = ActiveUserCell.Designation },
                        onValueChange = { designation = it },
                        onNext = {
                            designationCustomMode = false
                            activeCell = ActiveUserCell.Designation.nextCell()
                        },
                        modifier = Modifier.weight(1f).testTag("custom_designation_input")
                    )
                } else {
                    TapToSelectSheetDropdownCell(
                        value = designation,
                        placeholder = "Select Designation",
                        options = DesignationCatalog.options,
                        height = rowH,
                        scale = s,
                        onOptionSelected = { newDesig ->
                            designationCustomMode = false
                            designation = newDesig
                            if (!systemRoleCustomMode) {
                                systemRole = DesignationCatalog.defaultSystemRoleFor(newDesig)
                            }
                            if (DesignationCatalog.isOwnerDesignation(newDesig)) {
                                selectedModuleIds = AccessPermissionResolver.allModuleIds()
                            }
                        },
                        onCustomSelected = {
                            designationCustomMode = true
                            if (DesignationCatalog.isPreset(designation)) {
                                designation = ""
                            }
                            activeCell = ActiveUserCell.Designation
                        },
                        modifier = Modifier.weight(1f).testTag("designation_dropdown_trigger")
                    )
                }
                SheetFieldLabelCell("CENTER (HQ) -", labelW, height = rowH, scale = s)
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveUserCell.CenterHq,
                    value = centerHq,
                    placeholder = "HEADQUARTER",
                    height = rowH,
                    scale = s,
                    capitalization = KeyboardCapitalization.Characters,
                    onActivate = { activeCell = ActiveUserCell.CenterHq },
                    onValueChange = { centerHq = it },
                    onNext = { activeCell = ActiveUserCell.CenterHq.nextCell() },
                    modifier = Modifier.weight(1f)
                )
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                SheetFieldLabelCell("SYSTEM ROLE -", labelW, height = rowH, scale = s)
                if (systemRoleCustomMode || activeCell == ActiveUserCell.SystemRole) {
                    TapToEditSheetValueCell(
                        isActive = activeCell == ActiveUserCell.SystemRole,
                        value = systemRole,
                        placeholder = "Enter Custom Role",
                        height = rowH,
                        scale = s,
                        capitalization = KeyboardCapitalization.Words,
                        onActivate = { activeCell = ActiveUserCell.SystemRole },
                        onValueChange = { systemRole = it },
                        onNext = {
                            systemRoleCustomMode = false
                            activeCell = ActiveUserCell.SystemRole.nextCell()
                        },
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    TapToSelectSheetDropdownCell(
                        value = systemRole,
                        placeholder = "Select System Role",
                        options = FormDropdownCatalogs.systemRoles,
                        height = rowH,
                        scale = s,
                        onOptionSelected = { selectedRole ->
                            systemRoleCustomMode = false
                            systemRole = selectedRole
                        },
                        onCustomSelected = {
                            systemRoleCustomMode = true
                            activeCell = ActiveUserCell.SystemRole
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                SheetFieldLabelCell("MOBILE NO -", labelW, height = rowH, scale = s)
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveUserCell.MobileNo,
                    value = mobileNo,
                    placeholder = "10 DIGIT MOBILE",
                    height = rowH,
                    scale = s,
                    keyboardType = KeyboardType.Phone,
                    onActivate = { activeCell = ActiveUserCell.MobileNo },
                    onValueChange = { mobileNo = it.filter { ch -> ch.isDigit() || ch == '+' }.take(14) },
                    onNext = { activeCell = ActiveUserCell.MobileNo.nextCell() },
                    modifier = Modifier.weight(1f)
                )
                SheetFieldLabelCell("ALT / WHATSAPP -", labelW, height = rowH, scale = s)
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveUserCell.AltWhatsapp,
                    value = altWhatsapp,
                    placeholder = "ALT CONTACT",
                    height = rowH,
                    scale = s,
                    keyboardType = KeyboardType.Phone,
                    onActivate = { activeCell = ActiveUserCell.AltWhatsapp },
                    onValueChange = { altWhatsapp = it.filter { ch -> ch.isDigit() || ch == '+' }.take(14) },
                    onNext = { activeCell = ActiveUserCell.AltWhatsapp.nextCell() },
                    modifier = Modifier.weight(1f)
                )
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                SheetFieldLabelCell("EMAIL ID -", labelW, height = rowH, scale = s)
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveUserCell.EmailId,
                    value = emailId,
                    placeholder = "name@company.com",
                    height = rowH,
                    scale = s,
                    keyboardType = KeyboardType.Email,
                    onActivate = { activeCell = ActiveUserCell.EmailId },
                    onValueChange = { emailId = it },
                    onNext = { activeCell = ActiveUserCell.EmailId.nextCell() },
                    modifier = Modifier.weight(1f)
                )
                SheetFieldLabelCell("STATE -", labelW, height = rowH, scale = s)
                if (stateCustomMode || activeCell == ActiveUserCell.State) {
                    TapToEditSheetValueCell(
                        isActive = activeCell == ActiveUserCell.State,
                        value = state,
                        placeholder = "Enter State",
                        height = rowH,
                        scale = s,
                        capitalization = KeyboardCapitalization.Words,
                        onActivate = { activeCell = ActiveUserCell.State },
                        onValueChange = { state = it },
                        onNext = {
                            stateCustomMode = false
                            activeCell = ActiveUserCell.State.nextCell()
                        },
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    TapToSelectSheetDropdownCell(
                        value = state,
                        placeholder = "Select State",
                        options = FormDropdownCatalogs.states,
                        height = rowH,
                        scale = s,
                        onOptionSelected = { selectedState ->
                            stateCustomMode = false
                            state = selectedState
                        },
                        onCustomSelected = {
                            stateCustomMode = true
                            activeCell = ActiveUserCell.State
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                SheetFieldLabelCell("FULL ADDRESS -", labelW, height = rowH, scale = s)
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveUserCell.FullAddress,
                    value = fullAddress,
                    placeholder = "FULL ADDRESS",
                    height = rowH,
                    scale = s,
                    capitalization = KeyboardCapitalization.Characters,
                    onActivate = { activeCell = ActiveUserCell.FullAddress },
                    onValueChange = { fullAddress = it },
                    onNext = { activeCell = ActiveUserCell.FullAddress.nextCell() },
                    modifier = Modifier.weight(1f)
                )
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                SheetFieldLabelCell("VILLAGE / CITY -", labelW, height = rowH, scale = s)
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveUserCell.VillageCity,
                    value = villageCity,
                    placeholder = "VILLAGE / CITY",
                    height = rowH,
                    scale = s,
                    capitalization = KeyboardCapitalization.Characters,
                    onActivate = { activeCell = ActiveUserCell.VillageCity },
                    onValueChange = { villageCity = it },
                    onNext = { activeCell = ActiveUserCell.VillageCity.nextCell() },
                    modifier = Modifier.weight(1f)
                )
                SheetFieldLabelCell("TALUKA / TEHSIL -", labelW, height = rowH, scale = s)
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveUserCell.TalukaTehsil,
                    value = talukaTehsil,
                    placeholder = "TALUKA / TEHSIL",
                    height = rowH,
                    scale = s,
                    capitalization = KeyboardCapitalization.Characters,
                    onActivate = { activeCell = ActiveUserCell.TalukaTehsil },
                    onValueChange = { talukaTehsil = it },
                    onNext = { activeCell = ActiveUserCell.TalukaTehsil.nextCell() },
                    modifier = Modifier.weight(1f)
                )
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                SheetFieldLabelCell("DISTRICT -", labelW, height = rowH, scale = s)
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveUserCell.District,
                    value = district,
                    placeholder = "DISTRICT",
                    height = rowH,
                    scale = s,
                    capitalization = KeyboardCapitalization.Characters,
                    onActivate = { activeCell = ActiveUserCell.District },
                    onValueChange = { district = it },
                    onNext = { activeCell = ActiveUserCell.District.nextCell() },
                    modifier = Modifier.weight(1f)
                )
                SheetFieldLabelCell("PIN CODE -", labelW, height = rowH, scale = s)
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveUserCell.PinCode,
                    value = pinCode,
                    placeholder = "416409",
                    height = rowH,
                    scale = s,
                    keyboardType = KeyboardType.Number,
                    onActivate = { activeCell = ActiveUserCell.PinCode },
                    onValueChange = { pinCode = it.filter { ch -> ch.isDigit() }.take(6) },
                    onNext = { activeCell = ActiveUserCell.PinCode.nextCell() },
                    modifier = Modifier.weight(1f)
                )
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                SheetFieldLabelCell("DATE OF BIRTH -", labelW, height = rowH, scale = s)
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveUserCell.DateOfBirth,
                    value = dateOfBirth,
                    placeholder = "DD/MM/YYYY",
                    height = rowH,
                    scale = s,
                    onActivate = { activeCell = ActiveUserCell.DateOfBirth },
                    onValueChange = { dateOfBirth = it },
                    onNext = { activeCell = ActiveUserCell.DateOfBirth.nextCell() },
                    modifier = Modifier.weight(1f)
                )
                SheetFieldLabelCell("AADHAAR NO -", labelW, height = rowH, scale = s)
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveUserCell.AadhaarNo,
                    value = aadhaarNo,
                    placeholder = "12 DIGIT AADHAAR",
                    height = rowH,
                    scale = s,
                    keyboardType = KeyboardType.Number,
                    onActivate = { activeCell = ActiveUserCell.AadhaarNo },
                    onValueChange = { aadhaarNo = it.filter { ch -> ch.isDigit() || ch == ' ' }.take(14) },
                    onNext = { activeCell = ActiveUserCell.AadhaarNo.nextCell() },
                    modifier = Modifier.weight(1f)
                )
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                SheetFieldLabelCell("PAN CARD NO -", labelW, height = rowH, scale = s)
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveUserCell.PanCardNo,
                    value = panCardNo,
                    placeholder = "ABCDE1234F",
                    height = rowH,
                    scale = s,
                    capitalization = KeyboardCapitalization.Characters,
                    onActivate = { activeCell = ActiveUserCell.PanCardNo },
                    onValueChange = { panCardNo = it.uppercase().take(10) },
                    onNext = { activeCell = ActiveUserCell.PanCardNo.nextCell() },
                    modifier = Modifier.weight(1f)
                )
            }

            SheetSectionBanner(
                title = "BANKING & SECURITY CHEQUE DETAILS",
                backgroundColor = com.example.ui.components.FormSheetNavy,
                scale = s
            )

            Row(modifier = Modifier.fillMaxWidth()) {
                SheetFieldLabelCell("BANK NAME -", labelW, height = rowH, scale = s)
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveUserCell.BankName,
                    value = bankName,
                    placeholder = "BANK NAME (E.G. STATE BANK OF INDIA)",
                    height = rowH,
                    scale = s,
                    capitalization = KeyboardCapitalization.Characters,
                    onActivate = { activeCell = ActiveUserCell.BankName },
                    onValueChange = { bankName = it },
                    onNext = { activeCell = ActiveUserCell.BankName.nextCell() },
                    modifier = Modifier.weight(1f)
                )
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                SheetFieldLabelCell("BANK ADDRESS -", labelW, height = rowH, scale = s)
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveUserCell.BankAddress,
                    value = bankAddress,
                    placeholder = "BRANCH / BANK ADDRESS",
                    height = rowH,
                    scale = s,
                    capitalization = KeyboardCapitalization.Characters,
                    onActivate = { activeCell = ActiveUserCell.BankAddress },
                    onValueChange = { bankAddress = it },
                    onNext = { activeCell = ActiveUserCell.BankAddress.nextCell() },
                    modifier = Modifier.weight(1f)
                )
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                SheetFieldLabelCell("ACCOUNT NO -", labelW, height = rowH, scale = s)
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveUserCell.AccountNo,
                    value = accountNo,
                    placeholder = "ACCOUNT NUMBER",
                    height = rowH,
                    scale = s,
                    keyboardType = KeyboardType.Number,
                    onActivate = { activeCell = ActiveUserCell.AccountNo },
                    onValueChange = { accountNo = it.filter { ch -> ch.isDigit() } },
                    onNext = { activeCell = ActiveUserCell.AccountNo.nextCell() },
                    modifier = Modifier.weight(1f)
                )
                SheetFieldLabelCell("IFSC CODE -", labelW, height = rowH, scale = s)
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveUserCell.IfscCode,
                    value = ifscCode,
                    placeholder = "SBIN000XXXX",
                    height = rowH,
                    scale = s,
                    capitalization = KeyboardCapitalization.Characters,
                    onActivate = { activeCell = ActiveUserCell.IfscCode },
                    onValueChange = { ifscCode = it.uppercase().take(11) },
                    onNext = { activeCell = ActiveUserCell.IfscCode.nextCell() },
                    modifier = Modifier.weight(1f)
                )
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                SheetFieldLabelCell("SECURITY CHEQUE -", labelW, height = rowH, scale = s)
                TapToSelectSheetDropdownCell(
                    value = securityCheque,
                    placeholder = "NO (नाही)",
                    options = FormDropdownCatalogs.securityChequeOptions,
                    height = rowH,
                    scale = s,
                    onOptionSelected = { securityCheque = it },
                    modifier = Modifier.weight(1f)
                )
                SheetFieldLabelCell("CHEQUE NO -", labelW, height = rowH, scale = s)
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveUserCell.ChequeNo,
                    value = chequeNo,
                    placeholder = "CHEQUE NUMBER",
                    height = rowH,
                    scale = s,
                    keyboardType = KeyboardType.Number,
                    onActivate = { activeCell = ActiveUserCell.ChequeNo },
                    onValueChange = { chequeNo = it },
                    onNext = { activeCell = ActiveUserCell.ChequeNo.nextCell() },
                    modifier = Modifier.weight(1f)
                )
            }

            SheetSectionBanner(
                title = "LOGIN & ACCESS CREDENTIALS",
                backgroundColor = com.example.ui.components.FormSheetNavy,
                scale = s
            )

            Row(modifier = Modifier.fillMaxWidth()) {
                SheetFieldLabelCell("LOGIN ID -", labelW, height = rowH, scale = s)
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveUserCell.LoginId,
                    value = loginId,
                    placeholder = "pravin01",
                    height = rowH,
                    scale = s,
                    valueColor = UserFormGreen,
                    onActivate = { activeCell = ActiveUserCell.LoginId },
                    onValueChange = {
                        loginId = it
                        loginIdManuallyEdited = true
                    },
                    onNext = { activeCell = ActiveUserCell.LoginId.nextCell() },
                    modifier = Modifier.weight(1f)
                )
                SheetFieldLabelCell("PASSWORD -", labelW, height = rowH, scale = s)
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveUserCell.Password,
                    value = password,
                    placeholder = if (isNewUser) "bw2468" else "New password (optional)",
                    height = rowH,
                    scale = s,
                    onActivate = { activeCell = ActiveUserCell.Password },
                    onValueChange = { password = it },
                    onNext = { activeCell = ActiveUserCell.Password.nextCell() },
                    trailingContent = {
                        Icon(
                            imageVector = Icons.Outlined.Casino,
                            contentDescription = "Generate simple password",
                            tint = TargetBlue,
                            modifier = Modifier
                                .size(sdp(18f))
                                .clickable {
                                    password = PasswordSecurity.generateSimplePassword()
                                }
                        )
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            if (isAdmin) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    SheetFieldLabelCell("ACCOUNT STATUS -", labelW, height = rowH, scale = s)
                    TapToSelectSheetDropdownCell(
                        value = accountStatus,
                        placeholder = "ACTIVE",
                        options = FormDropdownCatalogs.accountStatusOptions,
                        height = rowH,
                        valueColor = if (accountStatus == "ACTIVE") UserFormGreen else BrandCrimson,
                        scale = s,
                        onOptionSelected = { accountStatus = it },
                        modifier = Modifier.weight(1f)
                    )
                    SheetFieldLabelCell("MODULE ACCESS -", labelW, height = rowH, scale = s)
                    TapToSelectMultiModuleDropdownCell(
                        selectedModuleIds = selectedModuleIds,
                        isOwnerAdmin = isOwnerAdmin,
                        height = rowH,
                        scale = s,
                        onSelectionChange = { selectedModuleIds = it },
                        modifier = Modifier.weight(1f).testTag("module_access_dropdown_trigger")
                    )
                }
            }

            Spacer(modifier = Modifier.height(sdp(20f)))
        }
    }

    if (showDeleteConfirm && onDelete != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(stringResource(R.string.uf_delete_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.uf_delete_msg,
                        fullName.ifBlank { empCode.ifBlank { autoCodeLabel } }
                    )
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = LogoutRed)
                ) {
                    Text(stringResource(R.string.ts_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}
