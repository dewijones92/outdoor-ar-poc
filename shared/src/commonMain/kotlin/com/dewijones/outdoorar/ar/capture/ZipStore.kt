package com.dewijones.outdoorar.ar.capture

object Crc32 {
    private const val POLYNOMIAL = 0xEDB88320.toInt()

    private val table =
        IntArray(256) { index ->
            (0 until 8).fold(index) { value, _ ->
                if (value and 1 != 0) (value ushr 1) xor POLYNOMIAL else value ushr 1
            }
        }

    fun of(bytes: ByteArray): Int {
        var crc = -1
        for (byte in bytes) {
            crc = (crc ushr 8) xor table[(crc xor byte.toInt()) and 0xFF]
        }
        return crc.inv()
    }
}

data class ZipTimestamp(
    val year: Int,
    val month: Int,
    val day: Int,
    val hour: Int,
    val minute: Int,
    val second: Int,
) {
    val dosTime: Int
        get() = (hour shl 11) or (minute shl 5) or (second / 2)

    val dosDate: Int
        get() = ((year - 1980).coerceIn(0, 127) shl 9) or (month shl 5) or day
}

class ZipStoreWriter(private val timestamp: ZipTimestamp) {
    private val entries = mutableListOf<Entry>()
    private var offset = 0

    fun header(
        name: String,
        data: ByteArray,
    ): ByteArray {
        val entry =
            Entry(name = name.encodeToByteArray(), crc = Crc32.of(data), size = data.size, headerOffset = offset)
        entries += entry
        val header =
            LittleEndianBytes()
                .int(LOCAL_HEADER_SIGNATURE)
                .short(VERSION_NEEDED)
                .also { writeShared(it, entry) }
                .bytes(entry.name)
                .toByteArray()
        offset += header.size + data.size
        return header
    }

    fun ending(): ByteArray {
        val directory = LittleEndianBytes()
        entries.forEach { entry ->
            directory
                .int(CENTRAL_HEADER_SIGNATURE)
                .short(VERSION_NEEDED)
                .short(VERSION_NEEDED)
                .also { writeShared(it, entry) }
                .short(0)
                .short(0)
                .short(0)
                .int(0)
                .int(entry.headerOffset)
                .bytes(entry.name)
        }
        val directorySize = directory.size
        return directory
            .int(END_SIGNATURE)
            .short(0)
            .short(0)
            .short(entries.size)
            .short(entries.size)
            .int(directorySize)
            .int(offset)
            .short(0)
            .toByteArray()
    }

    private fun writeShared(
        out: LittleEndianBytes,
        entry: Entry,
    ) {
        out.short(UTF8_NAMES_FLAG)
            .short(STORED)
            .short(timestamp.dosTime)
            .short(timestamp.dosDate)
            .int(entry.crc)
            .int(entry.size)
            .int(entry.size)
            .short(entry.name.size)
            .short(0)
    }

    private class Entry(
        val name: ByteArray,
        val crc: Int,
        val size: Int,
        val headerOffset: Int,
    )

    private class LittleEndianBytes {
        private val bytes = ArrayList<Byte>()

        val size: Int
            get() = bytes.size

        fun short(value: Int): LittleEndianBytes = littleEndian(value, 2)

        fun int(value: Int): LittleEndianBytes = littleEndian(value, 4)

        fun bytes(values: ByteArray): LittleEndianBytes = apply { values.forEach { bytes.add(it) } }

        fun toByteArray(): ByteArray = bytes.toByteArray()

        private fun littleEndian(
            value: Int,
            count: Int,
        ): LittleEndianBytes = apply { repeat(count) { index -> bytes.add((value ushr (8 * index)).toByte()) } }
    }

    private companion object {
        const val LOCAL_HEADER_SIGNATURE = 0x04034B50
        const val CENTRAL_HEADER_SIGNATURE = 0x02014B50
        const val END_SIGNATURE = 0x06054B50
        const val VERSION_NEEDED = 20
        const val UTF8_NAMES_FLAG = 0x0800
        const val STORED = 0
    }
}
