package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

// -----------------------------------------------------------------------------
// 1. Daily Work Window & Missed Punch-Out Policy (12:00 AM -> 12:00 PM Grace)
// -----------------------------------------------------------------------------

object DailyWorkPolicy {
    const val WORK_DAY_START_HOUR = 0 // 12:00 AM midnight
    const val GRACE_END_HOUR = 12     // 12:00 PM noon next day
    const val STATUS_MISSED = "MISSED"

    sealed class PunchOutEligibility {
        data class Allowed(
            val workDateKey: String,
            val isGraceWindow: Boolean
        ) : PunchOutEligibility()

        data class LockedSubmitted(val status: String) : PunchOutEligibility()

        data class MissedWindow(
            val workDateKey: String,
            val reason: String
        ) : PunchOutEligibility()
    }

    fun computeDateKey(timeMillis: Long): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(timeMillis))

    fun formatDateLabel(workDateKey: String): String {
        return runCatching {
            val parsed = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(workDateKey)
            if (parsed != null) SimpleDateFormat("dd/MM/yyyy", Locale.US).format(parsed) else workDateKey
        }.getOrDefault(workDateKey)
    }

    fun offsetDateKey(workDateKey: String, daysOffset: Int): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val cal = Calendar.getInstance()
        val parsed = runCatching { sdf.parse(workDateKey) }.getOrNull()
        if (parsed != null) cal.time = parsed
        cal.add(Calendar.DAY_OF_MONTH, daysOffset)
        return sdf.format(cal.time)
    }

    fun isExplicitlyUnlocked(log: DailyPunchLogRecord?): Boolean {
        if (log == null) return false
        return log.status == PunchApprovalStatus.OPEN &&
            !log.isLocked &&
            log.reviewedAtMillis > 0L
    }

    fun evaluatePunchOutEligibility(
        log: DailyPunchLogRecord?,
        targetWorkDateKey: String,
        nowMillis: Long = System.currentTimeMillis()
    ): PunchOutEligibility {
        if (log != null) {
            if (log.isLocked ||
                log.status == PunchApprovalStatus.PENDING ||
                log.status == PunchApprovalStatus.APPROVED
            ) {
                return PunchOutEligibility.LockedSubmitted(log.status)
            }
            if (isExplicitlyUnlocked(log)) {
                return PunchOutEligibility.Allowed(
                    workDateKey = targetWorkDateKey,
                    isGraceWindow = targetWorkDateKey != computeDateKey(nowMillis)
                )
            }
        }

        val todayKey = computeDateKey(nowMillis)
        val yesterdayKey = offsetDateKey(todayKey, -1)
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val hourOfDay = cal.get(Calendar.HOUR_OF_DAY)

        return when {
            targetWorkDateKey == todayKey ->
                PunchOutEligibility.Allowed(workDateKey = targetWorkDateKey, isGraceWindow = false)
            targetWorkDateKey == yesterdayKey && hourOfDay < GRACE_END_HOUR ->
                PunchOutEligibility.Allowed(workDateKey = targetWorkDateKey, isGraceWindow = true)
            else ->
                PunchOutEligibility.MissedWindow(
                    workDateKey = targetWorkDateKey,
                    reason = "Daily Punch-Out grace window (until 12:00 PM) expired for ${formatDateLabel(targetWorkDateKey)}. Please send an Unlock Request to ASM/Admin."
                )
        }
    }

    /**
     * Finds the most recent unclosed log from a prior date for the given officer so
     * Daily Work can handle either Yesterday's Grace Punch-Out (<12:00 PM) or Missed Unlock Request (>=12:00 PM).
     */
    fun findPriorOpenLog(
        logs: List<DailyPunchLogRecord>,
        userId: String,
        officerName: String,
        nowMillis: Long = System.currentTimeMillis()
    ): DailyPunchLogRecord? {
        val todayKey = computeDateKey(nowMillis)
        val uid = userId.trim()
        val uname = OperationsAccessHelper.normalizeNameForMatch(officerName)
        return logs.filter { log ->
            val ownerMatches = (uid.isNotBlank() && log.userId == uid) ||
                (uname.isNotBlank() && OperationsAccessHelper.normalizeNameForMatch(log.officerName) == uname)
            ownerMatches &&
                log.workDateKey < todayKey &&
                log.openingKm > 0 &&
                log.closingKm <= 0 &&
                log.status != PunchApprovalStatus.APPROVED &&
                log.status != PunchApprovalStatus.PENDING
        }.maxByOrNull { it.workDateKey }
    }
}

// -----------------------------------------------------------------------------
// 2. Policy-Driven Expense Management (Auto-Approval + Exception Queue)
// -----------------------------------------------------------------------------

object ExpenseCategory {
    const val FUEL = "Fuel"
    const val DA_FOOD = "DA / Food"
    const val LODGING = "Lodging"
    const val TOLL_PARKING = "Toll / Parking"
    const val OTHER = "Other"

    val options: List<String> = listOf(FUEL, DA_FOOD, LODGING, TOLL_PARKING, OTHER)
}

object ExpenseApprovalStatus {
    const val AUTO_APPROVED = "AUTO_APPROVED"
    const val PENDING = "PENDING"
    const val APPROVED = "APPROVED"
    const val REJECTED = "REJECTED"
}

data class ExpensePolicyEvaluation(
    val status: String,
    val reason: String,
    val totalAmount: Double,
    val allowedTravelLimit: Double
)

object ExpensePolicyEvaluator {
    const val FUEL_RATE_PER_KM = 4.5
    const val MIN_BASE_TRAVEL_ALLOWANCE = 150.0
    const val DAILY_OTHER_CAP = 500.0
    const val RECEIPT_REQUIRED_ABOVE = 500.0
    const val MAX_AUTO_APPROVE_TOTAL = 2000.0

    fun evaluate(
        category: String,
        totalKm: Int,
        travelAmount: Double,
        otherAmount: Double,
        hasBillAttachment: Boolean
    ): ExpensePolicyEvaluation {
        val safeTravel = travelAmount.coerceAtLeast(0.0)
        val safeOther = otherAmount.coerceAtLeast(0.0)
        val total = safeTravel + safeOther
        val travelLimit = if (totalKm > 0) {
            maxOf(MIN_BASE_TRAVEL_ALLOWANCE, totalKm * FUEL_RATE_PER_KM)
        } else {
            MIN_BASE_TRAVEL_ALLOWANCE
        }

        if (total <= 0.0) {
            return ExpensePolicyEvaluation(
                status = ExpenseApprovalStatus.AUTO_APPROVED,
                reason = "No expense claimed",
                totalAmount = 0.0,
                allowedTravelLimit = travelLimit
            )
        }

        val violations = mutableListOf<String>()
        if (safeTravel > travelLimit) {
            violations.add("Travel ₹${safeTravel.toInt()} exceeds limit ₹${travelLimit.toInt()} for $totalKm KM")
        }
        if (safeOther > DAILY_OTHER_CAP) {
            violations.add("Other expense ₹${safeOther.toInt()} exceeds ₹${DAILY_OTHER_CAP.toInt()} daily cap")
        }
        if (total > MAX_AUTO_APPROVE_TOTAL) {
            violations.add("Total claim ₹${total.toInt()} exceeds ₹${MAX_AUTO_APPROVE_TOTAL.toInt()} auto-approval cap")
        }
        if (total > RECEIPT_REQUIRED_ABOVE && !hasBillAttachment) {
            violations.add("Bill photo/PDF missing for claim above ₹${RECEIPT_REQUIRED_ABOVE.toInt()}")
        }

        return if (violations.isEmpty()) {
            ExpensePolicyEvaluation(
                status = ExpenseApprovalStatus.AUTO_APPROVED,
                reason = "Within $category policy limit",
                totalAmount = total,
                allowedTravelLimit = travelLimit
            )
        } else {
            ExpensePolicyEvaluation(
                status = ExpenseApprovalStatus.PENDING,
                reason = violations.joinToString(" • "),
                totalAmount = total,
                allowedTravelLimit = travelLimit
            )
        }
    }
}

object ExpensePaymentStatus {
    const val UNPAID = "UNPAID"
    const val PAID = "PAID"
}

@Entity(tableName = "expense_entries")
data class ExpenseEntryEntity(
    @PrimaryKey val id: String,
    val dailyPunchLogId: String = "",
    val companyId: String = "",
    val userId: String = "",
    val ownerUid: String = "",
    val officerName: String = "",
    val designation: String = "",
    val workDateKey: String = "",
    val dateLabel: String = "",
    val expenseCategory: String = ExpenseCategory.FUEL,
    val totalKm: Int = 0,
    val travelAmount: Double = 0.0,
    val otherAmount: Double = 0.0,
    val totalAmount: Double = 0.0,
    val billPhotoPath: String = "",
    val status: String = ExpenseApprovalStatus.PENDING,
    val paymentStatus: String = ExpensePaymentStatus.UNPAID,
    val paidAtMillis: Long = 0L,
    val paidByName: String = "",
    val policyNote: String = "",
    val reviewedByName: String = "",
    val reviewedByRole: String = "",
    val reviewedAtMillis: Long = 0L,
    val reviewRemark: String = "",
    val updatedByName: String = "",
    val syncStatus: String = SyncStatusCatalog.PENDING_SYNC,
    val syncError: String = "",
    val isDeleted: Boolean = false,
    val syncedAtMillis: Long = 0L,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

data class ExpenseEntryRecord(
    val id: String = "",
    val dailyPunchLogId: String = "",
    val companyId: String = "",
    val userId: String = "",
    val ownerUid: String = "",
    val officerName: String = "",
    val designation: String = "",
    val workDateKey: String = "",
    val dateLabel: String = "",
    val expenseCategory: String = ExpenseCategory.FUEL,
    val totalKm: Int = 0,
    val travelAmount: Double = 0.0,
    val otherAmount: Double = 0.0,
    val totalAmount: Double = 0.0,
    val billPhotoPath: String = "",
    val status: String = ExpenseApprovalStatus.PENDING,
    val paymentStatus: String = ExpensePaymentStatus.UNPAID,
    val paidAtMillis: Long = 0L,
    val paidByName: String = "",
    val policyNote: String = "",
    val reviewedByName: String = "",
    val reviewedByRole: String = "",
    val reviewedAtMillis: Long = 0L,
    val reviewRemark: String = "",
    val updatedByName: String = "",
    val syncStatus: String = SyncStatusCatalog.PENDING_SYNC,
    val syncError: String = "",
    val isDeleted: Boolean = false,
    val syncedAtMillis: Long = 0L,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

fun ExpenseEntryEntity.toDomain() = ExpenseEntryRecord(
    id = id,
    dailyPunchLogId = dailyPunchLogId,
    companyId = companyId,
    userId = userId,
    ownerUid = ownerUid,
    officerName = officerName,
    designation = designation,
    workDateKey = workDateKey,
    dateLabel = dateLabel,
    expenseCategory = expenseCategory,
    totalKm = totalKm,
    travelAmount = travelAmount,
    otherAmount = otherAmount,
    totalAmount = totalAmount,
    billPhotoPath = billPhotoPath,
    status = status,
    paymentStatus = paymentStatus.ifBlank { ExpensePaymentStatus.UNPAID },
    paidAtMillis = paidAtMillis,
    paidByName = paidByName,
    policyNote = policyNote,
    reviewedByName = reviewedByName,
    reviewedByRole = reviewedByRole,
    reviewedAtMillis = reviewedAtMillis,
    reviewRemark = reviewRemark,
    updatedByName = updatedByName,
    syncStatus = syncStatus,
    syncError = syncError,
    isDeleted = isDeleted,
    syncedAtMillis = syncedAtMillis,
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis
)

fun ExpenseEntryRecord.toEntity(
    resolvedId: String,
    createdAt: Long = createdAtMillis,
    updatedAt: Long = System.currentTimeMillis()
) = ExpenseEntryEntity(
    id = resolvedId,
    dailyPunchLogId = dailyPunchLogId,
    companyId = companyId,
    userId = userId,
    ownerUid = ownerUid,
    officerName = officerName,
    designation = designation,
    workDateKey = workDateKey,
    dateLabel = dateLabel,
    expenseCategory = expenseCategory,
    totalKm = totalKm,
    travelAmount = travelAmount,
    otherAmount = otherAmount,
    totalAmount = totalAmount,
    billPhotoPath = billPhotoPath,
    status = status,
    paymentStatus = paymentStatus.ifBlank { ExpensePaymentStatus.UNPAID },
    paidAtMillis = paidAtMillis,
    paidByName = paidByName,
    policyNote = policyNote,
    reviewedByName = reviewedByName,
    reviewedByRole = reviewedByRole,
    reviewedAtMillis = reviewedAtMillis,
    reviewRemark = reviewRemark,
    updatedByName = updatedByName,
    syncStatus = syncStatus,
    syncError = syncError,
    isDeleted = isDeleted,
    syncedAtMillis = syncedAtMillis,
    createdAtMillis = createdAt,
    updatedAtMillis = updatedAt
)

@Dao
interface ExpenseEntryDao {
    @Query("SELECT * FROM expense_entries WHERE isDeleted = 0 ORDER BY workDateKey DESC, updatedAtMillis DESC")
    fun observeAll(): Flow<List<ExpenseEntryEntity>>

    @Query("SELECT * FROM expense_entries WHERE isDeleted = 0 ORDER BY workDateKey DESC, updatedAtMillis DESC")
    suspend fun getAllSnapshot(): List<ExpenseEntryEntity>

    @Query("SELECT * FROM expense_entries ORDER BY workDateKey DESC, updatedAtMillis DESC")
    suspend fun getAllSnapshotIncludingDeleted(): List<ExpenseEntryEntity>

    @Query("SELECT * FROM expense_entries WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ExpenseEntryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ExpenseEntryEntity)

    @Query("UPDATE expense_entries SET syncStatus = :status, syncError = :error, syncedAtMillis = :syncedAt WHERE id = :id")
    suspend fun updateSyncState(id: String, status: String, error: String, syncedAt: Long)

    @Query("DELETE FROM expense_entries WHERE id = :id")
    suspend fun deleteById(id: String)
}

// -----------------------------------------------------------------------------
// 3. End-to-End Order Management Workflow (Submit -> Approve -> Pack -> Dispatch -> Deliver)
// -----------------------------------------------------------------------------

object OrderStatus {
    const val SUBMITTED = "SUBMITTED"
    const val APPROVED = "APPROVED"
    const val PACKING = "PACKING"
    const val DISPATCHED = "DISPATCHED"
    const val DELIVERED = "DELIVERED"
    const val REJECTED = "REJECTED"

    fun displayLabel(status: String): String = when (status) {
        SUBMITTED -> "Submitted • Pending ASM"
        APPROVED -> "Approved • Ready Dispatch"
        PACKING -> "Packing in Progress"
        DISPATCHED -> "Dispatched / In Transit"
        DELIVERED -> "Delivered & Completed"
        REJECTED -> "Rejected"
        else -> status
    }
}

data class OrderLineItem(
    val productId: String = "",
    val productName: String = "",
    val packSize: String = "",
    val qty: Double = 1.0,
    val rate: Double = 0.0,
    val gstPercent: Double = 0.0
) {
    val lineSubtotal: Double get() = qty.coerceAtLeast(0.0) * rate.coerceAtLeast(0.0)
    val lineGst: Double get() = lineSubtotal * (gstPercent.coerceIn(0.0, 100.0) / 100.0)
    val lineTotal: Double get() = lineSubtotal + lineGst

    companion object {
        fun listToJson(items: List<OrderLineItem>): String = JSONArray().apply {
            items.forEach { item ->
                put(
                    JSONObject().apply {
                        put("productId", item.productId)
                        put("productName", item.productName)
                        put("packSize", item.packSize)
                        put("qty", item.qty)
                        put("rate", item.rate)
                        put("gstPercent", item.gstPercent)
                    }
                )
            }
        }.toString()

        fun jsonToList(raw: String): List<OrderLineItem> {
            if (raw.isBlank()) return emptyList()
            return runCatching {
                val arr = JSONArray(raw)
                buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.getJSONObject(i)
                        add(
                            OrderLineItem(
                                productId = obj.optString("productId"),
                                productName = obj.optString("productName"),
                                packSize = obj.optString("packSize"),
                                qty = obj.optDouble("qty", 1.0),
                                rate = obj.optDouble("rate", 0.0),
                                gstPercent = obj.optDouble("gstPercent", 0.0)
                            )
                        )
                    }
                }
            }.getOrDefault(emptyList())
        }
    }
}

@Entity(tableName = "order_records")
data class OrderEntity(
    @PrimaryKey val id: String,
    val orderNo: String = "",
    val companyId: String = "",
    val userId: String = "",
    val ownerUid: String = "",
    val officerName: String = "",
    val officerDesignation: String = "",
    val dealerId: String = "",
    val dealerName: String = "",
    val dealerMobile: String = "",
    val dealerVillage: String = "",
    val itemsJson: String = "[]",
    val itemsSummary: String = "",
    val subtotalAmount: Double = 0.0,
    val gstAmount: Double = 0.0,
    val totalAmount: Double = 0.0,
    val orderNotes: String = "",
    val status: String = OrderStatus.SUBMITTED,
    val approvedByName: String = "",
    val approvedAtMillis: Long = 0L,
    val approvalRemark: String = "",
    val packingBoxes: Int = 0,
    val packingWeightKg: Double = 0.0,
    val packingNotes: String = "",
    val packedByName: String = "",
    val packedAtMillis: Long = 0L,
    val lrDocketNo: String = "",
    val transporterName: String = "",
    val vehicleNo: String = "",
    val dispatchNotes: String = "",
    val dispatchedByName: String = "",
    val dispatchedAtMillis: Long = 0L,
    val deliveredToName: String = "",
    val deliveryNotes: String = "",
    val deliveredByName: String = "",
    val deliveredAtMillis: Long = 0L,
    val updatedByName: String = "",
    val syncStatus: String = SyncStatusCatalog.PENDING_SYNC,
    val syncError: String = "",
    val isDeleted: Boolean = false,
    val syncedAtMillis: Long = 0L,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

data class OrderRecord(
    val id: String = "",
    val orderNo: String = "",
    val companyId: String = "",
    val userId: String = "",
    val ownerUid: String = "",
    val officerName: String = "",
    val officerDesignation: String = "",
    val dealerId: String = "",
    val dealerName: String = "",
    val dealerMobile: String = "",
    val dealerVillage: String = "",
    val items: List<OrderLineItem> = emptyList(),
    val itemsSummary: String = "",
    val subtotalAmount: Double = 0.0,
    val gstAmount: Double = 0.0,
    val totalAmount: Double = 0.0,
    val orderNotes: String = "",
    val status: String = OrderStatus.SUBMITTED,
    val approvedByName: String = "",
    val approvedAtMillis: Long = 0L,
    val approvalRemark: String = "",
    val packingBoxes: Int = 0,
    val packingWeightKg: Double = 0.0,
    val packingNotes: String = "",
    val packedByName: String = "",
    val packedAtMillis: Long = 0L,
    val lrDocketNo: String = "",
    val transporterName: String = "",
    val vehicleNo: String = "",
    val dispatchNotes: String = "",
    val dispatchedByName: String = "",
    val dispatchedAtMillis: Long = 0L,
    val deliveredToName: String = "",
    val deliveryNotes: String = "",
    val deliveredByName: String = "",
    val deliveredAtMillis: Long = 0L,
    val updatedByName: String = "",
    val syncStatus: String = SyncStatusCatalog.PENDING_SYNC,
    val syncError: String = "",
    val isDeleted: Boolean = false,
    val syncedAtMillis: Long = 0L,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

fun OrderEntity.toDomain() = OrderRecord(
    id = id,
    orderNo = orderNo,
    companyId = companyId,
    userId = userId,
    ownerUid = ownerUid,
    officerName = officerName,
    officerDesignation = officerDesignation,
    dealerId = dealerId,
    dealerName = dealerName,
    dealerMobile = dealerMobile,
    dealerVillage = dealerVillage,
    items = OrderLineItem.jsonToList(itemsJson),
    itemsSummary = itemsSummary,
    subtotalAmount = subtotalAmount,
    gstAmount = gstAmount,
    totalAmount = totalAmount,
    orderNotes = orderNotes,
    status = status,
    approvedByName = approvedByName,
    approvedAtMillis = approvedAtMillis,
    approvalRemark = approvalRemark,
    packingBoxes = packingBoxes,
    packingWeightKg = packingWeightKg,
    packingNotes = packingNotes,
    packedByName = packedByName,
    packedAtMillis = packedAtMillis,
    lrDocketNo = lrDocketNo,
    transporterName = transporterName,
    vehicleNo = vehicleNo,
    dispatchNotes = dispatchNotes,
    dispatchedByName = dispatchedByName,
    dispatchedAtMillis = dispatchedAtMillis,
    deliveredToName = deliveredToName,
    deliveryNotes = deliveryNotes,
    deliveredByName = deliveredByName,
    deliveredAtMillis = deliveredAtMillis,
    updatedByName = updatedByName,
    syncStatus = syncStatus,
    syncError = syncError,
    isDeleted = isDeleted,
    syncedAtMillis = syncedAtMillis,
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis
)

fun OrderRecord.toEntity(
    resolvedId: String,
    createdAt: Long = createdAtMillis,
    updatedAt: Long = System.currentTimeMillis()
): OrderEntity {
    val summary = itemsSummary.ifBlank {
        items.joinToString(", ") { "${it.productName} x${if (it.qty % 1.0 == 0.0) it.qty.toInt() else it.qty}" }
    }
    return OrderEntity(
        id = resolvedId,
        orderNo = orderNo,
        companyId = companyId,
        userId = userId,
        ownerUid = ownerUid,
        officerName = officerName,
        officerDesignation = officerDesignation,
        dealerId = dealerId,
        dealerName = dealerName,
        dealerMobile = dealerMobile,
        dealerVillage = dealerVillage,
        itemsJson = OrderLineItem.listToJson(items),
        itemsSummary = summary,
        subtotalAmount = subtotalAmount,
        gstAmount = gstAmount,
        totalAmount = totalAmount,
        orderNotes = orderNotes,
        status = status,
        approvedByName = approvedByName,
        approvedAtMillis = approvedAtMillis,
        approvalRemark = approvalRemark,
        packingBoxes = packingBoxes,
        packingWeightKg = packingWeightKg,
        packingNotes = packingNotes,
        packedByName = packedByName,
        packedAtMillis = packedAtMillis,
        lrDocketNo = lrDocketNo,
        transporterName = transporterName,
        vehicleNo = vehicleNo,
        dispatchNotes = dispatchNotes,
        dispatchedByName = dispatchedByName,
        dispatchedAtMillis = dispatchedAtMillis,
        deliveredToName = deliveredToName,
        deliveryNotes = deliveryNotes,
        deliveredByName = deliveredByName,
        deliveredAtMillis = deliveredAtMillis,
        updatedByName = updatedByName,
        syncStatus = syncStatus,
        syncError = syncError,
        isDeleted = isDeleted,
        syncedAtMillis = syncedAtMillis,
        createdAtMillis = createdAt,
        updatedAtMillis = updatedAt
    )
}

@Dao
interface OrderDao {
    @Query("SELECT * FROM order_records WHERE isDeleted = 0 ORDER BY updatedAtMillis DESC")
    fun observeAll(): Flow<List<OrderEntity>>

    @Query("SELECT * FROM order_records WHERE isDeleted = 0 ORDER BY updatedAtMillis DESC")
    suspend fun getAllSnapshot(): List<OrderEntity>

    @Query("SELECT * FROM order_records ORDER BY updatedAtMillis DESC")
    suspend fun getAllSnapshotIncludingDeleted(): List<OrderEntity>

    @Query("SELECT * FROM order_records WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): OrderEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: OrderEntity)

    @Query("UPDATE order_records SET syncStatus = :status, syncError = :error, syncedAtMillis = :syncedAt WHERE id = :id")
    suspend fun updateSyncState(id: String, status: String, error: String, syncedAt: Long)

    @Query("UPDATE order_records SET isDeleted = 1, syncStatus = 'PENDING_SYNC', updatedAtMillis = :updatedAt, updatedByName = :actorName WHERE id = :id")
    suspend fun softDeleteById(id: String, updatedAt: Long, actorName: String)

    @Query("DELETE FROM order_records WHERE id = :id")
    suspend fun deleteById(id: String)
}

// -----------------------------------------------------------------------------
// 4. Defense-in-Depth Role-Based Access Guard & Login Rate Limiter
// -----------------------------------------------------------------------------

object RoleAccessGuard {
    fun canReviewPunchAndExpense(actor: UserProfile): Boolean =
        OperationsAccessHelper.canReviewApprovals(actor)

    fun canApproveOrders(actor: UserProfile): Boolean =
        OperationsAccessHelper.canReviewApprovals(actor)

    fun canManageDispatch(actor: UserProfile): Boolean =
        OperationsAccessHelper.isDispatchRole(actor.role) || actor.isAdmin

    fun canDeliverOrder(actor: UserProfile, order: OrderRecord): Boolean {
        if (actor.isAdmin || canManageDispatch(actor) || canApproveOrders(actor)) return true
        val uid = actor.loggedInUserId.trim()
        val uname = OperationsAccessHelper.normalizeNameForMatch(actor.fullName)
        return (uid.isNotBlank() && order.userId == uid) ||
            (uname.isNotBlank() && OperationsAccessHelper.normalizeNameForMatch(order.officerName) == uname)
    }

    fun isOrderCreator(actor: UserProfile, order: OrderRecord): Boolean {
        val uid = actor.loggedInUserId.trim()
        val uname = OperationsAccessHelper.normalizeNameForMatch(actor.fullName)
        return (uid.isNotBlank() && order.userId == uid) ||
            (uname.isNotBlank() && OperationsAccessHelper.normalizeNameForMatch(order.officerName) == uname)
    }

    /**
     * Order edit permissions:
     * - SUBMITTED (before approval): creator, ASM/approver, or Admin/Owner
     * - APPROVED (after ASM approval): ASM/approver or Admin/Owner
     * - PACKING / DISPATCHED / DELIVERED / REJECTED: Admin/Owner only
     */
    fun canEditOrder(actor: UserProfile, order: OrderRecord): Boolean {
        if (actor.isAdmin) return true
        return when (order.status) {
            OrderStatus.SUBMITTED -> isOrderCreator(actor, order) || canApproveOrders(actor)
            OrderStatus.APPROVED -> canApproveOrders(actor)
            else -> false
        }
    }

    fun validateOrderStageTransition(
        actor: UserProfile,
        existingOrder: OrderRecord,
        nextStatus: String
    ): Result<Unit> {
        val current = existingOrder.status
        val target = nextStatus.trim().uppercase(Locale.US)
        if (current == target) {
            return Result.failure(IllegalStateException("Order is already in $target stage."))
        }
        return when (target) {
            OrderStatus.APPROVED, OrderStatus.REJECTED -> {
                if (!canApproveOrders(actor)) {
                    Result.failure(SecurityException("Only ASM or Owner can approve or reject orders."))
                } else if (current != OrderStatus.SUBMITTED) {
                    Result.failure(IllegalStateException("Only SUBMITTED orders can be $target."))
                } else {
                    Result.success(Unit)
                }
            }
            OrderStatus.PACKING -> {
                if (!canManageDispatch(actor)) {
                    Result.failure(SecurityException("Only Dispatch Department or Owner can start packing."))
                } else if (current != OrderStatus.APPROVED) {
                    Result.failure(IllegalStateException("Order must be APPROVED before Packing."))
                } else {
                    Result.success(Unit)
                }
            }
            OrderStatus.DISPATCHED -> {
                if (!canManageDispatch(actor)) {
                    Result.failure(SecurityException("Only Dispatch Department or Owner can dispatch orders."))
                } else if (current != OrderStatus.PACKING && current != OrderStatus.APPROVED) {
                    Result.failure(IllegalStateException("Order must be APPROVED/PACKING before Dispatch."))
                } else {
                    Result.success(Unit)
                }
            }
            OrderStatus.DELIVERED -> {
                if (!canDeliverOrder(actor, existingOrder)) {
                    Result.failure(SecurityException("Not authorized to confirm delivery for this order."))
                } else if (current != OrderStatus.DISPATCHED) {
                    Result.failure(IllegalStateException("Order must be DISPATCHED before marking Delivered."))
                } else {
                    Result.success(Unit)
                }
            }
            else -> Result.failure(IllegalArgumentException("Unsupported order stage: $nextStatus"))
        }
    }
}

object LoginRateLimiter {
    private const val PREFS_NAME = "blackworm_auth_rate_guard"
    private const val MAX_ATTEMPTS = 5
    private const val WINDOW_MILLIS = 10L * 60L * 1000L
    private const val LOCKOUT_MILLIS = 60L * 1000L

    private data class AttemptBucket(
        val failCount: Int = 0,
        val windowStartMillis: Long = 0L,
        val lockedUntilMillis: Long = 0L
    )

    private val memoryBuckets = ConcurrentHashMap<String, AttemptBucket>()

    private fun normalizeKey(loginId: String): String =
        loginId.trim().lowercase(Locale.US).ifBlank { "__blank__" }

    private fun loadBucket(context: Context?, key: String): AttemptBucket {
        if (context == null) return memoryBuckets[key] ?: AttemptBucket()
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return AttemptBucket(
            failCount = prefs.getInt("c_$key", 0),
            windowStartMillis = prefs.getLong("w_$key", 0L),
            lockedUntilMillis = prefs.getLong("l_$key", 0L)
        )
    }

    private fun saveBucket(context: Context?, key: String, bucket: AttemptBucket) {
        if (context == null) {
            memoryBuckets[key] = bucket
            return
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putInt("c_$key", bucket.failCount)
            .putLong("w_$key", bucket.windowStartMillis)
            .putLong("l_$key", bucket.lockedUntilMillis)
            .apply()
    }

    fun checkAllowed(
        context: Context?,
        loginId: String,
        nowMillis: Long = System.currentTimeMillis()
    ): Result<Unit> {
        val key = normalizeKey(loginId)
        val b = loadBucket(context, key)
        if (b.lockedUntilMillis > nowMillis) {
            val secLeft = ((b.lockedUntilMillis - nowMillis) / 1000L).coerceAtLeast(1L)
            return Result.failure(
                SecurityException("Too many failed attempts. Please wait ${secLeft}s before trying again.")
            )
        }
        return Result.success(Unit)
    }

    fun recordFailure(
        context: Context?,
        loginId: String,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        val key = normalizeKey(loginId)
        val b = loadBucket(context, key)
        val withinWindow = b.windowStartMillis > 0L && (nowMillis - b.windowStartMillis) <= WINDOW_MILLIS
        val nextCount = if (withinWindow) b.failCount + 1 else 1
        val nextWindowStart = if (withinWindow) b.windowStartMillis else nowMillis
        val lockUntil = if (nextCount >= MAX_ATTEMPTS) nowMillis + LOCKOUT_MILLIS else 0L
        saveBucket(
            context,
            key,
            AttemptBucket(
                failCount = if (nextCount >= MAX_ATTEMPTS) 0 else nextCount,
                windowStartMillis = if (nextCount >= MAX_ATTEMPTS) 0L else nextWindowStart,
                lockedUntilMillis = lockUntil
            )
        )
    }

    fun recordSuccess(context: Context?, loginId: String) {
        val key = normalizeKey(loginId)
        if (context == null) {
            memoryBuckets.remove(key)
        } else {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                .remove("c_$key")
                .remove("w_$key")
                .remove("l_$key")
                .apply()
        }
    }

    fun clearAllForTests() {
        memoryBuckets.clear()
    }
}
