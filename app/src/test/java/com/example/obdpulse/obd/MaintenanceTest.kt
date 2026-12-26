package com.example.obdpulse.obd

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MaintenanceTest {
    private val now = 1_700_000_000_000L
    private val day = 86_400_000L
    private val oil = Maintenance.items.first { it.id == "oil" }

    @Test
    fun freshRecordIsOk() {
        val e = Maintenance.evaluate(oil, MaintenanceRecord(1000.0, now, true), 1500.0, now)
        assertEquals(MaintenanceStatus.OK, e.status)
        assertEquals(9500.0, e.kmLeft!!, 0.001)
        assertEquals(365, e.daysLeft)
    }

    @Test
    fun dueAtDistanceLimit() {
        val e = Maintenance.evaluate(oil, MaintenanceRecord(1000.0, now, true), 11_000.0, now)
        assertEquals(MaintenanceStatus.DUE, e.status)
        assertEquals(0.0, e.kmLeft!!, 0.001)
    }

    @Test
    fun dueSoonNearDistanceLimit() {
        val e = Maintenance.evaluate(oil, MaintenanceRecord(1000.0, now, true), 10_700.0, now)
        assertEquals(MaintenanceStatus.SOON, e.status)
    }

    @Test
    fun overDistanceLimitIsDue() {
        val e = Maintenance.evaluate(oil, MaintenanceRecord(1000.0, now, true), 12_500.0, now)
        assertEquals(MaintenanceStatus.DUE, e.status)
        assertEquals(-1500.0, e.kmLeft!!, 0.001)
    }

    @Test
    fun dueAtTimeLimit() {
        val e = Maintenance.evaluate(oil, MaintenanceRecord(1000.0, now - 366 * day, true), 1000.0, now)
        assertEquals(MaintenanceStatus.DUE, e.status)
        assertEquals(-1, e.daysLeft)
    }

    @Test
    fun dueSoonNearTimeLimit() {
        val e = Maintenance.evaluate(oil, MaintenanceRecord(1000.0, now - 355 * day, true), 1000.0, now)
        assertEquals(MaintenanceStatus.SOON, e.status)
    }

    @Test
    fun lowerOdometerDoesNotCountAsDriven() {
        // App distance can start lower after a reinstall.
        val e = Maintenance.evaluate(oil, MaintenanceRecord(5000.0, now, true), 100.0, now)
        assertEquals(MaintenanceStatus.OK, e.status)
        assertEquals(10_000.0, e.kmLeft!!, 0.001)
    }

    @Test
    fun customRangeOverridesDefault() {
        val record = MaintenanceRecord(1000.0, now, true, customIntervalKm = 5000, customIntervalDays = 180)
        assertEquals(5000, Maintenance.effectiveKm(oil, record))
        assertEquals(180, Maintenance.effectiveDays(oil, record))
        val e = Maintenance.evaluate(oil, record, 6000.0, now)
        assertEquals(MaintenanceStatus.DUE, e.status)
        assertEquals(0.0, e.kmLeft!!, 0.001)
        assertEquals(180, e.daysLeft)
    }

    @Test
    fun customRangeShowsDistanceLeftInCustomRange() {
        val record = MaintenanceRecord(1000.0, now, true, customIntervalKm = 3000)
        val e = Maintenance.evaluate(oil, record, 3000.0, now)
        assertEquals(MaintenanceStatus.OK, e.status)
        assertEquals(1000.0, e.kmLeft!!, 0.001)
        assertEquals(365, e.daysLeft)
    }

    @Test
    fun zeroOrNullCustomRangeUsesDefault() {
        val record = MaintenanceRecord(1000.0, now, true, customIntervalKm = 0, customIntervalDays = 0)
        assertEquals(oil.intervalKm, Maintenance.effectiveKm(oil, record))
        assertEquals(oil.intervalDays, Maintenance.effectiveDays(oil, record))
    }

    @Test
    fun rebaseUnmarkedMovesFreshItemsOnly() {
        val records = mapOf(
            "oil" to MaintenanceRecord(0.0, now, marked = false),
            "brakes" to MaintenanceRecord(70_000.0, now - 30 * day, marked = true)
        )
        val next = Maintenance.rebaseUnmarked(records, 120_000.0)
        assertEquals(120_000.0, next.getValue("oil").lastKm, 0.001)
        assertFalse(next.getValue("oil").marked)
        assertEquals(70_000.0, next.getValue("brakes").lastKm, 0.001)
        assertEquals(now - 30 * day, next.getValue("brakes").lastMs)
        // Fresh item counts from the entered odometer, so it is not due.
        val e = Maintenance.evaluate(oil, next.getValue("oil"), 120_000.0, now)
        assertEquals(MaintenanceStatus.OK, e.status)
    }

    @Test
    fun initialRecordsCoverAllItemsUnmarked() {
        val records = Maintenance.initialRecords(123.0, now)
        assertEquals(Maintenance.items.size, records.size)
        assertTrue(records.values.all { !it.marked && it.lastKm == 123.0 && it.lastMs == now })
        assertFalse(records.keys.any { it !in Maintenance.items.map { item -> item.id } })
    }
}
