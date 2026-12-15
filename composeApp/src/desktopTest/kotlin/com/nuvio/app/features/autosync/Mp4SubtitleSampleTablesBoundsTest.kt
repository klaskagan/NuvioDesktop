package com.nuvio.app.features.autosync

import java.io.ByteArrayOutputStream
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * NUVIO-BUG-158: a table count read from a hostile MP4 sized an array before any bounds check, so
 * a 200-byte `moov` with an edit-list count of Int.MAX_VALUE threw OutOfMemoryError, which nothing
 * catches. Every count is now checked against the bytes its box has left (a fixed-size stsz, which
 * has none per sample, against a cap far above any subtitle track), and the file is rejected (parse
 * returns null) like any other malformed box. Media3 equivalence for well-formed files stays in
 * androidHostTest's Mp4SubtitleSampleTablesTest.
 */
class Mp4SubtitleSampleTablesBoundsTest {

    @Test
    fun hugeEditListCountIsRejected() {
        for (version in listOf(0, 1)) {
            val moov = movie(trak(version = version, elst = elst(version, declaredCount = Int.MAX_VALUE, edits = 1)))
            assertNull(Mp4SubtitleSampleTables.parse(moov), "elst version $version")
        }
    }

    @Test
    fun hugeSampleSizeTableCountsAreRejected() {
        val perSample = fullBox("stsz", 0) { int(0); int(Int.MAX_VALUE); repeat(3) { int(10) } }
        val fixedSize = fullBox("stsz", 0) { int(10); int(Int.MAX_VALUE) }
        val compact = fullBox("stz2", 0) { int(8); int(Int.MAX_VALUE); bytes(byteArrayOf(10, 10, 10)) }
        for ((name, sizeBox) in listOf("stsz" to perSample, "fixed stsz" to fixedSize, "stz2" to compact)) {
            val moov = movie(trak(sizeBox = sizeBox, samplesPerChunk = Int.MAX_VALUE))
            assertNull(Mp4SubtitleSampleTables.parse(moov), name)
        }
    }

    @Test
    fun wellFormedTrackParsesAsBefore() {
        val plain = assertNotNull(Mp4SubtitleSampleTables.parse(movie(trak()))).tables.single()
        assertContentEquals(longArrayOf(0L, 1_000_000L, 2_000_000L), plain.timestampsUs)
        assertContentEquals(intArrayOf(10, 11, 12), plain.sizes)
        assertEquals(3_000_000L, plain.durationUs)

        // One edit with zero duration shifts every sample by its media time.
        val edited = assertNotNull(Mp4SubtitleSampleTables.parse(movie(trak(elst = elst(0, declaredCount = 1, edits = 1)))))
        assertContentEquals(longArrayOf(-500_000L, 500_000L, 1_500_000L), edited.tables.single().timestampsUs)
    }

    @Test
    fun sampleCountBeyondTheChunkDataKeepsTheSamplesRead() {
        // Media3 keeps the samples read so far when the chunk table ends first; so does the bound.
        val sizeBox = fullBox("stsz", 0) { int(0); int(10); repeat(3) { int(10 + it) } }
        val table = assertNotNull(Mp4SubtitleSampleTables.parse(movie(trak(sizeBox = sizeBox, samplesPerChunk = 3)))).tables.single()
        assertContentEquals(intArrayOf(10, 11, 12), table.sizes)
        assertContentEquals(longArrayOf(0L, 1_000_000L, 2_000_000L), table.timestampsUs)
    }

    /** Zero-duration edits with media time 500 (timescale 1000); [declaredCount] may lie. */
    private fun elst(version: Int, declaredCount: Int, edits: Int): ByteArray = fullBox("elst", version) {
        int(declaredCount)
        repeat(edits) {
            if (version == 1) { long(0); long(500) } else { int(0); int(500) }
            short(1); short(0)
        }
    }

    private fun movie(trak: ByteArray): ByteArray {
        val mvhd = fullBox("mvhd", 0) { int(0); int(0); int(1_000); int(0); bytes(ByteArray(80)) }
        return box("moov", mvhd + trak)
    }

    /** A tx3g track of three 1 s samples in one chunk, timescale 1000. */
    private fun trak(
        version: Int = 0,
        elst: ByteArray? = null,
        sizeBox: ByteArray = fullBox("stsz", 0) { int(0); int(3); repeat(3) { int(10 + it) } },
        samplesPerChunk: Int = 3,
    ): ByteArray {
        val tkhd = fullBox("tkhd", version) {
            if (version == 0) { int(0); int(0) } else { long(0); long(0) }
            int(1); int(0)
            if (version == 0) int(3_000) else long(3_000)
            bytes(ByteArray(60))
        }
        val mdhd = fullBox("mdhd", 0) { int(0); int(0); int(1_000); int(0); short(0x15C7); short(0) }
        val hdlr = fullBox("hdlr", 0) { int(0); int(fourCc("text")); bytes(ByteArray(12)); bytes(byteArrayOf(0)) }
        val stsd = fullBox("stsd", 0) { int(1); bytes(box("tx3g", ByteArray(16))) }
        val stts = fullBox("stts", 0) { int(1); int(3); int(1_000) }
        val stsc = fullBox("stsc", 0) { int(1); int(1); int(samplesPerChunk); int(1) }
        val stco = fullBox("stco", 0) { int(1); int(1_000) }
        val stbl = box("stbl", stsd + stts + stsc + sizeBox + stco)
        val mdia = box("mdia", mdhd + hdlr + box("minf", stbl))
        return box("trak", tkhd + (elst?.let { box("edts", it) } ?: ByteArray(0)) + mdia)
    }

    private class Writer {
        val out = ByteArrayOutputStream()
        fun int(value: Int) { repeat(4) { out.write((value ushr (24 - 8 * it)) and 0xFF) } }
        fun long(value: Long) { int((value ushr 32).toInt()); int(value.toInt()) }
        fun short(value: Int) { out.write((value ushr 8) and 0xFF); out.write(value and 0xFF) }
        fun bytes(value: ByteArray) { out.write(value) }
    }

    private fun fullBox(type: String, version: Int, body: Writer.() -> Unit): ByteArray =
        box(type, Writer().apply { int(version shl 24) }.apply(body).out.toByteArray())

    private fun box(type: String, payload: ByteArray): ByteArray =
        Writer().apply { int(payload.size + 8); int(fourCc(type)); bytes(payload) }.out.toByteArray()

    private fun fourCc(type: String): Int = type.fold(0) { acc, c -> (acc shl 8) or c.code }
}
