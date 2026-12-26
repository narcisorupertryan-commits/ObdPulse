package com.example.obdpulse.obd

enum class MaintenanceStatus { OK, SOON, DUE }

data class MaintenanceItem(
    val id: String,
    val title: String,
    val intervalKm: Int,
    val intervalDays: Int
)

data class MaintenanceRecord(
    val lastKm: Double = 0.0,
    val lastMs: Long = 0L,
    val marked: Boolean = false,
    // Custom replacement range. Null means use the item default.
    val customIntervalKm: Int? = null,
    val customIntervalDays: Int? = null
)

data class MaintenanceEntry(
    val item: MaintenanceItem,
    val record: MaintenanceRecord,
    val kmLeft: Double?,
    val daysLeft: Int?,
    val status: MaintenanceStatus
)

/**
 * Service tracker by time and by distance driven since the last service.
 * The app cannot reset service lights, so the user marks an item as done.
 * Distance comes from the app odometer.
 */
object Maintenance {
    private const val DAY_MS = 86_400_000L
    const val SOON_KM = 500.0
    const val SOON_DAYS = 14

    val items: List<MaintenanceItem> = listOf(
        MaintenanceItem("oil", "Engine oil", 10_000, 365),
        MaintenanceItem("tires", "Tire rotation", 10_000, 365),
        MaintenanceItem("air_filter", "Air filter", 20_000, 730),
        MaintenanceItem("brakes", "Brake check", 20_000, 365),
        MaintenanceItem("coolant", "Coolant", 50_000, 1825)
    )

    /** Replacement range in km for one record. Uses the custom value when set. */
    fun effectiveKm(item: MaintenanceItem, record: MaintenanceRecord?): Int =
        record?.customIntervalKm?.takeIf { it > 0 } ?: item.intervalKm

    /** Replacement range in days for one record. Uses the custom value when set. */
    fun effectiveDays(item: MaintenanceItem, record: MaintenanceRecord?): Int =
        record?.customIntervalDays?.takeIf { it > 0 } ?: item.intervalDays

    /** Start record for a new install: counts from the current odometer and time. */
    fun initialRecords(odometerKm: Double, nowMs: Long): Map<String, MaintenanceRecord> =
        items.associate { it.id to MaintenanceRecord(odometerKm, nowMs, marked = false) }

    /** Moves items that were never marked done to a new odometer value. Done items keep their km. */
    fun rebaseUnmarked(records: Map<String, MaintenanceRecord>, odometerKm: Double): Map<String, MaintenanceRecord> =
        records.mapValues { (_, record) -> if (record.marked) record else record.copy(lastKm = odometerKm) }

    fun evaluate(
        item: MaintenanceItem,
        record: MaintenanceRecord,
        odometerKm: Double,
        nowMs: Long
    ): MaintenanceEntry {
        val intervalKm = effectiveKm(item, record)
        val intervalDays = effectiveDays(item, record)
        val driven = (odometerKm - record.lastKm).coerceAtLeast(0.0)
        val kmLeft = if (intervalKm > 0) {
            (intervalKm - driven).coerceAtMost(intervalKm.toDouble())
        } else {
            null
        }
        val daysLeft = if (intervalDays > 0 && record.lastMs > 0L) {
            val dueMs = record.lastMs + intervalDays * DAY_MS
            Math.ceil((dueMs - nowMs) / DAY_MS.toDouble()).toInt()
        } else {
            null
        }
        val status = when {
            (kmLeft != null && kmLeft <= 0.0) || (daysLeft != null && daysLeft <= 0) -> MaintenanceStatus.DUE
            (kmLeft != null && kmLeft <= SOON_KM) || (daysLeft != null && daysLeft <= SOON_DAYS) -> MaintenanceStatus.SOON
            else -> MaintenanceStatus.OK
        }
        return MaintenanceEntry(item, record, kmLeft, daysLeft, status)
    }
}
