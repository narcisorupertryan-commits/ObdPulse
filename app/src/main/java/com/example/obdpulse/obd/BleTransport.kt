package com.example.obdpulse.obd

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.os.Build
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID

/**
 * Low-energy Bluetooth (BLE) serial transport for adapters that expose a
 * write + notify characteristic pair (for example FFE0/FFE1, FFF0/FFF1,
 * 18F0/2AF0 or the Nordic UART service).
 */
internal class BleTransport(
    context: Context,
    private val device: BluetoothDevice
) : ObdTransport {
    private val appContext = context.applicationContext
    private var gatt: BluetoothGatt? = null
    private var writeChar: BluetoothGattCharacteristic? = null
    private val incoming = Channel<ByteArray>(Channel.UNLIMITED)
    private var buffer = StringBuilder()
    private val ready = CompletableDeferred<Unit>()
    private var writeDone: CompletableDeferred<Unit>? = null
    @Volatile
    private var linkLost = false

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                g.discoverServices()
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                linkLost = true
                if (!ready.isCompleted) {
                    ready.completeExceptionally(IllegalStateException("BLE adapter disconnected"))
                }
                writeDone?.completeExceptionally(IllegalStateException("BLE adapter disconnected"))
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                ready.completeExceptionally(IllegalStateException("BLE service discovery failed ($status)"))
                return
            }
            val all = g.services.flatMap { it.characteristics }
            fun canWrite(c: BluetoothGattCharacteristic): Boolean =
                (c.properties and (BluetoothGattCharacteristic.PROPERTY_WRITE or BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE)) != 0
            fun canNotify(c: BluetoothGattCharacteristic): Boolean =
                (c.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0

            val preferredWrite = listOf(
                "0000ffe1-0000-1000-8000-00805f9b34fb",
                "0000fff2-0000-1000-8000-00805f9b34fb",
                "0000fff1-0000-1000-8000-00805f9b34fb",
                "00002af0-0000-1000-8000-00805f9b34fb",
                "6e400002-b5a3-f393-e0a9-e50e24dcca9e"
            )
            val preferredNotify = listOf(
                "0000ffe1-0000-1000-8000-00805f9b34fb",
                "0000fff1-0000-1000-8000-00805f9b34fb",
                "00002af0-0000-1000-8000-00805f9b34fb",
                "6e400003-b5a3-f393-e0a9-e50e24dcca9e"
            )
            fun findCharacteristic(ids: List<String>, usable: (BluetoothGattCharacteristic) -> Boolean): BluetoothGattCharacteristic? =
                ids.firstNotNullOfOrNull { id -> all.firstOrNull { it.uuid == UUID.fromString(id) && usable(it) } }
                    ?: all.firstOrNull(usable)

            val writeCandidate = findCharacteristic(preferredWrite, ::canWrite)
            val notifyCandidate = findCharacteristic(preferredNotify, ::canNotify)

            if (writeCandidate == null || notifyCandidate == null) {
                ready.completeExceptionally(IllegalStateException("Adapter has no BLE serial characteristic"))
                return
            }

            writeChar = writeCandidate
            if (!g.setCharacteristicNotification(notifyCandidate, true)) {
                ready.completeExceptionally(IllegalStateException("Could not enable BLE notifications"))
                return
            }
            val descriptor = notifyCandidate.getDescriptor(CCCD_UUID)
            if (descriptor == null) {
                if (!ready.isCompleted) ready.complete(Unit)
                return
            }
            val started = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                g.writeDescriptor(descriptor, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE) == BluetoothGatt.GATT_SUCCESS
            } else {
                @Suppress("DEPRECATION")
                run {
                    descriptor.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                    g.writeDescriptor(descriptor)
                }
            }
            if (!started) {
                ready.completeExceptionally(IllegalStateException("Could not start BLE notification setup"))
            }
            // ready completes in onDescriptorWrite, so ATZ is not sent too early.
        }

        override fun onDescriptorWrite(g: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                if (!ready.isCompleted) ready.complete(Unit)
            } else {
                ready.completeExceptionally(IllegalStateException("BLE notification setup failed ($status)"))
            }
        }

        override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                writeDone?.complete(Unit)
            } else {
                writeDone?.completeExceptionally(IllegalStateException("BLE write failed ($status)"))
            }
        }

        @Suppress("DEPRECATION")
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                @Suppress("DEPRECATION")
                val value = c.value ?: return
                incoming.trySend(value)
            }
        }

        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) {
            incoming.trySend(value)
        }
    }

    @SuppressLint("MissingPermission")
    override suspend fun connect() {
        val g = device.connectGatt(appContext, false, callback, BluetoothDevice.TRANSPORT_LE)
            ?: error("Could not start BLE connection")
        gatt = g
        try {
            val connected = withTimeoutOrNull(15000) { ready.await() }
            if (connected == null) {
                throw IllegalStateException("BLE connection timed out")
            }
        } catch (e: Throwable) {
            runCatching { g.disconnect() }
            runCatching { g.close() }
            throw e
        }
    }

    override suspend fun write(data: ByteArray) {
        if (linkLost) error("BLE adapter disconnected")
        val g = gatt ?: error("Not connected")
        val c = writeChar ?: error("BLE write characteristic missing")
        var offset = 0
        while (offset < data.size) {
            val end = minOf(offset + 20, data.size)
            val chunk = data.copyOfRange(offset, end)
            val done = CompletableDeferred<Unit>()
            writeDone = done
            val started = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                g.writeCharacteristic(c, chunk, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT) == BluetoothGatt.GATT_SUCCESS
            } else {
                @Suppress("DEPRECATION")
                run {
                    c.value = chunk
                    g.writeCharacteristic(c)
                }
            }
            if (!started) error("BLE write could not start")
            withTimeoutOrNull(1000) { done.await() }
            if (linkLost) error("BLE adapter disconnected")
            offset = end
            if (offset < data.size) delay(25)
        }
    }

    override suspend fun readPrompts(count: Int, timeoutMs: Long): List<String> {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (buffer.count { it == '>' } < count) {
            if (linkLost) error("BLE adapter disconnected")
            val remaining = deadline - System.currentTimeMillis()
            if (remaining <= 0) break
            val chunk = withTimeoutOrNull(minOf(remaining, 100)) { incoming.receive() }
            if (chunk != null) buffer.append(String(chunk, Charsets.US_ASCII))
        }
        val parts = buffer.toString().split('>')
        val completed = parts.dropLast(1).map { it.trim() }
        if (completed.isEmpty()) {
            buffer.setLength(0)
        } else {
            buffer = StringBuilder(parts.last())
        }
        return completed
    }

    @SuppressLint("MissingPermission")
    override suspend fun close() {
        linkLost = true
        runCatching { gatt?.disconnect() }
        runCatching { gatt?.close() }
        gatt = null
        writeChar = null
        incoming.close()
        buffer.setLength(0)
    }

    private companion object {
        val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    }
}
