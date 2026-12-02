package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.DealerFormRecord
import com.example.data.FormDropdownCatalogs
import com.example.ui.components.AutoChipBadge
import com.example.ui.components.FormSheetBorder
import com.example.ui.components.FormSheetDarkText
import com.example.ui.components.FormSheetNavy
import com.example.ui.components.LocalCompanyLogoPath
import com.example.ui.components.ScaledFormPaperViewport
import com.example.ui.components.SheetFieldLabelCell
import com.example.ui.components.SheetHeaderWithPhoto
import com.example.ui.components.SheetSectionBanner
import com.example.ui.components.TapToEditSheetValueCell
import com.example.ui.components.TapToSelectSheetDropdownCell
import com.example.ui.theme.BrandCrimson
import com.example.ui.theme.LogoutRed
import com.example.ui.theme.TargetBlue
import com.example.util.DealerFormPdfGenerator
import com.example.util.PhotoStorageHelper
import kotlinx.coroutines.launch

private val CoralDealershipBanner = Color(0xFFEF7A7A)
private val EmeraldSectionBanner = Color(0xFF10B981)
private val SlateDeclarationBanner = Color(0xFF64748B)
private val YellowChequeNoticeBg = Color(0xFFFEFCE8)
private val YellowChequeNoticeText = Color(0xFF854D0E)

private const val DEALER_BASE_WIDTH_DP = 620f
private const val DEALER_MIN_ZOOM = 0.75f
private const val DEALER_MAX_ZOOM = 2.60f

private sealed interface ActiveDealerCell {
    data object Center : ActiveDealerCell
    data object FormDate : ActiveDealerCell
    data object DealerCode : ActiveDealerCell
    data object Village : ActiveDealerCell
    data object Deposit : ActiveDealerCell
    data object DepositAmount : ActiveDealerCell
    data object DepositRefNo : ActiveDealerCell
    data object DepositNotes : ActiveDealerCell
    data object FirmName : ActiveDealerCell
    data object ProprietorName : ActiveDealerCell
    data object Contact : ActiveDealerCell
    data object State : ActiveDealerCell
    data object EmailId : ActiveDealerCell
    data object Taluka : ActiveDealerCell
    data object ResponsiblePerson : ActiveDealerCell
    data object ResponsibleContact : ActiveDealerCell
    data object AadhaarNo : ActiveDealerCell
    data object District : ActiveDealerCell
    data object PanNo : ActiveDealerCell
    data object Dob : ActiveDealerCell
    data object GstNo : ActiveDealerCell
    data object PinCode : ActiveDealerCell
    data object BankName : ActiveDealerCell
    data object BankAddress : ActiveDealerCell
    data object AccountNo : ActiveDealerCell
    data object IfscCode : ActiveDealerCell
    data object ChequeNo : ActiveDealerCell
    data object Place : ActiveDealerCell
    data object SignDateTime : ActiveDealerCell
    data object Remarks : ActiveDealerCell
    data object OfficerName : ActiveDealerCell

    fun nextCell(): ActiveDealerCell? = when (this) {
        Center -> FormDate
        FormDate -> DealerCode
        DealerCode -> Village
        Village -> Deposit
        Deposit -> FirmName
        FirmName -> ProprietorName
        ProprietorName -> Contact
        Contact -> State
        State -> EmailId
        EmailId -> Taluka
        Taluka -> ResponsiblePerson
        ResponsiblePerson -> ResponsibleContact
        ResponsibleContact -> AadhaarNo
        AadhaarNo -> District
        District -> PanNo
        PanNo -> Dob
        Dob -> GstNo
        GstNo -> PinCode
        PinCode -> DepositAmount
        DepositAmount -> DepositRefNo
        DepositRefNo -> DepositNotes
        DepositNotes -> BankName
        BankName -> BankAddress
        BankAddress -> AccountNo
        AccountNo -> IfscCode
        IfscCode -> ChequeNo
        ChequeNo -> Place
        Place -> SignDateTime
        SignDateTime -> Remarks
        Remarks -> OfficerName
        OfficerName -> null
    }
}

@Composable
fun DealerFormSheetScreen(
    initialRecord: DealerFormRecord,
    defaultOfficerName: String,
    onBack: () -> Unit,
    onDelete: (() -> Unit)? = null,
    onSave: (DealerFormRecord, (Result<DealerFormRecord>) -> Unit) -> Unit
) {
    val context = LocalContext.current
    val companyLogoPath = LocalCompanyLogoPath.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val savedMsg = stringResource(R.string.df_saved_msg)

    var activeId by rememberSaveable(initialRecord.id) { mutableStateOf(initialRecord.id) }
    var activeCell by remember(initialRecord.id) { mutableStateOf<ActiveDealerCell?>(null) }
    var isSaving by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var userZoom by rememberSaveable { mutableFloatStateOf(1.0f) }

    var center by rememberSaveable(initialRecord.id) { mutableStateOf(initialRecord.center) }
    var formDate by rememberSaveable(initialRecord.id) { mutableStateOf(initialRecord.formDate) }
    var dealerCode by rememberSaveable(initialRecord.id) { mutableStateOf(initialRecord.dealerCode) }
    var village by rememberSaveable(initialRecord.id) { mutableStateOf(initialRecord.village) }
    var deposit by rememberSaveable(initialRecord.id) { mutableStateOf(initialRecord.deposit) }
    var depositAmount by rememberSaveable(initialRecord.id) { mutableStateOf(initialRecord.depositAmount) }
    var depositMode by rememberSaveable(initialRecord.id) { mutableStateOf(initialRecord.depositMode) }
    var depositRefNo by rememberSaveable(initialRecord.id) { mutableStateOf(initialRecord.depositRefNo) }
    var depositNotes by rememberSaveable(initialRecord.id) { mutableStateOf(initialRecord.depositNotes) }
    var firmName by rememberSaveable(initialRecord.id) { mutableStateOf(initialRecord.firmName) }
    var proprietorName by rememberSaveable(initialRecord.id) { mutableStateOf(initialRecord.proprietorName) }
    var contact by rememberSaveable(initialRecord.id) { mutableStateOf(initialRecord.contact) }
    var state by rememberSaveable(initialRecord.id) { mutableStateOf(initialRecord.state) }
    var emailId by rememberSaveable(initialRecord.id) { mutableStateOf(initialRecord.emailId) }
    var taluka by rememberSaveable(initialRecord.id) { mutableStateOf(initialRecord.taluka) }
    var responsiblePerson by rememberSaveable(initialRecord.id) { mutableStateOf(initialRecord.responsiblePerson) }
    var responsibleContact by rememberSaveable(initialRecord.id) { mutableStateOf(initialRecord.responsibleContact) }
    var aadhaarNo by rememberSaveable(initialRecord.id) { mutableStateOf(initialRecord.aadhaarNo) }
    var district by rememberSaveable(initialRecord.id) { mutableStateOf(initialRecord.district) }
    var panNo by rememberSaveable(initialRecord.id) { mutableStateOf(initialRecord.panNo) }
    var dob by rememberSaveable(initialRecord.id) { mutableStateOf(initialRecord.dob) }
    var gstNo by rememberSaveable(initialRecord.id) { mutableStateOf(initialRecord.gstNo) }
    var pinCode by rememberSaveable(initialRecord.id) { mutableStateOf(initialRecord.pinCode) }
    var bankName by rememberSaveable(initialRecord.id) { mutableStateOf(initialRecord.bankName) }
    var bankAddress by rememberSaveable(initialRecord.id) { mutableStateOf(initialRecord.bankAddress) }
    var accountNo by rememberSaveable(initialRecord.id) { mutableStateOf(initialRecord.accountNo) }
    var ifscCode by rememberSaveable(initialRecord.id) { mutableStateOf(initialRecord.ifscCode) }
    var chequeNo by rememberSaveable(initialRecord.id) { mutableStateOf(initialRecord.chequeNo) }
    var place by rememberSaveable(initialRecord.id) {
        mutableStateOf(initialRecord.village.ifBlank { initialRecord.place })
    }
    var signDateTime by rememberSaveable(initialRecord.id) { mutableStateOf(initialRecord.signDateTime) }
    var remarks by rememberSaveable(initialRecord.id) { mutableStateOf(initialRecord.remarks) }
    var officerName by rememberSaveable(initialRecord.id) {
        mutableStateOf(initialRecord.officerName.ifBlank { defaultOfficerName })
    }
    var photoPath by rememberSaveable(initialRecord.id) { mutableStateOf(initialRecord.photoPath) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    photoPath = PhotoStorageHelper.savePickedPhoto(context, uri, "dealer")
                } catch (_: Exception) {
                    snackbarHostState.showSnackbar("Failed to load photo")
                }
            }
        }
    }

    fun buildRecord(): DealerFormRecord {
        val cleanVillage = village.trim().ifBlank { place.trim() }
        val cleanAmount = depositAmount.trim()
        val cleanMode = depositMode.trim()
        val computedDepositSummary = if (deposit.trim().isNotEmpty() && !deposit.trim().equals("NA", ignoreCase = true)) {
            deposit.trim()
        } else if (cleanAmount.isNotEmpty() || cleanMode.isNotEmpty()) {
            listOfNotNull(
                cleanAmount.takeIf { it.isNotEmpty() }?.let { "Rs. $it" },
                cleanMode.takeIf { it.isNotEmpty() }
            ).joinToString(" - ")
        } else {
            deposit.trim().ifEmpty { "NA" }
        }
        return initialRecord.copy(
            id = activeId,
            center = center.trim(),
            formDate = formDate.trim(),
            dealerCode = dealerCode.trim().ifEmpty { "100" },
            village = cleanVillage,
            deposit = computedDepositSummary,
            depositAmount = cleanAmount,
            depositMode = cleanMode,
            depositRefNo = depositRefNo.trim(),
            depositNotes = depositNotes.trim(),
            firmName = firmName.trim(),
            proprietorName = proprietorName.trim(),
            contact = contact.trim(),
            state = state.trim().uppercase(),
            emailId = emailId.trim(),
            taluka = taluka.trim(),
            responsiblePerson = responsiblePerson.trim(),
            responsibleContact = responsibleContact.trim(),
            aadhaarNo = aadhaarNo.trim(),
            district = district.trim(),
            panNo = panNo.trim().uppercase(),
            dob = dob.trim(),
            gstNo = gstNo.trim().uppercase(),
            pinCode = pinCode.trim(),
            bankName = bankName.trim(),
            bankAddress = bankAddress.trim(),
            accountNo = accountNo.trim(),
            ifscCode = ifscCode.trim().uppercase(),
            chequeNo = chequeNo.trim(),
            place = cleanVillage,
            signDateTime = signDateTime.trim(),
            remarks = remarks.trim(),
            officerName = officerName.trim(),
            photoPath = photoPath
        )
    }

    fun sharePdf() {
        activeCell = null
        scope.launch {
            try {
                DealerFormPdfGenerator.generateAndSharePdf(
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
                            modifier = Modifier.testTag("df_form_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back)
                            )
                        }
                        Text(
                            text = stringResource(R.string.module_dealer_management),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        AutoChipBadge(
                            text = "#${dealerCode.ifBlank { "100" }}",
                            borderColor = BrandCrimson,
                            textColor = BrandCrimson
                        )
                        if (activeId.isNotBlank() && onDelete != null) {
                            IconButton(
                                onClick = { showDeleteConfirm = true },
                                modifier = Modifier.testTag("df_form_delete_button")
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
                            modifier = Modifier.testTag("df_form_share_pdf_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PictureAsPdf,
                                contentDescription = stringResource(R.string.df_share_pdf),
                                tint = TargetBlue
                            )
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surface) {
                Column(modifier = Modifier.navigationBarsPadding()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { sharePdf() },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.2.dp, TargetBlue),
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
                                text = stringResource(R.string.df_share_pdf),
                                color = TargetBlue,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Button(
                            onClick = {
                                activeCell = null
                                val rec = buildRecord()
                                if (rec.firmName.isBlank() && rec.proprietorName.isBlank()) {
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Firm Name or Proprietor Name is required")
                                    }
                                    return@Button
                                }
                                isSaving = true
                                onSave(rec) { result ->
                                    isSaving = false
                                    result.onSuccess { savedRecord ->
                                        activeId = savedRecord.id
                                        dealerCode = savedRecord.dealerCode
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
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("df_save_button")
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
                                Text(text = stringResource(R.string.df_save), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        ScaledFormPaperViewport(
            baseWidthDp = DEALER_BASE_WIDTH_DP,
            userZoom = userZoom,
            minZoom = DEALER_MIN_ZOOM,
            maxZoom = DEALER_MAX_ZOOM,
            onZoomChange = { userZoom = it },
            horizontalScroll = horizontalScroll,
            modifier = Modifier
                .padding(innerPadding)
                .imePadding()
        ) { s, sdp, ssp ->
            val labelW = sdp(128f)
            val rowH = sdp(38f)

            SheetHeaderWithPhoto(
                showTaglineOrange = true,
                photoPath = photoPath,
                photoHintText = "CAMERA / GALLERY",
                onPickPhoto = {
                    photoPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                scale = s
            )

            SheetSectionBanner(
                title = "APPLICATION FOR DEALERSHIP",
                backgroundColor = CoralDealershipBanner,
                scale = s
            )
            SheetSectionBanner(
                title = "DEALER DATA",
                backgroundColor = EmeraldSectionBanner,
                scale = s
            )

            // Asymmetric Top 4-row Dealer Grid matching PDF #108
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        SheetFieldLabelCell("CENTER -", labelW, height = rowH, scale = s)
                        TapToEditSheetValueCell(
                            isActive = activeCell == ActiveDealerCell.Center,
                            value = center,
                            placeholder = "",
                            height = rowH,
                            scale = s,
                            capitalization = KeyboardCapitalization.Words,
                            onActivate = { activeCell = ActiveDealerCell.Center },
                            onValueChange = { center = it },
                            onNext = { activeCell = ActiveDealerCell.Center.nextCell() },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .border((0.8f * s).coerceAtLeast(0.5f).dp, FormSheetBorder)
                            .background(Color.White)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        SheetFieldLabelCell("DATE -", labelW, height = rowH, scale = s)
                        TapToEditSheetValueCell(
                            isActive = activeCell == ActiveDealerCell.FormDate,
                            value = formDate,
                            placeholder = "YYYY-MM-DD",
                            height = rowH,
                            scale = s,
                            onActivate = { activeCell = ActiveDealerCell.FormDate },
                            onValueChange = { formDate = it },
                            onNext = { activeCell = ActiveDealerCell.FormDate.nextCell() },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth()) {
                        LabelWithAutoBadgeCell(
                            label = "CODE",
                            badge = "AUTO SERIAL",
                            width = labelW,
                            height = rowH,
                            scale = s
                        )
                        TapToEditSheetValueCell(
                            isActive = activeCell == ActiveDealerCell.DealerCode,
                            value = dealerCode,
                            placeholder = "100",
                            height = rowH,
                            scale = s,
                            valueColor = BrandCrimson,
                            keyboardType = KeyboardType.Number,
                            onActivate = { activeCell = ActiveDealerCell.DealerCode },
                            onValueChange = { dealerCode = it },
                            onNext = { activeCell = ActiveDealerCell.DealerCode.nextCell() },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth()) {
                        SheetFieldLabelCell("VILLAGE", labelW, height = rowH, scale = s)
                        TapToEditSheetValueCell(
                            isActive = activeCell == ActiveDealerCell.Village,
                            value = village,
                            placeholder = "Enter Village",
                            height = rowH,
                            scale = s,
                            capitalization = KeyboardCapitalization.Words,
                            onActivate = { activeCell = ActiveDealerCell.Village },
                            onValueChange = {
                                village = it
                                place = it
                            },
                            onNext = { activeCell = ActiveDealerCell.Village.nextCell() },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth()) {
                        SheetFieldLabelCell("DEPOSIT", labelW, height = rowH, scale = s)
                        TapToEditSheetValueCell(
                            isActive = activeCell == ActiveDealerCell.Deposit,
                            value = deposit,
                            placeholder = "NA",
                            height = rowH,
                            scale = s,
                            onActivate = { activeCell = ActiveDealerCell.Deposit },
                            onValueChange = { deposit = it },
                            onNext = { activeCell = ActiveDealerCell.Deposit.nextCell() },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                SheetFieldLabelCell("FIRM NAME -", labelW, height = rowH, scale = s)
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveDealerCell.FirmName,
                    value = firmName,
                    placeholder = "ENTER FIRM NAME",
                    height = rowH,
                    scale = s,
                    capitalization = KeyboardCapitalization.Words,
                    onActivate = { activeCell = ActiveDealerCell.FirmName },
                    onValueChange = { firmName = it },
                    onNext = { activeCell = ActiveDealerCell.FirmName.nextCell() },
                    modifier = Modifier.weight(1f).testTag("df_firm_name_input")
                )
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                SheetFieldLabelCell("PROPRIETOR NAME -", labelW, height = rowH, scale = s)
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveDealerCell.ProprietorName,
                    value = proprietorName,
                    placeholder = "ENTER PROPRIETOR NAME",
                    height = rowH,
                    scale = s,
                    capitalization = KeyboardCapitalization.Words,
                    onActivate = { activeCell = ActiveDealerCell.ProprietorName },
                    onValueChange = { proprietorName = it },
                    onNext = { activeCell = ActiveDealerCell.ProprietorName.nextCell() },
                    modifier = Modifier.weight(1f).testTag("df_proprietor_input")
                )
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                IconFieldLabelCell(
                    icon = Icons.Outlined.Call,
                    label = "CONTACT -",
                    width = labelW,
                    height = rowH,
                    scale = s
                )
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveDealerCell.Contact,
                    value = contact,
                    placeholder = "",
                    height = rowH,
                    scale = s,
                    keyboardType = KeyboardType.Phone,
                    onActivate = { activeCell = ActiveDealerCell.Contact },
                    onValueChange = { contact = it.filter { ch -> ch.isDigit() || ch == '+' }.take(14) },
                    onNext = { activeCell = ActiveDealerCell.Contact.nextCell() },
                    modifier = Modifier.weight(1f)
                )
                SheetFieldLabelCell("STATE", labelW, height = rowH, scale = s)
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveDealerCell.State,
                    value = state,
                    placeholder = "MAHARASHTRA",
                    height = rowH,
                    scale = s,
                    capitalization = KeyboardCapitalization.Characters,
                    onActivate = { activeCell = ActiveDealerCell.State },
                    onValueChange = { state = it },
                    onNext = { activeCell = ActiveDealerCell.State.nextCell() },
                    modifier = Modifier.weight(1f)
                )
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                IconFieldLabelCell(
                    icon = Icons.Outlined.Email,
                    label = "E-MAIL ID -",
                    width = labelW,
                    height = rowH,
                    scale = s
                )
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveDealerCell.EmailId,
                    value = emailId,
                    placeholder = "",
                    height = rowH,
                    scale = s,
                    keyboardType = KeyboardType.Email,
                    onActivate = { activeCell = ActiveDealerCell.EmailId },
                    onValueChange = { emailId = it },
                    onNext = { activeCell = ActiveDealerCell.EmailId.nextCell() },
                    modifier = Modifier.weight(1f)
                )
                SheetFieldLabelCell("TALUKA", labelW, height = rowH, scale = s)
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveDealerCell.Taluka,
                    value = taluka,
                    placeholder = "Enter Taluka",
                    height = rowH,
                    scale = s,
                    capitalization = KeyboardCapitalization.Words,
                    onActivate = { activeCell = ActiveDealerCell.Taluka },
                    onValueChange = { taluka = it },
                    onNext = { activeCell = ActiveDealerCell.Taluka.nextCell() },
                    modifier = Modifier.weight(1f)
                )
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                SheetFieldLabelCell("RESPONSIBLE PERSON -", labelW, height = rowH, scale = s)
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveDealerCell.ResponsiblePerson,
                    value = responsiblePerson,
                    placeholder = "",
                    height = rowH,
                    scale = s,
                    capitalization = KeyboardCapitalization.Words,
                    onActivate = { activeCell = ActiveDealerCell.ResponsiblePerson },
                    onValueChange = { responsiblePerson = it },
                    onNext = { activeCell = ActiveDealerCell.ResponsiblePerson.nextCell() },
                    modifier = Modifier.weight(1f)
                )
                SheetFieldLabelCell("CONTACT", labelW, height = rowH, scale = s)
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveDealerCell.ResponsibleContact,
                    value = responsibleContact,
                    placeholder = "",
                    height = rowH,
                    scale = s,
                    keyboardType = KeyboardType.Phone,
                    onActivate = { activeCell = ActiveDealerCell.ResponsibleContact },
                    onValueChange = { responsibleContact = it.filter { ch -> ch.isDigit() || ch == '+' }.take(14) },
                    onNext = { activeCell = ActiveDealerCell.ResponsibleContact.nextCell() },
                    modifier = Modifier.weight(1f)
                )
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                SheetFieldLabelCell("AADHAAR NO -", labelW, height = rowH, scale = s)
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveDealerCell.AadhaarNo,
                    value = aadhaarNo,
                    placeholder = "",
                    height = rowH,
                    scale = s,
                    keyboardType = KeyboardType.Number,
                    onActivate = { activeCell = ActiveDealerCell.AadhaarNo },
                    onValueChange = { aadhaarNo = it.filter { ch -> ch.isDigit() || ch == ' ' }.take(14) },
                    onNext = { activeCell = ActiveDealerCell.AadhaarNo.nextCell() },
                    modifier = Modifier.weight(1f)
                )
                SheetFieldLabelCell("DISTRICT", labelW, height = rowH, scale = s)
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveDealerCell.District,
                    value = district,
                    placeholder = "Enter District",
                    height = rowH,
                    scale = s,
                    capitalization = KeyboardCapitalization.Words,
                    onActivate = { activeCell = ActiveDealerCell.District },
                    onValueChange = { district = it },
                    onNext = { activeCell = ActiveDealerCell.District.nextCell() },
                    modifier = Modifier.weight(1f)
                )
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                SheetFieldLabelCell("PAN NO -", labelW, height = rowH, scale = s)
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveDealerCell.PanNo,
                    value = panNo,
                    placeholder = "",
                    height = rowH,
                    scale = s,
                    capitalization = KeyboardCapitalization.Characters,
                    onActivate = { activeCell = ActiveDealerCell.PanNo },
                    onValueChange = { panNo = it.uppercase().take(10) },
                    onNext = { activeCell = ActiveDealerCell.PanNo.nextCell() },
                    modifier = Modifier.weight(1f)
                )
                SheetFieldLabelCell("D.O.B.", labelW, height = rowH, scale = s)
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveDealerCell.Dob,
                    value = dob,
                    placeholder = "",
                    height = rowH,
                    scale = s,
                    onActivate = { activeCell = ActiveDealerCell.Dob },
                    onValueChange = { dob = it },
                    onNext = { activeCell = ActiveDealerCell.Dob.nextCell() },
                    modifier = Modifier.weight(1f)
                )
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                SheetFieldLabelCell("GST NO -", labelW, height = rowH, scale = s)
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveDealerCell.GstNo,
                    value = gstNo,
                    placeholder = "",
                    height = rowH,
                    scale = s,
                    capitalization = KeyboardCapitalization.Characters,
                    onActivate = { activeCell = ActiveDealerCell.GstNo },
                    onValueChange = { gstNo = it.uppercase().take(15) },
                    onNext = { activeCell = ActiveDealerCell.GstNo.nextCell() },
                    modifier = Modifier.weight(1f)
                )
                SheetFieldLabelCell("PIN CODE", labelW, height = rowH, scale = s)
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveDealerCell.PinCode,
                    value = pinCode,
                    placeholder = "",
                    height = rowH,
                    scale = s,
                    keyboardType = KeyboardType.Number,
                    onActivate = { activeCell = ActiveDealerCell.PinCode },
                    onValueChange = { pinCode = it.filter { ch -> ch.isDigit() }.take(6) },
                    onNext = { activeCell = ActiveDealerCell.PinCode.nextCell() },
                    modifier = Modifier.weight(1f)
                )
            }

            SheetSectionBanner(
                title = "DEPOSIT DETAILS",
                backgroundColor = EmeraldSectionBanner,
                scale = s
            )

            Row(modifier = Modifier.fillMaxWidth()) {
                SheetFieldLabelCell("DEPOSIT AMOUNT (₹) -", labelW, height = rowH, scale = s)
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveDealerCell.DepositAmount,
                    value = depositAmount,
                    placeholder = "Enter Amount",
                    height = rowH,
                    scale = s,
                    keyboardType = KeyboardType.Number,
                    onActivate = { activeCell = ActiveDealerCell.DepositAmount },
                    onValueChange = { depositAmount = it },
                    onNext = { activeCell = ActiveDealerCell.DepositAmount.nextCell() },
                    modifier = Modifier.weight(1f)
                )
                SheetFieldLabelCell("PAYMENT MODE -", labelW, height = rowH, scale = s)
                TapToSelectSheetDropdownCell(
                    value = depositMode,
                    placeholder = "Cheque / Cash / UPI",
                    options = FormDropdownCatalogs.depositPaymentModes,
                    height = rowH,
                    scale = s,
                    onOptionSelected = { depositMode = it },
                    modifier = Modifier.weight(1f)
                )
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                SheetFieldLabelCell("CHEQUE / REF NO -", labelW, height = rowH, scale = s)
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveDealerCell.DepositRefNo,
                    value = depositRefNo,
                    placeholder = "Cheque / UTR / DD No",
                    height = rowH,
                    scale = s,
                    onActivate = { activeCell = ActiveDealerCell.DepositRefNo },
                    onValueChange = { depositRefNo = it },
                    onNext = { activeCell = ActiveDealerCell.DepositRefNo.nextCell() },
                    modifier = Modifier.weight(1f)
                )
                SheetFieldLabelCell("DEPOSIT NOTE -", labelW, height = rowH, scale = s)
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveDealerCell.DepositNotes,
                    value = depositNotes,
                    placeholder = "e.g. Taken by Cheque / Bank",
                    height = rowH,
                    scale = s,
                    capitalization = KeyboardCapitalization.Sentences,
                    onActivate = { activeCell = ActiveDealerCell.DepositNotes },
                    onValueChange = { depositNotes = it },
                    onNext = { activeCell = ActiveDealerCell.DepositNotes.nextCell() },
                    modifier = Modifier.weight(1f)
                )
            }

            SheetSectionBanner(
                title = "BANK DETAILS",
                backgroundColor = EmeraldSectionBanner,
                scale = s
            )

            Row(modifier = Modifier.fillMaxWidth()) {
                SheetFieldLabelCell("BANK NAME -", labelW, height = rowH, scale = s)
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveDealerCell.BankName,
                    value = bankName,
                    placeholder = "",
                    height = rowH,
                    scale = s,
                    capitalization = KeyboardCapitalization.Characters,
                    onActivate = { activeCell = ActiveDealerCell.BankName },
                    onValueChange = { bankName = it },
                    onNext = { activeCell = ActiveDealerCell.BankName.nextCell() },
                    modifier = Modifier.weight(1f)
                )
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                SheetFieldLabelCell("BANK ADDRESS -", labelW, height = rowH, scale = s)
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveDealerCell.BankAddress,
                    value = bankAddress,
                    placeholder = "",
                    height = rowH,
                    scale = s,
                    capitalization = KeyboardCapitalization.Characters,
                    onActivate = { activeCell = ActiveDealerCell.BankAddress },
                    onValueChange = { bankAddress = it },
                    onNext = { activeCell = ActiveDealerCell.BankAddress.nextCell() },
                    modifier = Modifier.weight(1f)
                )
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                SheetFieldLabelCell("ACCOUNT NO -", labelW, height = rowH, scale = s)
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveDealerCell.AccountNo,
                    value = accountNo,
                    placeholder = "",
                    height = rowH,
                    scale = s,
                    keyboardType = KeyboardType.Number,
                    onActivate = { activeCell = ActiveDealerCell.AccountNo },
                    onValueChange = { accountNo = it.filter { ch -> ch.isDigit() } },
                    onNext = { activeCell = ActiveDealerCell.AccountNo.nextCell() },
                    modifier = Modifier.weight(1f)
                )
                SheetFieldLabelCell("IFSC CODE -", labelW, height = rowH, scale = s)
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveDealerCell.IfscCode,
                    value = ifscCode,
                    placeholder = "",
                    height = rowH,
                    scale = s,
                    capitalization = KeyboardCapitalization.Characters,
                    onActivate = { activeCell = ActiveDealerCell.IfscCode },
                    onValueChange = { ifscCode = it.uppercase().take(11) },
                    onNext = { activeCell = ActiveDealerCell.IfscCode.nextCell() },
                    modifier = Modifier.weight(1f)
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(YellowChequeNoticeBg)
                    .border((0.8f * s).coerceAtLeast(0.5f).dp, FormSheetBorder)
                    .padding(vertical = sdp(6f), horizontal = sdp(7f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "SECURITY CHEQUE DETAILS (BLANK CHEQUE CROSSED ON 'BLACKWORM AGRITECH PVT LTD'. ISSUE NATIONALISED BANK CHEQUE ONLY.)",
                    color = YellowChequeNoticeText,
                    fontSize = ssp(9.2f),
                    lineHeight = ssp(12.5f),
                    fontWeight = FontWeight.ExtraBold,
                    fontStyle = FontStyle.Italic,
                    textAlign = TextAlign.Center
                )
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                SheetFieldLabelCell("CHEQUE NO -", labelW, height = rowH, scale = s)
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveDealerCell.ChequeNo,
                    value = chequeNo,
                    placeholder = "",
                    height = rowH,
                    scale = s,
                    keyboardType = KeyboardType.Number,
                    onActivate = { activeCell = ActiveDealerCell.ChequeNo },
                    onValueChange = { chequeNo = it },
                    onNext = { activeCell = ActiveDealerCell.ChequeNo.nextCell() },
                    modifier = Modifier.weight(1f)
                )
            }

            SheetSectionBanner(
                title = "DECLARATION",
                backgroundColor = SlateDeclarationBanner,
                scale = s
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .border((0.8f * s).coerceAtLeast(0.5f).dp, FormSheetBorder)
                    .background(Color.White)
                    .padding(horizontal = sdp(12f), vertical = sdp(10f))
            ) {
                Text(
                    text = "I / WE CERTIFY THAT THE FOREGOING INFORMATION IS CORRECT AND COMPLETE TO THE BEST OF MY/OUR KNOWLEDGE AND BELIEF AND NOTHING HAS BEEN CONCEALED. I SHALL ABIDE TO POLICIES & PROCEDURE LAID BY COMPANY FROM TIME TO TIME. IF AT ANY TIME, I / WE HAVE CONCEALED ANY MATERIAL / INFORMATION OR GIVEN ANY FALSE DETAILS, OUR APPOINTMENT SHALL BE LIABLE TO SUMMARY TERMINATION WITHOUT NOTICE OR COMPENSATION.",
                    color = FormSheetDarkText,
                    fontSize = ssp(9.8f),
                    fontWeight = FontWeight.Bold,
                    fontStyle = FontStyle.Italic,
                    lineHeight = ssp(14.5f)
                )
                Spacer(modifier = Modifier.height(sdp(16f)))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1.4f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "VILLAGE - ",
                                fontSize = ssp(10.5f),
                                fontWeight = FontWeight.ExtraBold,
                                color = FormSheetDarkText
                            )
                            TapToEditSheetValueCell(
                                isActive = activeCell == ActiveDealerCell.Place,
                                value = village.ifBlank { place },
                                placeholder = "Enter Village",
                                height = sdp(32f),
                                scale = s,
                                capitalization = KeyboardCapitalization.Words,
                                onActivate = { activeCell = ActiveDealerCell.Place },
                                onValueChange = {
                                    place = it
                                    village = it
                                },
                                onNext = { activeCell = ActiveDealerCell.Place.nextCell() },
                                modifier = Modifier.width(sdp(160f))
                            )
                        }
                        Spacer(modifier = Modifier.height(sdp(5f)))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "DATE - ",
                                fontSize = ssp(10.5f),
                                fontWeight = FontWeight.ExtraBold,
                                color = FormSheetDarkText
                            )
                            TapToEditSheetValueCell(
                                isActive = activeCell == ActiveDealerCell.SignDateTime,
                                value = signDateTime,
                                placeholder = "Date & Time",
                                height = sdp(32f),
                                scale = s,
                                onActivate = { activeCell = ActiveDealerCell.SignDateTime },
                                onValueChange = { signDateTime = it },
                                onNext = { activeCell = ActiveDealerCell.SignDateTime.nextCell() },
                                modifier = Modifier.width(sdp(170f))
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(sdp(16f)))

                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        HorizontalDivider(thickness = (1.2f * s).coerceAtLeast(0.8f).dp, color = FormSheetDarkText)
                        Spacer(modifier = Modifier.height(sdp(4f)))
                        Text(
                            text = "PROPRIETOR SIGN",
                            fontSize = ssp(10.5f),
                            fontWeight = FontWeight.ExtraBold,
                            color = FormSheetDarkText,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = sdp(12f))
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(sdp(10f))
                ) {
                    Box(
                        modifier = Modifier
                            .background(FormSheetNavy, RoundedCornerShape(sdp(4f)))
                            .padding(horizontal = sdp(9f), vertical = sdp(6f))
                    ) {
                        Text(
                            text = "FOR OFFICE USE",
                            color = Color.White,
                            fontSize = ssp(9.5f),
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                    Text(
                        text = "REMARKS :-",
                        fontSize = ssp(10.5f),
                        fontWeight = FontWeight.Bold,
                        fontStyle = FontStyle.Italic,
                        color = FormSheetDarkText
                    )
                    TapToEditSheetValueCell(
                        isActive = activeCell == ActiveDealerCell.Remarks,
                        value = remarks,
                        placeholder = "Write office remark...",
                        height = sdp(34f),
                        scale = s,
                        capitalization = KeyboardCapitalization.Sentences,
                        onActivate = { activeCell = ActiveDealerCell.Remarks },
                        onValueChange = { remarks = it },
                        onNext = { activeCell = ActiveDealerCell.Remarks.nextCell() },
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(sdp(10f)))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Column(
                        modifier = Modifier.width(sdp(210f)),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        TapToEditSheetValueCell(
                            isActive = activeCell == ActiveDealerCell.OfficerName,
                            value = officerName,
                            placeholder = "OFFICER NAME",
                            height = sdp(34f),
                            scale = s,
                            capitalization = KeyboardCapitalization.Characters,
                            onActivate = { activeCell = ActiveDealerCell.OfficerName },
                            onValueChange = { officerName = it },
                            onNext = { activeCell = null },
                            modifier = Modifier.fillMaxWidth()
                        )
                        HorizontalDivider(thickness = (1.2f * s).coerceAtLeast(0.8f).dp, color = FormSheetDarkText)
                        Spacer(modifier = Modifier.height(sdp(4f)))
                        Text(
                            text = "OFFICER NAME & SIGNATURE",
                            fontSize = ssp(9.5f),
                            fontWeight = FontWeight.ExtraBold,
                            color = FormSheetDarkText,
                            textAlign = TextAlign.Center
                        )
                    }
                }
                Spacer(modifier = Modifier.height(sdp(18f)))
            }
        }
    }

    if (showDeleteConfirm && onDelete != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(stringResource(R.string.df_delete_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.df_delete_msg,
                        dealerCode.ifBlank { "100" },
                        firmName.ifBlank { proprietorName.ifBlank { "Dealer" } }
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

@Composable
private fun LabelWithAutoBadgeCell(
    label: String,
    badge: String,
    width: Dp,
    height: Dp,
    scale: Float = 1f
) {
    Row(
        modifier = Modifier
            .width(width)
            .height(height)
            .border((0.8f * scale).coerceAtLeast(0.5f).dp, FormSheetBorder)
            .background(Color.White)
            .padding(horizontal = (5f * scale).dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            fontSize = (9.8f * scale).sp,
            fontWeight = FontWeight.ExtraBold,
            color = FormSheetDarkText
        )
        Surface(
            shape = RoundedCornerShape((4f * scale).dp),
            color = Color(0xFFFFF1F2),
            border = BorderStroke(0.8.dp, BrandCrimson.copy(alpha = 0.4f))
        ) {
            Text(
                text = badge,
                color = BrandCrimson,
                fontSize = (7.2f * scale).sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.padding(horizontal = (4f * scale).dp, vertical = (1.5f * scale).dp)
            )
        }
    }
}

@Composable
private fun IconFieldLabelCell(
    icon: ImageVector,
    label: String,
    width: Dp,
    height: Dp,
    scale: Float = 1f
) {
    Row(
        modifier = Modifier
            .width(width)
            .height(height)
            .border((0.8f * scale).coerceAtLeast(0.5f).dp, FormSheetBorder)
            .background(Color.White)
            .padding(horizontal = (6f * scale).dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = BrandCrimson,
            modifier = Modifier.size((13f * scale).dp)
        )
        Spacer(modifier = Modifier.width((4f * scale).dp))
        Text(
            text = label,
            fontSize = (10.2f * scale).sp,
            fontWeight = FontWeight.ExtraBold,
            color = FormSheetDarkText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
