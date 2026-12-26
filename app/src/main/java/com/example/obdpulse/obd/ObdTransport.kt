package com.example.obdpulse.obd

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

internal interface ObdTransport {
    suspend fun connect()
    suspend fun write(data: ByteArray)
    suspend fun readPrompts(count: Int, timeoutMs: Long): List<String>
    suspend fun close()
}

internal class ClassicTransport(
    private val device: BluetoothDevice,
    private val sppUuid: UUID
) : ObdTransport {
    private var socket: BluetoothSocket? = null
    private var input: InputStream? = null
    private var output: OutputStream? = null

    @SuppressLint("MissingPermission")
    override suspend fun connect() = withContext(Dispatchers.IO) {
        val connected = try {
            val secure = device.createRfcommSocketToServiceRecord(sppUuid)
            try {
                connectSocket(secure)
            } catch (e: Throwable) {
                runCatching { secure.close() }
                throw e
            }
            secure
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            if (e.message == "Bluetooth connect timed out") throw e
            val insecure = device.createInsecureRfcommSocketToServiceRecord(sppUuid)
            try {
                connectSocket(insecure)
            } catch (err: Throwable) {
                runCatching { insecure.close() }
                throw err
            }
            insecure
        } catch (_: Throwable) {
            // Close the failed secure socket before trying the insecure fallback.
            val insecure = device.createInsecureRfcommSocketToServiceRecord(sppUuid)
            try {
                connectSocket(insecure)
            } catch (e: Throwable) {
                runCatching { insecure.close() }
                throw e
            }
            insecure
        }
        socket = connected
        input = connected.inputStream
        output = connected.outputStream
    }

    /**
     * The platform socket connect call is blocking. This wrapper closes the
     * socket on timeout or cancel, which makes the blocked call return.
     */
    private suspend fun connectSocket(target: BluetoothSocket) {
        coroutineScope {
            val task = async(Dispatchers.IO) { target.connect() }
            try {
                val outcome = withTimeoutOrNull(SOCKET_CONNECT_TIMEOUT_MS) {
                    runCatching { task.await() }
                }
                if (outcome == null) {
                    runCatching { target.close() }
                    task.cancel()
                    throw IOException("Bluetooth connect timed out")
                }
                outcome.getOrThrow()
            } catch (e: CancellationException) {
                runCatching { target.close() }
                task.cancel()
                throw e
            }
        }
    }

    override suspend fun write(data: ByteArray) = withContext(Dispatchers.IO) {
        val out = output ?: error("Not connected")
        out.write(data)
        out.flush()
    }

    override suspend fun readPrompts(count: Int, timeoutMs: Long): List<String> = withContext(Dispatchers.IO) {
        val inp = input ?: error("Not connected")
        val sb = StringBuilder()
        var prompts = 0
        val deadline = System.currentTimeMillis() + timeoutMs
        while (prompts < count && System.currentTimeMillis() < deadline) {
            currentCoroutineContext().ensureActive()
            if (inp.available() > 0) {
                val c = inp.read().toChar()
                sb.append(c)
                if (c == '>') prompts++
            } else {
                delay(5)
            }
        }
        val parts = sb.toString().split('>')
        parts.dropLast(1).map { it.trim() }
    }

    override suspend fun close() = withContext(Dispatchers.IO) {
        runCatching { input?.close() }
        runCatching { output?.close() }
        runCatching { socket?.close() }
        input = null
        output = null
        socket = null
    }

    private companion object {
        const val SOCKET_CONNECT_TIMEOUT_MS = 8000L
    }
}
