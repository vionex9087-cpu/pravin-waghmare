package com.example.data

import java.util.Calendar
import java.util.Locale

data class TravelingDayEntry(
    val dayOfMonth: Int,
    val date: String,
    val dayName: String,
    val isSunday: Boolean = false,
    val route: String = if (isSunday) "SUNDAY / OFF" else "",
    val openingKm: Int = 0,
    val closingKm: Int = 0,
    val manualKm: Int? = null,
    val amount: Double = 0.0,
    val otherExpense: Double = 0.0,
    val otherExpenseNote: String = ""
) {
    val km: Int
        get() = manualKm ?: if (closingKm > openingKm) (closingKm - openingKm) else 0

    val subtotal: Double
        get() = amount + otherExpense
}

data class TravelingSheetRecord(
    val id: String = "",
    val userId: String = "",
    val officerName: String = "",
    val designation: String = "ASM",
    val monthNumber: Int = currentCalendarMonth(),
    val yearNumber: Int = currentCalendarYear(),
    val monthYearLabel: String = monthTitle(currentCalendarYear(), currentCalendarMonth()),
    val photoPath: String = "",
    val days: List<TravelingDayEntry> = generateDaysForMonth(currentCalendarYear(), currentCalendarMonth()),
    val syncStatus: String = SyncStatusCatalog.PENDING_SYNC,
    val syncError: String = "",
    val ownerUid: String = "",
    val updatedByName: String = "",
    val isDeleted: Boolean = false,
    val syncedAtMillis: Long = 0L,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    val totalKm: Int
        get() = days.sumOf { it.km }

    val totalAmount: Double
        get() = days.sumOf { it.amount }

    val totalOtherExpense: Double
        get() = days.sumOf { it.otherExpense }

    val totalExpensesAmount: Double
        get() = days.sumOf { it.subtotal }

    companion object {
        val MONTH_NAMES = listOf(
            "JANUARY", "FEBRUARY", "MARCH", "APRIL",
            "MAY", "JUNE", "JULY", "AUGUST",
            "SEPTEMBER", "OCTOBER", "NOVEMBER", "DECEMBER"
        )

        private val DAY_SHORT_NAMES = mapOf(
            Calendar.SUNDAY to "Sun",
            Calendar.MONDAY to "Mon",
            Calendar.TUESDAY to "Tue",
            Calendar.WEDNESDAY to "Wed",
            Calendar.THURSDAY to "Thu",
            Calendar.FRIDAY to "Fri",
            Calendar.SATURDAY to "Sat"
        )

        fun currentCalendarMonth(): Int = Calendar.getInstance().get(Calendar.MONTH) + 1

        fun currentCalendarYear(): Int = Calendar.getInstance().get(Calendar.YEAR)

        fun monthTitle(year: Int, monthOneBased: Int): String {
            val safeMonth = monthOneBased.coerceIn(1, 12)
            return "${MONTH_NAMES[safeMonth - 1]} $year"
        }

        fun generateDaysForMonth(
            year: Int,
            monthOneBased: Int,
            existing: List<TravelingDayEntry> = emptyList()
        ): List<TravelingDayEntry> {
            val safeMonth = monthOneBased.coerceIn(1, 12)
            val cal = Calendar.getInstance().apply {
                clear()
                set(Calendar.YEAR, year)
                set(Calendar.MONTH, safeMonth - 1)
                set(Calendar.DAY_OF_MONTH, 1)
            }
            val maxDays = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
            val existingByDay = existing.associateBy { it.dayOfMonth }

            return (1..maxDays).map { day ->
                cal.set(Calendar.DAY_OF_MONTH, day)
                val dow = cal.get(Calendar.DAY_OF_WEEK)
                val isSun = dow == Calendar.SUNDAY
                val dayName = DAY_SHORT_NAMES[dow] ?: "Day"
                val formattedDate = String.format(Locale.US, "%02d/%02d/%04d", day, safeMonth, year)
                val prev = existingByDay[day]
                TravelingDayEntry(
                    dayOfMonth = day,
                    date = formattedDate,
                    dayName = dayName,
                    isSunday = isSun,
                    route = prev?.route?.takeIf { it.isNotBlank() || !isSun }
                        ?: if (isSun) "SUNDAY / OFF" else "",
                    openingKm = prev?.openingKm ?: 0,
                    closingKm = prev?.closingKm ?: 0,
                    manualKm = prev?.manualKm,
                    amount = prev?.amount ?: 0.0,
                    otherExpense = prev?.otherExpense ?: 0.0,
                    otherExpenseNote = prev?.otherExpenseNote ?: ""
                )
            }
        }
    }
}
