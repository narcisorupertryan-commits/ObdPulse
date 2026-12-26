package com.example.obdpulse.obd

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.UUID
import kotlin.coroutines.coroutineContext

class Elm327Client(
    private val adapter: BluetoothAdapter?,
    private val appContext: Context? = null
) {
    private val sppUuid: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    private val mutex = Mutex()
    private var transport: ObdTransport? = null
    private var canProtocol = false
    private var transProbed = false
    private var transCandidate: String? = null

    @SuppressLint("MissingPermission")
    suspend fun connect(address: String, ble: Boolean = false): Result<AdapterInfo> = withContext(Dispatchers.IO) {
        mutex.withLock {
            try {
                disconnectInternal()
                val btAdapter = adapter ?: error("Bluetooth adapter unavailable")
                val device = btAdapter.getRemoteDevice(address)
                runCatching { btAdapter.cancelDiscovery() }

                val newTransport: ObdTransport = if (ble) {
                    val context = appContext ?: error("BLE needs an application context")
                    BleTransport(context, device).also { it.connect() }
                } else {
                    ClassicTransport(device, sppUuid).also { it.connect() }
                }
                transport = newTransport
                coroutineContext.ensureActive()

                val atz = try {
                    sendRawInternal("ATZ", timeoutMs = 5000)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: IOException) {
                    throw IOException("Adapter did not answer the start command. Check the plug and ignition.")
                }
                if (atz.isBlank()) {
                    throw IOException("Adapter did not answer the start command. Check the plug and ignition.")
                }
                // Spaces stay ON (no ATS0) so replies can be split into tokens and lines.
                listOf("ATE0", "ATL0", "ATH0", "ATSP0").forEach { cmd ->
                    try {
                        sendRawInternal(cmd)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Throwable) {
                    }
                }

                val rawName = tryCommand("ATI")
                val rawProtocol = tryCommand("ATDPN")
                canProtocol = isCanProtocol(rawProtocol)
                transProbed = false
                transCandidate = null
                Result.success(
                    AdapterInfo(
                        name = parseAdapterName(rawName),
                        protocol = protocolName(rawProtocol),
                        isBle = ble
                    )
                )
            } catch (e: CancellationException) {
                disconnectInternal()
                throw e
            } catch (e: Throwable) {
                disconnectInternal()
                Result.failure(e)
            }
        }
    }

    suspend fun pollTelemetry(): ObdTelemetry = withContext(Dispatchers.IO) {
        mutex.withLock {
            val commands = listOf("010C", "010D", "0105", "0111", "0104", "ATRV", "0110", "015E")
            val batch = try {
                sendBatchInternal(commands, timeoutMs = 1800)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                emptyList()
            }
            // The ELM327 answers one prompt per command, in order. Keep the
            // batch when the adapter gave one reply for each command. A slot
            // may be "NO DATA" when the car has no PID for it; that must not
            // throw away the other answers.
            val responses = if (batch.size == commands.size && batch.any { it.isNotBlank() }) {
                batch
            } else {
                commands.map { cmd ->
                    try {
                        sendRawInternal(cmd, timeoutMs = 900)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Throwable) {
                        ""
                    }
                }
            }
            if (responses.all { it.isBlank() }) {
                throw IOException("No reply from adapter")
            }
            buildTelemetry(responses[0], responses[1], responses[2], responses[3], responses[4], responses[5], responses[6], responses[7])
        }
    }

    suspend fun readVehicleInfo(): VehicleInfo = withContext(Dispatchers.IO) {
        mutex.withLock {
            val vinRaw = tryCommand("0902", timeoutMs = 3000)
            val calRaw = tryCommand("0904", timeoutMs = 3000)
            val cvnRaw = tryCommand("0906", timeoutMs = 3000)
            val ecuRaw = tryCommand("090A", timeoutMs = 3000)
            VehicleInfo(
                vin = parseAsciiAfter(vinRaw, "49", "02", 17),
                calibrationId = parseAsciiAfter(calRaw, "49", "04", 12),
                cvn = parseHexAfter(cvnRaw, "49", "06"),
                ecuName = parseAsciiAfter(ecuRaw, "49", "0A", 24)
            )
        }
    }

    /**
     * Reads stored (Mode 03), pending (Mode 07) and permanent (Mode 0A) codes.
     * A failure of the stored-code request throws, so the UI does not show
     * "no codes" when the link is down.
     */
    suspend fun readDiagnostics(): Diagnostics = withContext(Dispatchers.IO) {
        mutex.withLock {
            val storedRaw = sendRawInternal("03", timeoutMs = 3500)
            val stored = parseDtcResponse(storedRaw, "43")
                ?: throw IOException(describeMissingReply(storedRaw, "stored fault codes"))
            val pending = try {
                parseDtcResponse(sendRawInternal("07", timeoutMs = 1800), "47").orEmpty()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                emptyList()
            }
            val permanent = try {
                parseDtcResponse(sendRawInternal("0A", timeoutMs = 1800), "4A").orEmpty()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                emptyList()
            }
            val readiness = try {
                parseReadiness(sendRawInternal("0101", timeoutMs = 1500))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                null
            }
            val freezeFrame = if (stored.isNotEmpty()) {
                try {
                    readFreezeFrameInternal()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    null
                }
            } else {
                null
            }
            Diagnostics(
                stored = stored,
                pending = pending,
                permanent = permanent,
                readiness = readiness,
                freezeFrame = freezeFrame
            )
        }
    }

    suspend fun clearDtcs(): Result<Boolean> = withContext(Dispatchers.IO) {
        mutex.withLock {
            try {
                val response = sendRawInternal("04", timeoutMs = 5000)
                Result.success(isClearConfirmed(response))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                Result.failure(e)
            }
        }
    }

    suspend fun disconnect() = withContext(Dispatchers.IO) {
        mutex.withLock { disconnectInternal() }
    }

    private suspend fun disconnectInternal() {
        val old = transport
        transport = null
        runCatching { old?.close() }
    }

    private suspend fun tryCommand(cmd: String, timeoutMs: Long = 1500): String =
        try {
            sendRawInternal(cmd, timeoutMs)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            ""
        }

    private suspend fun sendRawInternal(cmd: String, timeoutMs: Long = 1500): String {
        val active = transport ?: error("Not connected")
        active.write("$cmd\r".toByteArray(Charsets.US_ASCII))
        return clean(active.readPrompts(1, timeoutMs).firstOrNull().orEmpty())
    }

    private suspend fun sendBatchInternal(commands: List<String>, timeoutMs: Long = 2000): List<String> {
        val active = transport ?: error("Not connected")
        active.write(commands.joinToString("") { "$it\r" }.toByteArray(Charsets.US_ASCII))
        return active.readPrompts(commands.size, timeoutMs).map { clean(it) }
    }

    /** Keeps line breaks so multi-frame replies and line numbers stay separate. */
    private fun clean(raw: String): String =
        raw.uppercase()
            .replace("\r", "\n")
            .lines()
            .joinToString("\n") { it.trim() }
            .trim()

    internal fun buildTelemetry(
        rpmResp: String,
        speedResp: String,
        coolantResp: String,
        throttleResp: String,
        loadResp: String,
        voltageResp: String,
        mafResp: String,
        fuelRateResp: String
    ): ObdTelemetry {
        val rpm = parseRpm(rpmResp)
        // Adapters send replies with or without spaces ("41 0D 32" or
        // "410D32"). Read the bytes, not the raw text. Null means no reply.
        val speed = byteAfter(speedResp, "410D")?.coerceIn(0, 255) ?: 0
        val coolant = byteAfter(coolantResp, "4105")?.let { (it - 40).coerceIn(-40, 215) } ?: 0
        val throttle = byteAfter(throttleResp, "4111")?.let { percent(it) } ?: 0
        val load = byteAfter(loadResp, "4104")?.let { percent(it) } ?: 0
        val voltage = parseVoltage(voltageResp)

        // Fuel flow: prefer the direct fuel rate PID (0x5E). Fall back to MAF
        // with a stoichiometric ratio of 14.7 and petrol density of 745 g/L.
        val mafRaw = parseTwoBytes(mafResp, "4110")
        val directRaw = parseTwoBytes(fuelRateResp, "415E")
        val fuelLph = when {
            directRaw > 0 -> directRaw / 20.0
            mafRaw > 0 -> (mafRaw / 100.0) * 3600.0 / (14.7 * 745.0)
            else -> 0.0
        }
        val consumption = if (fuelLph > 0.0 && speed >= 5) fuelLph * 100.0 / speed else null

        return ObdTelemetry(
            rpm = rpm.coerceIn(0, 9000),
            speedKmh = speed.coerceIn(0, 300),
            coolantTempC = coolant,
            throttlePercent = throttle,
            batteryVoltage = if (voltage in 5.0..30.0) voltage else 0.0,
            engineLoadPercent = load,
            fuelLph = fuelLph,
            consumptionL100 = consumption,
            gear = GearEstimator.estimate(rpm, speed)
        )
    }

    private fun percent(byte: Int): Int = ((byte * 100 + 127) / 255).coerceIn(0, 100)

    /**
     * Reads transmission fluid temperature. Generic OBD-II has no PID for it,
     * so this tries the three most common manufacturer PIDs once (CAN cars
     * only) and keeps the first that answers:
     *  - Ford:   mode 22 PID 1E1C, signed 16-bit / 16 degrees C
     *  - GM:     mode 22 PID 1940, byte A - 40
     *  - Toyota: mode 21 PID 82, 16-bit / 256 - 40
     * Returns null when the car does not answer any of them.
     */
    suspend fun readTransmissionTemp(): Int? = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (transport == null || !canProtocol) return@withLock null
            try {
                if (!transProbed) {
                    transProbed = true
                    transCandidate = probeTransmissionTemp()
                }
                val candidate = transCandidate ?: return@withLock null
                val command = transCommand(candidate) ?: return@withLock null
                val raw = readWithHeader("7E0", command)
                parseTransTemp(candidate, raw)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                null
            }
        }
    }

    /** Command for each maker's transmission temperature PID. */
    internal fun transCommand(candidate: String): String? = when (candidate) {
        "FORD" -> "221E1C"
        "GM" -> "221940"
        "TOYOTA" -> "2182"
        else -> null
    }

    private suspend fun probeTransmissionTemp(): String? {
        for (candidate in TRANS_CANDIDATES) {
            val command = transCommand(candidate) ?: continue
            val raw = try {
                readWithHeader("7E0", command)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                ""
            }
            if (parseTransTemp(candidate, raw) != null) return candidate
        }
        return null
    }

    private suspend fun readWithHeader(header: String, command: String): String {
        return try {
            sendRawInternal("ATSH$header", timeoutMs = 500)
            sendRawInternal(command, timeoutMs = 900)
        } finally {
            runCatching { sendRawInternal("ATSH7DF", timeoutMs = 500) }
        }
    }

    /** Parses a transmission temperature reply for the given candidate PID. */
    internal fun parseTransTemp(candidate: String, raw: String): Int? {
        if (raw.isBlank() || raw.contains("NO DATA", ignoreCase = true)) return null
        val bytes = responseBytes(raw)
        return when (candidate) {
            "FORD" -> {
                val i = findSequence(bytes, listOf(0x62, 0x1E, 0x1C))
                if (i == -1 || bytes.size < i + 5) return null
                val a = if (bytes[i + 3] >= 0x80) bytes[i + 3] - 0x100 else bytes[i + 3]
                val v = ((a * 256) + bytes[i + 4]) / 16.0
                if (v in -40.0..200.0) Math.round(v).toInt() else null
            }
            "GM" -> {
                val i = findSequence(bytes, listOf(0x62, 0x19, 0x40))
                if (i == -1 || bytes.size < i + 4) return null
                val v = bytes[i + 3] - 40
                if (v in -40..200) v else null
            }
            "TOYOTA" -> {
                val i = findSequence(bytes, listOf(0x61, 0x82))
                if (i == -1 || bytes.size < i + 4) return null
                val v = (bytes[i + 2] * 256 + bytes[i + 3]) / 256.0 - 40.0
                if (v in -40.0..200.0) Math.round(v).toInt() else null
            }
            else -> null
        }
    }

    private fun isCanProtocol(raw: String): Boolean {
        val value = clean(raw).replace("\n", "").removePrefix("A")
        return value.firstOrNull()?.toString() in CAN_PROTOCOL_CODES
    }

    private suspend fun readFreezeFrameInternal(): FreezeFrame? {
        val pids = listOf("0C" to "420C00", "0D" to "420D00", "05" to "420500", "11" to "421100", "04" to "420400")
        val batch = try {
            sendBatchInternal(pids.map { "02${it.first}00" }, timeoutMs = 1800)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            emptyList()
        }
        val rpmResp = readFreezeValue("0C", "420C00", batch, 0)
        val speedResp = readFreezeValue("0D", "420D00", batch, 1)
        val coolantResp = readFreezeValue("05", "420500", batch, 2)
        val throttleResp = readFreezeValue("11", "421100", batch, 3)
        val loadResp = readFreezeValue("04", "420400", batch, 4)
        if (!hasHeader(rpmResp, "420C00") && !hasHeader(speedResp, "420D00") && !hasHeader(coolantResp, "420500")) return null
        return FreezeFrame(
            rpm = parseRpm(rpmResp, "420C00"),
            speedKmh = parseSingleByte(speedResp, "420D00").coerceAtLeast(0),
            coolantTempC = (parseSingleByte(coolantResp, "420500") - 40).coerceAtLeast(-40),
            throttlePercent = ((parseSingleByte(throttleResp, "421100") * 100) / 255).coerceIn(0, 100),
            engineLoadPercent = ((parseSingleByte(loadResp, "420400") * 100) / 255).coerceIn(0, 100)
        )
    }

    private suspend fun readFreezeValue(pid: String, header: String, batch: List<String>, index: Int): String {
        val fromBatch = batch.getOrNull(index).orEmpty()
        if (hasHeader(fromBatch, header)) return fromBatch
        return tryCommand("02${pid}00", timeoutMs = 1200)
    }

    private fun parseRpm(resp: String, header: String = "410C"): Int {
        val bytes = hexBytes(resp, header, 2) ?: return 0
        return (bytes[0] * 256 + bytes[1]) / 4
    }

    private fun parseSingleByte(resp: String, header: String): Int =
        byteAfter(resp, header) ?: 0

    /** First data byte after the header bytes, or null when the reply has no header. */
    private fun byteAfter(resp: String, header: String): Int? =
        hexBytes(resp, header, 1)?.first()

    private fun parseTwoBytes(resp: String, header: String): Int {
        val bytes = hexBytes(resp, header, 2) ?: return 0
        return bytes[0] * 256 + bytes[1]
    }

    /** Reads [count] hex bytes that follow the header bytes in a response, or null if absent. */
    private fun hexBytes(resp: String, header: String, count: Int): IntArray? {
        val headerBytes = header.chunked(2).mapNotNull { it.toIntOrNull(16) }
        if (headerBytes.isEmpty()) return null
        val bytes = responseBytes(resp)
        val idx = findSequence(bytes, headerBytes)
        if (idx == -1) return null
        val offset = idx + headerBytes.size
        if (bytes.size < offset + count) return null
        return IntArray(count) { bytes[offset + it] }
    }

    private fun responseBytes(raw: String): List<Int> = responseByteLines(raw).flatten()

    /** True when the reply holds the given hex header bytes, with or without spaces. */
    private fun hasHeader(resp: String, header: String): Boolean {
        val pattern = header.chunked(2).mapNotNull { it.toIntOrNull(16) }
        if (pattern.isEmpty()) return false
        return findSequence(responseBytes(resp), pattern) != -1
    }

    private fun findSequence(bytes: List<Int>, pattern: List<Int>): Int {
        if (pattern.isEmpty() || bytes.size < pattern.size) return -1
        for (i in 0..bytes.size - pattern.size) {
            var match = true
            for (j in pattern.indices) {
                if (bytes[i + j] != pattern[j]) {
                    match = false
                    break
                }
            }
            if (match) return i
        }
        return -1
    }

    /**
     * Splits a reply into lines, removes ELM327 line-number prefixes ("0: ")
     * and converts each hex line into bytes. Non-hex lines such as
     * "SEARCHING..." or "NO DATA" are ignored.
     */
    internal fun responseByteLines(raw: String): List<List<Int>> {
        val result = mutableListOf<List<Int>>()
        val lines = raw.uppercase().replace("\r", "\n").split('\n')
        for (line in lines) {
            val stripped = line.trim().replace(Regex("^[0-9A-F]:\\s*"), "").trim()
            if (stripped.isEmpty()) continue
            val tokens = stripped.split(Regex("[\\s:>]+")).filter { it.isNotEmpty() }
            if (tokens.isEmpty()) continue
            val bytes = mutableListOf<Int>()
            var valid = true
            for (token in tokens) {
                if (token.length % 2 == 0 && token.all { it in '0'..'9' || it in 'A'..'F' }) {
                    var i = 0
                    while (i < token.length) {
                        bytes += token.substring(i, i + 2).toInt(16)
                        i += 2
                    }
                } else {
                    valid = false
                    break
                }
            }
            if (valid && bytes.isNotEmpty()) result += bytes
        }
        return result
    }

    private fun parseVoltage(resp: String): Double {
        val value = Regex("\\d+(?:\\.\\d+)?").find(resp)?.value
        return value?.toDoubleOrNull() ?: 0.0
    }

    /**
     * Decodes stored (Mode 03, header 0x43), pending (Mode 07, 0x47) or
     * permanent (Mode 0A, 0x4A) codes. Returns null when the header is missing.
     *
     * CAN replies carry a count byte before the code pairs ("43 02 01 33 04 20").
     * Legacy (non-CAN) replies do not ("43 01 33 00 00 00 00"). The first line
     * tells them apart: CAN has an odd number of bytes after the header and the
     * first byte is a valid count. Legacy replies have an even byte count.
     */
    internal fun parseDtcResponse(raw: String, headerHex: String): List<String>? {
        val header = headerHex.toIntOrNull(16) ?: return null
        val lines = responseByteLines(raw)
        val headerLineIndex = lines.indexOfFirst { it.contains(header) }
        if (headerLineIndex == -1) return null
        val headerLine = lines[headerLineIndex]
        val headerPos = headerLine.indexOf(header)
        val firstAfter = headerLine.drop(headerPos + 1)
        val first = firstAfter.firstOrNull()
        val hasCount = first != null && first in 1..63 &&
            firstAfter.size % 2 == 1 &&
            (firstAfter.size == first * 2 + 1 || firstAfter.size == 7)
        val data = mutableListOf<Int>()
        data += firstAfter
        for (i in headerLineIndex + 1 until lines.size) {
            data += lines[i]
        }
        if (hasCount) {
            val count = first ?: 0
            val payload = data.drop(1).take(count * 2)
            return payload.chunked(2)
                .filter { it.size == 2 && !(it[0] == 0 && it[1] == 0) }
                .map { decodeDtc("%02X%02X".format(it[0], it[1])) }
                .filter { isValidDtc(it) }
                .distinct()
        }
        return data.chunked(2)
            .filter { it.size == 2 && !(it[0] == 0 && it[1] == 0) }
            .map { decodeDtc("%02X%02X".format(it[0], it[1])) }
            .filter { isValidDtc(it) }
            .distinct()
    }

    /** A DTC is one letter P/C/B/U, a digit 0-3 and three hex digits. */
    internal fun isValidDtc(code: String): Boolean = isValidDtcFormat(code)

    /**
     * Clear is confirmed only on a positive Mode 04 reply (0x44) or an exact
     * "OK" line. A negative reply (7F 04 xx) always fails, even if 44 follows.
     */
    internal fun isClearConfirmed(raw: String): Boolean {
        val bytes = responseBytes(raw)
        for (i in 0 until bytes.size - 1) {
            if (bytes[i] == 0x7F && bytes[i + 1] == 0x04) return false
        }
        if (bytes.contains(0x44)) return true
        return clean(raw).replace("\n", " ").trim() == "OK"
    }

    internal fun describeMissingReply(raw: String, label: String): String {
        val bytes = responseBytes(raw)
        for (i in 0 until bytes.size - 2) {
            if (bytes[i] == 0x7F && bytes[i + 1] == 0x03) {
                return "Car rejected the $label request (code 7F 03 ${"%02X".format(bytes[i + 2])})"
            }
        }
        val text = clean(raw).replace("\n", " ")
        return if (text.isBlank()) {
            "No reply to the $label request"
        } else {
            "Invalid reply to the $label request: ${text.take(40)}"
        }
    }

    private fun parseReadiness(raw: String): Readiness? {
        val bytes = bytesAfter(raw, "4101")
        if (bytes.size < 4) return null
        val a = bytes[0]
        val b = bytes[1]
        val c = bytes[2]
        val d = bytes[3]
        val monitors = mutableListOf<MonitorStatus>()
        if (b and 0x01 != 0) monitors += MonitorStatus("Misfire", ready = (b and 0x10) == 0)
        if (b and 0x02 != 0) monitors += MonitorStatus("Fuel system", ready = (b and 0x20) == 0)
        if (b and 0x04 != 0) monitors += MonitorStatus("Components", ready = (b and 0x40) == 0)
        val diesel = (b and 0x08) != 0
        val names = if (diesel) {
            listOf("NMHC catalyst", "NOx aftertreatment", "Reserved", "Boost pressure", "Reserved", "Exhaust sensor", "PM filter", "EGR/VVT")
        } else {
            listOf("Catalyst", "Heated catalyst", "Evaporative system", "Secondary air", "A/C refrigerant", "Oxygen sensor", "O2 heater", "EGR/VVT")
        }
        for (i in 0 until 8) {
            val bit = 1 shl i
            if (c and bit != 0 && names[i] != "Reserved") {
                monitors += MonitorStatus(names[i], ready = (d and bit) == 0)
            }
        }
        return Readiness(milOn = (a and 0x80) != 0, dtcCount = a and 0x7F, monitors = monitors)
    }

    private fun bytesAfter(raw: String, headerHex: String): List<Int> {
        val pattern = headerHex.chunked(2).mapNotNull { it.toIntOrNull(16) }
        val bytes = responseBytes(raw)
        val idx = findSequence(bytes, pattern)
        if (idx == -1) return emptyList()
        return bytes.drop(idx + pattern.size)
    }

    /**
     * Reads text (VIN, calibration ID, ECU name) from the ASCII bytes after
     * "49 <pid>". Handles multi-line replies where each line repeats "49 <pid>".
     */
    private fun parseAsciiAfter(raw: String, serviceHex: String, pidHex: String, maxLen: Int): String {
        val service = serviceHex.toIntOrNull(16) ?: return ""
        val pid = pidHex.toIntOrNull(16) ?: return ""
        val lines = responseByteLines(raw)
        val sb = StringBuilder()
        var started = false
        for (line in lines) {
            var found = -1
            for (i in 0..line.size - 2) {
                if (line[i] == service && line[i + 1] == pid) {
                    found = i
                    break
                }
            }
            if (!started) {
                if (found == -1) continue
                started = true
            }
            val start = if (found >= 0) found + 2 else 0
            for (i in start until line.size) {
                val b = line[i]
                if (b in 0x30..0x39 || b in 0x41..0x5A || b in 0x61..0x7A) {
                    sb.append(b.toChar())
                }
                if (sb.length >= maxLen) break
            }
            if (sb.length >= maxLen) break
        }
        return sb.toString().uppercase().take(maxLen)
    }

    /** Reads the hex bytes after "49 <pid>" (for example the CVN of mode 09/06). */
    private fun parseHexAfter(raw: String, serviceHex: String, pidHex: String): String {
        val service = serviceHex.toIntOrNull(16) ?: return ""
        val pid = pidHex.toIntOrNull(16) ?: return ""
        val lines = responseByteLines(raw)
        val data = mutableListOf<Int>()
        var started = false
        for (line in lines) {
            var found = -1
            for (i in 0..line.size - 2) {
                if (line[i] == service && line[i + 1] == pid) {
                    found = i
                    break
                }
            }
            if (!started) {
                if (found == -1) continue
                started = true
            }
            val start = if (found >= 0) found + 2 else 0
            for (i in start until line.size) data += line[i]
        }
        if (data.isEmpty()) return ""
        // The CVN is 4 bytes. Drop any frame-count byte before it.
        val cvn = if (data.size > 4) data.takeLast(4) else data
        return cvn.joinToString("") { "%02X".format(it) }
    }

    private fun parseAdapterName(raw: String): String {
        val text = clean(raw).replace("\n", " ").trim()
        return if (text.isBlank()) "Unknown adapter" else text.take(40)
    }

    private fun protocolName(raw: String): String {
        val value = clean(raw).replace("\n", "").removePrefix("A")
        val code = value.firstOrNull()?.toString() ?: return "Unknown protocol"
        return when (code) {
            "1" -> "SAE J1850 PWM"
            "2" -> "SAE J1850 VPW"
            "3" -> "ISO 9141-2"
            "4" -> "ISO 14230-4 slow"
            "5" -> "ISO 14230-4 fast"
            "6" -> "CAN 11-bit 500k"
            "7" -> "CAN 29-bit 500k"
            "8" -> "CAN 11-bit 250k"
            "9" -> "CAN 29-bit 250k"
            "A" -> "SAE J1939 CAN"
            else -> "Protocol $code"
        }
    }

    companion object {
        internal fun isValidDtcFormat(code: String): Boolean =
            code.length == 5 && code[0] in "PCBU" && code[1] in '0'..'3' &&
                code.substring(2).all { it in '0'..'9' || it in 'A'..'F' }

        private val TRANS_CANDIDATES = listOf("FORD", "GM", "TOYOTA")
        private val CAN_PROTOCOL_CODES = setOf("6", "7", "8", "9", "A")
    }

    private fun decodeDtc(fourHex: String): String {
        val firstNibble = fourHex[0].digitToInt(16)
        val prefix = when ((firstNibble and 0xC) shr 2) {
            0 -> "P"
            1 -> "C"
            2 -> "B"
            else -> "U"
        }
        val secondDigit = firstNibble and 0x3
        return "$prefix$secondDigit${fourHex.substring(1)}"
    }
}
