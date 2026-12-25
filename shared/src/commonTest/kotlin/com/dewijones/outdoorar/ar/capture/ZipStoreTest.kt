package com.dewijones.outdoorar.ar.capture

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ZipStoreTest {
    @Test
    fun theChecksumMatchesTheStandardCheckValue() {
        assertEquals("cbf43926", hex(Crc32.of("123456789".encodeToByteArray())))
        assertEquals(0, Crc32.of(ByteArray(0)))
    }

    @Test
    fun oneStoredFileMatchesTheKnownBytes() {
        val data = "hi\n".encodeToByteArray()
        val writer = ZipStoreWriter(ZipTimestamp(2026, 12, 25, 10, 30, 8))

        val header = writer.header("a.txt", data)
        val ending = writer.ending()

        val checksum = littleEndianHex(Crc32.of(data))
        val shared = "0008" + "0000" + "c453" + "995d" + checksum + "03000000" + "03000000" + "0500" + "0000"
        val name = "612e747874"
        assertEquals("504b0304" + "1400" + shared + name, hexOf(header))
        assertEquals(
            "504b0102" + "1400" + "1400" + shared + "0000" + "0000" + "0000" + "00000000" + "00000000" + name +
                "504b0506" + "0000" + "0000" + "0100" + "0100" + "33000000" + "26000000" + "0000",
            hexOf(ending),
        )
    }

    @Test
    fun theSecondFileStartsWhereTheFirstOneEnds() {
        val writer = ZipStoreWriter(ZipTimestamp(2026, 1, 1, 0, 0, 0))
        val firstHeader = writer.header("one", ByteArray(100))
        writer.header("two", ByteArray(7))

        val ending = hexOf(writer.ending())

        val secondOffset = littleEndianHex(firstHeader.size + 100)
        assertTrue(ending.contains(secondOffset + "74776f"), ending)
    }

    private fun hexOf(bytes: ByteArray): String =
        bytes.joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }

    private fun hex(value: Int): String = value.toUInt().toString(16).padStart(8, '0')

    private fun littleEndianHex(value: Int): String = hex(value).chunked(2).reversed().joinToString("")
}
