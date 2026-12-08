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
import com.example.ui.icons.Casino
import com.example.ui.icons.DeleteOutline
import com.example.ui.icons.PictureAsPdf
import com.example.ui.icons.Save
import com.example.ui.icons.Visibility
import com.example.ui.icons.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AccessPermissionResolver
import com.example.data.DesignationCatalog
import com.example.data.EmployeeCodeGenerator
import com.example.data.FormDropdownCatalogs
import com.example.data.UserFormRecord
import com.example.ui.components.AutoChipBadge
import com.example.ui.components.InlineBorderlessSheetInput
import com.example.ui.components.LocalCompanyLogoPath
import com.example.ui.components.PdfActionChooserDialog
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
import com.example.util.DealerFormPdfGenerator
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
    data object ChequeNo1 : ActiveUserCell
    data object ChequeNo2 : ActiveUserCell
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
        State -> District
        District -> TalukaTehsil
        TalukaTehsil -> VillageCity
        VillageCity -> PinCode
        PinCode -> FullAddress
        FullAddress -> DateOfBirth
        DateOfBirth -> AadhaarNo
        AadhaarNo -> PanCardNo
        PanCardNo -> BankName
        BankName -> BankAddress
        BankAddress -> AccountNo
        AccountNo -> IfscCode
        IfscCode -> ChequeNo1
        ChequeNo1 -> ChequeNo2
        ChequeNo2 -> LoginId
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
    remember { PasswordSecurity.init(context.applicationContext); true }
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
    var showPdfOptions by remember { mutableStateOf(false) }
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
    var state by rememberSaveable(initialRecord.id) {
        mutableStateOf(FormDropdownCatalogs.normalizeState(initialRecord.state.ifBlank { "Maharashtra" }))
    }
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
    val initialChequePair = remember(initialRecord.id, initialRecord.chequeNo) {
        DealerFormPdfGenerator.parseSecurityChequeNumbers(initialRecord.chequeNo)
    }
    var chequeNo1 by rememberSaveable(initialRecord.id) { mutableStateOf(initialChequePair.first) }
    var chequeNo2 by rememberSaveable(initialRecord.id) { mutableStateOf(initialChequePair.second) }

    var loginId by rememberSaveable(initialRecord.id) {
        mutableStateOf(
            initialRecord.loginId.ifBlank {
                EmployeeCodeGenerator.generateSimpleLoginId(initialRecord.fullName, initialRecord.empCode, otherUsers)
            }
        )
    }
    var loginIdManuallyEdited by rememberSaveable(initialRecord.id) { mutableStateOf(!isNewUser) }
    val hasExistingSavedPassword = remember(
        initialRecord.id,
        initialRecord.passwordHash,
        initialRecord.password
    ) {
        initialRecord.id.isNotBlank() &&
            (initialRecord.passwordHash.isNotBlank() || initialRecord.password.isNotBlank())
    }
    var sealedSavedPassword by rememberSaveable(initialRecord.id) {
        mutableStateOf(initialRecord.password)
    }
    var isPasswordLocked by rememberSaveable(initialRecord.id) {
        mutableStateOf(hasExistingSavedPassword)
    }
    var showSavedPassword by remember { mutableStateOf(false) }
    var showEditablePassword by remember { mutableStateOf(false) }
    var lastSyncedUpdatedAt by rememberSaveable(initialRecord.id) {
        mutableLongStateOf(initialRecord.updatedAtMillis)
    }
    var showChangePasswordConfirm by remember { mutableStateOf(false) }
    var password by rememberSaveable(initialRecord.id) {
        mutableStateOf(if (hasExistingSavedPassword) "" else initialRecord.password)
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

    LaunchedEffect(existingUsers, activeId) {
        if (activeId.isNotBlank() && !isSaving && activeCell == null) {
            val remote = existingUsers.firstOrNull { it.id == activeId }
            if (remote != null && remote.updatedAtMillis > lastSyncedUpdatedAt) {
                empCode = remote.empCode.ifBlank { generatedCodePair.first }
                joiningDate = remote.joiningDate
                fullName = remote.fullName
                designation = remote.designation.ifBlank { DesignationCatalog.options[1] }
                centerHq = remote.centerHq
                systemRole = remote.systemRole.ifBlank { DesignationCatalog.defaultSystemRoleFor(designation) }
                mobileNo = remote.mobileNo
                altWhatsapp = remote.altWhatsapp
                emailId = remote.emailId
                state = FormDropdownCatalogs.normalizeState(remote.state.ifBlank { "Maharashtra" })
                fullAddress = remote.fullAddress
                villageCity = remote.villageCity
                talukaTehsil = remote.talukaTehsil
                district = remote.district
                pinCode = remote.pinCode
                dateOfBirth = remote.dateOfBirth
                aadhaarNo = remote.aadhaarNo
                panCardNo = remote.panCardNo
                bankName = remote.bankName
                bankAddress = remote.bankAddress
                accountNo = remote.accountNo
                ifscCode = remote.ifscCode
                securityCheque = remote.securityCheque
                val pair = DealerFormPdfGenerator.parseSecurityChequeNumbers(remote.chequeNo)
                chequeNo1 = pair.first
                chequeNo2 = pair.second
                if (remote.loginId.isNotBlank()) loginId = remote.loginId
                if (remote.password.isNotBlank()) {
                    sealedSavedPassword = remote.password
                }
                if (remote.passwordHash.isNotBlank() || remote.password.isNotBlank()) {
                    isPasswordLocked = true
                }
                accountStatus = remote.accountStatus
                selectedModuleIds = AccessPermissionResolver.resolveAllowedModuleIds(remote)
                photoPath = remote.photoPath
                lastSyncedUpdatedAt = remote.updatedAtMillis
            }
        }
    }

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
            chequeNo = DealerFormPdfGenerator.formatSecurityChequeText(chequeNo1, chequeNo2),
            loginId = loginId.trim(),
            password = if (isPasswordLocked) "" else password.trim(),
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
                    logoPath = companyLogoPath,
                    includeCredentials = isAdmin
                )
            } catch (e: Exception) {
                snackbarHostState.showSnackbar(e.localizedMessage ?: "PDF share failed")
            }
        }
    }

    fun downloadPdf() {
        activeCell = null
        scope.launch {
            try {
                val (_, location) = UserFormPdfGenerator.downloadPdf(
                    context = context,
                    record = buildRecord(),
                    logoPath = companyLogoPath,
                    includeCredentials = isAdmin
                )
                snackbarHostState.showSnackbar("PDF saved to $location")
            } catch (e: Exception) {
                snackbarHostState.showSnackbar(e.localizedMessage ?: "PDF download failed")
            }
        }
    }

    fun triggerSave() {
        if (!isAdmin || isSaving) return
        activeCell = null
        val rawPassTrimmed = password.trim()
        if (!isPasswordLocked && rawPassTrimmed.isNotEmpty() && rawPassTrimmed.length < 4) {
            scope.launch {
                snackbarHostState.showSnackbar("Password must be at least 4 characters")
            }
            return
        }
        val rec = buildRecord()
        val missingError = when {
            rec.fullName.isBlank() -> "Full Name is required"
            rec.designation.isBlank() -> "Designation is required"
            rec.mobileNo.isBlank() -> "Mobile No is required"
            rec.state.isBlank() -> "State is required"
            rec.district.isBlank() -> "District is required"
            rec.talukaTehsil.isBlank() -> "Tehsil is required"
            rec.villageCity.isBlank() -> "Village is required"
            rec.pinCode.isBlank() -> "Pin Code is required"
            rec.loginId.isBlank() -> "Login ID is required"
            !isPasswordLocked && !hasExistingSavedPassword && rawPassTrimmed.length < 4 ->
                "Please enter Password (minimum 4 characters)"
            else -> null
        }
        if (missingError != null) {
            scope.launch { snackbarHostState.showSnackbar(missingError) }
            return
        }
        isSaving = true
        onSave(rec) { result ->
            isSaving = false
            result.onSuccess { newId ->
                activeId = newId
                if (rawPassTrimmed.isNotEmpty()) {
                    sealedSavedPassword = PasswordSecurity.sealAdminViewPassword(rawPassTrimmed)
                        .ifBlank { rawPassTrimmed }
                }
                if (rawPassTrimmed.isNotEmpty() || isPasswordLocked) {
                    isPasswordLocked = true
                    password = ""
                }
                showSavedPassword = false
                showEditablePassword = false
                lastSyncedUpdatedAt = System.currentTimeMillis()
                scope.launch { snackbarHostState.showSnackbar(savedMsg) }
            }.onFailure { err ->
                scope.launch {
                    snackbarHostState.showSnackbar(err.localizedMessage ?: "Failed to save")
                }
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
            androidx.compose.material3.Surface(color = MaterialTheme.colorScheme.surface) {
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
                            text = "Profile Form",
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
                        if (isAdmin && onDelete != null && activeId.isNotBlank()) {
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
                            onClick = {
                                activeCell = null
                                showPdfOptions = true
                            },
                            modifier = Modifier.testTag("uf_form_share_pdf_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PictureAsPdf,
                                contentDescription = stringResource(R.string.uf_share_pdf),
                                tint = TargetBlue
                            )
                        }
                        if (isAdmin) {
                            IconButton(
                                onClick = { triggerSave() },
                                enabled = !isSaving,
                                modifier = Modifier.testTag("uf_save_button")
                            ) {
                                if (isSaving) {
                                    CircularProgressIndicator(
                                        color = BrandCrimson,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(18.dp)
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Save,
                                        contentDescription = stringResource(R.string.uf_save),
                                        tint = BrandCrimson
                                    )
                                }
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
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
                photoHintText = if (isAdmin) "CLICK TO ADD PHOTO" else "PHOTO",
                onPickPhoto = {
                    if (isAdmin) {
                        photoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }
                },
                scale = s,
                enabled = isAdmin
            )

            SheetSectionBanner(
                title = "PROFILE FORM",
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
                    enabled = isAdmin,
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
                    enabled = isAdmin,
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
                    enabled = isAdmin,
                    capitalization = KeyboardCapitalization.Characters,
                    onActivate = { activeCell = ActiveUserCell.CenterHq },
                    onValueChange = { centerHq = it },
                    onNext = { activeCell = ActiveUserCell.CenterHq.nextCell() },
                    modifier = Modifier.weight(1f)
                )
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                SheetFieldLabelCell("SYSTEM ROLE -", labelW, height = rowH, scale = s)
                if (isAdmin && (systemRoleCustomMode || activeCell == ActiveUserCell.SystemRole)) {
                    TapToEditSheetValueCell(
                        isActive = activeCell == ActiveUserCell.SystemRole,
                        value = systemRole,
                        placeholder = "Enter Custom Role",
                        height = rowH,
                        scale = s,
                        enabled = isAdmin,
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
                        enabled = isAdmin,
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
                    enabled = isAdmin,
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
                    enabled = isAdmin,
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
                    placeholder = "user@gmail.com",
                    height = rowH,
                    scale = s,
                    enabled = isAdmin,
                    keyboardType = KeyboardType.Email,
                    onActivate = { activeCell = ActiveUserCell.EmailId },
                    onValueChange = { emailId = it },
                    onNext = { activeCell = ActiveUserCell.EmailId.nextCell() },
                    modifier = Modifier.weight(1f)
                )
            }

            if (isAdmin) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border((0.8f * s).coerceAtLeast(0.5f).dp, com.example.ui.components.FormSheetBorder)
                        .background(Color(0xFFEFF6FF))
                        .padding(horizontal = sdp(8f), vertical = sdp(4f))
                ) {
                    Text(
                        text = "TEAM CLOUD LINK: Enter employee's Gmail ID above so their phone joins this company automatically (no separate company setup needed).",
                        color = TargetBlue,
                        fontSize = ssp(8.5f),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            // Location fields strictly in State -> District -> Tehsil -> Village -> Pin Code order
            Row(modifier = Modifier.fillMaxWidth()) {
                SheetFieldLabelCell("STATE -", labelW, height = rowH, scale = s)
                if (isAdmin && (stateCustomMode || activeCell == ActiveUserCell.State)) {
                    TapToEditSheetValueCell(
                        isActive = activeCell == ActiveUserCell.State,
                        value = state,
                        placeholder = "Enter State",
                        height = rowH,
                        scale = s,
                        enabled = isAdmin,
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
                        enabled = isAdmin,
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
                SheetFieldLabelCell("DISTRICT -", labelW, height = rowH, scale = s)
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveUserCell.District,
                    value = district,
                    placeholder = "DISTRICT",
                    height = rowH,
                    scale = s,
                    enabled = isAdmin,
                    capitalization = KeyboardCapitalization.Characters,
                    onActivate = { activeCell = ActiveUserCell.District },
                    onValueChange = { district = it },
                    onNext = { activeCell = ActiveUserCell.District.nextCell() },
                    modifier = Modifier.weight(1f)
                )
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                SheetFieldLabelCell("TEHSIL -", labelW, height = rowH, scale = s)
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveUserCell.TalukaTehsil,
                    value = talukaTehsil,
                    placeholder = "TEHSIL",
                    height = rowH,
                    scale = s,
                    enabled = isAdmin,
                    capitalization = KeyboardCapitalization.Characters,
                    onActivate = { activeCell = ActiveUserCell.TalukaTehsil },
                    onValueChange = { talukaTehsil = it },
                    onNext = { activeCell = ActiveUserCell.TalukaTehsil.nextCell() },
                    modifier = Modifier.weight(1f)
                )
                SheetFieldLabelCell("VILLAGE -", labelW, height = rowH, scale = s)
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveUserCell.VillageCity,
                    value = villageCity,
                    placeholder = "VILLAGE",
                    height = rowH,
                    scale = s,
                    enabled = isAdmin,
                    capitalization = KeyboardCapitalization.Characters,
                    onActivate = { activeCell = ActiveUserCell.VillageCity },
                    onValueChange = { villageCity = it },
                    onNext = { activeCell = ActiveUserCell.VillageCity.nextCell() },
                    modifier = Modifier.weight(1f)
                )
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                SheetFieldLabelCell("PIN CODE -", labelW, height = rowH, scale = s)
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveUserCell.PinCode,
                    value = pinCode,
                    placeholder = "416409",
                    height = rowH,
                    scale = s,
                    enabled = isAdmin,
                    keyboardType = KeyboardType.Number,
                    onActivate = { activeCell = ActiveUserCell.PinCode },
                    onValueChange = { pinCode = it.filter { ch -> ch.isDigit() }.take(6) },
                    onNext = { activeCell = ActiveUserCell.PinCode.nextCell() },
                    modifier = Modifier.weight(1f)
                )
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                SheetFieldLabelCell("FULL ADDRESS -", labelW, height = rowH, scale = s)
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveUserCell.FullAddress,
                    value = fullAddress,
                    placeholder = "FULL ADDRESS",
                    height = rowH,
                    scale = s,
                    enabled = isAdmin,
                    capitalization = KeyboardCapitalization.Characters,
                    onActivate = { activeCell = ActiveUserCell.FullAddress },
                    onValueChange = { fullAddress = it },
                    onNext = { activeCell = ActiveUserCell.FullAddress.nextCell() },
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
                    enabled = isAdmin,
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
                    enabled = isAdmin,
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
                    enabled = isAdmin,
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
                    enabled = isAdmin,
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
                    enabled = isAdmin,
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
                    enabled = isAdmin,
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
                    enabled = isAdmin,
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
                    enabled = isAdmin,
                    onOptionSelected = { securityCheque = it },
                    modifier = Modifier.weight(0.72f)
                )
                SheetFieldLabelCell("CHEQUE NO -", labelW, height = rowH, scale = s)
                Row(
                    modifier = Modifier
                        .weight(1.28f)
                        .height(rowH)
                        .border((0.8f * s).coerceAtLeast(0.5f).dp, com.example.ui.components.FormSheetBorder)
                        .background(if (isAdmin) com.example.ui.components.FormSheetEditableBg else Color(0xFFF8FAFC))
                        .padding(horizontal = sdp(6f)),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(sdp(4f))
                ) {
                    Text(
                        text = "1)",
                        fontSize = ssp(9.5f),
                        fontWeight = FontWeight.ExtraBold,
                        color = com.example.ui.components.FormSheetDarkText
                    )
                    InlineBorderlessSheetInput(
                        isActive = activeCell == ActiveUserCell.ChequeNo1,
                        value = chequeNo1,
                        placeholder = "Cheque 1",
                        scale = s,
                        fontSize = ssp(10.5f),
                        keyboardType = KeyboardType.Number,
                        enabled = isAdmin,
                        onActivate = { activeCell = ActiveUserCell.ChequeNo1 },
                        onValueChange = { raw ->
                            if (raw.contains(' ')) {
                                val before = raw.substringBefore(' ').filter { it.isDigit() }.take(12)
                                val after = raw.substringAfter(' ').filter { it.isDigit() }.take(12)
                                if (before.isNotEmpty()) {
                                    chequeNo1 = before
                                    if (after.isNotEmpty()) chequeNo2 = after
                                    activeCell = ActiveUserCell.ChequeNo2
                                } else {
                                    chequeNo1 = raw.filter { it.isDigit() }.take(12)
                                }
                            } else {
                                chequeNo1 = raw.filter { it.isDigit() }.take(12)
                            }
                        },
                        onNext = { activeCell = ActiveUserCell.ChequeNo2 },
                        modifier = Modifier.weight(1f).testTag("uf_cheque_1_input")
                    )
                    Text(
                        text = "2)",
                        fontSize = ssp(9.5f),
                        fontWeight = FontWeight.ExtraBold,
                        color = com.example.ui.components.FormSheetDarkText
                    )
                    InlineBorderlessSheetInput(
                        isActive = activeCell == ActiveUserCell.ChequeNo2,
                        value = chequeNo2,
                        placeholder = "Cheque 2",
                        scale = s,
                        fontSize = ssp(10.5f),
                        keyboardType = KeyboardType.Number,
                        enabled = isAdmin,
                        onActivate = { activeCell = ActiveUserCell.ChequeNo2 },
                        onValueChange = { raw ->
                            chequeNo2 = raw.filter { it.isDigit() }.take(12)
                        },
                        onNext = { activeCell = if (isAdmin) ActiveUserCell.LoginId else null },
                        modifier = Modifier.weight(1f).testTag("uf_cheque_2_input")
                    )
                }
            }

            if (isAdmin) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("uf_login_access_section")
                ) {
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
                        if (isPasswordLocked) {
                            val revealedPassword = remember(sealedSavedPassword, showSavedPassword) {
                                if (showSavedPassword && sealedSavedPassword.isNotBlank()) {
                                    PasswordSecurity.unsealAdminViewPassword(sealedSavedPassword)
                                } else {
                                    ""
                                }
                            }
                            val canRevealPassword = remember(sealedSavedPassword) {
                                sealedSavedPassword.isNotBlank() &&
                                    PasswordSecurity.unsealAdminViewPassword(sealedSavedPassword).isNotBlank()
                            }
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(rowH)
                                    .border((0.8f * s).coerceAtLeast(0.5f).dp, com.example.ui.components.FormSheetBorder)
                                    .background(if (canRevealPassword) Color(0xFFF0FDF4) else Color(0xFFFFFBEB))
                                    .padding(horizontal = sdp(6f))
                                    .testTag("uf_password_locked_cell"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(sdp(4f))
                            ) {
                                Text(
                                    text = when {
                                        showSavedPassword && revealedPassword.isNotBlank() -> revealedPassword
                                        canRevealPassword -> "••••••••"
                                        else -> "Tap Set to view"
                                    },
                                    color = if (canRevealPassword) UserFormGreen else BrandCrimson,
                                    fontSize = ssp(10f),
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("uf_saved_password_value")
                                )
                                if (canRevealPassword) {
                                    Row(
                                        modifier = Modifier
                                            .border(
                                                (0.8f * s).coerceAtLeast(0.5f).dp,
                                                TargetBlue.copy(alpha = 0.45f),
                                                RoundedCornerShape(sdp(5f))
                                            )
                                            .background(Color(0xFFEFF6FF), RoundedCornerShape(sdp(5f)))
                                            .clickable { showSavedPassword = !showSavedPassword }
                                            .padding(horizontal = sdp(6f), vertical = sdp(3f))
                                            .testTag("uf_view_password_button"),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(sdp(3f))
                                    ) {
                                        Icon(
                                            imageVector = if (showSavedPassword) {
                                                Icons.Outlined.VisibilityOff
                                            } else {
                                                Icons.Outlined.Visibility
                                            },
                                            contentDescription = if (showSavedPassword) "Hide saved password" else "View saved password",
                                            tint = TargetBlue,
                                            modifier = Modifier.size(sdp(15f))
                                        )
                                        Text(
                                            text = if (showSavedPassword) "Hide" else "Show",
                                            color = TargetBlue,
                                            fontSize = ssp(9f),
                                            fontWeight = FontWeight.ExtraBold,
                                            maxLines = 1
                                        )
                                    }
                                    Text(
                                        text = "Reset",
                                        color = BrandCrimson,
                                        fontSize = ssp(9f),
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier
                                            .clickable { showChangePasswordConfirm = true }
                                            .padding(horizontal = sdp(4f), vertical = sdp(2f))
                                            .testTag("uf_password_change_trigger")
                                    )
                                } else {
                                    Row(
                                        modifier = Modifier
                                            .border(
                                                (0.8f * s).coerceAtLeast(0.5f).dp,
                                                BrandCrimson.copy(alpha = 0.55f),
                                                RoundedCornerShape(sdp(5f))
                                            )
                                            .background(Color(0xFFFEF2F2), RoundedCornerShape(sdp(5f)))
                                            .clickable {
                                                isPasswordLocked = false
                                                showSavedPassword = false
                                                showEditablePassword = true
                                                password = ""
                                                activeCell = ActiveUserCell.Password
                                            }
                                            .padding(horizontal = sdp(7f), vertical = sdp(3f))
                                            .testTag("uf_password_change_trigger"),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Set Password",
                                            color = BrandCrimson,
                                            fontSize = ssp(9f),
                                            fontWeight = FontWeight.ExtraBold,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        } else {
                            TapToEditSheetValueCell(
                                isActive = activeCell == ActiveUserCell.Password,
                                value = password,
                                placeholder = "Enter Password",
                                height = rowH,
                                scale = s,
                                visualTransformation = if (showEditablePassword) {
                                    VisualTransformation.None
                                } else {
                                    PasswordVisualTransformation()
                                },
                                onActivate = { activeCell = ActiveUserCell.Password },
                                onValueChange = { password = it },
                                onNext = { activeCell = ActiveUserCell.Password.nextCell() },
                                trailingContent = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(sdp(4f))
                                    ) {
                                        Icon(
                                            imageVector = if (showEditablePassword) {
                                                Icons.Outlined.VisibilityOff
                                            } else {
                                                Icons.Outlined.Visibility
                                            },
                                            contentDescription = if (showEditablePassword) "Hide password" else "Show password",
                                            tint = TargetBlue,
                                            modifier = Modifier
                                                .size(sdp(17f))
                                                .clickable { showEditablePassword = !showEditablePassword }
                                                .testTag("uf_edit_password_toggle")
                                        )
                                        if (password.isBlank()) {
                                            Icon(
                                                imageVector = Icons.Outlined.Casino,
                                                contentDescription = "Generate simple password",
                                                tint = TargetBlue,
                                                modifier = Modifier
                                                    .size(sdp(17f))
                                                    .clickable {
                                                        password = PasswordSecurity.generateSimplePassword()
                                                        showEditablePassword = true
                                                    }
                                            )
                                        }
                                    }
                                },
                                modifier = Modifier.weight(1f).testTag("uf_password_input")
                            )
                        }
                    }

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
            }

            Spacer(modifier = Modifier.height(sdp(20f)))
        }
    }

    if (showPdfOptions) {
        PdfActionChooserDialog(
            title = "Profile Form PDF",
            onDownloadPdf = { downloadPdf() },
            onSharePdf = { sharePdf() },
            onDismiss = { showPdfOptions = false }
        )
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

    if (showChangePasswordConfirm) {
        AlertDialog(
            onDismissRequest = { showChangePasswordConfirm = false },
            title = { Text("Reset Saved Password?", fontWeight = FontWeight.ExtraBold) },
            text = {
                Text(
                    "The existing password is saved and locked so it never changes automatically. Do you want to unlock and manually reset it?"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showChangePasswordConfirm = false
                        isPasswordLocked = false
                        showSavedPassword = false
                        showEditablePassword = true
                        password = ""
                        activeCell = ActiveUserCell.Password
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BrandCrimson)
                ) {
                    Text("Unlock & Reset")
                }
            },
            dismissButton = {
                TextButton(onClick = { showChangePasswordConfirm = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}
