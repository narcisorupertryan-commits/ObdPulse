package com.example.obdpulse.obd

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Elm327ClientTest {
    private val client = Elm327Client(adapter = null, appContext = null)

    // Response line splitting.

    @Test
    fun splitsCrLfAndRemovesSpaces() {
        val lines = client.responseByteLines("43 01 33 04 20\r\n47 01 03\r")
        assertEquals(listOf(listOf(0x43, 0x01, 0x33, 0x04, 0x20), listOf(0x47, 0x01, 0x03)), lines)
    }

    @Test
    fun removesLineNumberPrefixes() {
        val lines = client.responseByteLines("0: 43 04 01 33 04 20 01 34\n1: 05 55 00 00 00 00 00")
        assertEquals(2, lines.size)
        assertEquals(listOf(0x43, 0x04, 0x01, 0x33, 0x04, 0x20, 0x01, 0x34), lines[0])
        assertEquals(listOf(0x05, 0x55, 0x00, 0x00, 0x00, 0x00, 0x00), lines[1])
    }

    @Test
    fun ignoresNonHexLinesAndBlankLines() {
        val lines = client.responseByteLines("SEARCHING...\r\r43 01 33\rNO DATA\r>")
        assertEquals(listOf(listOf(0x43, 0x01, 0x33)), lines)
    }

    @Test
    fun splitsCompactHexLineWithoutSpaces() {
        val lines = client.responseByteLines("4301330420")
        assertEquals(listOf(listOf(0x43, 0x01, 0x33, 0x04, 0x20)), lines)
    }

    // Live data parser: adapter replies have spaces (real ELM327) or none.

    @Test
    fun readsSpacedLiveReplies() {
        val t = client.buildTelemetry(
            "41 0C 2E E0", // 3000 rpm
            "41 0D 32",    // 50 km/h
            "41 05 7B",    // 83 C
            "41 11 33",    // 20 %
            "41 04 40",    // 25 %
            "14.2V",
            "41 10 12 34",
            "NO DATA"
        )
        assertEquals(3000, t.rpm)
        assertEquals(50, t.speedKmh)
        assertEquals(83, t.coolantTempC)
        assertEquals(20, t.throttlePercent)
        assertEquals(25, t.engineLoadPercent)
        assertEquals(14.2, t.batteryVoltage, 0.001)
        assertEquals(2, t.gear)
        assertTrue(t.fuelLph > 0.0)
    }

    @Test
    fun readsCompactLiveReplies() {
        val t = client.buildTelemetry(
            "410C2EE0",
            "410D32",
            "41057B",
            "411133",
            "410440",
            "14.2V",
            "41101234",
            "415E03E8"
        )
        assertEquals(3000, t.rpm)
        assertEquals(50, t.speedKmh)
        assertEquals(83, t.coolantTempC)
        assertEquals(20, t.throttlePercent)
        assertEquals(25, t.engineLoadPercent)
        assertEquals(14.2, t.batteryVoltage, 0.001)
        assertEquals(2, t.gear)
    }

    @Test
    fun missingPidDoesNotBreakOtherReadings() {
        val t = client.buildTelemetry(
            "41 0C 2E E0",
            "NO DATA",
            "41 05 7B",
            "41 11 33",
            "41 04 40",
            "NO DATA",
            "41 10 12 34",
            "NO DATA"
        )
        assertEquals(3000, t.rpm)
        assertEquals(0, t.speedKmh)
        assertEquals(83, t.coolantTempC)
        assertEquals(0.0, t.batteryVoltage, 0.001)
        assertEquals(0, t.gear)
    }

    // Fault-code parser: CAN.

    @Test
    fun decodesCanStoredCodes() {
        val codes = client.parseDtcResponse("43 02 01 33 04 20", "43")
        assertEquals(listOf("P0133", "P0420"), codes)
    }

    @Test
    fun decodesCanStoredCodesWithLineNumber() {
        val codes = client.parseDtcResponse("0: 43 02 01 33 04 20", "43")
        assertEquals(listOf("P0133", "P0420"), codes)
    }

    @Test
    fun decodesCanMultiFrameCodes() {
        val raw = "0: 43 04 01 33 04 20 01 34\n1: 05 55 00 00 00 00 00"
        val codes = client.parseDtcResponse(raw, "43")
        assertEquals(listOf("P0133", "P0420", "P0134", "P0555"), codes)
    }

    @Test
    fun decodesCanNoCodes() {
        val codes = client.parseDtcResponse("43 00", "43")
        assertEquals(emptyList<String>(), codes)
    }

    @Test
    fun decodesCanPendingAndPermanentCodes() {
        assertEquals(listOf("P0301"), client.parseDtcResponse("47 01 03 01", "47"))
        assertEquals(listOf("P0301"), client.parseDtcResponse("4A 01 03 01", "4A"))
    }

    // Fault-code parser: legacy.

    @Test
    fun decodesLegacyStoredCodes() {
        val codes = client.parseDtcResponse("43 01 33 04 20 00 00", "43")
        assertEquals(listOf("P0133", "P0420"), codes)
    }

    @Test
    fun decodesLegacyNoCodes() {
        val codes = client.parseDtcResponse("43 00 00 00 00 00 00", "43")
        assertEquals(emptyList<String>(), codes)
    }

    @Test
    fun decodesChassisBodyAndNetworkCodes() {
        val codes = client.parseDtcResponse("43 03 43 01 81 83 C1 21", "43")
        assertEquals(listOf("C0301", "B0183", "U0121"), codes)
    }

    // Fault-code parser: negative and invalid replies.

    @Test
    fun returnsNullForNegativeStoredReply() {
        val raw = "7F 03 12"
        assertNull(client.parseDtcResponse(raw, "43"))
        assertEquals(
            "Car rejected the stored fault codes request (code 7F 03 12)",
            client.describeMissingReply(raw, "stored fault codes")
        )
    }

    @Test
    fun returnsNullForNoDataOrWrongHeader() {
        assertNull(client.parseDtcResponse("NO DATA", "43"))
        assertNull(client.parseDtcResponse("7F 03 11", "43"))
        assertNull(client.parseDtcResponse("", "43"))
    }

    // Clear confirmation.

    @Test
    fun confirmsClearOnExact44() {
        assertTrue(client.isClearConfirmed("44"))
        assertTrue(client.isClearConfirmed("0: 44"))
        assertTrue(client.isClearConfirmed("44\r\n"))
    }

    @Test
    fun confirmsClearOnOkReply() {
        assertTrue(client.isClearConfirmed("OK"))
    }

    // Transmission temperature parsing (manufacturer PIDs).

    @Test
    fun parsesFordTransmissionTemperature() {
        // 0x03E0 = 992 / 16 = 62 C.
        assertEquals(62, client.parseTransTemp("FORD", "621E1C 03 E0"))
        assertEquals(74, client.parseTransTemp("FORD", "0: 62 1E 1C 04 A0"))
        assertNull(client.parseTransTemp("FORD", "NO DATA"))
        assertNull(client.parseTransTemp("FORD", "621E1C 7F FF"))
    }

    @Test
    fun parsesGmTransmissionTemperature() {
        assertEquals(78, client.parseTransTemp("GM", "621940 76"))
        assertEquals(40, client.parseTransTemp("GM", "621940 50"))
        assertNull(client.parseTransTemp("GM", "7F 22 12"))
    }

    @Test
    fun parsesToyotaTransmissionTemperature() {
        // 0x3E80 = 16000 / 256 = 62.5 - 40 = 22.5 -> 23 C.
        assertEquals(23, client.parseTransTemp("TOYOTA", "6182 3E 80"))
        assertNull(client.parseTransTemp("TOYOTA", "NO DATA"))
    }

    @Test
    fun usesRealCommandForEachTransmissionTempCandidate() {
        assertEquals("221E1C", client.transCommand("FORD"))
        assertEquals("221940", client.transCommand("GM"))
        assertEquals("2182", client.transCommand("TOYOTA"))
        assertNull(client.transCommand("OTHER"))
    }

    @Test
    fun estimatesGearFromSpeedAndRpm() {
        assertEquals(0, GearEstimator.estimate(700, 0))
        assertEquals(0, GearEstimator.estimate(700, 2))
        // 110 rpm per km/h in first gear.
        assertEquals(1, GearEstimator.estimate(2600, 15))
        // 71 rpm per km/h in second gear.
        assertEquals(2, GearEstimator.estimate(2200, 31))
        // 46 rpm per km/h in third gear.
        assertEquals(3, GearEstimator.estimate(1840, 40))
        // 35 rpm per km/h in fourth gear.
        assertEquals(4, GearEstimator.estimate(2300, 60))
        // 24 rpm per km/h in fifth gear.
        assertEquals(5, GearEstimator.estimate(1800, 80))
        // 18 rpm per km/h in sixth gear.
        assertEquals(6, GearEstimator.estimate(1800, 100))
        // There is no seventh gear.
        assertEquals(6, GearEstimator.estimate(1700, 110))
    }

    @Test
    fun rejectsClearOnNegativeReply() {
        assertFalse(client.isClearConfirmed("7F 04 22"))
        assertFalse(client.isClearConfirmed("7F 04 22\r\n44"))
        assertFalse(client.isClearConfirmed("NO DATA"))
    }

}
