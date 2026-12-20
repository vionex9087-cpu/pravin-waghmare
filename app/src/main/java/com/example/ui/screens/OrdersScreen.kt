package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.DealerFormRecord
import com.example.data.OperationsAccessHelper
import com.example.data.OrderLineItem
import com.example.data.OrderRecord
import com.example.data.OrderStatus
import com.example.data.PriceListItemRecord
import com.example.data.RoleAccessGuard
import com.example.data.UserProfile
import com.example.ui.components.LocalCompanyLogoPath
import com.example.ui.components.LocalCompanyProfile
import com.example.ui.icons.Cancel
import com.example.ui.icons.CheckCircle
import com.example.ui.icons.DeleteOutline
import com.example.ui.icons.DirectionsCar
import com.example.ui.icons.DoneAll
import com.example.ui.icons.FileDownload
import com.example.ui.icons.Inventory2
import com.example.ui.icons.ShoppingBag
import com.example.ui.icons.Visibility
import com.example.ui.theme.BrandCrimson
import com.example.ui.theme.CollectionsEmerald
import com.example.ui.theme.LocationOrange
import com.example.ui.theme.LogoutRed
import com.example.ui.theme.OrdersPurple
import com.example.ui.theme.OrdersPurpleBg
import com.example.ui.theme.TargetBlue
import com.example.ui.theme.TravelingAmber
import com.example.util.OrderImageHelper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val OrderTipBg = Color(0xFFFFFBEB)
private val OrderTipBorder = Color(0xFFFCD34D)
private val OrderTipText = Color(0xFF92400E)
private val OrderPackSelectedBg = Color(0xFF8B2FC9)
private val OrderAddGreen = Color(0xFF059669)
private val OrderRemoveBg = Color(0xFFFEE2E2)
private val OrderProductBrandColor = Color(0xFFB45309)

private data class StageActionPrompt(
    val orderId: String,
    val nextStatus: String
)

private fun formatCleanPackLabel(rawPackSize: String): String {
    val cleaned = rawPackSize
        .substringBefore("*")
        .substringBefore("×")
        .substringBefore("x ")
        .trim()
    return cleaned.ifBlank { rawPackSize.trim() }
}

internal fun formatPriceListDisplayName(
    block: PriceListProductBlock,
    categoryName: String = ""
): String {
    val name = block.productName.trim()
    val grade = block.productGrade.trim()
    val normName = name.lowercase(Locale.US)
    val normCat = categoryName.lowercase(Locale.US)
    val isWaterSolubleOrSpecialty = normName.contains("airawat") ||
        normCat.contains("water soluble") ||
        normCat.contains("specialty") ||
        normCat.contains("speciality") ||
        normCat.startsWith("group a") ||
        Regex("\\b\\d{1,2}:\\d{1,2}:\\d{1,2}\\b").containsMatchIn(grade)
    return if (isWaterSolubleOrSpecialty && grade.isNotBlank() && !name.contains(grade, ignoreCase = true)) {
        "$name $grade"
    } else {
        name
    }
}

private fun buildOrderShareText(
    companyName: String,
    order: OrderRecord,
    hideRatesAndTotals: Boolean = false
): String = buildString {
    appendLine("*$companyName — ${if (hideRatesAndTotals) "DISPATCH SLIP" else "ORDER"}*")
    appendLine("Order No: ${order.orderNo}")
    appendLine("Dealer: ${order.dealerName}")
    if (order.dealerMobile.isNotBlank()) appendLine("Mobile: ${order.dealerMobile}")
    if (order.dealerVillage.isNotBlank()) appendLine("Location: ${order.dealerVillage}")
    appendLine("Status: ${order.status}")
    appendLine()
    appendLine("*ITEMS:*")
    order.items.forEachIndexed { idx, item ->
        val unitsPerBox = OrderImageHelper.parseUnitsPerBox(item.packSize)
        val qtyNum = if (item.qty % 1.0 == 0.0) item.qty.toInt().toString() else String.format(Locale.US, "%.2f", item.qty)
        val qtyStr = if (unitsPerBox > 1) "$qtyNum Box" else qtyNum
        val packSuffix = item.packSize.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
        if (hideRatesAndTotals) {
            appendLine("${idx + 1}. ${item.productName}$packSuffix — $qtyStr")
        } else {
            appendLine("${idx + 1}. ${item.productName}$packSuffix — $qtyStr × ₹${formatDecimalShort(item.rate)} = ₹${formatDecimalShort(item.lineTotal)}")
        }
    }
    if (!hideRatesAndTotals) {
        appendLine()
        appendLine("*Total Bill: ₹${formatDecimalShort(order.totalAmount)}*")
    }
    if (order.orderNotes.isNotBlank()) appendLine("Note: ${order.orderNotes}")
}.trim()

private fun copyOrderText(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    clipboard?.setPrimaryClip(ClipData.newPlainText("Blackworm Order", text))
}

@Composable
fun OrdersScreen(
    userProfile: UserProfile,
    orders: List<OrderRecord>,
    dealers: List<DealerFormRecord> = emptyList(),
    priceListItems: List<PriceListItemRecord> = emptyList(),
    onBack: () -> Unit,
    onCreateOrder: (
        dealerId: String,
        dealerName: String,
        dealerMobile: String,
        dealerVillage: String,
        items: List<OrderLineItem>,
        orderNotes: String,
        onResult: (Result<OrderRecord>) -> Unit
    ) -> Unit = { _, _, _, _, _, _, cb -> cb(Result.failure(IllegalStateException("Unavailable"))) },
    onUpdateOrder: (
        orderId: String,
        dealerId: String,
        dealerName: String,
        dealerMobile: String,
        dealerVillage: String,
        items: List<OrderLineItem>,
        orderNotes: String,
        onResult: (Result<OrderRecord>) -> Unit
    ) -> Unit = { _, _, _, _, _, _, _, cb -> cb(Result.failure(IllegalStateException("Unavailable"))) },
    onAdvanceStage: (
        orderId: String,
        nextStatus: String,
        packingBoxes: Int,
        packingWeightKg: Double,
        packingNotes: String,
        lrDocketNo: String,
        transporterName: String,
        vehicleNo: String,
        dispatchNotes: String,
        deliveredToName: String,
        deliveryNotes: String,
        remark: String,
        onResult: (Result<OrderRecord>) -> Unit
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _, _, _, cb -> cb(Result.failure(IllegalStateException("Unavailable"))) },
    onDeleteOrder: (orderId: String, onResult: (Result<Unit>) -> Unit) -> Unit = { _, cb -> cb(Result.success(Unit)) }
) {
    val context = LocalContext.current
    val companyProfile = LocalCompanyProfile.current
    val companyLogoPath = LocalCompanyLogoPath.current
    val hidePricingForDispatch = remember(userProfile) {
        OperationsAccessHelper.isDispatchRole(userProfile.role) &&
            !userProfile.isAdmin &&
            !OperationsAccessHelper.canReviewApprovals(userProfile)
    }

    var showCreateForm by remember { mutableStateOf(false) }
    var editingOrder by remember { mutableStateOf<OrderRecord?>(null) }
    var statusFilter by remember { mutableStateOf("ALL") }
    var showStatusMenu by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var officerFilter by remember { mutableStateOf("All Officers") }
    var showOfficerMenu by remember { mutableStateOf(false) }
    var feedbackMessage by remember { mutableStateOf("") }
    var feedbackIsError by remember { mutableStateOf(false) }
    var activePrompt by remember { mutableStateOf<StageActionPrompt?>(null) }
    var savedOrderConfirmation by remember { mutableStateOf<OrderRecord?>(null) }
    var deleteConfirmOrder by remember { mutableStateOf<OrderRecord?>(null) }
    var viewDetailsOrder by remember { mutableStateOf<OrderRecord?>(null) }

    BackHandler(enabled = true) {
        when {
            viewDetailsOrder != null -> viewDetailsOrder = null
            deleteConfirmOrder != null -> deleteConfirmOrder = null
            savedOrderConfirmation != null -> savedOrderConfirmation = null
            editingOrder != null -> editingOrder = null
            showCreateForm -> showCreateForm = false
            activePrompt != null -> activePrompt = null
            else -> onBack()
        }
    }

    val officerOptions = remember(orders) {
        listOf("All Officers") + orders.map { it.officerName.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .sorted()
    }

    val orderCounts = remember(orders) {
        val byStatus = orders.groupingBy { it.status }.eachCount()
        mapOf(
            "ALL" to orders.size,
            OrderStatus.SUBMITTED to (byStatus[OrderStatus.SUBMITTED] ?: 0),
            OrderStatus.APPROVED to (byStatus[OrderStatus.APPROVED] ?: 0),
            OrderStatus.PACKING to (byStatus[OrderStatus.PACKING] ?: 0),
            OrderStatus.DISPATCHED to (byStatus[OrderStatus.DISPATCHED] ?: 0),
            OrderStatus.DELIVERED to (byStatus[OrderStatus.DELIVERED] ?: 0),
            OrderStatus.REJECTED to (byStatus[OrderStatus.REJECTED] ?: 0)
        )
    }

    val roleStatusOptions = remember(userProfile, orderCounts) {
        val canApprove = RoleAccessGuard.canApproveOrders(userProfile)
        val canDispatch = RoleAccessGuard.canManageDispatch(userProfile)
        val keys = buildList {
            add("ALL" to "All Orders")
            if (userProfile.isAdmin || canApprove || !canDispatch) {
                add(OrderStatus.SUBMITTED to "Pending Approval")
            }
            add(OrderStatus.APPROVED to "Approved")
            add(OrderStatus.PACKING to "Packing")
            add(OrderStatus.DISPATCHED to "Dispatched")
            add(OrderStatus.DELIVERED to "Delivered")
            if (userProfile.isAdmin || canApprove || !canDispatch) {
                add(OrderStatus.REJECTED to "Rejected")
            }
        }
        keys.map { (k, label) -> Triple(k, label, orderCounts[k] ?: 0) }
    }

    val filteredOrders = remember(orders, statusFilter, searchQuery, officerFilter) {
        val q = searchQuery.trim().lowercase(Locale.US)
        orders.filter { order ->
            val matchesStatus = statusFilter == "ALL" || order.status == statusFilter
            val matchesOfficer = officerFilter == "All Officers" ||
                order.officerName.equals(officerFilter, ignoreCase = true)
            val matchesQuery = q.isEmpty() ||
                order.orderNo.lowercase(Locale.US).contains(q) ||
                order.dealerName.lowercase(Locale.US).contains(q) ||
                order.dealerMobile.lowercase(Locale.US).contains(q) ||
                order.dealerVillage.lowercase(Locale.US).contains(q) ||
                order.items.any { it.productName.lowercase(Locale.US).contains(q) }
            matchesStatus && matchesOfficer && matchesQuery
        }
    }

    // Delete confirmation dialog
    deleteConfirmOrder?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteConfirmOrder = null },
            title = { Text("Delete Order?", fontWeight = FontWeight.ExtraBold, color = LogoutRed) },
            text = {
                Text("Are you sure you want to delete ${target.orderNo} for ${target.dealerName}? This action cannot be undone.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        val idToDelete = target.id
                        val orderNo = target.orderNo
                        deleteConfirmOrder = null
                        onDeleteOrder(idToDelete) { res ->
                            res.onSuccess {
                                feedbackIsError = false
                                feedbackMessage = "Order $orderNo removed."
                            }.onFailure { err ->
                                feedbackIsError = true
                                feedbackMessage = err.localizedMessage ?: "Cannot delete order"
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = LogoutRed),
                    modifier = Modifier.testTag("order_confirm_delete_button")
                ) { Text("Delete", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { deleteConfirmOrder = null }) { Text("Cancel", fontWeight = FontWeight.Bold) }
            }
        )
    }

    // View full Order Details dialog
    viewDetailsOrder?.let { detail ->
        val dtFmt = remember { SimpleDateFormat("dd/MM/yyyy, hh:mm a", Locale.US) }
        val totalQty = detail.items.sumOf { it.qty }
        val totalBoxes = detail.items.sumOf { item ->
            val upb = OrderImageHelper.parseUnitsPerBox(item.packSize)
            if (upb > 1) item.qty else 0.0
        }
        AlertDialog(
            onDismissRequest = { viewDetailsOrder = null },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(detail.orderNo, fontWeight = FontWeight.ExtraBold, color = OrdersPurple, fontSize = 16.sp)
                    Surface(shape = RoundedCornerShape(8.dp), color = OrdersPurpleBg) {
                        Text(
                            text = detail.status,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = OrdersPurple,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState())
                        .testTag("order_details_dialog"),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(detail.dealerName, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                    Text(
                        text = listOfNotNull(
                            detail.dealerVillage.takeIf { it.isNotBlank() },
                            detail.dealerMobile.takeIf { it.isNotBlank() }?.let { "Mob: $it" }
                        ).joinToString(" • "),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    HorizontalDivider()
                    Text("Submitted By: ${detail.officerName.ifBlank { "-" }}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text("Submitted At: ${dtFmt.format(Date(detail.createdAtMillis))}", fontSize = 12.sp)
                    if (detail.approvedByName.isNotBlank()) {
                        Text("Reviewed By: ${detail.approvedByName}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                    if (detail.packingBoxes > 0) {
                        Text("Packing: ${detail.packingBoxes} Boxes (${formatDecimalShort(detail.packingWeightKg)} Kg) ${detail.packingNotes}".trim(), fontSize = 12.sp)
                    }
                    if (detail.lrDocketNo.isNotBlank() || detail.vehicleNo.isNotBlank()) {
                        Text("Dispatch: LR ${detail.lrDocketNo.ifBlank { "-" }} • Veh ${detail.vehicleNo.ifBlank { "-" }} • ${detail.transporterName.ifBlank { "-" }}", fontSize = 12.sp)
                    }
                    if (detail.deliveredToName.isNotBlank()) {
                        Text("Delivered (POD): ${detail.deliveredToName} ${detail.deliveryNotes}".trim(), fontSize = 12.sp)
                    }
                    if (detail.approvalRemark.isNotBlank()) {
                        Text("Remark: ${detail.approvalRemark}", fontSize = 12.sp, color = TravelingAmber, fontWeight = FontWeight.SemiBold)
                    }
                    if (detail.orderNotes.isNotBlank()) {
                        Text("Order Note: ${detail.orderNotes}", fontSize = 12.sp)
                    }
                    HorizontalDivider()
                    Text(
                        text = "Items (${detail.items.size}) • Total Qty: ${formatDecimalShort(totalQty)}${if (totalBoxes > 0.0) " • Boxes: ${formatDecimalShort(totalBoxes)}" else ""}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = OrdersPurple
                    )
                    detail.items.forEach { item ->
                        val upb = OrderImageHelper.parseUnitsPerBox(item.packSize)
                        val qLbl = if (upb > 1) "${formatDecimalShort(item.qty)} Box" else formatDecimalShort(item.qty)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${item.productName} (${item.packSize})",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (hidePricingForDispatch) qLbl else "$qLbl = ₹${formatDecimalShort(item.lineTotal)}",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    if (!hidePricingForDispatch) {
                        HorizontalDivider()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Total Bill Amount", fontWeight = FontWeight.ExtraBold, fontSize = 13.5.sp)
                            Text("₹${formatDecimalShort(detail.totalAmount)}", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, color = OrdersPurple)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { viewDetailsOrder = null }) { Text("Close", fontWeight = FontWeight.ExtraBold) }
            }
        )
    }

    savedOrderConfirmation?.let { confirmed ->
        val shareText = remember(confirmed, companyProfile.displayCompanyName, hidePricingForDispatch) {
            buildOrderShareText(companyProfile.displayCompanyName, confirmed, hidePricingForDispatch)
        }
        AlertDialog(
            onDismissRequest = { savedOrderConfirmation = null },
            icon = {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(CollectionsEmerald.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CheckCircle,
                        contentDescription = null,
                        tint = CollectionsEmerald,
                        modifier = Modifier.size(28.dp)
                    )
                }
            },
            title = {
                Text(
                    text = "Saved",
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.testTag("order_saved_dialog")
                ) {
                    Text(
                        text = "Order No: ${confirmed.orderNo}",
                        fontWeight = FontWeight.ExtraBold,
                        color = OrdersPurple,
                        fontSize = 14.sp
                    )
                    Text("Dealer: ${confirmed.dealerName}", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    Text(
                        text = if (hidePricingForDispatch) {
                            "Items: ${confirmed.items.size}"
                        } else {
                            "Items: ${confirmed.items.size} • Total Bill: ₹${formatDecimalShort(confirmed.totalAmount)}"
                        },
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                    Text(
                        text = "Status: ${OrderStatus.displayLabel(confirmed.status)}",
                        color = TravelingAmber,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                OrderImageHelper.shareOrderImageOnWhatsApp(
                                    context = context,
                                    companyName = companyProfile.displayCompanyName,
                                    logoPath = companyLogoPath,
                                    order = confirmed,
                                    hideRatesAndTotals = hidePricingForDispatch,
                                    companyProfile = companyProfile
                                ).onFailure { err ->
                                    feedbackIsError = true
                                    feedbackMessage = err.localizedMessage ?: "Failed to share order image."
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = OrderAddGreen),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("order_saved_share_button")
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("Share", fontWeight = FontWeight.ExtraBold, fontSize = 12.5.sp, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = {
                                OrderImageHelper.saveOrderImageToGallery(
                                    context = context,
                                    companyName = companyProfile.displayCompanyName,
                                    logoPath = companyLogoPath,
                                    order = confirmed,
                                    hideRatesAndTotals = hidePricingForDispatch,
                                    companyProfile = companyProfile
                                ).onSuccess {
                                    feedbackIsError = false
                                    feedbackMessage = "${confirmed.orderNo} image saved to Gallery."
                                }.onFailure { err ->
                                    feedbackIsError = true
                                    feedbackMessage = err.localizedMessage ?: "Failed to save order image."
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, TargetBlue),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("order_saved_download_button")
                        ) {
                            Icon(
                                Icons.Outlined.FileDownload,
                                contentDescription = null,
                                tint = TargetBlue,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("Download", fontWeight = FontWeight.ExtraBold, fontSize = 12.5.sp, color = TargetBlue, maxLines = 1)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { savedOrderConfirmation = null }) {
                    Text("Close", fontWeight = FontWeight.ExtraBold)
                }
            }
        )
    }

    val currentEditTarget = editingOrder
    if (showCreateForm || currentEditTarget != null) {
        OrderEntryFullForm(
            dealers = dealers,
            priceListItems = priceListItems,
            editingOrder = currentEditTarget,
            onCancel = {
                showCreateForm = false
                editingOrder = null
            },
            onSubmit = { dealerId, dealerName, dealerMobile, dealerVillage, items, notes ->
                if (currentEditTarget != null) {
                    onUpdateOrder(currentEditTarget.id, dealerId, dealerName, dealerMobile, dealerVillage, items, notes) { res ->
                        res.onSuccess { updated ->
                            feedbackIsError = false
                            feedbackMessage = "${updated.orderNo} updated."
                            editingOrder = null
                        }.onFailure { err ->
                            feedbackIsError = true
                            feedbackMessage = err.localizedMessage ?: "Failed to update order"
                        }
                    }
                } else {
                    onCreateOrder(dealerId, dealerName, dealerMobile, dealerVillage, items, notes) { res ->
                        res.onSuccess { saved ->
                            feedbackIsError = false
                            feedbackMessage = if (hidePricingForDispatch) {
                                "${saved.orderNo} submitted for approval."
                            } else {
                                "${saved.orderNo} submitted (₹${formatDecimalShort(saved.totalAmount)}) for approval."
                            }
                            showCreateForm = false
                            savedOrderConfirmation = saved
                        }.onFailure { err ->
                            feedbackIsError = true
                            feedbackMessage = err.localizedMessage ?: "Failed to submit order"
                        }
                    }
                }
            }
        )
        return
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag("orders_screen"),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 1.dp) {
                Column(modifier = Modifier.statusBarsPadding()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(58.dp)
                            .padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("orders_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back)
                            )
                        }
                        Text(
                            text = stringResource(R.string.orders_screen_title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val newOrderPulse = rememberInfiniteTransition(label = "newOrderPulse")
                        val newOrderScale by newOrderPulse.animateFloat(
                            initialValue = 0.97f,
                            targetValue = 1.03f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(durationMillis = 950),
                                repeatMode = RepeatMode.Reverse
                            ),
                            label = "newOrderScale"
                        )
                        Button(
                            onClick = {
                                feedbackMessage = ""
                                showCreateForm = true
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = OrdersPurple),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .graphicsLayer {
                                    scaleX = newOrderScale
                                    scaleY = newOrderScale
                                }
                                .testTag("new_order_button")
                        ) {
                            Text("New Order", fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
        ) {
            if (feedbackMessage.isNotBlank()) {
                Surface(
                    color = if (feedbackIsError) LogoutRed.copy(alpha = 0.12f) else CollectionsEmerald.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = feedbackMessage,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (feedbackIsError) LogoutRed else CollectionsEmerald,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            // Compact single-row Search + Officer Filter
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search order, dealer...", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("orders_search_input")
                )

                if (officerOptions.size > 1) {
                    Box {
                        OutlinedButton(
                            onClick = { showOfficerMenu = true },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .height(52.dp)
                                .testTag("orders_officer_dropdown_button")
                        ) {
                            Text(
                                text = if (officerFilter == "All Officers") "All Officer" else officerFilter.substringBefore(" "),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Icon(Icons.Rounded.ArrowDropDown, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        DropdownMenu(
                            expanded = showOfficerMenu,
                            onDismissRequest = { showOfficerMenu = false }
                        ) {
                            officerOptions.forEach { officer ->
                                DropdownMenuItem(
                                    text = { Text(officer, fontSize = 13.sp, fontWeight = if (officer == officerFilter) FontWeight.ExtraBold else FontWeight.SemiBold) },
                                    onClick = {
                                        officerFilter = officer
                                        showOfficerMenu = false
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Role-based Status Filter Dropdown (replaces big KPI stat boxes & crowded chip strip)
            val currentStatusEntry = roleStatusOptions.firstOrNull { it.first == statusFilter }
                ?: roleStatusOptions.first()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box {
                    Surface(
                        onClick = { showStatusMenu = true },
                        shape = RoundedCornerShape(10.dp),
                        color = OrdersPurpleBg,
                        border = BorderStroke(1.dp, OrdersPurple.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("order_status_filter_dropdown")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "${currentStatusEntry.second} (${currentStatusEntry.third})",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = OrdersPurple
                            )
                            Icon(Icons.Rounded.ArrowDropDown, contentDescription = null, tint = OrdersPurple, modifier = Modifier.size(18.dp))
                        }
                    }
                    DropdownMenu(
                        expanded = showStatusMenu,
                        onDismissRequest = { showStatusMenu = false }
                    ) {
                        roleStatusOptions.forEach { (key, label, count) ->
                            val isSelected = key == statusFilter
                            DropdownMenuItem(
                                modifier = Modifier.testTag("order_filter_${key.lowercase(Locale.US)}"),
                                text = {
                                    Text(
                                        text = "$label ($count)",
                                        fontSize = 13.sp,
                                        fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                        color = if (isSelected) OrdersPurple else MaterialTheme.colorScheme.onSurface
                                    )
                                },
                                trailingIcon = if (isSelected) {
                                    { Icon(Icons.Rounded.Check, contentDescription = null, tint = OrdersPurple, modifier = Modifier.size(16.dp)) }
                                } else null,
                                onClick = {
                                    statusFilter = key
                                    showStatusMenu = false
                                }
                            )
                        }
                    }
                }
                Text(
                    text = "${filteredOrders.size} Orders",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (filteredOrders.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Rounded.ShoppingBag,
                            contentDescription = null,
                            tint = OrdersPurple.copy(alpha = 0.65f),
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.orders_empty_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.orders_empty_subtitle),
                            fontSize = 12.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(items = filteredOrders, key = { it.id }) { order ->
                        OrderWorkflowCard(
                            order = order,
                            userProfile = userProfile,
                            hidePricing = hidePricingForDispatch,
                            isPromptOpen = activePrompt?.orderId == order.id,
                            activePromptStatus = activePrompt?.takeIf { it.orderId == order.id }?.nextStatus,
                            onShare = {
                                OrderImageHelper.shareOrderImageOnWhatsApp(
                                    context = context,
                                    companyName = companyProfile.displayCompanyName,
                                    logoPath = companyLogoPath,
                                    order = order,
                                    hideRatesAndTotals = hidePricingForDispatch,
                                    companyProfile = companyProfile
                                ).onFailure { err ->
                                    feedbackIsError = true
                                    feedbackMessage = err.localizedMessage ?: "Failed to share order image."
                                }
                            },
                            onDownloadImage = {
                                OrderImageHelper.saveOrderImageToGallery(
                                    context = context,
                                    companyName = companyProfile.displayCompanyName,
                                    logoPath = companyLogoPath,
                                    order = order,
                                    hideRatesAndTotals = hidePricingForDispatch,
                                    companyProfile = companyProfile
                                ).onSuccess {
                                    feedbackIsError = false
                                    feedbackMessage = "${order.orderNo} image saved to Gallery."
                                }.onFailure { err ->
                                    feedbackIsError = true
                                    feedbackMessage = err.localizedMessage ?: "Failed to save order image."
                                }
                            },
                            onOpenPrompt = { nextStatus ->
                                activePrompt = StageActionPrompt(order.id, nextStatus)
                            },
                            onClosePrompt = { activePrompt = null },
                            onExecuteTransition = { nextStatus, boxes, weightKg, packNotes, lrNo, transporter, vehicle, dispNotes, delTo, delNotes, remark ->
                                onAdvanceStage(
                                    order.id,
                                    nextStatus,
                                    boxes,
                                    weightKg,
                                    packNotes,
                                    lrNo,
                                    transporter,
                                    vehicle,
                                    dispNotes,
                                    delTo,
                                    delNotes,
                                    remark
                                ) { res ->
                                    res.onSuccess { updated ->
                                        activePrompt = null
                                        feedbackIsError = false
                                        feedbackMessage = "${updated.orderNo} updated to ${updated.status}."
                                    }.onFailure { err ->
                                        feedbackIsError = true
                                        feedbackMessage = err.localizedMessage ?: "Failed to update order stage"
                                    }
                                }
                            },
                            onViewDetails = { viewDetailsOrder = order },
                            onEdit = {
                                feedbackMessage = ""
                                editingOrder = order
                            },
                            onDelete = { deleteConfirmOrder = order }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OrderStatBox(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, color.copy(alpha = 0.28f))
    ) {
        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)) {
            Text(label, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Text(value, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = color, maxLines = 1)
        }
    }
}

@Composable
private fun OrderWorkflowCard(
    order: OrderRecord,
    userProfile: UserProfile,
    hidePricing: Boolean = false,
    isPromptOpen: Boolean,
    activePromptStatus: String?,
    onShare: () -> Unit,
    onDownloadImage: () -> Unit = {},
    onViewDetails: () -> Unit = {},
    onEdit: () -> Unit = {},
    onOpenPrompt: (String) -> Unit,
    onClosePrompt: () -> Unit,
    onExecuteTransition: (
        nextStatus: String,
        boxes: Int,
        weightKg: Double,
        packNotes: String,
        lrNo: String,
        transporter: String,
        vehicle: String,
        dispNotes: String,
        delTo: String,
        delNotes: String,
        remark: String
    ) -> Unit,
    onDelete: () -> Unit
) {
    val dateFormatter = remember { SimpleDateFormat("dd/MM/yyyy, hh:mm a", Locale.US) }
    val statusColor = when (order.status) {
        OrderStatus.SUBMITTED -> TravelingAmber
        OrderStatus.APPROVED -> TargetBlue
        OrderStatus.PACKING -> LocationOrange
        OrderStatus.DISPATCHED -> OrdersPurple
        OrderStatus.DELIVERED -> CollectionsEmerald
        OrderStatus.REJECTED -> LogoutRed
        else -> TargetBlue
    }

    val canApprove = order.status == OrderStatus.SUBMITTED && RoleAccessGuard.canApproveOrders(userProfile)
    val canPack = order.status == OrderStatus.APPROVED && RoleAccessGuard.canManageDispatch(userProfile)
    val canDispatch = (order.status == OrderStatus.APPROVED || order.status == OrderStatus.PACKING) &&
        RoleAccessGuard.canManageDispatch(userProfile)
    val canDeliver = order.status == OrderStatus.DISPATCHED && RoleAccessGuard.canDeliverOrder(userProfile, order)
    val canEdit = RoleAccessGuard.canEditOrder(userProfile, order)
    val canDelete = userProfile.isAdmin ||
        (RoleAccessGuard.isOrderCreator(userProfile, order) &&
            (order.status == OrderStatus.SUBMITTED || order.status == OrderStatus.REJECTED))

    var boxesText by remember(order.id) { mutableStateOf(order.packingBoxes.takeIf { it > 0 }?.toString() ?: "1") }
    var weightText by remember(order.id) { mutableStateOf(order.packingWeightKg.takeIf { it > 0.0 }?.toString().orEmpty()) }
    var packNotesText by remember(order.id) { mutableStateOf(order.packingNotes) }
    var lrNoText by remember(order.id) { mutableStateOf(order.lrDocketNo) }
    var transporterText by remember(order.id) { mutableStateOf(order.transporterName) }
    var vehicleText by remember(order.id) { mutableStateOf(order.vehicleNo) }
    var dispNotesText by remember(order.id) { mutableStateOf(order.dispatchNotes) }
    var delToText by remember(order.id) { mutableStateOf(order.deliveredToName.ifBlank { order.dealerName }) }
    var delNotesText by remember(order.id) { mutableStateOf("") }
    var remarkText by remember(order.id) { mutableStateOf("") }

    Surface(
        onClick = onViewDetails,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Line 1: Order No + Status Badge + Date & Time
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = order.orderNo,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = OrdersPurple
                    )
                    Surface(shape = RoundedCornerShape(8.dp), color = statusColor.copy(alpha = 0.14f)) {
                        Text(
                            text = order.status,
                            color = statusColor,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }
                Text(
                    text = dateFormatter.format(Date(order.createdAtMillis)),
                    fontSize = 10.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Line 2: Full-width Dealer Name, with ₹Amount directly below so long names never clip
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("order_summary_dealer_row_${order.id}"),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = order.dealerName,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth()
                )
                if (!hidePricing) {
                    Text(
                        text = "₹${formatDecimalShort(order.totalAmount)}",
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = OrdersPurple,
                        maxLines = 1
                    )
                }
            }

            if (order.items.isNotEmpty() && hidePricing) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val totalUnits = order.items.sumOf { it.qty }
                        Text(
                            text = "ORDER ITEMS  •  ${order.items.size} ITEMS  •  ${formatDecimalShort(totalUnits)} QTY",
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        order.items.forEach { item ->
                            val unitsPerBox = OrderImageHelper.parseUnitsPerBox(item.packSize)
                            val qtyLabel = if (unitsPerBox > 1) "${formatDecimalShort(item.qty)} Box" else formatDecimalShort(item.qty)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "• ${item.productName}${item.packSize.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()}",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TargetBlue,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (hidePricing) {
                                        qtyLabel
                                    } else {
                                        "$qtyLabel × ₹${formatDecimalShort(item.rate)} = ₹${formatDecimalShort(item.lineTotal)}"
                                    },
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            // Detailed tracking & item breakdown live inside the View Details modal (avoids clutter & repeated status)

            if (isPromptOpen && activePromptStatus != null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, OrdersPurple.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = when (activePromptStatus) {
                                    OrderStatus.REJECTED -> "Reject Order ${order.orderNo}"
                                    OrderStatus.PACKING -> "Enter Packing Details"
                                    OrderStatus.DISPATCHED -> "Enter Dispatch / LR Details"
                                    OrderStatus.DELIVERED -> "Confirm Delivery (POD)"
                                    else -> "Update Order"
                                },
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = OrdersPurple
                            )
                            IconButton(onClick = onClosePrompt) {
                                Icon(Icons.Rounded.Close, contentDescription = "Close")
                            }
                        }

                        when (activePromptStatus) {
                            OrderStatus.REJECTED -> {
                                OutlinedTextField(
                                    value = remarkText,
                                    onValueChange = { remarkText = it },
                                    label = { Text("Rejection Reason *") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            OrderStatus.PACKING -> {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = boxesText,
                                        onValueChange = { boxesText = it.filter { ch -> ch.isDigit() } },
                                        label = { Text("Cartons / Boxes") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = weightText,
                                        onValueChange = { weightText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                                        label = { Text("Weight (Kg)") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                OutlinedTextField(
                                    value = packNotesText,
                                    onValueChange = { packNotesText = it },
                                    label = { Text("Godown / Packing Note") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            OrderStatus.DISPATCHED -> {
                                OutlinedTextField(
                                    value = lrNoText,
                                    onValueChange = { lrNoText = it },
                                    label = { Text("LR / Docket No *") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = transporterText,
                                        onValueChange = { transporterText = it },
                                        label = { Text("Transporter") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = vehicleText,
                                        onValueChange = { vehicleText = it },
                                        label = { Text("Vehicle No") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                OutlinedTextField(
                                    value = dispNotesText,
                                    onValueChange = { dispNotesText = it },
                                    label = { Text("Dispatch Remarks") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            OrderStatus.DELIVERED -> {
                                OutlinedTextField(
                                    value = delToText,
                                    onValueChange = { delToText = it },
                                    label = { Text("Received By / POD Name") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = delNotesText,
                                    onValueChange = { delNotesText = it },
                                    label = { Text("Delivery Remarks") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        Button(
                            onClick = {
                                onExecuteTransition(
                                    activePromptStatus,
                                    boxesText.toIntOrNull() ?: 1,
                                    weightText.toDoubleOrNull() ?: 0.0,
                                    packNotesText,
                                    lrNoText,
                                    transporterText,
                                    vehicleText,
                                    dispNotesText,
                                    delToText,
                                    delNotesText,
                                    remarkText
                                )
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (activePromptStatus == OrderStatus.REJECTED) LogoutRed else OrdersPurple
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("confirm_order_stage_button")
                        ) {
                            Text("Confirm ${activePromptStatus.lowercase().replaceFirstChar { it.uppercase() }}", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Clear full-width stage buttons (Approve / Reject / Pack / Dispatch / Deliver)
            if (canApprove || canPack || canDispatch || canDeliver) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (canApprove) {
                        Button(
                            onClick = {
                                onExecuteTransition(OrderStatus.APPROVED, 0, 0.0, "", "", "", "", "", "", "", "Approved")
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = OrderAddGreen),
                            shape = RoundedCornerShape(9.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 44.dp)
                                .testTag("order_approve_${order.id}")
                        ) {
                            Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("Approve", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { onOpenPrompt(OrderStatus.REJECTED) },
                            shape = RoundedCornerShape(9.dp),
                            border = BorderStroke(1.2.dp, LogoutRed.copy(alpha = 0.7f)),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 44.dp)
                                .testTag("order_reject_${order.id}")
                        ) {
                            Icon(Icons.Outlined.Cancel, contentDescription = null, tint = LogoutRed, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("Reject", fontSize = 13.sp, color = LogoutRed, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                        }
                    }
                    if (canPack) {
                        OutlinedButton(
                            onClick = { onOpenPrompt(OrderStatus.PACKING) },
                            shape = RoundedCornerShape(9.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 44.dp)
                        ) {
                            Icon(Icons.Outlined.Inventory2, contentDescription = null, tint = LocationOrange, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Pack", fontSize = 12.5.sp, color = LocationOrange, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                        }
                    }
                    if (canDispatch) {
                        Button(
                            onClick = { onOpenPrompt(OrderStatus.DISPATCHED) },
                            colors = ButtonDefaults.buttonColors(containerColor = OrdersPurple),
                            shape = RoundedCornerShape(9.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 44.dp)
                                .testTag("order_dispatch_${order.id}")
                        ) {
                            Icon(Icons.Outlined.DirectionsCar, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Dispatch", fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                        }
                    }
                    if (canDeliver) {
                        Button(
                            onClick = { onOpenPrompt(OrderStatus.DELIVERED) },
                            colors = ButtonDefaults.buttonColors(containerColor = CollectionsEmerald),
                            shape = RoundedCornerShape(9.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 44.dp)
                                .testTag("order_deliver_${order.id}")
                        ) {
                            Icon(Icons.Outlined.DoneAll, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Deliver POD", fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                        }
                    }
                }
            }

            // Compact secondary icon row: Share, View, Edit, Download, Delete
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onShare,
                    modifier = Modifier.testTag("order_share_${order.id}")
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = "Share order image", tint = OrdersPurple, modifier = Modifier.size(18.dp))
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(0.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (canEdit) {
                        IconButton(
                            onClick = onEdit,
                            modifier = Modifier.testTag("order_edit_${order.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = "Edit Order",
                                tint = TargetBlue,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = onViewDetails,
                        modifier = Modifier.testTag("order_view_details_${order.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Visibility,
                            contentDescription = "View Order Details",
                            tint = OrdersPurple,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = onDownloadImage,
                        modifier = Modifier.testTag("order_download_image_${order.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.FileDownload,
                            contentDescription = "Download Order Image",
                            tint = TargetBlue,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    if (canDelete) {
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier.testTag("order_delete_${order.id}")
                        ) {
                            Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete Order", tint = LogoutRed, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OrderStageProgressStrip(status: String) {
    if (status == OrderStatus.REJECTED) {
        Text(
            text = "Stage: Rejected by Reviewer",
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = LogoutRed
        )
        return
    }
    val stages = listOf("Submit", "Approve", "Pack", "Dispatch", "Deliver")
    val reachedIdx = when (status) {
        OrderStatus.SUBMITTED -> 0
        OrderStatus.APPROVED -> 1
        OrderStatus.PACKING -> 2
        OrderStatus.DISPATCHED -> 3
        OrderStatus.DELIVERED -> 4
        else -> 0
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        stages.forEachIndexed { idx, label ->
            val reached = idx <= reachedIdx
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = if (reached) CollectionsEmerald.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = label,
                    fontSize = 9.5.sp,
                    fontWeight = if (reached) FontWeight.ExtraBold else FontWeight.Medium,
                    color = if (reached) CollectionsEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 3.dp)
                )
            }
        }
    }
}

@Composable
private fun CompactOrderInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    leadingIcon: @Composable (() -> Unit)? = null,
    label: String? = null,
    keyboardType: KeyboardType = KeyboardType.Text
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (!label.isNullOrBlank()) {
            Text(
                text = label,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                leadingIcon?.invoke()
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (value.isEmpty()) {
                        Text(
                            text = placeholder,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = value,
                        onValueChange = onValueChange,
                        singleLine = true,
                        textStyle = LocalTextStyle.current.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        cursorBrush = SolidColor(OrdersPurple),
                        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun OrderEntryFullForm(
    dealers: List<DealerFormRecord>,
    priceListItems: List<PriceListItemRecord>,
    editingOrder: OrderRecord? = null,
    onCancel: () -> Unit,
    onSubmit: (
        dealerId: String,
        dealerName: String,
        dealerMobile: String,
        dealerVillage: String,
        items: List<OrderLineItem>,
        notes: String
    ) -> Unit
) {
    // Step 1: Saved Dealer selection state
    var selectedDealerId by remember(editingOrder?.id) { mutableStateOf(editingOrder?.dealerId.orEmpty()) }
    var dealerName by remember(editingOrder?.id) { mutableStateOf(editingOrder?.dealerName.orEmpty()) }
    var dealerMobile by remember(editingOrder?.id) { mutableStateOf(editingOrder?.dealerMobile.orEmpty()) }
    var dealerVillage by remember(editingOrder?.id) { mutableStateOf(editingOrder?.dealerVillage.orEmpty()) }
    var dealerCodeSelected by remember(editingOrder?.id) {
        mutableStateOf(
            if (editingOrder != null && editingOrder.dealerId.isNotBlank()) {
                dealers.firstOrNull { it.id == editingOrder.dealerId }?.dealerCode.orEmpty()
            } else ""
        )
    }
    var dealerSearch by remember { mutableStateOf("") }
    var dealerOfficerFilter by remember { mutableStateOf("All Officers") }
    var showDealerOfficerMenu by remember { mutableStateOf(false) }

    // Step 2: Price List driven product browser state
    val priceGroups = remember(priceListItems) { buildPriceListSheetGroups(priceListItems) }
    var selectedPriceCategory by remember { mutableStateOf("All") }
    var showCategoryDropdown by remember { mutableStateOf(false) }
    var productSearch by remember { mutableStateOf("") }
    var selectedProductBlock by remember { mutableStateOf<PriceListProductBlock?>(null) }
    var selectedProductCategory by remember { mutableStateOf("") }
    var selectedPackItem by remember { mutableStateOf<PriceListItemRecord?>(null) }
    var cfgRateText by remember { mutableStateOf("") }
    var cfgQtyText by remember { mutableStateOf("1") }
    var cfgDiscountText by remember { mutableStateOf("0") }

    // Manual/Custom toggles — collapsed automatically when saved lists exist for a cleaner, compact form
    var showManualDealerFields by remember(dealers.isEmpty(), priceListItems.isEmpty()) {
        mutableStateOf(dealers.isEmpty() || priceListItems.isEmpty())
    }
    var showCustomProductFields by remember(priceListItems.isEmpty()) { mutableStateOf(priceListItems.isEmpty()) }

    // Manual/Custom item fallback (keeps existing tags intact)
    var draftProductName by remember { mutableStateOf("") }
    var draftPackSize by remember { mutableStateOf("") }
    var draftQtyText by remember { mutableStateOf("1") }
    var draftRateText by remember { mutableStateOf("") }
    var draftGstText by remember { mutableStateOf("0") }

    var notesText by remember(editingOrder?.id) { mutableStateOf(editingOrder?.orderNotes.orEmpty()) }
    var localError by remember { mutableStateOf("") }
    val addedItems = remember(editingOrder?.id) {
        mutableStateListOf<OrderLineItem>().apply {
            editingOrder?.items?.let { addAll(it) }
        }
    }

    val totalUniqueProducts = remember(priceGroups) { priceGroups.sumOf { it.products.size } }
    val subtotal = addedItems.sumOf { it.lineSubtotal }
    val totalGst = addedItems.sumOf { it.lineGst }
    val grandTotal = subtotal + totalGst

    val dealerOfficers = remember(dealers) {
        listOf("All Officers") + dealers.map { it.officerName.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .sorted()
    }
    val filteredDealers = remember(dealers, dealerSearch, dealerOfficerFilter) {
        val q = dealerSearch.trim().lowercase(Locale.US)
        dealers.filter { d ->
            val matchesOfficer = dealerOfficerFilter == "All Officers" ||
                d.officerName.equals(dealerOfficerFilter, ignoreCase = true)
            val matchesQuery = q.isEmpty() ||
                d.firmName.lowercase(Locale.US).contains(q) ||
                d.proprietorName.lowercase(Locale.US).contains(q) ||
                d.contact.lowercase(Locale.US).contains(q) ||
                d.village.lowercase(Locale.US).contains(q) ||
                d.dealerCode.lowercase(Locale.US).contains(q)
            matchesOfficer && matchesQuery
        }
    }

    val filteredProductEntries = remember(priceGroups, selectedPriceCategory, productSearch) {
        val q = productSearch.trim().lowercase(Locale.US)
        buildList {
            priceGroups.forEach { group ->
                if (selectedPriceCategory != "All" && group.categoryName != selectedPriceCategory) return@forEach
                group.products.forEach { block ->
                    val matchesSearch = q.isEmpty() ||
                        block.productName.lowercase(Locale.US).contains(q) ||
                        block.productGrade.lowercase(Locale.US).contains(q) ||
                        group.categoryName.lowercase(Locale.US).contains(q) ||
                        block.packs.any { it.packSize.lowercase(Locale.US).contains(q) }
                    if (matchesSearch) add(group.categoryName to block)
                }
            }
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag("order_entry_form"),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 1.dp) {
                Column(modifier = Modifier.statusBarsPadding()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(58.dp)
                            .padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onCancel) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                        }
                        Text(
                            text = if (editingOrder != null) "Edit ${editingOrder.orderNo}" else "New Order Entry",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onCancel) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close")
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (localError.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = LogoutRed.copy(alpha = 0.12f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = localError,
                        color = LogoutRed,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                    )
                }
            }

            // STEP 1: Ultra-Compact Dealer Selection (auto-minimizes after selection)
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, if (selectedDealerId.isNotBlank()) OrdersPurple.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant)
            ) {
                if (selectedDealerId.isNotBlank()) {
                    // Auto-minimized single-row summary bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(OrdersPurpleBg.copy(alpha = 0.55f))
                            .padding(start = 10.dp, end = 4.dp, top = 2.dp, bottom = 2.dp)
                            .testTag("order_selected_dealer_bar"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (dealerCodeSelected.isNotBlank()) {
                            Surface(shape = RoundedCornerShape(5.dp), color = OrdersPurple.copy(alpha = 0.16f)) {
                                Text(
                                    text = dealerCodeSelected,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = OrdersPurple,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = dealerName,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 12.5.sp,
                            color = OrdersPurple,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = {
                                selectedDealerId = ""
                                showManualDealerFields = false
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("order_change_dealer_button")
                        ) {
                            Text("Change", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = OrdersPurple)
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier.padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        // Compact single header row: Dealer label + inline small Search + All officer dropdown
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Dealer",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 12.5.sp,
                                color = OrdersPurple,
                                maxLines = 1
                            )
                            if (dealers.isNotEmpty()) {
                                CompactOrderInput(
                                    value = dealerSearch,
                                    onValueChange = { dealerSearch = it },
                                    placeholder = "Search code / name…",
                                    leadingIcon = {
                                        Icon(
                                            Icons.Rounded.Search,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("order_dealer_search_input")
                                )
                                if (dealerOfficers.size > 1) {
                                    Box {
                                        Surface(
                                            onClick = { showDealerOfficerMenu = true },
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .height(34.dp)
                                                .testTag("order_dealer_officer_dropdown")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 7.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = if (dealerOfficerFilter == "All Officers") "All" else dealerOfficerFilter.substringBefore(" "),
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1
                                                )
                                                Icon(Icons.Rounded.ArrowDropDown, contentDescription = null, modifier = Modifier.size(16.dp))
                                            }
                                        }
                                        DropdownMenu(
                                            expanded = showDealerOfficerMenu,
                                            onDismissRequest = { showDealerOfficerMenu = false }
                                        ) {
                                            dealerOfficers.forEach { name ->
                                                DropdownMenuItem(
                                                    text = { Text(name, fontSize = 12.5.sp) },
                                                    onClick = {
                                                        dealerOfficerFilter = name
                                                        showDealerOfficerMenu = false
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            } else {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }

                        if (dealers.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 128.dp)
                            ) {
                                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                                    filteredDealers.take(30).forEachIndexed { idx, d ->
                                        val label = d.firmName.ifBlank { d.proprietorName }.ifBlank { "Dealer ${d.dealerCode}" }
                                        if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    selectedDealerId = d.id
                                                    dealerName = label
                                                    dealerMobile = d.contact
                                                    dealerVillage = d.village.ifBlank { d.place }.ifBlank { d.taluka }
                                                    dealerCodeSelected = d.dealerCode
                                                    showManualDealerFields = false
                                                    localError = ""
                                                }
                                                .padding(horizontal = 8.dp, vertical = 6.dp)
                                                .testTag("order_pick_dealer_$idx"),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            if (d.dealerCode.isNotBlank()) {
                                                Surface(shape = RoundedCornerShape(5.dp), color = OrdersPurpleBg) {
                                                    Text(
                                                        text = d.dealerCode,
                                                        fontSize = 10.5.sp,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        color = OrdersPurple,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                            Text(
                                                text = label,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                    if (filteredDealers.isEmpty()) {
                                        Text(
                                            text = "No dealers match search",
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 8.dp)
                                        )
                                    }
                                }
                            }
                        }

                        if (showManualDealerFields) {
                            OutlinedTextField(
                                value = dealerName,
                                onValueChange = {
                                    dealerName = it
                                    if (selectedDealerId.isNotBlank()) selectedDealerId = ""
                                },
                                label = { Text("Dealer / Firm Name *") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("order_dealer_name_input")
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedTextField(
                                    value = dealerMobile,
                                    onValueChange = { dealerMobile = it.filter { ch -> ch.isDigit() }.take(10) },
                                    label = { Text("Mobile") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = dealerVillage,
                                    onValueChange = { dealerVillage = it },
                                    label = { Text("Village / Town") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            // STEP 2: Compact Product Picker & Pack Configurator
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (priceListItems.isEmpty()) "2. Add Product" else "2. Products (${filteredProductEntries.size}/$totalUniqueProducts)",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 12.5.sp,
                            color = OrdersPurple
                        )
                    }

                    if (priceListItems.isNotEmpty()) {
                        // Compact single row: Product Search first + All Groups dropdown beside it
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CompactOrderInput(
                                value = productSearch,
                                onValueChange = { productSearch = it },
                                placeholder = "Search product…",
                                leadingIcon = {
                                    Icon(
                                        Icons.Rounded.Search,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(14.dp)
                                    )
                                },
                                modifier = Modifier
                                    .weight(0.56f)
                                    .testTag("order_price_list_search")
                            )

                            Box(modifier = Modifier.weight(0.44f)) {
                                Surface(
                                    onClick = { showCategoryDropdown = true },
                                    shape = RoundedCornerShape(8.dp),
                                    color = OrdersPurpleBg.copy(alpha = 0.65f),
                                    border = BorderStroke(1.dp, OrdersPurple.copy(alpha = 0.4f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .minimumInteractiveComponentSize()
                                        .height(34.dp)
                                        .testTag("order_category_dropdown")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = if (selectedPriceCategory == "All") "All Groups" else selectedPriceCategory,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = OrdersPurple,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Icon(
                                            Icons.Rounded.ArrowDropDown,
                                            contentDescription = "Select product group",
                                            tint = OrdersPurple,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                                DropdownMenu(
                                    expanded = showCategoryDropdown,
                                    onDismissRequest = { showCategoryDropdown = false }
                                ) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = "All Groups ($totalUniqueProducts)",
                                                fontSize = 12.5.sp,
                                                fontWeight = if (selectedPriceCategory == "All") FontWeight.ExtraBold else FontWeight.Medium
                                            )
                                        },
                                        onClick = {
                                            selectedPriceCategory = "All"
                                            showCategoryDropdown = false
                                        }
                                    )
                                    priceGroups.forEach { grp ->
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = "${grp.categoryName} (${grp.products.size})",
                                                    fontSize = 12.5.sp,
                                                    fontWeight = if (selectedPriceCategory == grp.categoryName) FontWeight.ExtraBold else FontWeight.Medium
                                                )
                                            },
                                            onClick = {
                                                selectedPriceCategory = grp.categoryName
                                                showCategoryDropdown = false
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 196.dp)
                        ) {
                            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                                filteredProductEntries.forEachIndexed { idx, (groupCategory, block) ->
                                    val isSelected = selectedProductBlock?.productName == block.productName &&
                                        selectedProductBlock?.productGrade == block.productGrade
                                    val displayName = formatPriceListDisplayName(block, groupCategory)
                                    if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(if (isSelected) OrdersPurpleBg.copy(alpha = 0.7f) else Color.Transparent)
                                            .clickable {
                                                selectedProductBlock = block
                                                selectedProductCategory = groupCategory
                                                val firstPack = block.packs.firstOrNull()
                                                selectedPackItem = firstPack
                                                val rate = firstPack?.let { resolveDisplayWithGstRate(it) } ?: 0.0
                                                cfgRateText = if (rate > 0.0) formatDecimalShort(rate) else ""
                                                cfgQtyText = "1"
                                                cfgDiscountText = "0"
                                            }
                                            .padding(horizontal = 8.dp, vertical = 5.dp)
                                            .testTag("order_pick_product_$idx"),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = displayName,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (isSelected) OrdersPurple else OrderProductBrandColor,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(5.dp),
                                            color = if (isSelected) OrdersPurple else MaterialTheme.colorScheme.surfaceVariant
                                        ) {
                                            Text(
                                                text = if (isSelected) "✓" else "${block.packs.size} pk",
                                                fontSize = 9.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                if (filteredProductEntries.isEmpty()) {
                                    Text(
                                        text = "No products match search",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 10.dp)
                                    )
                                }
                            }
                        }

                        // Compact Inline Pack & Box-Qty Configurator
                        val activeBlock = selectedProductBlock
                        if (activeBlock != null) {
                            val chosenPack = selectedPackItem ?: activeBlock.packs.firstOrNull()
                            val unitsPerBox = remember(chosenPack?.packSize) {
                                OrderImageHelper.parseUnitsPerBox(chosenPack?.packSize.orEmpty())
                            }
                            val cfgQty = cfgQtyText.toDoubleOrNull() ?: 0.0
                            val cfgRate = cfgRateText.toDoubleOrNull() ?: 0.0
                            val cfgDisc = cfgDiscountText.toDoubleOrNull()?.coerceIn(0.0, 100.0) ?: 0.0
                            val netUnitRate = cfgRate * (1.0 - cfgDisc / 100.0)
                            val boxRate = netUnitRate * unitsPerBox
                            val previewTotal = cfgQty * boxRate

                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = OrdersPurpleBg.copy(alpha = 0.45f),
                                border = BorderStroke(1.dp, OrdersPurple.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("order_product_config_card")
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Text(
                                            text = formatPriceListDisplayName(activeBlock, selectedProductCategory),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = OrdersPurple,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        val cleanPack = formatCleanPackLabel(chosenPack?.packSize.orEmpty())
                                        if (cleanPack.isNotBlank()) {
                                            Surface(
                                                shape = RoundedCornerShape(5.dp),
                                                color = OrdersPurple.copy(alpha = 0.14f)
                                            ) {
                                                Text(
                                                    text = cleanPack,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = OrdersPurple,
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                )
                                            }
                                        }
                                        Box(
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .clip(RoundedCornerShape(6.dp))
                                                .clickable {
                                                    selectedProductBlock = null
                                                    selectedProductCategory = ""
                                                    selectedPackItem = null
                                                }
                                                .padding(horizontal = 5.dp, vertical = 2.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text("Clear", fontSize = 10.5.sp, color = LogoutRed, fontWeight = FontWeight.ExtraBold)
                                        }
                                    }

                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                        items(activeBlock.packs) { pack ->
                                            val isChosen = selectedPackItem?.id == pack.id
                                            val withGst = resolveDisplayWithGstRate(pack)
                                            Surface(
                                                onClick = {
                                                    selectedPackItem = pack
                                                    cfgRateText = if (withGst > 0.0) formatDecimalShort(withGst) else ""
                                                },
                                                shape = RoundedCornerShape(7.dp),
                                                color = if (isChosen) OrderPackSelectedBg else MaterialTheme.colorScheme.surface,
                                                border = BorderStroke(1.dp, if (isChosen) OrderPackSelectedBg else OrdersPurple.copy(alpha = 0.4f)),
                                                modifier = Modifier.minimumInteractiveComponentSize()
                                            ) {
                                                Text(
                                                    text = formatCleanPackLabel(pack.packSize).ifBlank { "Std" },
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = if (isChosen) Color.White else MaterialTheme.colorScheme.onSurface,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                                )
                                            }
                                        }
                                    }

                                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                        CompactOrderInput(
                                            value = cfgRateText,
                                            onValueChange = { cfgRateText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                                            label = if (unitsPerBox > 1) "1 Unit ₹" else "Rate ₹",
                                            placeholder = "0",
                                            keyboardType = KeyboardType.Decimal,
                                            modifier = Modifier.weight(1.1f)
                                        )
                                        CompactOrderInput(
                                            value = cfgQtyText,
                                            onValueChange = { cfgQtyText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                                            label = if (unitsPerBox > 1) "Boxes *" else "Qty *",
                                            placeholder = "1",
                                            keyboardType = KeyboardType.Decimal,
                                            modifier = Modifier
                                                .weight(0.9f)
                                                .testTag("order_config_qty_input")
                                        )
                                        CompactOrderInput(
                                            value = cfgDiscountText,
                                            onValueChange = { cfgDiscountText = sanitizeDiscountInput(it) },
                                            label = "Disc %",
                                            placeholder = "0",
                                            keyboardType = KeyboardType.Decimal,
                                            modifier = Modifier.weight(0.8f)
                                        )
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text(
                                                text = "₹${formatDecimalShort(previewTotal)}",
                                                fontWeight = FontWeight.ExtraBold,
                                                fontSize = 13.5.sp,
                                                color = OrdersPurple
                                            )
                                            if (unitsPerBox > 1) {
                                                Text(
                                                    text = "1 Box = $unitsPerBox pcs • ₹${formatDecimalShort(boxRate)}/Box",
                                                    fontSize = 9.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = OrderAddGreen
                                                )
                                            }
                                        }
                                        Button(
                                            onClick = {
                                                if (cfgQty <= 0.0 || boxRate <= 0.0) {
                                                    localError = "Enter quantity > 0 and valid rate."
                                                    return@Button
                                                }
                                                localError = ""
                                                addedItems.add(
                                                    OrderLineItem(
                                                        productId = chosenPack?.id.orEmpty(),
                                                        productName = formatPriceListDisplayName(activeBlock, selectedProductCategory),
                                                        packSize = chosenPack?.packSize.orEmpty(),
                                                        qty = cfgQty,
                                                        rate = boxRate,
                                                        gstPercent = 0.0
                                                    )
                                                )
                                                cfgQtyText = "1"
                                                cfgDiscountText = "0"
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = OrderAddGreen),
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .height(34.dp)
                                                .testTag("order_config_add_button")
                                        ) {
                                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(3.dp))
                                            Text("Add Item", fontWeight = FontWeight.ExtraBold, fontSize = 11.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Custom / Manual Product Entry (collapsed behind toggle when Price List exists)
                    if (showCustomProductFields) {
                        if (priceListItems.isNotEmpty()) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(
                                value = draftProductName,
                                onValueChange = { draftProductName = it },
                                label = { Text("Product Name *") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1.4f)
                                    .testTag("order_product_name_input")
                            )
                            OutlinedTextField(
                                value = draftPackSize,
                                onValueChange = { draftPackSize = it },
                                label = { Text("Pack") },
                                singleLine = true,
                                modifier = Modifier.weight(0.8f)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(
                                value = draftQtyText,
                                onValueChange = { draftQtyText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                                label = { Text("Qty *") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("order_qty_input")
                            )
                            OutlinedTextField(
                                value = draftRateText,
                                onValueChange = { draftRateText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                                label = { Text("Rate ₹ *") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("order_rate_input")
                            )
                            OutlinedTextField(
                                value = draftGstText,
                                onValueChange = { draftGstText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                                label = { Text("GST %") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(0.8f)
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                val name = draftProductName.trim()
                                val qty = draftQtyText.toDoubleOrNull() ?: 0.0
                                val rate = draftRateText.toDoubleOrNull() ?: 0.0
                                val gst = draftGstText.toDoubleOrNull() ?: 0.0
                                if (name.isEmpty() || qty <= 0.0 || rate <= 0.0) {
                                    localError = "Enter product name, quantity > 0, and rate > 0."
                                    return@OutlinedButton
                                }
                                localError = ""
                                addedItems.add(
                                    OrderLineItem(
                                        productId = "",
                                        productName = name,
                                        packSize = draftPackSize.trim(),
                                        qty = qty,
                                        rate = rate,
                                        gstPercent = gst
                                    )
                                )
                                draftProductName = ""
                                draftPackSize = ""
                                draftQtyText = "1"
                                draftRateText = ""
                                draftGstText = "0"
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("order_add_line_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Add Product to Order", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // STEP 3: Compact Order Cart
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, OrdersPurple.copy(alpha = 0.35f))
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "3. Items Added (${addedItems.size})",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 13.sp,
                            color = OrdersPurple
                        )
                        if (addedItems.isNotEmpty()) {
                            Text(
                                text = "Total: ₹${formatDecimalShort(grandTotal)}",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 13.sp,
                                color = OrdersPurple
                            )
                        }
                    }

                    if (addedItems.isEmpty()) {
                        Text(
                            text = "No items added yet.",
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp)
                        )
                    } else {
                        addedItems.forEachIndexed { index, item ->
                            val itemUnitsPerBox = OrderImageHelper.parseUnitsPerBox(item.packSize)
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "${index + 1}. ${item.productName}${item.packSize.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()}",
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = OrdersPurple,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Surface(
                                            onClick = { addedItems.removeAt(index) },
                                            shape = RoundedCornerShape(6.dp),
                                            color = OrderRemoveBg,
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Text(
                                                text = "काढा",
                                                color = LogoutRed,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            OutlinedButton(
                                                onClick = {
                                                    if (item.qty > 1.0) {
                                                        addedItems[index] = item.copy(qty = (item.qty - 1.0).coerceAtLeast(1.0))
                                                    }
                                                },
                                                contentPadding = PaddingValues(0.dp),
                                                shape = RoundedCornerShape(7.dp),
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .size(32.dp)
                                            ) { Text("−", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp) }
                                            Text(
                                                text = if (itemUnitsPerBox > 1) "${formatDecimalShort(item.qty)} Box" else formatDecimalShort(item.qty),
                                                fontWeight = FontWeight.ExtraBold,
                                                fontSize = 12.sp
                                            )
                                            OutlinedButton(
                                                onClick = {
                                                    addedItems[index] = item.copy(qty = item.qty + 1.0)
                                                },
                                                contentPadding = PaddingValues(0.dp),
                                                shape = RoundedCornerShape(7.dp),
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .size(32.dp)
                                            ) { Text("+", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp) }
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                text = "₹${formatDecimalShort(item.rate)}${if (itemUnitsPerBox > 1) "/Box" else ""}" + if (item.gstPercent > 0.0) " +${formatDecimalShort(item.gstPercent)}%" else "",
                                                fontSize = 10.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                text = "₹${formatDecimalShort(item.lineTotal)}",
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = OrdersPurple
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        if (totalGst > 0.0) {
                            HorizontalDivider()
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Subtotal ₹${formatDecimalShort(subtotal)} • GST ₹${formatDecimalShort(totalGst)}", fontSize = 11.sp)
                                Text("Total ₹${formatDecimalShort(grandTotal)}", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = OrdersPurple)
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = notesText,
                onValueChange = { notesText = it },
                label = { Text("Notes (Optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onCancel,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(0.38f)
                        .height(48.dp)
                ) {
                    Text("Cancel", fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = {
                        val itemsToSubmit = if (addedItems.isNotEmpty()) {
                            addedItems.toList()
                        } else {
                            val name = draftProductName.trim()
                            val qty = draftQtyText.toDoubleOrNull() ?: 0.0
                            val rate = draftRateText.toDoubleOrNull() ?: 0.0
                            val gst = draftGstText.toDoubleOrNull() ?: 0.0
                            if (name.isNotEmpty() && qty > 0.0 && rate > 0.0) {
                                listOf(OrderLineItem("", name, draftPackSize.trim(), qty, rate, gst))
                            } else emptyList()
                        }
                        if (dealerName.trim().isEmpty()) {
                            localError = "Dealer / Firm Name is required."
                            return@Button
                        }
                        if (itemsToSubmit.isEmpty()) {
                            localError = "Add at least one product item before submitting."
                            return@Button
                        }
                        onSubmit(
                            selectedDealerId,
                            dealerName.trim(),
                            dealerMobile.trim(),
                            dealerVillage.trim(),
                            itemsToSubmit,
                            notesText.trim()
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = OrdersPurple),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(0.62f)
                        .height(48.dp)
                        .testTag("submit_order_button")
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (editingOrder != null) "Update Order" else "Generate Order", fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
}
