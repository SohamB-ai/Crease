package com.crease.reader.engine.archive

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.EOFException
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import java.nio.charset.Charset
import java.util.zip.Inflater
import java.util.zip.InflaterInputStream
import java.util.zip.ZipInputStream
import kotlin.math.min

/**
 * Lightweight ZIP entry metadata parsed from the ZIP Central Directory.
 */
data class ZipEntryMeta(
    val name: String,
    val compressionMethod: Int,
    val compressedSize: Long,
    val uncompressedSize: Long,
    val localHeaderOffset: Long,
    val flags: Int
) {
    val isDirectory: Boolean
        get() = name.endsWith("/")
}

/**
 * Random-access ZIP reader operating directly over a seekable [FileChannel] (such as a SAF
 * [android.os.ParcelFileDescriptor]) without extracting archive contents to disk.
 *
 * Also supports falling back to sequential [ZipInputStream] when a virtual SAF provider exposes
 * a non-seekable pipe descriptor.
 */
class ZipArchiveReader private constructor(
    private val channel: FileChannel?,
    private val closeables: List<Closeable>,
    val entries: List<ZipEntryMeta>,
    private val streamFactory: (() -> InputStream?)?
) : Closeable {

    private val entryByName: Map<String, ZipEntryMeta> = entries.associateBy { it.name }

    fun findEntry(name: String): ZipEntryMeta? =
        entryByName[name] ?: entries.firstOrNull { it.name.equals(name, ignoreCase = true) }

    /**
     * Opens an uncompressed stream for [entry]. Caller must close the returned [InputStream].
     */
    fun openEntryStream(entry: ZipEntryMeta): InputStream {
        val activeChannel = channel
        if (activeChannel != null && entry.localHeaderOffset >= 0L) {
            return openChannelEntryStream(activeChannel, entry)
        }
        val stream = streamFactory?.invoke()
            ?: throw IOException("ZIP archive stream is unavailable for entry ${entry.name}")
        return readEntryFromSequentialZip(stream, entry.name)
    }

    /**
     * Reads the full entry bytes into memory (intended for small XML/OPF/HTML metadata files).
     */
    fun readEntryBytes(entry: ZipEntryMeta, maxBytes: Int = DEFAULT_MAX_TEXT_ENTRY_BYTES): ByteArray {
        openEntryStream(entry).use { input ->
            val buffer = ByteArrayOutputStream(
                entry.uncompressedSize.coerceIn(256L, maxBytes.toLong()).toInt()
            )
            val chunk = ByteArray(8192)
            var total = 0
            while (true) {
                val read = input.read(chunk)
                if (read <= 0) break
                total += read
                if (total > maxBytes) {
                    throw IOException("Entry ${entry.name} exceeds max text limit ($maxBytes bytes)")
                }
                buffer.write(chunk, 0, read)
            }
            return buffer.toByteArray()
        }
    }

    override fun close() {
        closeables.forEach { closeable ->
            runCatching { closeable.close() }
        }
    }

    private fun openChannelEntryStream(activeChannel: FileChannel, entry: ZipEntryMeta): InputStream {
        val header = ByteArray(LOCAL_FILE_HEADER_SIZE)
        readExactAt(activeChannel, entry.localHeaderOffset, header, 0, LOCAL_FILE_HEADER_SIZE)
        val bb = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
        val signature = bb.int
        if (signature != LOCAL_FILE_HEADER_SIG) {
            throw IOException("Corrupt ZIP local header for ${entry.name}")
        }
        val nameLen = bb.getShort(26).toInt() and 0xFFFF
        val extraLen = bb.getShort(28).toInt() and 0xFFFF
        val dataOffset = entry.localHeaderOffset + LOCAL_FILE_HEADER_SIZE + nameLen + extraLen
        val sliceStream = BoundedChannelInputStream(
            channel = activeChannel,
            startOffset = dataOffset,
            length = entry.compressedSize.coerceAtLeast(0L)
        )
        return when (entry.compressionMethod) {
            METHOD_STORED -> sliceStream
            METHOD_DEFLATED -> OwnedInflaterInputStream(sliceStream, Inflater(true), 8192)
            else -> throw IOException("Unsupported ZIP compression method ${entry.compressionMethod} for ${entry.name}")
        }
    }

    private fun readEntryFromSequentialZip(rawStream: InputStream, targetName: String): InputStream {
        ZipInputStream(rawStream).use { zis ->
            while (true) {
                val next = zis.nextEntry ?: break
                if (next.name == targetName || next.name.equals(targetName, ignoreCase = true)) {
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(8192)
                    while (true) {
                        val read = zis.read(buf)
                        if (read <= 0) break
                        out.write(buf, 0, read)
                    }
                    return ByteArrayInputStream(out.toByteArray())
                }
            }
        }
        throw IOException("ZIP entry not found in stream: $targetName")
    }

    private class BoundedChannelInputStream(
        private val channel: FileChannel,
        private val startOffset: Long,
        private val length: Long
    ) : InputStream() {
        private var position: Long = 0L

        override fun read(): Int {
            val single = ByteArray(1)
            val count = read(single, 0, 1)
            return if (count <= 0) -1 else single[0].toInt() and 0xFF
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            val remaining = length - position
            if (remaining <= 0L) return -1
            val toRead = min(len.toLong(), remaining).toInt()
            val buf = ByteBuffer.wrap(b, off, toRead)
            var totalRead = 0
            while (totalRead < toRead) {
                val read = channel.read(buf, startOffset + position + totalRead)
                if (read < 0) break
                totalRead += read
            }
            if (totalRead <= 0) return -1
            position += totalRead
            return totalRead
        }
    }

    companion object {
        private const val EOCD_SIG = 0x06054b50
        private const val CENTRAL_FILE_HEADER_SIG = 0x02014b50
        private const val LOCAL_FILE_HEADER_SIG = 0x04034b50
        private const val ZIP64_EOCD_LOCATOR_SIG = 0x07064b50
        private const val ZIP64_EOCD_SIG = 0x06064b50

        private const val EOCD_MIN_SIZE = 22
        private const val CENTRAL_HEADER_FIXED_SIZE = 46
        private const val LOCAL_FILE_HEADER_SIZE = 30
        private const val MAX_EOCD_SEARCH = 65535 + EOCD_MIN_SIZE

        private const val FLAG_UTF8 = 1 shl 11
        private const val METHOD_STORED = 0
        private const val METHOD_DEFLATED = 8
        private const val DEFAULT_MAX_TEXT_ENTRY_BYTES = 16 * 1024 * 1024

        fun open(file: File): ZipArchiveReader {
            val fis = FileInputStream(file)
            return try {
                openSeekableChannel(fis.channel, listOf(fis, fis.channel), null)
            } catch (t: Throwable) {
                runCatching { fis.close() }
                throw t
            }
        }

        fun open(
            fileChannel: FileChannel,
            ownedCloseables: List<Closeable>,
            streamFallback: (() -> InputStream?)? = null
        ): ZipArchiveReader {
            return try {
                openSeekableChannel(fileChannel, ownedCloseables, streamFallback)
            } catch (seekError: Throwable) {
                if (streamFallback != null) {
                    try {
                        val entries = scanSequentialEntries(streamFallback)
                        ZipArchiveReader(
                            channel = null,
                            closeables = emptyList(),
                            entries = entries,
                            streamFactory = streamFallback
                        )
                    } finally {
                        ownedCloseables.forEach { runCatching { it.close() } }
                    }
                } else {
                    ownedCloseables.forEach { runCatching { it.close() } }
                    throw seekError
                }
            }
        }

        private fun openSeekableChannel(
            channel: FileChannel,
            closeables: List<Closeable>,
            streamFallback: (() -> InputStream?)?
        ): ZipArchiveReader {
            val fileSize = channel.size()
            if (fileSize < EOCD_MIN_SIZE) {
                throw IOException("File is too small to be a valid ZIP archive ($fileSize bytes)")
            }

            val searchSize = min(fileSize, MAX_EOCD_SEARCH.toLong()).toInt()
            val tailStart = fileSize - searchSize
            val tail = ByteArray(searchSize)
            readExactAt(channel, tailStart, tail, 0, searchSize)

            val eocdLocalOffset = findEocdOffset(tail)
            if (eocdLocalOffset < 0) {
                throw IOException("ZIP End of Central Directory record not found")
            }

            val eocdBuf = ByteBuffer.wrap(tail, eocdLocalOffset, searchSize - eocdLocalOffset)
                .order(ByteOrder.LITTLE_ENDIAN)
            eocdBuf.int // signature
            eocdBuf.short // disk number
            eocdBuf.short // start disk
            eocdBuf.short // entries on disk
            var totalEntries = eocdBuf.short.toInt() and 0xFFFF
            var cdSize = eocdBuf.int.toLong() and 0xFFFFFFFFL
            var cdOffset = eocdBuf.int.toLong() and 0xFFFFFFFFL

            // Check ZIP64 locator immediately preceding EOCD if 32-bit fields are saturated
            val eocdAbsOffset = tailStart + eocdLocalOffset
            if ((totalEntries == 0xFFFF || cdSize == 0xFFFFFFFFL || cdOffset == 0xFFFFFFFFL) &&
                eocdAbsOffset >= 20L
            ) {
                val locator = ByteArray(20)
                readExactAt(channel, eocdAbsOffset - 20L, locator, 0, 20)
                val locBuf = ByteBuffer.wrap(locator).order(ByteOrder.LITTLE_ENDIAN)
                if (locBuf.int == ZIP64_EOCD_LOCATOR_SIG) {
                    locBuf.int // disk with zip64 eocd
                    val zip64Offset = locBuf.long
                    val zip64Header = ByteArray(56)
                    readExactAt(channel, zip64Offset, zip64Header, 0, 56)
                    val z64 = ByteBuffer.wrap(zip64Header).order(ByteOrder.LITTLE_ENDIAN)
                    if (z64.int == ZIP64_EOCD_SIG) {
                        z64.long // record size
                        z64.short // version made
                        z64.short // version needed
                        z64.int // disk num
                        z64.int // start disk
                        z64.long // entries on disk
                        totalEntries = z64.long.toInt()
                        cdSize = z64.long
                        cdOffset = z64.long
                    }
                }
            }

            if (cdOffset < 0 || cdSize < 0 || cdOffset + cdSize > fileSize) {
                throw IOException("Corrupt ZIP Central Directory bounds")
            }

            val cdBytes = ByteArray(cdSize.toInt())
            readExactAt(channel, cdOffset, cdBytes, 0, cdBytes.size)
            val entries = parseCentralDirectory(cdBytes, totalEntries)
            return ZipArchiveReader(
                channel = channel,
                closeables = closeables,
                entries = entries,
                streamFactory = streamFallback
            )
        }

        private fun findEocdOffset(tail: ByteArray): Int {
            for (i in tail.size - EOCD_MIN_SIZE downTo 0) {
                if (tail[i] == 0x50.toByte() &&
                    tail[i + 1] == 0x4b.toByte() &&
                    tail[i + 2] == 0x05.toByte() &&
                    tail[i + 3] == 0x06.toByte()
                ) {
                    val commentLen = ((tail[i + 21].toInt() and 0xFF) shl 8) or (tail[i + 20].toInt() and 0xFF)
                    if (i + EOCD_MIN_SIZE + commentLen == tail.size) {
                        return i
                    }
                }
            }
            return -1
        }

        private fun parseCentralDirectory(cdBytes: ByteArray, expectedCount: Int): List<ZipEntryMeta> {
            val bb = ByteBuffer.wrap(cdBytes).order(ByteOrder.LITTLE_ENDIAN)
            val entries = ArrayList<ZipEntryMeta>(expectedCount.coerceIn(16, 4096))
            while (bb.remaining() >= CENTRAL_HEADER_FIXED_SIZE) {
                val sig = bb.int
                if (sig != CENTRAL_FILE_HEADER_SIG) break
                bb.short // version made by
                bb.short // version needed
                val flags = bb.short.toInt() and 0xFFFF
                val method = bb.short.toInt() and 0xFFFF
                bb.short // mod time
                bb.short // mod date
                bb.int // crc32
                var compressedSize = bb.int.toLong() and 0xFFFFFFFFL
                var uncompressedSize = bb.int.toLong() and 0xFFFFFFFFL
                val nameLen = bb.short.toInt() and 0xFFFF
                val extraLen = bb.short.toInt() and 0xFFFF
                val commentLen = bb.short.toInt() and 0xFFFF
                bb.short // disk number start
                bb.short // internal file attrs
                bb.int // external file attrs
                var localHeaderOffset = bb.int.toLong() and 0xFFFFFFFFL

                if (bb.remaining() < nameLen + extraLen + commentLen) break
                val nameBytes = ByteArray(nameLen)
                bb.get(nameBytes)
                val charset = if ((flags and FLAG_UTF8) != 0) Charsets.UTF_8 else Charset.forName("Cp437")
                val name = String(nameBytes, charset)

                val extraBytes = ByteArray(extraLen)
                bb.get(extraBytes)
                if (uncompressedSize == 0xFFFFFFFFL ||
                    compressedSize == 0xFFFFFFFFL ||
                    localHeaderOffset == 0xFFFFFFFFL
                ) {
                    val eb = ByteBuffer.wrap(extraBytes).order(ByteOrder.LITTLE_ENDIAN)
                    while (eb.remaining() >= 4) {
                        val headerId = eb.short.toInt() and 0xFFFF
                        val dataSize = eb.short.toInt() and 0xFFFF
                        if (eb.remaining() < dataSize) break
                        if (headerId == 0x0001) {
                            if (uncompressedSize == 0xFFFFFFFFL && eb.remaining() >= 8) {
                                uncompressedSize = eb.long
                            }
                            if (compressedSize == 0xFFFFFFFFL && eb.remaining() >= 8) {
                                compressedSize = eb.long
                            }
                            if (localHeaderOffset == 0xFFFFFFFFL && eb.remaining() >= 8) {
                                localHeaderOffset = eb.long
                            }
                            break
                        } else {
                            eb.position(eb.position() + dataSize)
                        }
                    }
                }

                bb.position(bb.position() + commentLen)
                entries.add(
                    ZipEntryMeta(
                        name = name,
                        compressionMethod = method,
                        compressedSize = compressedSize,
                        uncompressedSize = uncompressedSize,
                        localHeaderOffset = localHeaderOffset,
                        flags = flags
                    )
                )
            }
            return entries
        }

        private fun scanSequentialEntries(streamFactory: () -> InputStream?): List<ZipEntryMeta> {
            val stream = streamFactory() ?: throw IOException("Unable to open ZIP input stream")
            val entries = mutableListOf<ZipEntryMeta>()
            ZipInputStream(stream).use { zis ->
                while (true) {
                    val next = zis.nextEntry ?: break
                    entries.add(
                        ZipEntryMeta(
                            name = next.name,
                            compressionMethod = next.method,
                            compressedSize = next.compressedSize,
                            uncompressedSize = next.size,
                            localHeaderOffset = -1L,
                            flags = 0
                        )
                    )
                }
            }
            return entries
        }

        private fun readExactAt(
            channel: FileChannel,
            offset: Long,
            dest: ByteArray,
            destOffset: Int,
            length: Int
        ) {
            val buf = ByteBuffer.wrap(dest, destOffset, length)
            var readTotal = 0
            while (readTotal < length) {
                val read = channel.read(buf, offset + readTotal)
                if (read < 0) {
                    throw EOFException("Unexpected EOF while reading ZIP at offset $offset")
                }
                readTotal += read
            }
        }
    }

    internal class OwnedInflaterInputStream(
        input: InputStream,
        private val ownedInflater: Inflater,
        bufferSize: Int = 8192
    ) : InflaterInputStream(input, ownedInflater, bufferSize) {
        private var isStreamClosed = false

        override fun close() {
            if (isStreamClosed) return
            isStreamClosed = true
            try {
                super.close()
            } finally {
                ownedInflater.end()
            }
        }
    }
}
