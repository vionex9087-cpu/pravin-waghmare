package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.CompanyProfileInfo
import com.example.data.OperationsAccessHelper
import com.example.data.ProfileUpdateRequest
import com.example.data.ProfileUpdateRequestStore
import com.example.data.ProfileUpdateStatus
import com.example.data.SyncOverviewState
import com.example.data.UserFormRecord
import com.example.data.UserProfile
import com.example.ui.components.BlackwormLogoMark
import com.example.ui.components.rememberUniversalFilePicker
import com.example.ui.icons.AdminPanelSettings
import com.example.ui.icons.CalendarMonth
import com.example.ui.icons.CloudDone
import com.example.ui.icons.CloudSync
import com.example.ui.icons.DeleteOutline
import com.example.ui.icons.Restore
import com.example.ui.icons.Storefront
import com.example.ui.icons.UploadFile
import com.example.ui.icons.Visibility
import com.example.ui.icons.VisibilityOff
import com.example.ui.icons.WarningAmber
import com.example.ui.theme.BrandCrimson
import com.example.ui.theme.BrandCrimsonDark
import com.example.ui.theme.BrandLeafGreen
import com.example.ui.theme.LogoutRed
import com.example.util.PhotoStorageHelper
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    userProfile: UserProfile,
    syncOverview: SyncOverviewState = SyncOverviewState(),
    onOpenSyncCenter: () -> Unit = {},
    onBack: () -> Unit,
    onUpdateCompanyLogo: (String) -> Unit,
    onRevealAdminPassword: ((String) -> Unit) -> Unit = { it("") },
    onUpdateAdminProfile: (
        fullName: String,
        mobileNumber: String,
        emailId: String,
        dateOfBirth: String,
        loginId: String,
        newPassword: String,
        (Result<Unit>) -> Unit
    ) -> Unit = { _, _, _, _, _, _, cb -> cb(Result.success(Unit)) },
    onUpdateCompanyProfile: (CompanyProfileInfo, (Result<Unit>) -> Unit) -> Unit = { _, cb -> cb(Result.success(Unit)) },
    onDeleteAccount: (currentPassword: String, (Result<Unit>) -> Unit) -> Unit = { _, cb -> cb(Result.success(Unit)) },
    onLogout: () -> Unit,
    ownerRegisteredMobile: String = "",
    onVerifyOwnerLocationMobile: ((String, (Boolean) -> Unit) -> Unit)? = null,
    onOpenHiddenLocation: () -> Unit = {},
    currentUserRecord: UserFormRecord? = null,
    profileUpdateRequests: List<ProfileUpdateRequest> = emptyList(),
    onSubmitProfileUpdateRequest: (ProfileUpdateRequest, (Result<Unit>) -> Unit) -> Unit = { _, cb -> cb(Result.success(Unit)) },
    onReviewProfileUpdateRequest: (requestId: String, approve: Boolean, remark: String, (Result<Unit>) -> Unit) -> Unit = { _, _, _, cb -> cb(Result.success(Unit)) }
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val logoUpdatedMessage = stringResource(R.string.settings_logo_updated)
    val canEditAdmin = userProfile.isAdmin
    var showLogoOptions by remember { mutableStateOf(false) }

    BackHandler(onBack = onBack)

    // Viewable Admin password state
    var revealedAdminPassword by remember { mutableStateOf("") }
    var isPasswordVisible by remember { mutableStateOf(false) }

    val showHiddenOwnerStatus = OperationsAccessHelper.isHiddenLocationOwner(userProfile)
    var showVerifyMobileDialog by remember { mutableStateOf(false) }
    var verifyMobileInput by remember { mutableStateOf("") }
    var verifyMobileError by remember { mutableStateOf("") }

    LaunchedEffect(canEditAdmin) {
        if (canEditAdmin) {
            onRevealAdminPassword { decrypted ->
                if (decrypted.isNotBlank()) {
                    revealedAdminPassword = decrypted
                    isPasswordVisible = true
                }
            }
        }
    }

    // Edit Company Info dialog state
    var showEditCompanyDialog by remember { mutableStateOf(false) }
    var compName by remember(userProfile.companyProfile) { mutableStateOf(userProfile.companyProfile.companyName) }
    var compTagline by remember(userProfile.companyProfile) { mutableStateOf(userProfile.companyProfile.tagline) }
    var compCin by remember(userProfile.companyProfile) { mutableStateOf(userProfile.companyProfile.cinNumber) }
    var compGst by remember(userProfile.companyProfile) { mutableStateOf(userProfile.companyProfile.gstNumber) }
    var compAddress by remember(userProfile.companyProfile) { mutableStateOf(userProfile.companyProfile.address) }
    var compEmail by remember(userProfile.companyProfile) { mutableStateOf(userProfile.companyProfile.email) }
    var compMobile by remember(userProfile.companyProfile) { mutableStateOf(userProfile.companyProfile.mobileNumber) }
    var compCustomerCare by remember(userProfile.companyProfile) { mutableStateOf(userProfile.companyProfile.customerCareNumber) }
    var compBankHolder by remember(userProfile.companyProfile) { mutableStateOf(userProfile.companyProfile.bankAccountHolderName) }
    var compBankName by remember(userProfile.companyProfile) { mutableStateOf(userProfile.companyProfile.bankName) }
    var compBankBranch by remember(userProfile.companyProfile) { mutableStateOf(userProfile.companyProfile.bankBranchName) }
    var compBankAccount by remember(userProfile.companyProfile) { mutableStateOf(userProfile.companyProfile.bankAccountNumber) }
    var compBankIfsc by remember(userProfile.companyProfile) { mutableStateOf(userProfile.companyProfile.bankIfscCode) }
    var compBankType by remember(userProfile.companyProfile) { mutableStateOf(userProfile.companyProfile.bankAccountType) }
    var compBankUpi by remember(userProfile.companyProfile) { mutableStateOf(userProfile.companyProfile.bankUpiId) }
    var companyEditError by remember { mutableStateOf("") }

    // Edit Admin Personal Info dialog state
    var showEditAdminDialog by remember { mutableStateOf(false) }
    var adminName by remember(userProfile) { mutableStateOf(userProfile.fullName) }
    var adminMobile by remember(userProfile) { mutableStateOf(userProfile.ownerMobile) }
    var adminEmail by remember(userProfile) { mutableStateOf(userProfile.ownerEmail) }
    var adminDob by remember(userProfile) { mutableStateOf(userProfile.ownerDob) }
    var adminLoginId by remember(userProfile) { mutableStateOf(userProfile.ownerLoginId) }
    var adminNewPassword by remember { mutableStateOf("") }
    var showEditAdminPass by remember { mutableStateOf(false) }
    var showAdminDobPicker by remember { mutableStateOf(false) }
    var adminEditError by remember { mutableStateOf("") }

    // Delete Account dialog state
    var showDeleteAccountDialog by remember { mutableStateOf(false) }
    var deleteConfirmPassword by remember { mutableStateOf("") }
    var showDeletePassword by remember { mutableStateOf(false) }
    var deleteError by remember { mutableStateOf("") }
    var isDeleteBusy by remember { mutableStateOf(false) }

    // Non-admin Profile Update Request dialog state (excludes login/access details)
    val canApproveProfileUpdates = ProfileUpdateRequestStore.canApproveProfileUpdates(userProfile)
    var showProfileUpdateDialog by remember { mutableStateOf(false) }
    var reqFullName by remember(currentUserRecord, userProfile.fullName) { mutableStateOf(currentUserRecord?.fullName?.ifBlank { userProfile.fullName } ?: userProfile.fullName) }
    var reqMobile by remember(currentUserRecord) { mutableStateOf(currentUserRecord?.mobileNo.orEmpty()) }
    var reqAltWhatsapp by remember(currentUserRecord) { mutableStateOf(currentUserRecord?.altWhatsapp.orEmpty()) }
    var reqEmail by remember(currentUserRecord) { mutableStateOf(currentUserRecord?.emailId.orEmpty()) }
    var reqDob by remember(currentUserRecord) { mutableStateOf(currentUserRecord?.dateOfBirth.orEmpty()) }
    var reqAddress by remember(currentUserRecord) { mutableStateOf(currentUserRecord?.fullAddress.orEmpty()) }
    var reqVillage by remember(currentUserRecord) { mutableStateOf(currentUserRecord?.villageCity.orEmpty()) }
    var reqDistrict by remember(currentUserRecord) { mutableStateOf(currentUserRecord?.district.orEmpty()) }
    var reqPin by remember(currentUserRecord) { mutableStateOf(currentUserRecord?.pinCode.orEmpty()) }
    var reqBankName by remember(currentUserRecord) { mutableStateOf(currentUserRecord?.bankName.orEmpty()) }
    var reqAccountNo by remember(currentUserRecord) { mutableStateOf(currentUserRecord?.accountNo.orEmpty()) }
    var reqIfsc by remember(currentUserRecord) { mutableStateOf(currentUserRecord?.ifscCode.orEmpty()) }
    var profileReqError by remember { mutableStateOf("") }

    val logoPicker = rememberUniversalFilePicker(
        title = "Upload Company Logo",
        subtitle = "Capture via Camera or pick any logo image, WhatsApp file, PDF, or gallery photo.",
        currentPhotoPath = userProfile.companyLogoPath,
        onRemovePhoto = if (canEditAdmin && userProfile.companyLogoPath.isNotBlank()) {
            { onUpdateCompanyLogo("") }
        } else null
    ) { uri ->
        if (canEditAdmin) {
            scope.launch {
                try {
                    val savedPath = PhotoStorageHelper.savePickedPhoto(context, uri, "company_logo")
                    onUpdateCompanyLogo(savedPath)
                    snackbarHostState.showSnackbar(logoUpdatedMessage)
                } catch (_: Exception) {
                    snackbarHostState.showSnackbar("Failed to load logo image")
                }
            }
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 1.dp
            ) {
                Column(modifier = Modifier.statusBarsPadding()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(58.dp)
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("settings_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back)
                            )
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.module_settings),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = onOpenSyncCenter,
                            modifier = Modifier.testTag("settings_cloud_status_icon")
                        ) {
                            val syncTint = when {
                                !syncOverview.isOnline -> Color(0xFFF59E0B)
                                syncOverview.failedCount > 0 -> BrandCrimson
                                syncOverview.isCloudLinked -> BrandLeafGreen
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                            Icon(
                                imageVector = if (syncOverview.isCloudLinked) Icons.Outlined.CloudDone else Icons.Outlined.CloudSync,
                                contentDescription = "Backup & Sync Status",
                                tint = syncTint
                            )
                        }
                    }
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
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
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // 1. Company Logo (Editable ONLY by Owner/Admin; display-only for Users)
                if (canEditAdmin) {
                    Surface(
                        onClick = { showLogoOptions = true },
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        shadowElevation = 1.5.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_logo_click_area")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 20.dp, horizontal = 18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color.White,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(width = 128.dp, height = 92.dp)
                                        .padding(8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    BlackwormLogoMark(
                                        logoPathOverride = userProfile.companyLogoPath,
                                        maxWidth = 112.dp,
                                        maxHeight = 76.dp
                                    )
                                }
                            }
                            Text(
                                text = stringResource(R.string.settings_logo_section),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Tap to upload or change company logo",
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        shadowElevation = 1.5.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 20.dp, horizontal = 18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color.White,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(width = 128.dp, height = 92.dp)
                                        .padding(8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    BlackwormLogoMark(
                                        logoPathOverride = userProfile.companyLogoPath,
                                        maxWidth = 112.dp,
                                        maxHeight = 76.dp
                                    )
                                }
                            }
                            Text(
                                text = userProfile.companyProfile.displayCompanyName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = BrandCrimsonDark
                            )
                            if (userProfile.companyProfile.contactDisplayLine.isNotBlank()) {
                                Text(
                                    text = userProfile.companyProfile.contactDisplayLine,
                                    fontSize = 11.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // 2. Company Information — visible to ALL users (expanded by default for non-admins; editable by Owner/Admin only)
                run {
                    val info = userProfile.companyProfile
                    var isCompanyInfoExpanded by rememberSaveable(canEditAdmin) { mutableStateOf(!canEditAdmin) }
                    val companyChevronAngle by animateFloatAsState(
                        targetValue = if (isCompanyInfoExpanded) 180f else 0f,
                        animationSpec = spring(stiffness = 450f),
                        label = "companyChevron"
                    )
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        shadowElevation = 1.5.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_company_info_card")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable(
                                        role = Role.Button,
                                        onClick = { isCompanyInfoExpanded = !isCompanyInfoExpanded }
                                    )
                                    .padding(horizontal = 4.dp, vertical = 10.dp)
                                    .testTag("settings_company_info_header"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Storefront,
                                    contentDescription = null,
                                    tint = BrandCrimson,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Company Information",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.weight(1f)
                                )
                                ChevronDownGlyph(
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .size(20.dp)
                                        .graphicsLayer { rotationZ = companyChevronAngle }
                                )
                            }

                            AnimatedVisibility(
                                visible = isCompanyInfoExpanded,
                                enter = expandVertically() + fadeIn(),
                                exit = shrinkVertically() + fadeOut()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 4.dp, bottom = 6.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Box(modifier = Modifier.weight(1f)) {
                                            SettingsInfoRow("Company Name", info.displayCompanyName)
                                        }
                                        if (canEditAdmin) {
                                            IconButton(
                                                onClick = {
                                                    compName = info.companyName
                                                    compTagline = info.tagline
                                                    compCin = info.cinNumber
                                                    compGst = info.gstNumber
                                                    compAddress = info.address
                                                    compEmail = info.email
                                                    compMobile = info.mobileNumber
                                                    compCustomerCare = info.customerCareNumber
                                                    compBankHolder = info.bankAccountHolderName
                                                    compBankName = info.bankName
                                                    compBankBranch = info.bankBranchName
                                                    compBankAccount = info.bankAccountNumber
                                                    compBankIfsc = info.bankIfscCode
                                                    compBankType = info.bankAccountType.ifBlank { "Current" }
                                                    compBankUpi = info.bankUpiId
                                                    companyEditError = ""
                                                    showEditCompanyDialog = true
                                                },
                                                modifier = Modifier.testTag("settings_edit_company_button")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.Edit,
                                                    contentDescription = "Edit Company Information",
                                                    tint = BrandCrimson,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }
                                    }
                                    SettingsInfoRow("Tagline", info.displayTagline)
                                    SettingsInfoRow("CIN Number", info.displayCin.ifBlank { "Not set" })
                                    SettingsInfoRow("GST Number", info.displayGst.ifBlank { "Not set" })
                                    SettingsInfoRow("Address", info.displayAddress.ifBlank { "Not set" })
                                    SettingsInfoRow("Company Email", info.displayEmail.ifBlank { "Not set" })
                                    SettingsInfoRow("Mobile Number", info.displayMobile.ifBlank { "Not set" })
                                    SettingsInfoRow("Customer Care", info.customerCareNumber.ifBlank { "Not set" })
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    Text(
                                        text = "Bank Account Details",
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = BrandCrimson
                                    )
                                    SettingsInfoRow("Account Holder", info.bankAccountHolderName.ifBlank { "Not set" })
                                    SettingsInfoRow("Bank Name", info.bankName.ifBlank { "Not set" })
                                    SettingsInfoRow("Branch", info.bankBranchName.ifBlank { "Not set" })
                                    SettingsInfoRow("Account Number", info.bankAccountNumber.ifBlank { "Not set" })
                                    SettingsInfoRow("IFSC Code", info.bankIfscCode.ifBlank { "Not set" })
                                    SettingsInfoRow("Account Type", info.bankAccountType.ifBlank { "Current" })
                                    if (info.bankUpiId.isNotBlank()) {
                                        SettingsInfoRow("UPI ID", info.bankUpiId)
                                    }
                                    if (info.bankUpdatedBy.isNotBlank()) {
                                        Text(
                                            text = "Last updated by: ${info.bankUpdatedBy}",
                                            fontSize = 10.5.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // My Profile Update moved to Dashboard -> Profile Form tile for non-admin users.

                // 2C. Owner / ASM Pending Profile Update Approvals Queue
                if (canApproveProfileUpdates) {
                    val pendingReqs = remember(profileUpdateRequests) {
                        profileUpdateRequests.filter { it.status == ProfileUpdateStatus.PENDING }
                    }
                    if (pendingReqs.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.2.dp, BrandCrimson.copy(alpha = 0.45f)),
                            shadowElevation = 2.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_pending_profile_updates_card")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "Pending Profile Updates (${pendingReqs.size})",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = BrandCrimson
                                )
                                pendingReqs.forEach { req ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = req.requesterName.ifBlank { req.fullName },
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                            Text(
                                                text = req.summaryLine(),
                                                fontSize = 11.5.sp,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Button(
                                                    onClick = {
                                                        onReviewProfileUpdateRequest(req.id, true, "Approved") { res ->
                                                            scope.launch {
                                                                snackbarHostState.showSnackbar(
                                                                    if (res.isSuccess) "Profile update approved & applied."
                                                                    else res.exceptionOrNull()?.localizedMessage ?: "Failed to approve"
                                                                )
                                                            }
                                                        }
                                                    },
                                                    colors = ButtonDefaults.buttonColors(containerColor = BrandLeafGreen),
                                                    shape = RoundedCornerShape(8.dp),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(48.dp)
                                                        .testTag("approve_profile_req_${req.id}")
                                                ) {
                                                    Text("Approve", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                                }
                                                OutlinedButton(
                                                    onClick = {
                                                        onReviewProfileUpdateRequest(req.id, false, "Rejected by reviewer") { res ->
                                                            scope.launch {
                                                                snackbarHostState.showSnackbar(
                                                                    if (res.isSuccess) "Profile update rejected."
                                                                    else res.exceptionOrNull()?.localizedMessage ?: "Failed to reject"
                                                                )
                                                            }
                                                        }
                                                    },
                                                    shape = RoundedCornerShape(8.dp),
                                                    border = BorderStroke(1.dp, LogoutRed),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(48.dp)
                                                        .testTag("reject_profile_req_${req.id}")
                                                ) {
                                                    Text("Reject", color = LogoutRed, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 3. Admin Personal Information (Collapsed by default; tap header to expand)
                if (canEditAdmin) {
                    var isAdminInfoExpanded by rememberSaveable { mutableStateOf(false) }
                    val adminChevronAngle by animateFloatAsState(
                        targetValue = if (isAdminInfoExpanded) 180f else 0f,
                        animationSpec = spring(stiffness = 450f),
                        label = "adminChevron"
                    )
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        shadowElevation = 1.5.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_admin_info_card")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable(
                                        role = Role.Button,
                                        onClick = { isAdminInfoExpanded = !isAdminInfoExpanded }
                                    )
                                    .padding(horizontal = 4.dp, vertical = 10.dp)
                                    .testTag("settings_admin_info_header"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.AdminPanelSettings,
                                    contentDescription = null,
                                    tint = BrandCrimson,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Admin Personal Information",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.weight(1f)
                                )
                                ChevronDownGlyph(
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .size(20.dp)
                                        .graphicsLayer { rotationZ = adminChevronAngle }
                                )
                            }

                            AnimatedVisibility(
                                visible = isAdminInfoExpanded,
                                enter = expandVertically() + fadeIn(),
                                exit = shrinkVertically() + fadeOut()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 4.dp, bottom = 6.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Box(modifier = Modifier.weight(1f)) {
                                            SettingsInfoRow("Full Name", userProfile.fullName.ifBlank { "Not set" })
                                        }
                                        IconButton(
                                            onClick = {
                                                adminName = userProfile.fullName
                                                adminMobile = userProfile.ownerMobile
                                                adminEmail = userProfile.ownerEmail
                                                adminDob = userProfile.ownerDob
                                                adminLoginId = userProfile.ownerLoginId
                                                adminNewPassword = ""
                                                adminEditError = ""
                                                showEditAdminDialog = true
                                            },
                                            modifier = Modifier.testTag("settings_edit_admin_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Edit,
                                                contentDescription = "Edit Admin Information",
                                                tint = BrandCrimson,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                    SettingsInfoRow("Mobile Number", userProfile.ownerMobile.ifBlank { "Not set" })
                                    SettingsInfoRow("Email ID", userProfile.ownerEmail.ifBlank { "Not set" })
                                    SettingsInfoRow("Date of Birth", userProfile.ownerDob.ifBlank { "Not set" })
                                    SettingsInfoRow("Login ID", userProfile.ownerLoginId.ifBlank { "Not set" })

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Password",
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                text = if (isPasswordVisible) {
                                                    revealedAdminPassword.ifBlank { "Unavailable (Change via Edit)" }
                                                } else {
                                                    "••••••••"
                                                },
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.testTag("settings_admin_password_value")
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                if (!isPasswordVisible) {
                                                    onRevealAdminPassword { decrypted ->
                                                        revealedAdminPassword = decrypted
                                                        isPasswordVisible = true
                                                    }
                                                } else {
                                                    isPasswordVisible = false
                                                }
                                            },
                                            modifier = Modifier.testTag("settings_view_admin_password_button")
                                        ) {
                                            Icon(
                                                imageVector = if (isPasswordVisible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                                contentDescription = if (isPasswordVisible) "Hide Password" else "Show Password",
                                                tint = BrandCrimson
                                            )
                                        }
                                    }

                                    if (showHiddenOwnerStatus) {
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "Account Status",
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Surface(
                                                onClick = {
                                                    verifyMobileInput = ""
                                                    verifyMobileError = ""
                                                    showVerifyMobileDialog = !showVerifyMobileDialog
                                                },
                                                shape = RoundedCornerShape(8.dp),
                                                color = BrandLeafGreen.copy(alpha = 0.14f),
                                                border = BorderStroke(1.dp, BrandLeafGreen.copy(alpha = 0.4f)),
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .testTag("settings_owner_account_status_active")
                                            ) {
                                                Text(
                                                    text = "Active",
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = BrandLeafGreen,
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                                )
                                            }
                                        }
                                        if (showVerifyMobileDialog) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(top = 6.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                OutlinedTextField(
                                                    value = verifyMobileInput,
                                                    onValueChange = {
                                                        verifyMobileInput = it.filter { ch -> ch.isDigit() }.take(12)
                                                        verifyMobileError = ""
                                                    },
                                                    label = { Text("Registered Mobile Number") },
                                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                                    singleLine = true,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .testTag("hidden_location_mobile_input")
                                                )
                                                if (verifyMobileError.isNotBlank()) {
                                                    Text(
                                                        text = verifyMobileError,
                                                        fontSize = 11.5.sp,
                                                        color = LogoutRed,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                }
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                                                ) {
                                                    TextButton(onClick = { showVerifyMobileDialog = false }) {
                                                        Text("Cancel")
                                                    }
                                                    Button(
                                                        onClick = {
                                                            val entered = verifyMobileInput.filter { it.isDigit() }.takeLast(10)
                                                            if (entered.length < 10) {
                                                                verifyMobileError = "Enter valid 10-digit mobile number"
                                                                return@Button
                                                            }
                                                            val checkDone: (Boolean) -> Unit = { ok ->
                                                                if (ok) {
                                                                    showVerifyMobileDialog = false
                                                                    verifyMobileInput = ""
                                                                    onOpenHiddenLocation()
                                                                } else {
                                                                    verifyMobileError = "Mobile number does not match your registered form number"
                                                                }
                                                            }
                                                            if (onVerifyOwnerLocationMobile != null) {
                                                                onVerifyOwnerLocationMobile(entered, checkDone)
                                                            } else {
                                                                val expected = ownerRegisteredMobile.ifBlank { userProfile.ownerMobile }
                                                                    .filter { it.isDigit() }
                                                                    .takeLast(10)
                                                                checkDone(expected.length >= 10 && entered == expected)
                                                            }
                                                        },
                                                        colors = ButtonDefaults.buttonColors(containerColor = BrandCrimson),
                                                        modifier = Modifier.testTag("hidden_location_mobile_verify_button")
                                                    ) {
                                                        Text("Verify")
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 4. Compact Logout & Delete Account Controls
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val logoutInteraction = remember { MutableInteractionSource() }
                    val logoutPressed by logoutInteraction.collectIsPressedAsState()
                    val logoutPressScale by animateFloatAsState(
                        targetValue = if (logoutPressed) 0.96f else 1f,
                        animationSpec = spring(dampingRatio = 0.6f),
                        label = "logoutScale"
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, LogoutRed.copy(alpha = 0.65f)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .widthIn(min = 172.dp, max = 236.dp)
                            .heightIn(min = 38.dp)
                            .graphicsLayer {
                                scaleX = logoutPressScale
                                scaleY = logoutPressScale
                            }
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(
                                interactionSource = logoutInteraction,
                                indication = null,
                                role = Role.Button,
                                onClick = onLogout
                            )
                            .testTag("settings_logout_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AnimatedPowerLogoutIcon(
                                tint = LogoutRed,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(7.dp))
                            Text(
                                text = stringResource(R.string.action_logout),
                                color = LogoutRed,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    if (canEditAdmin) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = LogoutRed.copy(alpha = 0.10f),
                            border = BorderStroke(0.9.dp, LogoutRed.copy(alpha = 0.42f)),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .widthIn(min = 216.dp, max = 264.dp)
                                .heightIn(min = 36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(
                                    role = Role.Button,
                                    onClick = {
                                        deleteConfirmPassword = ""
                                        deleteError = ""
                                        showDeleteAccountDialog = true
                                    }
                                )
                                .testTag("settings_delete_account_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = null,
                                    tint = LogoutRed,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Delete Account Permanently",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = LogoutRed
                                )
                            }
                        }
                    }
                }
            }
        }
    }



    if (showLogoOptions && canEditAdmin) {
        AlertDialog(
            onDismissRequest = { showLogoOptions = false },
            title = { Text(stringResource(R.string.settings_logo_section), fontWeight = FontWeight.ExtraBold) },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            showLogoOptions = false
                            logoPicker.openUploadSheet()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = BrandCrimson),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("settings_upload_logo_button")
                    ) {
                        Icon(
                            Icons.Outlined.UploadFile,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.settings_upload_logo),
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (userProfile.companyLogoPath.isNotBlank()) {
                        OutlinedButton(
                            onClick = {
                                showLogoOptions = false
                                onUpdateCompanyLogo("")
                                scope.launch {
                                    snackbarHostState.showSnackbar("Reset to default logo")
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Icon(
                                Icons.Outlined.Restore,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.settings_reset_logo),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLogoOptions = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (showEditCompanyDialog && canEditAdmin) {
        AlertDialog(
            onDismissRequest = { showEditCompanyDialog = false },
            title = { Text("Edit Company Information", fontWeight = FontWeight.ExtraBold) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = compName,
                        onValueChange = { compName = it },
                        label = { Text("Company Name *") },
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("edit_company_name_input")
                    )
                    OutlinedTextField(
                        value = compTagline,
                        onValueChange = { compTagline = it },
                        label = { Text("Tagline") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = compCin,
                        onValueChange = { compCin = it },
                        label = { Text("CIN Number") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = compGst,
                        onValueChange = { compGst = it },
                        label = { Text("GST Number") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = compAddress,
                        onValueChange = { compAddress = it },
                        label = { Text("Company Address") },
                        minLines = 2,
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = compEmail,
                        onValueChange = { compEmail = it },
                        label = { Text("Company Email ID") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = compMobile,
                        onValueChange = { compMobile = it },
                        label = { Text("Company Mobile Number") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = compCustomerCare,
                        onValueChange = { compCustomerCare = it },
                        label = { Text("Customer Care Number") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    HorizontalDivider()
                    Text(
                        text = "Bank Account Details (Admin Only)",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = BrandCrimson
                    )
                    OutlinedTextField(
                        value = compBankHolder,
                        onValueChange = { compBankHolder = it },
                        label = { Text("Account Holder Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = compBankName,
                        onValueChange = { compBankName = it },
                        label = { Text("Bank Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = compBankBranch,
                        onValueChange = { compBankBranch = it },
                        label = { Text("Branch Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = compBankAccount,
                        onValueChange = { compBankAccount = it.filter { ch -> ch.isDigit() }.take(18) },
                        label = { Text("Account Number (9–18 digits)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("company_bank_account_input")
                    )
                    OutlinedTextField(
                        value = compBankIfsc,
                        onValueChange = { compBankIfsc = it.uppercase().take(11) },
                        label = { Text("IFSC Code (e.g. SBIN0001234)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("company_bank_ifsc_input")
                    )
                    OutlinedTextField(
                        value = compBankType,
                        onValueChange = { compBankType = it },
                        label = { Text("Account Type (Current / Savings)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = compBankUpi,
                        onValueChange = { compBankUpi = it },
                        label = { Text("UPI ID (Optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (companyEditError.isNotBlank()) {
                        Text(
                            text = companyEditError,
                            color = MaterialTheme.colorScheme.error,
                            fontSize = 12.sp
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (!com.example.data.CompanyProfileInfo.isValidBankAccountNumber(compBankAccount)) {
                            companyEditError = "Account Number must be 9 to 18 digits."
                            return@Button
                        }
                        if (!com.example.data.CompanyProfileInfo.isValidIfscCode(compBankIfsc)) {
                            companyEditError = "Invalid IFSC Code (format: ABCD0123456)."
                            return@Button
                        }
                        val updated = userProfile.companyProfile.copy(
                            companyId = userProfile.companyId.ifBlank { userProfile.companyProfile.companyId },
                            companyName = compName.trim(),
                            tagline = compTagline.trim(),
                            cinNumber = compCin.trim(),
                            gstNumber = compGst.trim(),
                            address = compAddress.trim(),
                            email = compEmail.trim(),
                            mobileNumber = compMobile.trim(),
                            customerCareNumber = compCustomerCare.trim(),
                            bankAccountHolderName = compBankHolder.trim(),
                            bankName = compBankName.trim(),
                            bankBranchName = compBankBranch.trim(),
                            bankAccountNumber = compBankAccount.trim(),
                            bankIfscCode = compBankIfsc.trim().uppercase(),
                            bankAccountType = compBankType.trim().ifBlank { "Current" },
                            bankUpiId = compBankUpi.trim(),
                            bankUpdatedBy = userProfile.fullName.ifBlank { "Admin" },
                            updatedAtMillis = System.currentTimeMillis()
                        )
                        onUpdateCompanyProfile(updated) { res ->
                            res.onSuccess {
                                showEditCompanyDialog = false
                                scope.launch {
                                    snackbarHostState.showSnackbar("Company information updated")
                                }
                            }.onFailure { err ->
                                companyEditError = err.localizedMessage ?: "Failed to update company info"
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BrandCrimson),
                    modifier = Modifier.testTag("save_company_info_button")
                ) {
                    Text("Save", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditCompanyDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (showEditAdminDialog && canEditAdmin) {
        AlertDialog(
            onDismissRequest = { showEditAdminDialog = false },
            title = { Text("Edit Admin Personal Info", fontWeight = FontWeight.ExtraBold) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = adminName,
                        onValueChange = { adminName = it },
                        label = { Text("Full Name *") },
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("edit_admin_name_input")
                    )
                    OutlinedTextField(
                        value = adminMobile,
                        onValueChange = { input -> adminMobile = input.filter { it.isDigit() }.take(10) },
                        label = { Text("Mobile Number *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = adminEmail,
                        onValueChange = { adminEmail = it },
                        label = { Text("Email ID *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = adminDob,
                        onValueChange = { adminDob = it },
                        label = { Text("Date of Birth (DD/MM/YYYY) *") },
                        trailingIcon = {
                            IconButton(onClick = { showAdminDobPicker = true }) {
                                Icon(
                                    imageVector = Icons.Outlined.CalendarMonth,
                                    contentDescription = "Select Date of Birth",
                                    tint = BrandCrimson
                                )
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = adminLoginId,
                        onValueChange = { adminLoginId = it },
                        label = { Text("Login ID *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = adminNewPassword,
                        onValueChange = { adminNewPassword = it },
                        label = { Text("New Password (optional)") },
                        placeholder = { Text("Leave blank to keep existing") },
                        trailingIcon = {
                            IconButton(onClick = { showEditAdminPass = !showEditAdminPass }) {
                                Icon(
                                    imageVector = if (showEditAdminPass) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                    contentDescription = "Toggle password"
                                )
                            }
                        },
                        visualTransformation = if (showEditAdminPass) VisualTransformation.None else PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("edit_admin_password_input")
                    )
                    if (adminEditError.isNotBlank()) {
                        Text(
                            text = adminEditError,
                            color = MaterialTheme.colorScheme.error,
                            fontSize = 12.sp
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateAdminProfile(
                            adminName,
                            adminMobile,
                            adminEmail,
                            adminDob,
                            adminLoginId,
                            adminNewPassword
                        ) { res ->
                            res.onSuccess {
                                if (adminNewPassword.isNotBlank()) {
                                    revealedAdminPassword = adminNewPassword.trim()
                                }
                                showEditAdminDialog = false
                                scope.launch {
                                    snackbarHostState.showSnackbar("Admin profile updated")
                                }
                            }.onFailure { err ->
                                adminEditError = err.localizedMessage ?: "Update failed"
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BrandCrimson),
                    modifier = Modifier.testTag("save_admin_info_button")
                ) {
                    Text("Save", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditAdminDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (showAdminDobPicker) {
        val pickerState = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { showAdminDobPicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                            adminDob = formatSettingsPickerDate(millis)
                        }
                        showAdminDobPicker = false
                    }
                ) {
                    Text("OK", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAdminDobPicker = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }

    if (showDeleteAccountDialog && canEditAdmin) {
        AlertDialog(
            onDismissRequest = { if (!isDeleteBusy) showDeleteAccountDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Outlined.WarningAmber,
                    contentDescription = null,
                    tint = LogoutRed,
                    modifier = Modifier.size(34.dp)
                )
            },
            title = {
                Text(
                    text = "Delete Account Permanently?",
                    fontWeight = FontWeight.ExtraBold,
                    color = LogoutRed
                )
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        color = LogoutRed.copy(alpha = 0.08f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, LogoutRed.copy(alpha = 0.35f))
                    ) {
                        Text(
                            text = "Data Recovery शक्य नसून सर्व कंपनी, कर्मचारी व सर्व रेकॉर्ड्स कायमचे डिलीट होतील.\n\nThis action permanently erases your company, all employees, forms, sheets and cloud backups.",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = LogoutRed,
                            modifier = Modifier.padding(10.dp)
                        )
                    }

                    OutlinedTextField(
                        value = deleteConfirmPassword,
                        onValueChange = { deleteConfirmPassword = it },
                        label = { Text("Enter Current Admin Password *") },
                        trailingIcon = {
                            IconButton(onClick = { showDeletePassword = !showDeletePassword }) {
                                Icon(
                                    imageVector = if (showDeletePassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                    contentDescription = "Toggle password"
                                )
                            }
                        },
                        visualTransformation = if (showDeletePassword) VisualTransformation.None else PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("delete_account_password_input")
                    )

                    if (deleteError.isNotBlank()) {
                        Text(
                            text = deleteError,
                            color = MaterialTheme.colorScheme.error,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        isDeleteBusy = true
                        deleteError = ""
                        onDeleteAccount(deleteConfirmPassword) { res ->
                            isDeleteBusy = false
                            res.onSuccess {
                                showDeleteAccountDialog = false
                            }.onFailure { err ->
                                deleteError = err.localizedMessage ?: "Password verification failed"
                            }
                        }
                    },
                    enabled = !isDeleteBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = LogoutRed),
                    modifier = Modifier.testTag("delete_account_confirm_button")
                ) {
                    Text("Delete Forever", fontWeight = FontWeight.Bold, color = Color.White)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { if (!isDeleteBusy) showDeleteAccountDialog = false }
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun ChevronDownGlyph(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val path = Path().apply {
            moveTo(size.width * 0.24f, size.height * 0.38f)
            lineTo(size.width * 0.50f, size.height * 0.64f)
            lineTo(size.width * 0.76f, size.height * 0.38f)
        }
        drawPath(
            path = path,
            color = tint,
            style = Stroke(
                width = size.minDimension * 0.11f,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
    }
}

@Composable
private fun AnimatedPowerLogoutIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val stroke = size.minDimension * 0.13f
        val pad = stroke * 0.85f
        val arcSize = Size(size.width - pad * 2f, size.height - pad * 2f)
        // Outer power ring with top gap
        drawArc(
            color = tint,
            startAngle = -55f,
            sweepAngle = 290f,
            useCenter = false,
            topLeft = Offset(pad, pad),
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Round)
        )
        // Center vertical power stem
        drawLine(
            color = tint,
            start = Offset(size.width / 2f, pad * 0.3f),
            end = Offset(size.width / 2f, size.height * 0.50f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
    }
}

@Composable
private fun SettingsInfoRow(label: String, value: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

private fun formatSettingsPickerDate(millis: Long): String {
    val sdf = SimpleDateFormat("dd/MM/yyyy", Locale.US)
    sdf.timeZone = TimeZone.getTimeZone("UTC")
    return sdf.format(Date(millis))
}
