package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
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
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.AccessPermissionResolver
import com.example.data.DesignationCatalog
import com.example.data.EmployeeCodeGenerator
import com.example.data.FormDropdownCatalogs
import com.example.data.UserFormRecord
import com.example.ui.components.AutoFitSingleLineText
import com.example.ui.components.InlineBorderlessSheetInput
import com.example.ui.components.LocalCompanyLogoPath
import com.example.ui.components.LocalCompanyProfile
import com.example.ui.components.PdfActionChooserDialog
import com.example.ui.components.ScaledFormPaperViewport
import com.example.ui.components.SheetFieldLabelCell
import com.example.ui.components.SheetHeaderWithPhoto
import com.example.ui.components.SheetSectionBanner
import com.example.ui.components.TapToEditSheetValueCell
import com.example.ui.components.TapToSelectDateSheetCell
import com.example.ui.components.TapToSelectMultiModuleDropdownCell
import com.example.ui.components.TapToSelectSheetDropdownCell
import com.example.ui.components.rememberUniversalFilePicker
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
private const val USER_MIN_ZOOM = 0.65f
private const val USER_MAX_ZOOM = 3.50f

private sealed interface ActiveUserCell {
    data object EmpCode : ActiveUserCell
    data object JoiningDate : ActiveUserCell
    data object FullName : ActiveUserCell
    data object Designation : ActiveUserCell
    data object CenterHq : ActiveUserCell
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
        FullName -> DateOfBirth
        DateOfBirth -> Designation
        Designation -> CenterHq
        CenterHq -> MobileNo
        MobileNo -> AltWhatsapp
        AltWhatsapp -> EmailId
        EmailId -> AadhaarNo
        AadhaarNo -> PinCode
        PinCode -> PanCardNo
        PanCardNo -> State
        State -> District
        District -> TalukaTehsil
        TalukaTehsil -> VillageCity
        VillageCity -> FullAddress
        FullAddress -> BankName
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
    profileRequestMode: Boolean = false,
    latestProfileRequest: com.example.data.ProfileUpdateRequest? = null,
    onSubmitProfileRequest: ((com.example.data.ProfileUpdateRequest, (Result<Unit>) -> Unit) -> Unit)? = null,
    onBack: () -> Unit,
    onDelete: (() -> Unit)? = null,
    onSave: (UserFormRecord, (Result<String>) -> Unit) -> Unit
) {
    val canEditPersonalFields = isAdmin || profileRequestMode
    val context = LocalContext.current
    remember { PasswordSecurity.init(context.applicationContext); true }
    val companyLogoPath = LocalCompanyLogoPath.current
    val companyProfile = LocalCompanyProfile.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val savedMsg = stringResource(R.string.uf_saved_msg)

    val isNewUser = initialRecord.id.isBlank()
    var activeId by rememberSaveable(initialRecord.id) { mutableStateOf(initialRecord.id) }
    val otherUsers = remember(existingUsers, activeId) {
        existingUsers.filter { it.id != activeId }
    }
    val generatedCodePair = remember(otherUsers) {
        EmployeeCodeGenerator.generateNextCodePair(otherUsers)
    }

    var activeCell by remember { mutableStateOf<ActiveUserCell?>(null) }
    var isSaving by remember { mutableStateOf(false) }
    var justSaved by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showPdfOptions by remember { mutableStateOf(false) }
    var userZoom by rememberSaveable { mutableFloatStateOf(1.0f) }

    BackHandler {
        activeCell = null
        onBack()
    }

    LaunchedEffect(justSaved) {
        if (justSaved) {
            kotlinx.coroutines.delay(1600L)
            justSaved = false
        }
    }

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
    var showSavedPassword by remember { mutableStateOf(true) }
    var showEditablePassword by remember { mutableStateOf(true) }
    var lastSyncedUpdatedAt by rememberSaveable(initialRecord.id) {
        mutableLongStateOf(initialRecord.updatedAtMillis)
    }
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

    LaunchedEffect(initialRecord.id, initialRecord.password, initialRecord.passwordHash) {
        if (initialRecord.password.isNotBlank() &&
            activeCell != ActiveUserCell.Password &&
            isPasswordLocked &&
            sealedSavedPassword != initialRecord.password
        ) {
            sealedSavedPassword = initialRecord.password
            isPasswordLocked = true
        } else if (initialRecord.id.isNotBlank() &&
            (initialRecord.password.isNotBlank() || initialRecord.passwordHash.isNotBlank()) &&
            !isPasswordLocked &&
            password.isBlank() &&
            activeCell != ActiveUserCell.Password
        ) {
            sealedSavedPassword = initialRecord.password
            isPasswordLocked = true
        }
    }

    LaunchedEffect(existingUsers, activeId) {
        if (activeId.isNotBlank() && !isSaving && activeCell == null) {
            val remote = existingUsers.firstOrNull { it.id == activeId }
            if (remote != null) {
                if (remote.password.isNotBlank() &&
                    (sealedSavedPassword.isBlank() ||
                        (remote.password != sealedSavedPassword &&
                            PasswordSecurity.unsealAdminViewPassword(remote.password).isNotBlank()))
                ) {
                    sealedSavedPassword = remote.password
                    isPasswordLocked = true
                }
                if (remote.updatedAtMillis > lastSyncedUpdatedAt) {
                    empCode = remote.empCode.ifBlank { generatedCodePair.first }
                    joiningDate = remote.joiningDate
                    fullName = remote.fullName
                    designation = remote.designation.ifBlank { DesignationCatalog.options[1] }
                    centerHq = remote.centerHq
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
    }

    val isOwnerAdmin = initialRecord.isOwnerAdmin || DesignationCatalog.isOwnerDesignation(designation)
    val computedAccessSummary = AccessPermissionResolver.formatAccessSummary(
        selectedIds = selectedModuleIds,
        isOwner = isOwnerAdmin
    )

    val photoPicker = rememberUniversalFilePicker(
        title = "Upload Staff Photo / File",
        subtitle = "Capture live via Camera or pick from Gallery, WhatsApp files, Downloads, or any format.",
        currentPhotoPath = photoPath,
        onRemovePhoto = if (canEditPersonalFields) ({ photoPath = "" }) else null
    ) { uri ->
        scope.launch {
            try {
                photoPath = PhotoStorageHelper.savePickedPhoto(context, uri, "user")
            } catch (_: Exception) {
                snackbarHostState.showSnackbar("Failed to load photo or file")
            }
        }
    }

    fun buildRecord(forPdf: Boolean = false): UserFormRecord {
        val serializedMods = if (isOwnerAdmin) {
            AccessPermissionResolver.ALL_MARKER
        } else {
            AccessPermissionResolver.serializeModuleIds(selectedModuleIds)
        }
        val resolvedPassword = when {
            !isPasswordLocked -> password.trim()
            forPdf && isAdmin && sealedSavedPassword.isNotBlank() ->
                PasswordSecurity.unsealAdminViewPassword(sealedSavedPassword)
            else -> ""
        }
        return initialRecord.copy(
            id = activeId,
            empCode = empCode.trim(),
            autoCodeLabel = autoCodeLabel,
            joiningDate = joiningDate.trim(),
            fullName = fullName.trim(),
            designation = designation.trim(),
            centerHq = centerHq.trim(),
            systemRole = DesignationCatalog.defaultSystemRoleFor(designation),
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
            password = resolvedPassword,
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
                    record = buildRecord(forPdf = true),
                    logoPath = companyLogoPath,
                    includeCredentials = isAdmin,
                    companyProfile = companyProfile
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
                    record = buildRecord(forPdf = true),
                    logoPath = companyLogoPath,
                    includeCredentials = isAdmin,
                    companyProfile = companyProfile
                )
                snackbarHostState.showSnackbar("PDF saved to $location")
            } catch (e: Exception) {
                snackbarHostState.showSnackbar(e.localizedMessage ?: "PDF download failed")
            }
        }
    }

    fun triggerSave() {
        if (!canEditPersonalFields || isSaving) return
        activeCell = null
        if (profileRequestMode && onSubmitProfileRequest != null) {
            if (fullName.trim().isEmpty()) {
                scope.launch { snackbarHostState.showSnackbar("Full Name is required") }
                return
            }
            isSaving = true
            val req = com.example.data.ProfileUpdateRequest(
                userId = activeId.ifBlank { initialRecord.id },
                requesterName = initialRecord.fullName.ifBlank { fullName.trim() },
                fullName = fullName.trim(),
                mobileNo = mobileNo.trim(),
                altWhatsapp = altWhatsapp.trim(),
                emailId = emailId.trim(),
                dateOfBirth = dateOfBirth.trim(),
                state = state.trim(),
                fullAddress = fullAddress.trim(),
                villageCity = villageCity.trim(),
                talukaTehsil = talukaTehsil.trim(),
                district = district.trim(),
                pinCode = pinCode.trim(),
                aadhaarNo = aadhaarNo.trim(),
                panCardNo = panCardNo.trim().uppercase(),
                bankName = bankName.trim(),
                bankAddress = bankAddress.trim(),
                accountNo = accountNo.trim(),
                ifscCode = ifscCode.trim().uppercase()
            )
            onSubmitProfileRequest(req) { result ->
                isSaving = false
                result.onSuccess {
                    justSaved = true
                    scope.launch {
                        snackbarHostState.showSnackbar("Profile update submitted for ASM / Admin approval")
                    }
                }.onFailure { err ->
                    scope.launch {
                        snackbarHostState.showSnackbar(err.localizedMessage ?: "Failed to submit update")
                    }
                }
            }
            return
        }
        val rawPassTrimmed = password.trim()
        if (!isPasswordLocked && rawPassTrimmed.isNotEmpty() && rawPassTrimmed.length < 4) {
            scope.launch {
                snackbarHostState.showSnackbar("Password must be at least 4 characters")
            }
            return
        }
        val rec = buildRecord()
        val normalizedName = rec.fullName.trim().replace(Regex("\\s+"), " ").lowercase(java.util.Locale.US)
        val duplicateNameUser = otherUsers.firstOrNull {
            it.fullName.trim().replace(Regex("\\s+"), " ").lowercase(java.util.Locale.US) == normalizedName
        }
        val mobile10 = rec.mobileNo.filter { it.isDigit() }.let { if (it.length >= 10) it.takeLast(10) else it }
        val duplicateMobileUser = if (mobile10.length >= 10) {
            otherUsers.firstOrNull { other ->
                val other10 = other.mobileNo.filter { it.isDigit() }.let { if (it.length >= 10) it.takeLast(10) else it }
                other10 == mobile10
            }
        } else {
            null
        }
        val missingError = when {
            rec.fullName.isBlank() -> "Full Name is required"
            duplicateNameUser != null -> "User '${duplicateNameUser.fullName}' already exists. Duplicate user is not allowed."
            rec.designation.isBlank() -> "Designation is required"
            rec.mobileNo.isBlank() -> "Mobile No is required"
            duplicateMobileUser != null -> "Mobile number '${rec.mobileNo}' is already registered for ${duplicateMobileUser.fullName}."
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
                if (rawPassTrimmed.isNotEmpty() || isPasswordLocked || hasExistingSavedPassword) {
                    isPasswordLocked = true
                    password = ""
                }
                showSavedPassword = true
                showEditablePassword = true
                justSaved = true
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
            androidx.compose.material3.Surface(
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 1.dp
            ) {
                Column(modifier = Modifier.statusBarsPadding()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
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
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (isAdmin && onDelete != null && activeId.isNotBlank()) {
                                Surface(
                                    onClick = { showDeleteConfirm = true },
                                    shape = RoundedCornerShape(9.dp),
                                    color = LogoutRed.copy(alpha = 0.08f),
                                    border = BorderStroke(1.dp, LogoutRed.copy(alpha = 0.45f)),
                                    modifier = Modifier
                                        .size(34.dp)
                                        .testTag("uf_form_delete_button")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Outlined.DeleteOutline,
                                            contentDescription = stringResource(R.string.ts_delete),
                                            tint = LogoutRed,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                            Surface(
                                onClick = {
                                    activeCell = null
                                    showPdfOptions = true
                                },
                                shape = RoundedCornerShape(9.dp),
                                color = TargetBlue.copy(alpha = 0.08f),
                                border = BorderStroke(1.dp, TargetBlue.copy(alpha = 0.55f)),
                                modifier = Modifier
                                    .size(34.dp)
                                    .testTag("uf_form_share_pdf_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Outlined.PictureAsPdf,
                                        contentDescription = "PDF",
                                        tint = TargetBlue,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            if (canEditPersonalFields) {
                                val pulseTransition = rememberInfiniteTransition(label = "ufSavePulse")
                                val pulseScale by pulseTransition.animateFloat(
                                    initialValue = 0.94f,
                                    targetValue = 1.08f,
                                    animationSpec = infiniteRepeatable(
                                        animation = tween(durationMillis = 950, easing = FastOutSlowInEasing),
                                        repeatMode = RepeatMode.Reverse
                                    ),
                                    label = "ufSavePulseScale"
                                )
                                val savedBounceScale by animateFloatAsState(
                                    targetValue = if (justSaved) 1.12f else 1f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                        stiffness = Spring.StiffnessMedium
                                    ),
                                    label = "ufSavedBounce"
                                )
                                Surface(
                                    onClick = { if (!isSaving) triggerSave() },
                                    enabled = !isSaving,
                                    shape = RoundedCornerShape(9.dp),
                                    color = if (justSaved) UserFormGreen else BrandCrimson,
                                    shadowElevation = 2.dp,
                                    modifier = Modifier
                                        .size(34.dp)
                                        .testTag("uf_save_button")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        when {
                                            isSaving -> CircularProgressIndicator(
                                                color = Color.White,
                                                strokeWidth = 2.dp,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            justSaved -> Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = stringResource(R.string.uf_save),
                                                tint = Color.White,
                                                modifier = Modifier
                                                    .size(19.dp)
                                                    .graphicsLayer {
                                                        scaleX = savedBounceScale
                                                        scaleY = savedBounceScale
                                                    }
                                            )
                                            else -> Icon(
                                                imageVector = Icons.Rounded.Save,
                                                contentDescription = stringResource(R.string.uf_save),
                                                tint = Color.White,
                                                modifier = Modifier
                                                    .size(18.dp)
                                                    .graphicsLayer {
                                                        scaleX = pulseScale
                                                        scaleY = pulseScale
                                                    }
                                            )
                                        }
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
            val labelW = sdp(120f)
            val rowH = sdp(46f)
            val lblMax = 14.8f
            val lblMin = 10.4f
            val valMax = 17.9f
            val valMin = 11.2f
            val pickMax = 16.9f
            val pickMin = 10.8f

            if (profileRequestMode && latestProfileRequest != null) {
                val bannerColor = when (latestProfileRequest.status) {
                    com.example.data.ProfileUpdateStatus.APPROVED -> UserFormGreen
                    com.example.data.ProfileUpdateStatus.REJECTED -> LogoutRed
                    else -> Color(0xFFD97706)
                }
                val bannerText = when (latestProfileRequest.status) {
                    com.example.data.ProfileUpdateStatus.APPROVED -> "Last update request approved by ${latestProfileRequest.reviewedByName.ifBlank { "Admin" }}"
                    com.example.data.ProfileUpdateStatus.REJECTED -> "Last update rejected${latestProfileRequest.reviewRemark.takeIf { it.isNotBlank() }?.let { ": $it" } ?: ""}"
                    else -> "Update request pending ASM / Admin approval"
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(bannerColor.copy(alpha = 0.12f))
                        .border((0.8f * s).coerceAtLeast(0.6f).dp, bannerColor.copy(alpha = 0.45f))
                        .padding(horizontal = sdp(10f), vertical = sdp(6f))
                ) {
                    Text(
                        text = bannerText,
                        color = bannerColor,
                        fontSize = ssp(10.8f),
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }

            SheetHeaderWithPhoto(
                showTaglineOrange = false,
                photoPath = photoPath,
                photoHintText = if (canEditPersonalFields) "CAMERA / GALLERY" else "PHOTO",
                onPickPhoto = {
                    if (canEditPersonalFields) {
                        photoPicker.open()
                    }
                },
                scale = s,
                enabled = canEditPersonalFields
            )

            SheetSectionBanner(
                title = "PROFILE FORM",
                backgroundColor = com.example.ui.components.FormSheetNavy,
                scale = s
            )

            Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                SheetFieldLabelCell(
                    label = "USER / EMP CODE NO -",
                    width = labelW,
                    height = rowH,
                    scale = s,
                    labelMaxFontSize = lblMax,
                    labelMinFontSize = lblMin,
                    modifier = Modifier.fillMaxHeight()
                )
                if (isAdmin) {
                    TapToEditSheetValueCell(
                        isActive = activeCell == ActiveUserCell.EmpCode,
                        value = empCode,
                        placeholder = generatedCodePair.first,
                        height = rowH,
                        scale = s,
                        maxLines = 1,
                        maxFontSize = valMax,
                        minFontSize = valMin,
                        valueColor = BrandCrimson,
                        capitalization = KeyboardCapitalization.Characters,
                        onActivate = { activeCell = ActiveUserCell.EmpCode },
                        onValueChange = { empCode = it },
                        onNext = { activeCell = ActiveUserCell.EmpCode.nextCell() },
                        modifier = Modifier.weight(1f).fillMaxHeight().testTag("uf_empcode_input")
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .heightIn(min = rowH)
                            .border((0.8f * s).coerceAtLeast(0.5f).dp, com.example.ui.components.FormSheetBorder)
                            .background(Color(0xFFF8FAFC))
                            .padding(horizontal = sdp(6f)),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        AutoFitSingleLineText(
                            text = if (isOwnerAdmin) "OWNER" else empCode.ifBlank { autoCodeLabel },
                            color = BrandCrimson,
                            maxFontSize = ssp(valMax),
                            minFontSize = ssp(valMin),
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                SheetFieldLabelCell(
                    label = "JOINING DATE -",
                    width = labelW,
                    height = rowH,
                    scale = s,
                    labelMaxFontSize = lblMax,
                    labelMinFontSize = lblMin,
                    modifier = Modifier.fillMaxHeight()
                )
                TapToSelectDateSheetCell(
                    value = joiningDate,
                    placeholder = "DD/MM/YYYY",
                    height = rowH,
                    scale = s,
                    maxFontSize = pickMax,
                    minFontSize = pickMin,
                    enabled = isAdmin,
                    onDateSelected = { joiningDate = it },
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
            }

            Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                SheetFieldLabelCell(
                    label = "FULL NAME -",
                    width = labelW,
                    height = rowH,
                    scale = s,
                    labelMaxFontSize = lblMax,
                    labelMinFontSize = lblMin,
                    modifier = Modifier.fillMaxHeight()
                )
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveUserCell.FullName,
                    value = fullName,
                    placeholder = "ENTER FULL NAME",
                    height = rowH,
                    scale = s,
                    maxLines = 1,
                    maxFontSize = valMax,
                    minFontSize = valMin,
                    enabled = canEditPersonalFields,
                    capitalization = KeyboardCapitalization.Characters,
                    onActivate = { activeCell = ActiveUserCell.FullName },
                    onValueChange = { newName ->
                        fullName = newName
                        if (isNewUser && !loginIdManuallyEdited) {
                            loginId = EmployeeCodeGenerator.generateSimpleLoginId(newName, empCode, otherUsers)
                        }
                    },
                    onNext = { activeCell = ActiveUserCell.FullName.nextCell() },
                    modifier = Modifier.weight(1f).fillMaxHeight().testTag("uf_fullname_input")
                )
                SheetFieldLabelCell(
                    label = "DATE OF BIRTH -",
                    width = labelW,
                    height = rowH,
                    scale = s,
                    labelMaxFontSize = lblMax,
                    labelMinFontSize = lblMin,
                    modifier = Modifier.fillMaxHeight()
                )
                TapToSelectDateSheetCell(
                    value = dateOfBirth,
                    placeholder = "DD/MM/YYYY",
                    height = rowH,
                    scale = s,
                    maxFontSize = pickMax,
                    minFontSize = pickMin,
                    enabled = canEditPersonalFields,
                    onDateSelected = { dateOfBirth = it },
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
            }

            Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                SheetFieldLabelCell(
                    label = "DESIGNATION -",
                    width = labelW,
                    height = rowH,
                    scale = s,
                    labelMaxFontSize = lblMax,
                    labelMinFontSize = lblMin,
                    modifier = Modifier.fillMaxHeight()
                )
                if (isAdmin && (designationCustomMode || activeCell == ActiveUserCell.Designation)) {
                    TapToEditSheetValueCell(
                        isActive = activeCell == ActiveUserCell.Designation,
                        value = if (designation == DesignationCatalog.OTHER_OPTION) "" else designation,
                        placeholder = "Type Designation",
                        height = rowH,
                        scale = s,
                        maxLines = 1,
                        maxFontSize = valMax,
                        minFontSize = valMin,
                        capitalization = KeyboardCapitalization.Words,
                        onActivate = { activeCell = ActiveUserCell.Designation },
                        onValueChange = { designation = it },
                        onNext = {
                            designationCustomMode = false
                            activeCell = ActiveUserCell.Designation.nextCell()
                        },
                        modifier = Modifier.weight(1f).fillMaxHeight().testTag("custom_designation_input")
                    )
                } else {
                    TapToSelectSheetDropdownCell(
                        value = designation,
                        placeholder = "Select Designation",
                        options = DesignationCatalog.options,
                        height = rowH,
                        scale = s,
                        singleLine = true,
                        maxFontSize = pickMax,
                        minFontSize = pickMin,
                        enabled = isAdmin,
                        onOptionSelected = { newDesig ->
                            designationCustomMode = false
                            designation = newDesig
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
                        modifier = Modifier.weight(1f).fillMaxHeight().testTag("designation_dropdown_trigger")
                    )
                }
                SheetFieldLabelCell(
                    label = "CENTER (HQ) -",
                    width = labelW,
                    height = rowH,
                    scale = s,
                    labelMaxFontSize = lblMax,
                    labelMinFontSize = lblMin,
                    modifier = Modifier.fillMaxHeight()
                )
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveUserCell.CenterHq,
                    value = centerHq,
                    placeholder = "HEADQUARTER",
                    height = rowH,
                    scale = s,
                    maxLines = 1,
                    maxFontSize = valMax,
                    minFontSize = valMin,
                    enabled = isAdmin,
                    capitalization = KeyboardCapitalization.Characters,
                    onActivate = { activeCell = ActiveUserCell.CenterHq },
                    onValueChange = { centerHq = it },
                    onNext = { activeCell = ActiveUserCell.CenterHq.nextCell() },
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
            }

            Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                SheetFieldLabelCell(
                    label = "MOBILE NO -",
                    width = labelW,
                    height = rowH,
                    scale = s,
                    labelMaxFontSize = lblMax,
                    labelMinFontSize = lblMin,
                    modifier = Modifier.fillMaxHeight()
                )
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveUserCell.MobileNo,
                    value = mobileNo,
                    placeholder = "10 DIGIT MOBILE",
                    height = rowH,
                    scale = s,
                    maxLines = 1,
                    maxFontSize = valMax,
                    minFontSize = valMin,
                    enabled = canEditPersonalFields,
                    keyboardType = KeyboardType.Phone,
                    onActivate = { activeCell = ActiveUserCell.MobileNo },
                    onValueChange = { mobileNo = it.filter { ch -> ch.isDigit() || ch == '+' }.take(14) },
                    onNext = { activeCell = ActiveUserCell.MobileNo.nextCell() },
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
                SheetFieldLabelCell(
                    label = "ALT / WHATSAPP -",
                    width = labelW,
                    height = rowH,
                    scale = s,
                    labelMaxFontSize = lblMax,
                    labelMinFontSize = lblMin,
                    modifier = Modifier.fillMaxHeight()
                )
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveUserCell.AltWhatsapp,
                    value = altWhatsapp,
                    placeholder = "ALT CONTACT",
                    height = rowH,
                    scale = s,
                    maxLines = 1,
                    maxFontSize = valMax,
                    minFontSize = valMin,
                    enabled = canEditPersonalFields,
                    keyboardType = KeyboardType.Phone,
                    onActivate = { activeCell = ActiveUserCell.AltWhatsapp },
                    onValueChange = { altWhatsapp = it.filter { ch -> ch.isDigit() || ch == '+' }.take(14) },
                    onNext = { activeCell = ActiveUserCell.AltWhatsapp.nextCell() },
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
            }

            Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                SheetFieldLabelCell(
                    label = "EMAIL ID -",
                    width = labelW,
                    height = rowH,
                    scale = s,
                    labelMaxFontSize = lblMax,
                    labelMinFontSize = lblMin,
                    modifier = Modifier.fillMaxHeight()
                )
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveUserCell.EmailId,
                    value = emailId,
                    placeholder = "user@gmail.com",
                    height = rowH,
                    scale = s,
                    maxLines = 1,
                    maxFontSize = valMax,
                    minFontSize = valMin,
                    enabled = canEditPersonalFields,
                    keyboardType = KeyboardType.Email,
                    onActivate = { activeCell = ActiveUserCell.EmailId },
                    onValueChange = { emailId = it },
                    onNext = { activeCell = ActiveUserCell.EmailId.nextCell() },
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
                SheetFieldLabelCell(
                    label = "AADHAAR NO -",
                    width = labelW,
                    height = rowH,
                    scale = s,
                    labelMaxFontSize = lblMax,
                    labelMinFontSize = lblMin,
                    modifier = Modifier.fillMaxHeight()
                )
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveUserCell.AadhaarNo,
                    value = aadhaarNo,
                    placeholder = "12 DIGIT AADHAAR",
                    height = rowH,
                    scale = s,
                    maxLines = 1,
                    maxFontSize = valMax,
                    minFontSize = valMin,
                    enabled = canEditPersonalFields,
                    keyboardType = KeyboardType.Number,
                    onActivate = { activeCell = ActiveUserCell.AadhaarNo },
                    onValueChange = { aadhaarNo = it.filter { ch -> ch.isDigit() || ch == ' ' }.take(14) },
                    onNext = { activeCell = ActiveUserCell.AadhaarNo.nextCell() },
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
            }

            Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                SheetFieldLabelCell(
                    label = "PIN CODE -",
                    width = labelW,
                    height = rowH,
                    scale = s,
                    labelMaxFontSize = lblMax,
                    labelMinFontSize = lblMin,
                    modifier = Modifier.fillMaxHeight()
                )
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveUserCell.PinCode,
                    value = pinCode,
                    placeholder = "416409",
                    height = rowH,
                    scale = s,
                    maxLines = 1,
                    maxFontSize = valMax,
                    minFontSize = valMin,
                    enabled = canEditPersonalFields,
                    keyboardType = KeyboardType.Number,
                    onActivate = { activeCell = ActiveUserCell.PinCode },
                    onValueChange = { pinCode = it.filter { ch -> ch.isDigit() }.take(6) },
                    onNext = { activeCell = ActiveUserCell.PinCode.nextCell() },
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
                SheetFieldLabelCell(
                    label = "PAN CARD NO -",
                    width = labelW,
                    height = rowH,
                    scale = s,
                    labelMaxFontSize = lblMax,
                    labelMinFontSize = lblMin,
                    modifier = Modifier.fillMaxHeight()
                )
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveUserCell.PanCardNo,
                    value = panCardNo,
                    placeholder = "ABCDE1234F",
                    height = rowH,
                    scale = s,
                    maxLines = 1,
                    maxFontSize = valMax,
                    minFontSize = valMin,
                    enabled = canEditPersonalFields,
                    capitalization = KeyboardCapitalization.Characters,
                    onActivate = { activeCell = ActiveUserCell.PanCardNo },
                    onValueChange = { panCardNo = it.uppercase().take(10) },
                    onNext = { activeCell = ActiveUserCell.PanCardNo.nextCell() },
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
            }

            // Location fields in State -> District -> Tehsil -> Village order
            Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                SheetFieldLabelCell(
                    label = "STATE -",
                    width = labelW,
                    height = rowH,
                    scale = s,
                    labelMaxFontSize = lblMax,
                    labelMinFontSize = lblMin,
                    modifier = Modifier.fillMaxHeight()
                )
                if (canEditPersonalFields && (stateCustomMode || activeCell == ActiveUserCell.State)) {
                    TapToEditSheetValueCell(
                        isActive = activeCell == ActiveUserCell.State,
                        value = state,
                        placeholder = "Enter State",
                        height = rowH,
                        scale = s,
                        maxLines = 1,
                        maxFontSize = valMax,
                        minFontSize = valMin,
                        enabled = canEditPersonalFields,
                        capitalization = KeyboardCapitalization.Words,
                        onActivate = { activeCell = ActiveUserCell.State },
                        onValueChange = { state = it },
                        onNext = {
                            stateCustomMode = false
                            activeCell = ActiveUserCell.State.nextCell()
                        },
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                } else {
                    TapToSelectSheetDropdownCell(
                        value = state,
                        placeholder = "Select State",
                        options = FormDropdownCatalogs.states,
                        height = rowH,
                        scale = s,
                        singleLine = true,
                        maxFontSize = pickMax,
                        minFontSize = pickMin,
                        enabled = canEditPersonalFields,
                        onOptionSelected = { selectedState ->
                            stateCustomMode = false
                            state = FormDropdownCatalogs.toEnglishState(selectedState)
                        },
                        onCustomSelected = {
                            stateCustomMode = true
                            activeCell = ActiveUserCell.State
                        },
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                }
                SheetFieldLabelCell(
                    label = "DISTRICT -",
                    width = labelW,
                    height = rowH,
                    scale = s,
                    labelMaxFontSize = lblMax,
                    labelMinFontSize = lblMin,
                    modifier = Modifier.fillMaxHeight()
                )
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveUserCell.District,
                    value = district,
                    placeholder = "DISTRICT",
                    height = rowH,
                    scale = s,
                    maxLines = 1,
                    maxFontSize = valMax,
                    minFontSize = valMin,
                    enabled = canEditPersonalFields,
                    capitalization = KeyboardCapitalization.Characters,
                    onActivate = { activeCell = ActiveUserCell.District },
                    onValueChange = { district = it },
                    onNext = { activeCell = ActiveUserCell.District.nextCell() },
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
            }

            Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                SheetFieldLabelCell(
                    label = "TEHSIL -",
                    width = labelW,
                    height = rowH,
                    scale = s,
                    labelMaxFontSize = lblMax,
                    labelMinFontSize = lblMin,
                    modifier = Modifier.fillMaxHeight()
                )
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveUserCell.TalukaTehsil,
                    value = talukaTehsil,
                    placeholder = "TEHSIL",
                    height = rowH,
                    scale = s,
                    maxLines = 1,
                    maxFontSize = valMax,
                    minFontSize = valMin,
                    enabled = canEditPersonalFields,
                    capitalization = KeyboardCapitalization.Characters,
                    onActivate = { activeCell = ActiveUserCell.TalukaTehsil },
                    onValueChange = { talukaTehsil = it },
                    onNext = { activeCell = ActiveUserCell.TalukaTehsil.nextCell() },
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
                SheetFieldLabelCell(
                    label = "VILLAGE -",
                    width = labelW,
                    height = rowH,
                    scale = s,
                    labelMaxFontSize = lblMax,
                    labelMinFontSize = lblMin,
                    modifier = Modifier.fillMaxHeight()
                )
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveUserCell.VillageCity,
                    value = villageCity,
                    placeholder = "VILLAGE",
                    height = rowH,
                    scale = s,
                    maxLines = 1,
                    maxFontSize = valMax,
                    minFontSize = valMin,
                    enabled = canEditPersonalFields,
                    capitalization = KeyboardCapitalization.Characters,
                    onActivate = { activeCell = ActiveUserCell.VillageCity },
                    onValueChange = { villageCity = it },
                    onNext = { activeCell = ActiveUserCell.VillageCity.nextCell() },
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
            }

            Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                SheetFieldLabelCell(
                    label = "FULL ADDRESS -",
                    width = labelW,
                    height = rowH,
                    scale = s,
                    labelMaxFontSize = lblMax,
                    labelMinFontSize = lblMin,
                    modifier = Modifier.fillMaxHeight()
                )
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveUserCell.FullAddress,
                    value = fullAddress,
                    placeholder = "FULL ADDRESS",
                    height = rowH,
                    scale = s,
                    maxLines = 2,
                    maxFontSize = valMax,
                    minFontSize = valMin,
                    enabled = canEditPersonalFields,
                    capitalization = KeyboardCapitalization.Characters,
                    onActivate = { activeCell = ActiveUserCell.FullAddress },
                    onValueChange = { fullAddress = it },
                    onNext = { activeCell = ActiveUserCell.FullAddress.nextCell() },
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
            }

            SheetSectionBanner(
                title = "BANKING & SECURITY CHEQUE DETAILS",
                backgroundColor = com.example.ui.components.FormSheetNavy,
                scale = s
            )

            Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                SheetFieldLabelCell(
                    label = "BANK NAME -",
                    width = labelW,
                    height = rowH,
                    scale = s,
                    labelMaxFontSize = lblMax,
                    labelMinFontSize = lblMin,
                    modifier = Modifier.fillMaxHeight()
                )
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveUserCell.BankName,
                    value = bankName,
                    placeholder = "BANK NAME (E.G. STATE BANK OF INDIA)",
                    height = rowH,
                    scale = s,
                    maxLines = 1,
                    maxFontSize = valMax,
                    minFontSize = valMin,
                    enabled = canEditPersonalFields,
                    capitalization = KeyboardCapitalization.Characters,
                    onActivate = { activeCell = ActiveUserCell.BankName },
                    onValueChange = { bankName = it },
                    onNext = { activeCell = ActiveUserCell.BankName.nextCell() },
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
            }

            Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                SheetFieldLabelCell(
                    label = "BANK ADDRESS -",
                    width = labelW,
                    height = rowH,
                    scale = s,
                    labelMaxFontSize = lblMax,
                    labelMinFontSize = lblMin,
                    modifier = Modifier.fillMaxHeight()
                )
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveUserCell.BankAddress,
                    value = bankAddress,
                    placeholder = "BRANCH / BANK ADDRESS",
                    height = rowH,
                    scale = s,
                    maxLines = 1,
                    maxFontSize = valMax,
                    minFontSize = valMin,
                    enabled = canEditPersonalFields,
                    capitalization = KeyboardCapitalization.Characters,
                    onActivate = { activeCell = ActiveUserCell.BankAddress },
                    onValueChange = { bankAddress = it },
                    onNext = { activeCell = ActiveUserCell.BankAddress.nextCell() },
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
            }

            Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                SheetFieldLabelCell(
                    label = "ACCOUNT NO -",
                    width = labelW,
                    height = rowH,
                    scale = s,
                    labelMaxFontSize = lblMax,
                    labelMinFontSize = lblMin,
                    modifier = Modifier.fillMaxHeight()
                )
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveUserCell.AccountNo,
                    value = accountNo,
                    placeholder = "ACCOUNT NUMBER",
                    height = rowH,
                    scale = s,
                    maxLines = 1,
                    maxFontSize = valMax,
                    minFontSize = valMin,
                    enabled = canEditPersonalFields,
                    keyboardType = KeyboardType.Number,
                    onActivate = { activeCell = ActiveUserCell.AccountNo },
                    onValueChange = { accountNo = it.filter { ch -> ch.isDigit() } },
                    onNext = { activeCell = ActiveUserCell.AccountNo.nextCell() },
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
                SheetFieldLabelCell(
                    label = "IFSC CODE -",
                    width = labelW,
                    height = rowH,
                    scale = s,
                    labelMaxFontSize = lblMax,
                    labelMinFontSize = lblMin,
                    modifier = Modifier.fillMaxHeight()
                )
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveUserCell.IfscCode,
                    value = ifscCode,
                    placeholder = "SBIN000XXXX",
                    height = rowH,
                    scale = s,
                    maxLines = 1,
                    maxFontSize = valMax,
                    minFontSize = valMin,
                    enabled = canEditPersonalFields,
                    capitalization = KeyboardCapitalization.Characters,
                    onActivate = { activeCell = ActiveUserCell.IfscCode },
                    onValueChange = { ifscCode = it.uppercase().take(11) },
                    onNext = { activeCell = ActiveUserCell.IfscCode.nextCell() },
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
            }

            // Combined Security Cheque (YES/NO) directly opposite Cheque No 1 & 2 on the same row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
                    .background(Color.White),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SheetFieldLabelCell(
                    label = "SECURITY CHEQUE -",
                    width = labelW,
                    height = rowH,
                    scale = s,
                    labelMaxFontSize = lblMax,
                    labelMinFontSize = lblMin,
                    modifier = Modifier.fillMaxHeight()
                )
                TapToSelectSheetDropdownCell(
                    value = securityCheque,
                    placeholder = "NO (नाही)",
                    options = FormDropdownCatalogs.securityChequeOptions,
                    height = rowH,
                    scale = s,
                    singleLine = true,
                    maxFontSize = pickMax,
                    minFontSize = pickMin,
                    enabled = isAdmin,
                    onOptionSelected = { securityCheque = it },
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
                SheetFieldLabelCell(
                    label = "CHEQUE NO -",
                    width = labelW,
                    height = rowH,
                    scale = s,
                    labelMaxFontSize = lblMax,
                    labelMinFontSize = lblMin,
                    modifier = Modifier.fillMaxHeight()
                )
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .border((0.8f * s).coerceAtLeast(0.5f).dp, com.example.ui.components.FormSheetBorder)
                        .background(if (isAdmin) com.example.ui.components.FormSheetEditableBg else Color(0xFFF8FAFC))
                        .padding(horizontal = sdp(6f), vertical = sdp(3f)),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(sdp(4f))
                ) {
                    Text(
                        text = "1",
                        fontSize = ssp(12.2f),
                        fontWeight = FontWeight.ExtraBold,
                        color = BrandCrimson,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = sdp(2f))
                    )
                    InlineBorderlessSheetInput(
                        isActive = activeCell == ActiveUserCell.ChequeNo1,
                        value = chequeNo1,
                        placeholder = "1",
                        scale = s,
                        fontSize = ssp(13.0f),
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
                    Box(
                        modifier = Modifier
                            .width((0.8f * s).coerceAtLeast(0.6f).dp)
                            .fillMaxHeight()
                            .background(com.example.ui.components.FormSheetBorder.copy(alpha = 0.45f))
                    )
                    Text(
                        text = "2",
                        fontSize = ssp(12.2f),
                        fontWeight = FontWeight.ExtraBold,
                        color = BrandCrimson,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = sdp(2f))
                    )
                    InlineBorderlessSheetInput(
                        isActive = activeCell == ActiveUserCell.ChequeNo2,
                        value = chequeNo2,
                        placeholder = "2",
                        scale = s,
                        fontSize = ssp(13.0f),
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

                    Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                        SheetFieldLabelCell(
                            label = "LOGIN ID -",
                            width = labelW,
                            height = rowH,
                            scale = s,
                            labelMaxFontSize = lblMax,
                            labelMinFontSize = lblMin,
                            modifier = Modifier.fillMaxHeight()
                        )
                        TapToEditSheetValueCell(
                            isActive = activeCell == ActiveUserCell.LoginId,
                            value = loginId,
                            placeholder = "pravin01",
                            height = rowH,
                            scale = s,
                            maxLines = 1,
                            maxFontSize = valMax,
                            minFontSize = valMin,
                            valueColor = UserFormGreen,
                            onActivate = { activeCell = ActiveUserCell.LoginId },
                            onValueChange = {
                                loginId = it
                                loginIdManuallyEdited = true
                            },
                            onNext = { activeCell = ActiveUserCell.LoginId.nextCell() },
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        )
                        SheetFieldLabelCell(
                            label = "PASSWORD -",
                            width = labelW,
                            height = rowH,
                            scale = s,
                            labelMaxFontSize = lblMax,
                            labelMinFontSize = lblMin,
                            modifier = Modifier.fillMaxHeight()
                        )
                        if (isPasswordLocked) {
                            val revealedPassword = remember(sealedSavedPassword) {
                                if (sealedSavedPassword.isNotBlank()) {
                                    PasswordSecurity.unsealAdminViewPassword(sealedSavedPassword)
                                } else {
                                    ""
                                }
                            }
                            val canRevealPassword = revealedPassword.isNotBlank()
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = rowH)
                                    .fillMaxHeight()
                                    .border((0.8f * s).coerceAtLeast(0.5f).dp, com.example.ui.components.FormSheetBorder)
                                    .background(if (canRevealPassword) Color(0xFFF0FDF4) else Color(0xFFFFFBEB))
                                    .then(
                                        if (!canRevealPassword) {
                                            Modifier.clickable {
                                                isPasswordLocked = false
                                                showEditablePassword = true
                                                password = ""
                                                activeCell = ActiveUserCell.Password
                                            }
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .padding(horizontal = sdp(6f), vertical = sdp(4f))
                                    .testTag("uf_password_locked_cell"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(sdp(4f))
                            ) {
                                AutoFitSingleLineText(
                                    text = when {
                                        canRevealPassword && showSavedPassword -> revealedPassword
                                        canRevealPassword -> "••••••••"
                                        else -> "Tap to set"
                                    },
                                    color = if (canRevealPassword) UserFormGreen else BrandCrimson,
                                    maxFontSize = ssp(valMax),
                                    minFontSize = ssp(valMin),
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.weight(1f),
                                    textModifier = Modifier.testTag("uf_saved_password_value")
                                )
                                if (canRevealPassword) {
                                    Box(
                                        modifier = Modifier
                                            .size(sdp(20f))
                                            .clip(RoundedCornerShape(sdp(4f)))
                                            .clickable { showSavedPassword = !showSavedPassword }
                                            .testTag("uf_view_password_button"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if (showSavedPassword) {
                                                Icons.Outlined.VisibilityOff
                                            } else {
                                                Icons.Outlined.Visibility
                                            },
                                            contentDescription = if (showSavedPassword) "Hide saved password" else "View saved password",
                                            tint = TargetBlue,
                                            modifier = Modifier.size(sdp(14f))
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier
                                        .border(
                                            (0.8f * s).coerceAtLeast(0.5f).dp,
                                            TargetBlue.copy(alpha = 0.55f),
                                            RoundedCornerShape(sdp(4f))
                                        )
                                        .background(Color(0xFFEFF6FF), RoundedCornerShape(sdp(4f)))
                                        .clip(RoundedCornerShape(sdp(4f)))
                                        .clickable {
                                            isPasswordLocked = false
                                            showEditablePassword = true
                                            password = revealedPassword
                                            activeCell = ActiveUserCell.Password
                                        }
                                        .padding(horizontal = sdp(5f), vertical = sdp(2.5f))
                                        .testTag("uf_password_change_trigger"),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (canRevealPassword) "Change" else "Set",
                                        color = TargetBlue,
                                        fontSize = ssp(10.2f),
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        } else {
                            TapToEditSheetValueCell(
                                isActive = activeCell == ActiveUserCell.Password,
                                value = password,
                                placeholder = "Enter Password",
                                height = rowH,
                                scale = s,
                                maxLines = 1,
                                maxFontSize = valMax,
                                minFontSize = valMin,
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
                                        horizontalArrangement = Arrangement.spacedBy(sdp(3f))
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(sdp(20f))
                                                .clip(RoundedCornerShape(sdp(4f)))
                                                .clickable { showEditablePassword = !showEditablePassword }
                                                .testTag("uf_edit_password_toggle"),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = if (showEditablePassword) {
                                                    Icons.Outlined.VisibilityOff
                                                } else {
                                                    Icons.Outlined.Visibility
                                                },
                                                contentDescription = if (showEditablePassword) "Hide password" else "Show password",
                                                tint = TargetBlue,
                                                modifier = Modifier.size(sdp(14f))
                                            )
                                        }
                                        if (password.isBlank()) {
                                            Box(
                                                modifier = Modifier
                                                    .size(sdp(20f))
                                                    .clip(RoundedCornerShape(sdp(4f)))
                                                    .clickable {
                                                        password = PasswordSecurity.generateSimplePassword()
                                                        showEditablePassword = true
                                                    },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.Casino,
                                                    contentDescription = "Generate simple password",
                                                    tint = TargetBlue,
                                                    modifier = Modifier.size(sdp(14f))
                                                )
                                            }
                                        }
                                    }
                                },
                                modifier = Modifier.weight(1f).fillMaxHeight().testTag("uf_password_input")
                            )
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                        SheetFieldLabelCell(
                            label = "ACCOUNT STATUS -",
                            width = labelW,
                            height = rowH,
                            scale = s,
                            labelMaxFontSize = lblMax,
                            labelMinFontSize = lblMin,
                            modifier = Modifier.fillMaxHeight()
                        )
                        TapToSelectSheetDropdownCell(
                            value = accountStatus,
                            placeholder = "ACTIVE",
                            options = FormDropdownCatalogs.accountStatusOptions,
                            height = rowH,
                            valueColor = if (accountStatus == "ACTIVE") UserFormGreen else BrandCrimson,
                            scale = s,
                            singleLine = true,
                            maxFontSize = pickMax,
                            minFontSize = pickMin,
                            onOptionSelected = { accountStatus = it },
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        )
                        SheetFieldLabelCell(
                            label = "MODULE ACCESS -",
                            width = labelW,
                            height = rowH,
                            scale = s,
                            labelMaxFontSize = lblMax,
                            labelMinFontSize = lblMin,
                            modifier = Modifier.fillMaxHeight()
                        )
                        TapToSelectMultiModuleDropdownCell(
                            selectedModuleIds = selectedModuleIds,
                            isOwnerAdmin = isOwnerAdmin,
                            height = rowH,
                            scale = s,
                            maxFontSize = pickMax,
                            minFontSize = pickMin,
                            onSelectionChange = { selectedModuleIds = it },
                            modifier = Modifier.weight(1f).fillMaxHeight().testTag("module_access_dropdown_trigger")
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
}
