package com.example.usb

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicInteger

data class DetectedUsbDevice(
    val deviceName: String,
    val vendorId: Int,
    val productId: Int,
    val productName: String,
    val manufacturerName: String,
    val hasPermission: Boolean,
    val isCanon: Boolean,
    val isEosRp: Boolean,
    val isPtpCompatible: Boolean,
    val interfaceCount: Int,
    val detectedProfile: CanonCameraProfile = CanonCameraProfiles.GENERIC_CANON,
) {
    val vidHex: String get() = "0x${vendorId.toString(16).uppercase().padStart(4, '0')}"
    val pidHex: String get() = "0x${productId.toString(16).uppercase().padStart(4, '0')}"
    val isKnownCanonModel: Boolean
        get() = isCanon && detectedProfile.family != CanonCameraFamily.GENERIC_CANON
}

/**
 * Manages Android USB Host discovery, runtime USB permission broadcasts,
 * interface claiming, and mutex-guarded PTP bulk transfers.
 */
class CanonUsbTransport(
    private val context: Context,
    private val onLog: (String) -> Unit,
) {
    private val usbManager = context.getSystemService(Context.USB_SERVICE) as UsbManager
    private val actionPermission = "${context.packageName}.USB_PERMISSION"
    private val ioMutex = Mutex()
    private val transactionCounter = AtomicInteger(1)

    private var connection: UsbDeviceConnection? = null
    private var claimedInterface: UsbInterface? = null
    private var endpointOut: UsbEndpoint? = null
    private var endpointIn: UsbEndpoint? = null
    private var endpointInterrupt: UsbEndpoint? = null
    private var activeDevice: UsbDevice? = null
    private var needsResync: Boolean = false

    private val _detectedDevices = MutableStateFlow<List<DetectedUsbDevice>>(emptyList())
    val detectedDevices: StateFlow<List<DetectedUsbDevice>> = _detectedDevices.asStateFlow()

    private var onPermissionResult: ((UsbDevice, Boolean) -> Unit)? = null
    private var onDeviceDetached: ((UsbDevice) -> Unit)? = null
    private var receiverRegistered = false

    private val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            val action = intent?.action ?: return
            val device: UsbDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(UsbManager.EXTRA_DEVICE)
            }

            when (action) {
                actionPermission -> {
                    val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                    refreshDevices()
                    if (device != null) {
                        onLog("USB permission ${if (granted) "granted" else "denied"} for ${device.productName ?: device.deviceName}")
                        onPermissionResult?.invoke(device, granted)
                    }
                }
                UsbManager.ACTION_USB_DEVICE_ATTACHED -> {
                    refreshDevices()
                    device?.let { onLog("USB attached: ${it.productName ?: it.deviceName} (${it.vendorId}:${it.productId})") }
                }
                UsbManager.ACTION_USB_DEVICE_DETACHED -> {
                    refreshDevices()
                    if (device != null && device.deviceName == activeDevice?.deviceName) {
                        onLog("USB camera detached")
                        close()
                        onDeviceDetached?.invoke(device)
                    }
                }
            }
        }
    }

    fun register(
        onPermission: (UsbDevice, Boolean) -> Unit,
        onDetached: (UsbDevice) -> Unit,
    ) {
        onPermissionResult = onPermission
        onDeviceDetached = onDetached
        if (receiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(actionPermission)
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
        }
        ContextCompat.registerReceiver(
            context,
            usbReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        receiverRegistered = true
        refreshDevices()
    }

    fun unregister() {
        if (!receiverRegistered) return
        try {
            context.unregisterReceiver(usbReceiver)
        } catch (_: Exception) {
        }
        receiverRegistered = false
    }

    fun refreshDevices(): List<DetectedUsbDevice> {
        val list = usbManager.deviceList.values.map { device ->
            val ptp = findPtpInterface(device) != null
            val isCanon = device.vendorId == CanonEosConstants.CANON_VENDOR_ID
            val profile = CanonCameraProfiles.detectByUsb(
                vendorId = device.vendorId,
                productId = device.productId,
                productName = device.productName,
            )
            val isRp = profile.id == CanonCameraProfiles.EOS_RP.id
            DetectedUsbDevice(
                deviceName = device.deviceName,
                vendorId = device.vendorId,
                productId = device.productId,
                productName = device.productName ?: if (isCanon) profile.displayName else "USB Device",
                manufacturerName = device.manufacturerName ?: if (isCanon) "Canon Inc." else "Unknown",
                hasPermission = usbManager.hasPermission(device),
                isCanon = isCanon,
                isEosRp = isRp,
                isPtpCompatible = ptp || isCanon,
                interfaceCount = device.interfaceCount,
                detectedProfile = profile,
            )
        }.sortedWith(
            compareByDescending<DetectedUsbDevice> { it.isKnownCanonModel }
                .thenByDescending { it.isCanon }
                .thenByDescending { it.isPtpCompatible }
        )
        _detectedDevices.value = list
        return list
    }

    fun findRawDevice(deviceName: String): UsbDevice? = usbManager.deviceList[deviceName]

    fun hasPermission(device: UsbDevice): Boolean = usbManager.hasPermission(device)

    fun requestPermission(device: UsbDevice) {
        val explicitIntent = Intent(actionPermission).setPackage(context.packageName)
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_MUTABLE
        } else {
            0
        }
        val pi = PendingIntent.getBroadcast(context, 0, explicitIntent, flags)
        onLog("Requesting USB permission for ${device.productName ?: device.deviceName}")
        usbManager.requestPermission(device, pi)
    }

    fun openDevice(device: UsbDevice): Boolean {
        close()
        val ptpInterface = findPtpInterface(device)
        if (ptpInterface == null) {
            onLog("No PTP / Still Image interface found on ${device.productName ?: device.deviceName}")
            return false
        }
        val conn = usbManager.openDevice(device)
        if (conn == null) {
            onLog("UsbManager.openDevice returned null")
            return false
        }
        if (!conn.claimInterface(ptpInterface, true)) {
            onLog("Failed to claim USB PTP interface #${ptpInterface.id}")
            conn.close()
            return false
        }

        var epOut: UsbEndpoint? = null
        var epIn: UsbEndpoint? = null
        var epInt: UsbEndpoint? = null
        for (i in 0 until ptpInterface.endpointCount) {
            val ep = ptpInterface.getEndpoint(i)
            when {
                ep.type == UsbConstants.USB_ENDPOINT_XFER_BULK &&
                    ep.direction == UsbConstants.USB_DIR_OUT -> epOut = ep
                ep.type == UsbConstants.USB_ENDPOINT_XFER_BULK &&
                    ep.direction == UsbConstants.USB_DIR_IN -> epIn = ep
                ep.type == UsbConstants.USB_ENDPOINT_XFER_INT &&
                    ep.direction == UsbConstants.USB_DIR_IN -> epInt = ep
            }
        }

        if (epOut == null || epIn == null) {
            onLog("Missing bulk IN/OUT endpoints on interface #${ptpInterface.id}")
            conn.releaseInterface(ptpInterface)
            conn.close()
            return false
        }

        connection = conn
        claimedInterface = ptpInterface
        endpointOut = epOut
        endpointIn = epIn
        endpointInterrupt = epInt
        activeDevice = device
        needsResync = false
        transactionCounter.set(1)
        onLog("Opened PTP link on interface #${ptpInterface.id} (bulkIn=${epIn.maxPacketSize}B)")
        return true
    }

    fun close() {
        val iface = claimedInterface
        val conn = connection
        if (conn != null && iface != null) {
            try {
                conn.releaseInterface(iface)
            } catch (_: Exception) {
            }
        }
        try {
            conn?.close()
        } catch (_: Exception) {
        }
        connection = null
        claimedInterface = null
        endpointOut = null
        endpointIn = null
        endpointInterrupt = null
        activeDevice = null
        needsResync = false
    }

    val isOpen: Boolean
        get() = connection != null && endpointIn != null && endpointOut != null

    /**
     * Executes a single PTP USB request/optional-data-out/optional-data-in/response transaction
     * with ZLP handling and automatic stale-pipe drain recovery.
     */
    suspend fun transact(
        opCode: Int,
        params: IntArray = intArrayOf(),
        dataOut: ByteArray? = null,
        timeoutMs: Int = 5000,
    ): PtpProtocol.PtpTransactionResult = ioMutex.withLock {
        withContext(Dispatchers.IO) {
            val conn = connection ?: return@withContext PtpProtocol.PtpTransactionResult(
                CanonEosConstants.RC_SESSION_NOT_OPEN
            )
            val epOut = endpointOut ?: return@withContext PtpProtocol.PtpTransactionResult(
                CanonEosConstants.RC_GENERAL_ERROR
            )
            val epIn = endpointIn ?: return@withContext PtpProtocol.PtpTransactionResult(
                CanonEosConstants.RC_GENERAL_ERROR
            )

            val readBuf = ByteArray(maxOf(epIn.maxPacketSize, 16384))
            if (needsResync) {
                drainStalePackets(conn, epIn, readBuf)
                needsResync = false
            }

            val txId = if (opCode == CanonEosConstants.OC_OPEN_SESSION) {
                0
            } else {
                transactionCounter.getAndIncrement()
            }

            // 1. Send command container
            val cmdPacket = PtpProtocol.encodeCommand(opCode, txId, params)
            val cmdSent = conn.bulkTransfer(epOut, cmdPacket, cmdPacket.size, timeoutMs)
            if (cmdSent < 0) {
                needsResync = true
                return@withContext PtpProtocol.PtpTransactionResult(CanonEosConstants.RC_GENERAL_ERROR)
            }

            // 2. Optional data-out phase
            if (dataOut != null) {
                val dataPacket = PtpProtocol.encodeDataContainer(opCode, txId, dataOut)
                val sent = bulkWriteAll(conn, epOut, dataPacket, timeoutMs)
                if (!sent) {
                    needsResync = true
                    return@withContext PtpProtocol.PtpTransactionResult(CanonEosConstants.RC_GENERAL_ERROR)
                }
            }

            // 3. Read Data and/or Response container(s), tolerating ZLPs and stray event packets
            val dataStream = ByteArrayOutputStream()
            var responseCode = CanonEosConstants.RC_GENERAL_ERROR
            var responseParams = intArrayOf()
            var gotResponse = false
            var reads = 0
            var zlpSkips = 0

            while (reads < 6) {
                val received = conn.bulkTransfer(epIn, readBuf, readBuf.size, timeoutMs)
                if (received == 0) {
                    // Zero-length packet boundary (common on Android USB Host + Canon EOS)
                    zlpSkips++
                    if (zlpSkips > 3) {
                        needsResync = true
                        break
                    }
                    continue
                }
                if (received < 0) {
                    needsResync = true
                    break
                }
                reads++
                if (received < CanonEosConstants.PTP_HEADER_SIZE) {
                    needsResync = true
                    break
                }
                val header = PtpProtocol.decodeHeader(readBuf, received)
                if (header == null) {
                    needsResync = true
                    break
                }

                when (header.type) {
                    CanonEosConstants.CONTAINER_DATA -> {
                        // Safety cap: 40 MB max single PTP transfer to prevent OOM
                        val containerLenU32 = header.length.toLong() and 0xFFFFFFFFL
                        if (containerLenU32 > 40L * 1024L * 1024L) {
                            onLog("Aborted oversized PTP transfer: $containerLenU32 bytes")
                            needsResync = true
                            return@withContext PtpProtocol.PtpTransactionResult(CanonEosConstants.RC_GENERAL_ERROR)
                        }
                        val dataLenU32 = (containerLenU32 - CanonEosConstants.PTP_HEADER_SIZE.toLong()).coerceAtLeast(0L)
                        val validFirstPayload = minOf(header.payload.size.toLong(), dataLenU32).toInt()
                        if (validFirstPayload > 0) {
                            dataStream.write(header.payload, 0, validFirstPayload)
                        }
                        var remaining = (dataLenU32 - validFirstPayload.toLong()).coerceAtLeast(0L)
                        while (remaining > 0L) {
                            val n = conn.bulkTransfer(epIn, readBuf, minOf(readBuf.size.toLong(), remaining).toInt(), timeoutMs)
                            if (n == 0) continue
                            if (n < 0) {
                                needsResync = true
                                return@withContext PtpProtocol.PtpTransactionResult(CanonEosConstants.RC_GENERAL_ERROR)
                            }
                            dataStream.write(readBuf, 0, n)
                            remaining -= n
                        }
                    }
                    CanonEosConstants.CONTAINER_RESPONSE -> {
                        responseCode = header.code
                        responseParams = PtpProtocol.decodeResponseParams(header.payload)
                        gotResponse = true
                        break
                    }
                    CanonEosConstants.CONTAINER_EVENT -> {
                        // Ignore unexpected async event header and continue waiting for response
                        continue
                    }
                    else -> {
                        needsResync = true
                        break
                    }
                }
            }

            if (!gotResponse) {
                needsResync = true
            }

            PtpProtocol.PtpTransactionResult(
                responseCode = responseCode,
                responseParams = responseParams,
                data = dataStream.toByteArray(),
            )
        }
    }

    /**
     * Streams a large PTP OBJECT (JPEG, RAW .CR3, or MP4/MOV video) directly into [outputStream]
     * without buffering the entire file in Java heap. Eliminates OOM crashes and arbitrary size caps.
     */
    suspend fun transactStreamTo(
        opCode: Int,
        params: IntArray,
        outputStream: java.io.OutputStream,
        expectedBytes: Long = 0L,
        maxBytes: Long = 500L * 1024L * 1024L,
        chunkTimeoutMs: Int = 10000,
        onProgress: (percent: Int) -> Unit = {},
    ): PtpProtocol.PtpTransactionResult = ioMutex.withLock {
        withContext(Dispatchers.IO) {
            val conn = connection ?: return@withContext PtpProtocol.PtpTransactionResult(
                CanonEosConstants.RC_SESSION_NOT_OPEN
            )
            val epOut = endpointOut ?: return@withContext PtpProtocol.PtpTransactionResult(
                CanonEosConstants.RC_GENERAL_ERROR
            )
            val epIn = endpointIn ?: return@withContext PtpProtocol.PtpTransactionResult(
                CanonEosConstants.RC_GENERAL_ERROR
            )

            // Larger 32KB chunk buffer improves USB 2.0 Hi-Speed throughput for RAW/MP4 transfers
            val readBuf = ByteArray(maxOf(epIn.maxPacketSize, 32768))
            if (needsResync) {
                drainStalePackets(conn, epIn, readBuf)
                needsResync = false
            }

            val txId = transactionCounter.getAndIncrement()
            val cmdPacket = PtpProtocol.encodeCommand(opCode, txId, params)
            val cmdSent = conn.bulkTransfer(epOut, cmdPacket, cmdPacket.size, chunkTimeoutMs)
            if (cmdSent < 0) {
                needsResync = true
                return@withContext PtpProtocol.PtpTransactionResult(CanonEosConstants.RC_GENERAL_ERROR)
            }

            var responseCode = CanonEosConstants.RC_GENERAL_ERROR
            var responseParams = intArrayOf()
            var gotResponse = false
            var reads = 0
            var zlpSkips = 0
            var totalWritten = 0L
            var lastReportedPct = -1

            while (reads < 8) {
                val received = conn.bulkTransfer(epIn, readBuf, readBuf.size, chunkTimeoutMs)
                if (received == 0) {
                    zlpSkips++
                    if (zlpSkips > 5) {
                        needsResync = true
                        break
                    }
                    continue
                }
                if (received < 0) {
                    needsResync = true
                    break
                }
                reads++
                if (received < CanonEosConstants.PTP_HEADER_SIZE) {
                    needsResync = true
                    break
                }
                val header = PtpProtocol.decodeHeader(readBuf, received)
                if (header == null) {
                    needsResync = true
                    break
                }

                when (header.type) {
                    CanonEosConstants.CONTAINER_DATA -> {
                        val containerLenU32 = header.length.toLong() and 0xFFFFFFFFL
                        val dataLenU32 = (containerLenU32 - CanonEosConstants.PTP_HEADER_SIZE.toLong()).coerceAtLeast(0L)
                        if (dataLenU32 > maxBytes) {
                            onLog("Aborted oversized PTP object: $dataLenU32 bytes")
                            needsResync = true
                            return@withContext PtpProtocol.PtpTransactionResult(CanonEosConstants.RC_GENERAL_ERROR)
                        }
                        val denominator = if (dataLenU32 > 0L) dataLenU32 else expectedBytes.coerceAtLeast(1L)
                        val firstPayloadLen = minOf(
                            header.payload.size.toLong(),
                            dataLenU32,
                        ).toInt()
                        if (firstPayloadLen > 0) {
                            outputStream.write(header.payload, 0, firstPayloadLen)
                            totalWritten += firstPayloadLen
                        }
                        var remaining = (dataLenU32 - firstPayloadLen.toLong()).coerceAtLeast(0L)
                        var zeroRetries = 0

                        while (remaining > 0L) {
                            val toRead = minOf(readBuf.size.toLong(), remaining).toInt()
                            val n = conn.bulkTransfer(epIn, readBuf, toRead, chunkTimeoutMs)
                            if (n == 0) {
                                zeroRetries++
                                if (zeroRetries > 10) {
                                    needsResync = true
                                    return@withContext PtpProtocol.PtpTransactionResult(CanonEosConstants.RC_GENERAL_ERROR)
                                }
                                continue
                            }
                            if (n < 0) {
                                needsResync = true
                                return@withContext PtpProtocol.PtpTransactionResult(CanonEosConstants.RC_GENERAL_ERROR)
                            }
                            zeroRetries = 0
                            outputStream.write(readBuf, 0, n)
                            totalWritten += n
                            remaining -= n
                            val pct = ((totalWritten * 100L) / denominator).toInt().coerceIn(0, 100)
                            if (pct != lastReportedPct && (pct - lastReportedPct >= 3 || pct == 100)) {
                                lastReportedPct = pct
                                onProgress(pct)
                            }
                        }
                        outputStream.flush()
                    }
                    CanonEosConstants.CONTAINER_RESPONSE -> {
                        responseCode = header.code
                        responseParams = PtpProtocol.decodeResponseParams(header.payload)
                        gotResponse = true
                        break
                    }
                    CanonEosConstants.CONTAINER_EVENT -> {
                        continue
                    }
                    else -> {
                        needsResync = true
                        break
                    }
                }
            }

            if (!gotResponse) {
                needsResync = true
            }
            if (responseCode == CanonEosConstants.RC_OK && lastReportedPct < 100) {
                onProgress(100)
            }

            PtpProtocol.PtpTransactionResult(
                responseCode = responseCode,
                responseParams = responseParams,
            )
        }
    }

    private fun drainStalePackets(conn: UsbDeviceConnection, epIn: UsbEndpoint, buf: ByteArray) {
        var drained = 0
        for (i in 0 until 24) {
            val n = conn.bulkTransfer(epIn, buf, buf.size, 35)
            if (n <= 0) break
            drained += n
        }
        if (drained > 0) {
            onLog("USB pipe resynced (drained ${drained}B)")
        }
    }

    private fun bulkWriteAll(
        conn: UsbDeviceConnection,
        epOut: UsbEndpoint,
        packet: ByteArray,
        timeoutMs: Int,
    ): Boolean {
        var offset = 0
        val chunkLimit = 16384
        while (offset < packet.size) {
            val len = minOf(chunkLimit, packet.size - offset)
            val chunk = if (offset == 0 && len == packet.size) packet else packet.copyOfRange(offset, offset + len)
            val sent = conn.bulkTransfer(epOut, chunk, len, timeoutMs)
            if (sent <= 0) return false
            offset += sent
        }
        return true
    }

    private fun findPtpInterface(device: UsbDevice): UsbInterface? {
        for (i in 0 until device.interfaceCount) {
            val iface = device.getInterface(i)
            if (iface.interfaceClass == CanonEosConstants.USB_CLASS_STILL_IMAGE) {
                return iface
            }
        }
        if (device.vendorId == CanonEosConstants.CANON_VENDOR_ID && device.interfaceCount > 0) {
            return device.getInterface(0)
        }
        return null
    }
}
