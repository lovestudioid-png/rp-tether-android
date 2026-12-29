package com.example.usb

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Pure Kotlin binary codec for USB Picture Transfer Protocol (PTP / ISO 15740)
 * containers, EOS event streams, live view JPEG extraction, and object info parsing.
 */
object PtpProtocol {

    data class PtpContainer(
        val length: Int,
        val type: Short,
        val code: Int,
        val transactionId: Int,
        val payload: ByteArray,
    ) {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is PtpContainer) return false
            return length == other.length &&
                type == other.type &&
                code == other.code &&
                transactionId == other.transactionId &&
                payload.contentEquals(other.payload)
        }

        override fun hashCode(): Int {
            var result = length
            result = 31 * result + type
            result = 31 * result + code
            result = 31 * result + transactionId
            result = 31 * result + payload.contentHashCode()
            return result
        }
    }

    data class PtpTransactionResult(
        val responseCode: Int,
        val responseParams: IntArray = intArrayOf(),
        val data: ByteArray = ByteArray(0),
    ) {
        val isOk: Boolean
            get() = responseCode == CanonEosConstants.RC_OK ||
                responseCode == CanonEosConstants.RC_SESSION_ALREADY_OPEN
    }

    data class EosPropertyUpdate(
        val propertyCode: Int,
        val value: Int,
    )

    data class EosEventBatch(
        val propertyUpdates: List<EosPropertyUpdate>,
        val availableValues: Map<Int, List<Int>>,
        val addedObjects: List<AddedObjectEvent>,
        val afSuccess: Boolean?,
        val rawPropDumps: Map<Int, String> = emptyMap(),
        val rawAvailDumps: Map<Int, String> = emptyMap(),
    )

    data class AddedObjectEvent(
        val handle: Int,
        val storageId: Int,
        val objectFormat: Int,
        val fileSize: Long,
        val filename: String,
    )

    data class ParsedObjectInfo(
        val storageId: Int,
        val objectFormat: Int,
        val fileSize: Long,
        val thumbSize: Int,
        val imageWidth: Int,
        val imageHeight: Int,
        val filename: String,
        val captureDate: String,
    )

    data class DeviceInfoSummary(
        val manufacturer: String,
        val model: String,
        val deviceVersion: String,
        val serialNumber: String,
        val operationsSupported: Set<Int> = emptySet(),
        val eventsSupported: Set<Int> = emptySet(),
        val devicePropertiesSupported: Set<Int> = emptySet(),
    )

    fun encodeCommand(
        opCode: Int,
        transactionId: Int,
        params: IntArray = intArrayOf(),
    ): ByteArray {
        val length = CanonEosConstants.PTP_HEADER_SIZE + params.size * 4
        val buffer = ByteBuffer.allocate(length).order(ByteOrder.LITTLE_ENDIAN)
        buffer.putInt(length)
        buffer.putShort(CanonEosConstants.CONTAINER_COMMAND)
        buffer.putShort((opCode and 0xFFFF).toShort())
        buffer.putInt(transactionId)
        for (p in params) {
            buffer.putInt(p)
        }
        return buffer.array()
    }

    fun encodeDataContainer(
        opCode: Int,
        transactionId: Int,
        payload: ByteArray,
    ): ByteArray {
        val length = CanonEosConstants.PTP_HEADER_SIZE + payload.size
        val buffer = ByteBuffer.allocate(length).order(ByteOrder.LITTLE_ENDIAN)
        buffer.putInt(length)
        buffer.putShort(CanonEosConstants.CONTAINER_DATA)
        buffer.putShort((opCode and 0xFFFF).toShort())
        buffer.putInt(transactionId)
        buffer.put(payload)
        return buffer.array()
    }

    /**
     * Encodes the payload for EOS_SetDevicePropValueEx (0x9110):
     * [uint32 totalSize=12][uint32 propCode][uint32 value]
     */
    fun encodeEosPropertyPayload(propertyCode: Int, value: Int): ByteArray {
        val buffer = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN)
        buffer.putInt(12)
        buffer.putInt(propertyCode)
        buffer.putInt(value)
        return buffer.array()
    }

    /**
     * Encodes the 28-byte payload for EOS_SetLiveAfFrame (0x915A):
     * [count=1][reserved=0][reserved=0][centerX][centerY][width][height]
     */
    fun encodeLiveAfFramePayload(
        centerX: Int,
        centerY: Int,
        width: Int = 400,
        height: Int = 400,
    ): ByteArray {
        val buffer = ByteBuffer.allocate(28).order(ByteOrder.LITTLE_ENDIAN)
        buffer.putInt(1)
        buffer.putInt(0)
        buffer.putInt(0)
        buffer.putInt(centerX.coerceAtLeast(0))
        buffer.putInt(centerY.coerceAtLeast(0))
        buffer.putInt(width.coerceAtLeast(100))
        buffer.putInt(height.coerceAtLeast(100))
        return buffer.array()
    }

    fun decodeHeader(raw: ByteArray, validLength: Int = raw.size): PtpContainer? {
        if (validLength < CanonEosConstants.PTP_HEADER_SIZE) return null
        val buffer = ByteBuffer.wrap(raw, 0, validLength).order(ByteOrder.LITTLE_ENDIAN)
        val totalLen = buffer.int
        val type = buffer.short
        val code = buffer.short.toInt() and 0xFFFF
        val txId = buffer.int
        if (totalLen < CanonEosConstants.PTP_HEADER_SIZE) return null
        val payloadAvailable = (validLength - CanonEosConstants.PTP_HEADER_SIZE).coerceAtLeast(0)
        val payload = if (payloadAvailable > 0) {
            raw.copyOfRange(
                CanonEosConstants.PTP_HEADER_SIZE,
                CanonEosConstants.PTP_HEADER_SIZE + payloadAvailable,
            )
        } else {
            ByteArray(0)
        }
        return PtpContainer(
            length = totalLen,
            type = type,
            code = code,
            transactionId = txId,
            payload = payload,
        )
    }

    fun decodeResponseParams(payload: ByteArray): IntArray {
        val count = payload.size / 4
        if (count == 0) return intArrayOf()
        val buffer = ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN)
        return IntArray(count) { buffer.int }
    }

    fun decodeUint32Array(payload: ByteArray): IntArray {
        if (payload.size < 4) return intArrayOf()
        val buffer = ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN)
        val count = buffer.int
        val maxPossible = (payload.size - 4) / 4
        if (count <= 0 || count > maxPossible) return intArrayOf()
        return IntArray(count) { buffer.int }
    }

    fun parseDeviceInfo(data: ByteArray): DeviceInfoSummary? {
        if (data.size < 16) return null
        return try {
            val buf = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
            buf.short // standardVersion
            buf.int // vendorExtensionId
            buf.short // vendorExtensionVersion
            readPtpString(buf) // vendorExtensionDesc
            buf.short // functionalMode
            val opsSupported = readUint16Set(buf)
            val eventsSupported = readUint16Set(buf)
            val devicePropsSupported = readUint16Set(buf)
            skipUint16Array(buf) // captureFormats
            skipUint16Array(buf) // imageFormats
            val manufacturer = readPtpString(buf)
            val model = readPtpString(buf)
            val deviceVersion = readPtpString(buf)
            val serial = readPtpString(buf)
            DeviceInfoSummary(
                manufacturer = manufacturer,
                model = model,
                deviceVersion = deviceVersion,
                serialNumber = serial,
                operationsSupported = opsSupported,
                eventsSupported = eventsSupported,
                devicePropertiesSupported = devicePropsSupported,
            )
        } catch (_: Exception) {
            null
        }
    }

    fun parseObjectInfo(data: ByteArray): ParsedObjectInfo? {
        if (data.size < 52) return null
        return try {
            val buf = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
            val storageId = buf.int
            val objectFormat = buf.short.toInt() and 0xFFFF
            buf.short // protectionStatus
            val compressedSize = buf.int.toLong() and 0xFFFFFFFFL
            buf.short // thumbFormat
            val thumbSize = buf.int
            buf.int // thumbPixWidth
            buf.int // thumbPixHeight
            val imgWidth = buf.int
            val imgHeight = buf.int
            buf.int // imgBitDepth
            buf.int // parentObject
            buf.short // associationType
            buf.int // associationDesc
            buf.int // sequenceNumber
            val filename = readPtpString(buf)
            val captureDate = readPtpString(buf)
            ParsedObjectInfo(
                storageId = storageId,
                objectFormat = objectFormat,
                fileSize = compressedSize,
                thumbSize = thumbSize,
                imageWidth = imgWidth,
                imageHeight = imgHeight,
                filename = filename,
                captureDate = captureDate,
            )
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Parses the sequence of length-prefixed Canon EOS event records returned by
     * OC_EOS_GET_EVENT (0x9116).
     */
    fun parseEosEvents(data: ByteArray): EosEventBatch {
        val props = mutableListOf<EosPropertyUpdate>()
        val availMap = mutableMapOf<Int, List<Int>>()
        val added = mutableListOf<AddedObjectEvent>()
        val rawDumps = mutableMapOf<Int, String>()
        val rawAvailDumps = mutableMapOf<Int, String>()
        var afResult: Boolean? = null

        val debugProps = setOf(
            CanonEosConstants.DPC_EOS_IMAGE_FORMAT,
            CanonEosConstants.DPC_EOS_MOV_SIZE,
            CanonEosConstants.DPC_EOS_MOVIE_PARAM,
            CanonEosConstants.DPC_EOS_MOVIE_PARAM2,
            CanonEosConstants.DPC_EOS_MOVIE_PARAM3,
            CanonEosConstants.DPC_EOS_MOVIE_PARAM4,
        )

        val buf = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
        while (buf.remaining() >= 8) {
            val recordStart = buf.position()
            val recordSize = buf.int
            val eventCode = buf.int
            if (recordSize < 8 || recordStart + recordSize > data.size) break
            val recordEnd = recordStart + recordSize

            when (eventCode) {
                CanonEosConstants.EC_EOS_PROP_VALUE_CHANGED -> {
                    if (recordEnd - buf.position() >= 8) {
                        val propCode = buf.int
                        val valueStart = buf.position()
                        val value = buf.int
                        props.add(EosPropertyUpdate(propCode, value))
                        val valueLen = recordEnd - valueStart
                        if (valueLen >= 4 && propCode in debugProps) {
                            val dumpLen = minOf(valueLen, 64)
                            val bytes = ByteArray(dumpLen)
                            val savedPos = buf.position()
                            buf.position(valueStart)
                            buf.get(bytes)
                            buf.position(savedPos)
                            val hex = bytes.joinToString(" ") { "%02X".format(it) }
                            val truncated = if (valueLen > dumpLen) " ..." else ""
                            rawDumps[propCode] = "sz=$recordSize len=$valueLen [$hex$truncated]"
                        }
                    }
                }
                CanonEosConstants.EC_EOS_AVAIL_LIST_CHANGED -> {
                    if (recordEnd - buf.position() >= 12) {
                        val propCode = buf.int
                        val dataType = buf.int
                        val count = buf.int
                        val valueStart = buf.position()
                        val valueLen = (recordEnd - valueStart).coerceAtLeast(0)
                        if (propCode in debugProps) {
                            val dumpLen = minOf(valueLen, 64)
                            val bytes = ByteArray(dumpLen)
                            val savedPos = buf.position()
                            buf.position(valueStart)
                            buf.get(bytes)
                            buf.position(savedPos)
                            val hex = bytes.joinToString(" ") { "%02X".format(it) }
                            val truncated = if (valueLen > dumpLen) " ..." else ""
                            rawAvailDumps[propCode] =
                                "sz=$recordSize type=0x${dataType.toString(16)} cnt=$count len=$valueLen [$hex$truncated]"
                        }
                        if (count == 0) {
                            availMap[propCode] = emptyList()
                        } else if (count in 1..256 && valueLen >= count * 4) {
                            val list = List(count) { buf.int }
                            availMap[propCode] = list
                        }
                    }
                }
                CanonEosConstants.EC_EOS_OBJECT_ADDED_EX -> {
                    if (recordEnd - buf.position() >= 28) {
                        val handle = buf.int
                        val storageId = buf.int
                        val format = buf.short.toInt() and 0xFFFF
                        buf.short // unknown
                        buf.int // unknown
                        val size = buf.int.toLong() and 0xFFFFFFFFL
                        buf.int // unknown
                        val nameBytesLen = (recordEnd - buf.position()).coerceAtLeast(0)
                        val nameBytes = ByteArray(nameBytesLen)
                        buf.get(nameBytes)
                        val name = nameBytes
                            .takeWhile { it != 0.toByte() }
                            .toByteArray()
                            .toString(Charsets.US_ASCII)
                            .ifBlank { "IMG_${handle and 0xFFFF}.JPG" }
                        added.add(AddedObjectEvent(handle, storageId, format, size, name))
                    }
                }
                CanonEosConstants.EC_EOS_AF_RESULT -> {
                    if (recordEnd - buf.position() >= 4) {
                        afResult = buf.int == 0x01
                    }
                }
            }
            buf.position(recordEnd)
        }

        return EosEventBatch(
            propertyUpdates = props,
            availableValues = availMap,
            addedObjects = added,
            afSuccess = afResult,
            rawPropDumps = rawDumps,
            rawAvailDumps = rawAvailDumps,
        )
    }

    /**
     * Extracts the JPEG frame bytes from an OC_EOS_GET_VIEWFINDER_DATA (0x9153) payload.
     * Supports both structured Canon EVF chunk records (type == 1) and direct JPEG SOI/EOI markers.
     */
    fun extractLiveViewJpeg(data: ByteArray): ByteArray? {
        if (data.size < 16) return null

        // First attempt Canon EVF chunk table parsing: [uint32 size][uint32 type]...
        val buf = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
        var offset = 0
        while (offset + 8 <= data.size) {
            buf.position(offset)
            val chunkSize = buf.int
            val chunkType = buf.int
            if (chunkSize >= 8 && offset + chunkSize <= data.size) {
                if (chunkType == 1 && chunkSize > 12) {
                    val start = offset + 8
                    val end = offset + chunkSize
                    if (data[start] == 0xFF.toByte() && data[start + 1] == 0xD8.toByte()) {
                        return data.copyOfRange(start, end)
                    }
                }
                offset += chunkSize
            } else {
                break
            }
        }

        // Fallback: scan for JPEG SOI (FF D8) and trailing EOI (FF D9)
        var soi = -1
        for (i in 0 until data.size - 1) {
            if (data[i] == 0xFF.toByte() && data[i + 1] == 0xD8.toByte()) {
                soi = i
                break
            }
        }
        if (soi == -1) return null

        var eoi = -1
        for (i in data.size - 2 downTo soi + 2) {
            if (data[i] == 0xFF.toByte() && data[i + 1] == 0xD9.toByte()) {
                eoi = i + 2
                break
            }
        }
        return if (eoi > soi) data.copyOfRange(soi, eoi) else null
    }

    /** Returns the offset of the first JPEG SOI marker (FF D8), or -1 if absent. */
    fun findJpegStart(data: ByteArray): Int {
        for (i in 0 until data.size - 1) {
            if (data[i] == 0xFF.toByte() && data[i + 1] == 0xD8.toByte()) {
                return i
            }
        }
        return -1
    }

    private fun readPtpString(buf: ByteBuffer): String {
        if (buf.remaining() < 1) return ""
        val numChars = buf.get().toInt() and 0xFF
        if (numChars == 0) return ""
        val bytesNeeded = numChars * 2
        if (buf.remaining() < bytesNeeded) return ""
        val sb = StringBuilder(numChars)
        for (i in 0 until numChars) {
            val ch = buf.short.toInt() and 0xFFFF
            if (ch != 0) sb.append(ch.toChar())
        }
        return sb.toString()
    }

    private fun readUint16Set(buf: ByteBuffer): Set<Int> {
        if (buf.remaining() < 4) return emptySet()
        val count = buf.int
        if (count <= 0 || count > 2048 || buf.remaining() < count * 2) return emptySet()
        val out = HashSet<Int>(count)
        repeat(count) {
            out.add(buf.short.toInt() and 0xFFFF)
        }
        return out
    }

    private fun skipUint16Array(buf: ByteBuffer) {
        if (buf.remaining() < 4) return
        val count = buf.int
        val skipBytes = count * 2
        if (count >= 0 && buf.remaining() >= skipBytes) {
            buf.position(buf.position() + skipBytes)
        }
    }
}
