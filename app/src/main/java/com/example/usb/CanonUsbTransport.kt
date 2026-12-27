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
) {
    val vidHex: String get() = "0x${vendorId.toString(16).uppercase().padStart(4, '0')}"
    val pidHex: String get() = "0x${productId.toString(16).uppercase().padStart(4, '0')}"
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
            val isRp = isCanon && device.productId == CanonEosConstants.CANON_EOS_RP_PRODUCT_ID
            DetectedUsbDevice(
                deviceName = device.deviceName,
                vendorId = device.vendorId,
                productId = device.productId,
                productName = device.productName ?: if (isRp) "Canon EOS RP" else "USB Device",
                manufacturerName = device.manufacturerName ?: if (isCanon) "Canon Inc." else "Unknown",
                hasPermission = usbManager.hasPermission(device),
                isCanon = isCanon,
                isEosRp = isRp,
                isPtpCompatible = ptp || isCanon,
                interfaceCount = device.interfaceCount,
            )
        }.sortedWith(
            compareByDescending<DetectedUsbDevice> { it.isEosRp }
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
    }

    val isOpen: Boolean
        get() = connection != null && endpointIn != null && endpointOut != null

    /**
     * Executes a single PTP USB request/optional-data-out/optional-data-in/response transaction.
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

            val txId = if (opCode == CanonEosConstants.OC_OPEN_SESSION) {
                0
            } else {
                transactionCounter.getAndIncrement()
            }

            // 1. Send command container
            val cmdPacket = PtpProtocol.encodeCommand(opCode, txId, params)
            val cmdSent = conn.bulkTransfer(epOut, cmdPacket, cmdPacket.size, timeoutMs)
            if (cmdSent < 0) {
                return@withContext PtpProtocol.PtpTransactionResult(CanonEosConstants.RC_GENERAL_ERROR)
            }

            // 2. Optional data-out phase
            if (dataOut != null) {
                val dataPacket = PtpProtocol.encodeDataContainer(opCode, txId, dataOut)
                val sent = bulkWriteAll(conn, epOut, dataPacket, timeoutMs)
                if (!sent) {
                    return@withContext PtpProtocol.PtpTransactionResult(CanonEosConstants.RC_GENERAL_ERROR)
                }
            }

            // 3. Read Data and/or Response container(s)
            val dataStream = ByteArrayOutputStream()
            var responseCode = CanonEosConstants.RC_GENERAL_ERROR
            var responseParams = intArrayOf()
            val readBuf = ByteArray(maxOf(epIn.maxPacketSize, 16384))
            var reads = 0

            while (reads < 2) {
                reads++
                val received = conn.bulkTransfer(epIn, readBuf, readBuf.size, timeoutMs)
                if (received < CanonEosConstants.PTP_HEADER_SIZE) {
                    break
                }
                val header = PtpProtocol.decodeHeader(readBuf, received) ?: break
                val remainingTotal = (header.length - received).coerceAtLeast(0)

                when (header.type) {
                    CanonEosConstants.CONTAINER_DATA -> {
                        dataStream.write(header.payload)
                        var remaining = remainingTotal
                        // Safety cap: 40 MB max single PTP transfer to prevent OOM
                        if (header.length > 40 * 1024 * 1024) {
                            onLog("Aborted oversized PTP transfer: ${header.length} bytes")
                            return@withContext PtpProtocol.PtpTransactionResult(CanonEosConstants.RC_GENERAL_ERROR)
                        }
                        while (remaining > 0) {
                            val n = conn.bulkTransfer(epIn, readBuf, minOf(readBuf.size, remaining), timeoutMs)
                            if (n <= 0) break
                            dataStream.write(readBuf, 0, n)
                            remaining -= n
                        }
                    }
                    CanonEosConstants.CONTAINER_RESPONSE -> {
                        responseCode = header.code
                        responseParams = PtpProtocol.decodeResponseParams(header.payload)
                        break
                    }
                    else -> break
                }
            }

            PtpProtocol.PtpTransactionResult(
                responseCode = responseCode,
                responseParams = responseParams,
                data = dataStream.toByteArray(),
            )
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
