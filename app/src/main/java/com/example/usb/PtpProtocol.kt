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

    /**
     * Parsed entry from Canon EOS MovieParam4 (0xD1CD) EC_EOS_AVAIL_LIST_CHANGED
     * (36 bytes / 9 uint32 words) or EC_EOS_PROP_VALUE_CHANGED (44 bytes / 11 uint32 words).
     * Verified against Canon EOS RP (FW 3-1.7.0) and libgphoto2 canon-eos-r.txt.
     */
    data class MovieParam4Entry(
        val words: IntArray,
    ) {
        val resCode: Int get() = words.getOrElse(2) { -1 }
        val fpsX100: Int get() = words.getOrElse(3) { 0 }
        val bitrateIdx: Int get() = words.getOrElse(4) { 0 }
        val compCode: Int get() = words.getOrElse(6) { 0 }
        val hdrFlag: Int get() = words.getOrElse(8) { 0 }

        /** Stable unique tag-prefixed key disjoint from legacy 0x0101..0x0305 enum codes. */
        val optionCode: Int
            get() {
                val resPart = (resCode and 0xFF) shl 16
                val fpsPart = ((fpsX100 / 10).coerceIn(0, 0xFFF)) shl 4
                val compPart = (compCode and 0x07) shl 1
                val hdrPart = hdrFlag and 0x01
                return 0x4000_0000 or resPart or fpsPart or compPart or hdrPart
            }

        val label: String
            get() {
                val res = when (resCode) {
                    0x05 -> "4K"
                    0x00 -> "1080"
                    0x01 -> "720"
                    0x06 -> "4K DCI"
                    0x07 -> "8K"
                    else -> "M$resCode"
                }
                val fps = when {
                    fpsX100 <= 0 -> ""
                    fpsX100 in 2390..2405 -> "24p"
                    fpsX100 in 2490..2510 -> "25p"
                    fpsX100 in 2990..3010 -> "30p"
                    fpsX100 in 4990..5010 -> "50p"
                    fpsX100 in 5990..6010 -> "60p"
                    fpsX100 in 9990..10010 -> "100p"
                    fpsX100 in 11980..12010 -> "120p"
                    else -> "${Math.round(fpsX100 / 100.0)}p"
                }
                val comp = when (compCode) {
                    1 -> " ALL-I"
                    4 -> " IPB-L"
                    else -> ""
                }
                val hdr = if (hdrFlag == 1) " HDR" else ""
                return "$res $fps$comp$hdr".trim()
            }

        fun matchesSignature(other: MovieParam4Entry): Boolean {
            if (words.size < 9 || other.words.size < 9) return false
            for (i in 1..8) {
                if (words[i] != other.words[i]) return false
            }
            return true
        }

        fun summaryHex(): String = words.drop(1).joinToString(",") { it.toString() }

        override fun equals(other: Any?): Boolean =
            this === other || (other is MovieParam4Entry && words.contentEquals(other.words))

        override fun hashCode(): Int = words.contentHashCode()
    }

    data class EosEventBatch(
        val propertyUpdates: List<EosPropertyUpdate>,
        val availableValues: Map<Int, List<Int>>,
        val addedObjects: List<AddedObjectEvent>,
        val afSuccess: Boolean?,
        val rawPropDumps: Map<Int, String> = emptyMap(),
        val rawAvailDumps: Map<Int, String> = emptyMap(),
        val movieParam4Current: MovieParam4Entry? = null,
        val movieParam4Tail: IntArray? = null,
        val movieParam4Options: List<MovieParam4Entry>? = null,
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
     * Encodes a variable-length payload for EOS_SetDevicePropValueEx (0x9110):
     * [uint32 totalSize = 8 + valueBytes.size][uint32 propCode][valueBytes]
     */
    fun encodeEosRawPropertyPayload(propertyCode: Int, valueBytes: ByteArray): ByteArray {
        val totalSize = 8 + valueBytes.size
        val buffer = ByteBuffer.allocate(totalSize).order(ByteOrder.LITTLE_ENDIAN)
        buffer.putInt(totalSize)
        buffer.putInt(propertyCode)
        buffer.put(valueBytes)
        return buffer.array()
    }

    /**
     * Encodes a 44-byte (0x2C) Canon EOS MovieParam4 (0xD1CD) write payload matching
     * the exact EC_EOS_PROP_VALUE_CHANGED structure emitted by EOS R / RP firmware:
     * [totalSize=52][0xD1CD][0x2C][w1..w8][tail0][tail1]
     */
    fun encodeMovieParam4Payload(
        entry: MovieParam4Entry,
        tail0: Int = 0,
        tail1: Int = 0,
    ): ByteArray {
        val valueBuf = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        valueBuf.putInt(0x2C)
        for (i in 1..8) {
            valueBuf.putInt(entry.words.getOrElse(i) { 0 })
        }
        valueBuf.putInt(tail0)
        valueBuf.putInt(tail1)
        return encodeEosRawPropertyPayload(CanonEosConstants.DPC_EOS_MOVIE_PARAM4, valueBuf.array())
    }

    /**
     * Encodes Canon EOS ImageFormat (0xD120) matching libgphoto2 ptp_pack_EOS_ImageFormat:
     * [totalSize][0xD120][n (1 or 2)][0x10, type, size, comp] x n
     */
    fun encodeEosImageFormatPayload(propertyCode: Int, value: Int): ByteArray {
        val n = if ((value and 0xFF) == 0xFF) 1 else 2
        val valueSize = 4 + 0x10 * n
        val valueBuf = ByteBuffer.allocate(valueSize).order(ByteOrder.LITTLE_ENDIAN)
        fun packSize(x: Int): Int = if (x >= 0x0D) x + 1 else x

        valueBuf.putInt(n)
        valueBuf.putInt(0x10)
        valueBuf.putInt(if ((value and 0x0800) != 0) 6 else 1)
        valueBuf.putInt(packSize((value ushr 12) and 0x0F))
        valueBuf.putInt((value ushr 8) and 0x07)
        if (n == 2) {
            valueBuf.putInt(0x10)
            valueBuf.putInt(if ((value and 0x08) != 0) 6 else 1)
            valueBuf.putInt(packSize((value ushr 4) and 0x0F))
            valueBuf.putInt(value and 0x07)
        }
        return encodeEosRawPropertyPayload(propertyCode, valueBuf.array())
    }

    /**
     * Unpacks a single Canon EOS ImageFormat (0xD120) struct matching libgphoto2
     * ptp_unpack_EOS_ImageFormat. Returns Pair(packedU16, bytesConsumed) or null.
     */
    fun unpackEosImageFormat(data: ByteArray, startOffset: Int, maxLen: Int): Pair<Int, Int>? {
        if (maxLen < 20 || startOffset + 20 > data.size) return null
        val buf = ByteBuffer.wrap(data, startOffset, maxLen).order(ByteOrder.LITTLE_ENDIAN)
        val n = buf.int
        if (n != 1 && n != 2) return null
        val needed = 4 + 16 * n
        if (maxLen < needed || startOffset + needed > data.size) return null
        val l1 = buf.int
        if (l1 != 0x10) return null
        val t1 = buf.int
        var s1 = buf.int
        var c1 = buf.int
        var t2 = 0
        var s2 = 0
        var c2 = 0
        if (n == 2) {
            val l2 = buf.int
            if (l2 != 0x10) return null
            t2 = buf.int
            s2 = buf.int
            c2 = buf.int
        }
        if (s1 >= 0x0E) s1--
        if (s2 >= 0x0E) s2--
        if (t1 == 6) c1 = c1 or 8
        if (t2 == 6) c2 = c2 or 8
        if (n == 1 || (s2 == 0 && c2 == 0 && t2 == 0)) {
            s2 = 0x0F
            c2 = 0x0F
        }
        val packed = ((s1 and 0x0F) shl 12) or ((c1 and 0x0F) shl 8) or ((s2 and 0x0F) shl 4) or (c2 and 0x0F)
        return packed to needed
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
        var movieParam4Current: MovieParam4Entry? = null
        var movieParam4Tail: IntArray? = null
        var movieParam4Options: List<MovieParam4Entry>? = null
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
                        val valueLen = recordEnd - valueStart
                        if (propCode == CanonEosConstants.DPC_EOS_IMAGE_FORMAT && valueLen >= 20) {
                            val decoded = unpackEosImageFormat(data, valueStart, valueLen)
                            if (decoded != null) {
                                props.add(EosPropertyUpdate(propCode, decoded.first))
                            }
                        } else if (propCode == CanonEosConstants.DPC_EOS_MOVIE_PARAM4 && valueLen >= 36) {
                            val wordsBuf = ByteBuffer.wrap(data, valueStart, valueLen).order(ByteOrder.LITTLE_ENDIAN)
                            val words = IntArray(9) { wordsBuf.int }
                            val entry = MovieParam4Entry(words)
                            movieParam4Current = entry
                            if (valueLen >= 44) {
                                movieParam4Tail = intArrayOf(wordsBuf.int, wordsBuf.int)
                            }
                            props.add(EosPropertyUpdate(propCode, entry.optionCode))
                        } else {
                            val value = buf.int
                            props.add(EosPropertyUpdate(propCode, value))
                        }
                        if (valueLen >= 4 && propCode in debugProps) {
                            val dumpLen = minOf(valueLen, 64)
                            val bytes = ByteArray(dumpLen)
                            buf.position(valueStart)
                            buf.get(bytes)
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
                        when {
                            propCode == CanonEosConstants.DPC_EOS_MOVIE_PARAM4 -> {
                                if (count == 0) {
                                    movieParam4Options = emptyList()
                                } else if (count in 1..64 && valueLen >= count * 36) {
                                    val entryStride = if (valueLen % count == 0 && valueLen / count >= 36) {
                                        valueLen / count
                                    } else {
                                        36
                                    }
                                    val entries = mutableListOf<MovieParam4Entry>()
                                    for (i in 0 until count) {
                                        val entryOffset = valueStart + i * entryStride
                                        if (entryOffset + 36 > recordEnd) break
                                        val eBuf = ByteBuffer.wrap(data, entryOffset, 36).order(ByteOrder.LITTLE_ENDIAN)
                                        entries.add(MovieParam4Entry(IntArray(9) { eBuf.int }))
                                    }
                                    movieParam4Options = entries
                                }
                            }
                            propCode == CanonEosConstants.DPC_EOS_IMAGE_FORMAT -> {
                                if (count == 0) {
                                    availMap[propCode] = emptyList()
                                } else if (count in 1..128) {
                                    val formats = mutableListOf<Int>()
                                    var off = valueStart
                                    var rem = valueLen
                                    var ok = true
                                    repeat(count) {
                                        val decoded = unpackEosImageFormat(data, off, rem)
                                        if (decoded == null) {
                                            ok = false
                                            return@repeat
                                        }
                                        formats.add(decoded.first)
                                        off += decoded.second
                                        rem -= decoded.second
                                    }
                                    if (ok || formats.isNotEmpty()) {
                                        availMap[propCode] = formats
                                    }
                                }
                            }
                            count == 0 -> {
                                availMap[propCode] = emptyList()
                            }
                            count in 1..256 && valueLen >= count * 4 -> {
                                val list = List(count) { buf.int }
                                availMap[propCode] = list
                            }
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
            movieParam4Current = movieParam4Current,
            movieParam4Tail = movieParam4Tail,
            movieParam4Options = movieParam4Options,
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
