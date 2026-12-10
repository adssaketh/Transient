package com.demonlab.lune.tools

import java.io.File
import java.io.RandomAccessFile

/**
 * Reads a file's own header (a few bytes, no tags, no cover picture) to find what the file really is and how long it is.
 * MediaStore trusts the file extension and the length field of the header; files with a wrong extension or a damaged
 * or streamed WAV header then show the wrong type, length and bit rate.
 */
object AudioHeaderProbe {
    class Result(
        val format: String?,        // "WAV", "FLAC", "MP3", "OGG", "AAC", "WV", "DSD" or null when not recognised
        val durationMs: Long?,      // only for WAV and FLAC, where the header states it exactly
        val sampleRate: Int?,
<<<<<<< ours
        val bitDepth: Int?
=======
        val bitDepth: Int?,
        val bitrate: Int? = null     // exact PCM bit rate for WAV and AIFF
>>>>>>> theirs
    )

    fun probe(file: File): Result? = try {
        RandomAccessFile(file, "r").use { raf ->
            val head = ByteArray(12)
            if (raf.read(head) < 12) return null
            fun tag(o: Int, s: String) = String(head, o, s.length, Charsets.ISO_8859_1) == s
            when {
                (tag(0, "RIFF") || tag(0, "RF64")) && tag(8, "WAVE") -> probeWav(raf, file.length())
                tag(0, "fLaC") -> probeFlac(raf)
<<<<<<< ours
=======
                tag(0, "FORM") && (tag(8, "AIFF") || tag(8, "AIFC")) -> probeAiff(raf, file.length())
>>>>>>> theirs
                tag(0, "OggS") -> Result("OGG", null, null, null)
                tag(0, "wvpk") -> Result("WV", null, null, null)
                tag(0, "DSD ") -> Result("DSD", null, null, null)
                tag(4, "ftyp") -> Result("AAC", null, null, null)
                tag(0, "ID3") || ((head[0].toInt() and 0xFF) == 0xFF && (head[1].toInt() and 0xE0) == 0xE0) ->
                    Result("MP3", null, null, null)
                else -> null
            }
        }
    } catch (_: Throwable) { null }

    private fun le32(b: ByteArray, o: Int): Long =
        (b[o].toLong() and 0xFF) or ((b[o + 1].toLong() and 0xFF) shl 8) or
            ((b[o + 2].toLong() and 0xFF) shl 16) or ((b[o + 3].toLong() and 0xFF) shl 24)

    private fun le16(b: ByteArray, o: Int): Int = (b[o].toInt() and 0xFF) or ((b[o + 1].toInt() and 0xFF) shl 8)

    private fun probeWav(raf: RandomAccessFile, length: Long): Result {
        var pos = 12L
        var byteRate = 0L
        var sampleRate = 0
        var bits = 0
        val hdr = ByteArray(8)
        var guard = 0
        while (pos + 8 <= length && guard++ < 64) {
            raf.seek(pos)
            if (raf.read(hdr) < 8) break
            val id = String(hdr, 0, 4, Charsets.ISO_8859_1)
            val size = le32(hdr, 4)
            if (id == "fmt ") {
                val f = ByteArray(16)
                if (raf.read(f) < 16) break
                sampleRate = le32(f, 4).toInt()
                byteRate = le32(f, 8)
                bits = le16(f, 14)
            } else if (id == "data") {
                val start = pos + 8
                val real = length - start
                // A size of 0, 0xFFFFFFFF (streamed file) or one that runs past the end of the file cannot be trusted.
<<<<<<< ours
                val dataBytes = if (size == 0L || size > real) real else size
                val ms = if (byteRate > 0) dataBytes * 1000L / byteRate else null
                return Result("WAV", ms, sampleRate.takeIf { it > 0 }, bits.takeIf { it > 0 })
=======
                var dataBytes = if (size == 0L || size > real) real else size
                // WAV sizes are 32 bit, so a file of 4 GB or more (a very long or very high-resolution recording) stores a
                // wrapped-around size. If the data chunk is declared to end well before the end of the file and nothing
                // that looks like a chunk follows it, the audio really runs to the end of the file.
                if (dataBytes < real - 1_000_000L) {
                    val next = start + dataBytes + (dataBytes and 1L)
                    val id4 = ByteArray(4)
                    raf.seek(next)
                    val looksLikeChunk = raf.read(id4) == 4 && id4.all { it in 32..126 }
                    if (real >= 0xFFFFFFFFL || !looksLikeChunk) dataBytes = real
                }
                val ms = if (byteRate > 0) dataBytes * 1000L / byteRate else null
                val br = if (byteRate > 0) (byteRate * 8).toInt() else null
                return Result("WAV", ms, sampleRate.takeIf { it > 0 }, bits.takeIf { it > 0 }, br)
>>>>>>> theirs
            }
            pos += 8 + size + (size and 1L)
        }
        return Result("WAV", null, sampleRate.takeIf { it > 0 }, bits.takeIf { it > 0 })
    }

    private fun probeFlac(raf: RandomAccessFile): Result {
        raf.seek(4)
        val h = ByteArray(4)
        if (raf.read(h) < 4) return Result("FLAC", null, null, null)
        val b = ByteArray(34)
        if (raf.read(b) < 34) return Result("FLAC", null, null, null)
        // STREAMINFO: 20 bits sample rate, 3 bits channels-1, 5 bits bits-per-sample-1, 36 bits total samples.
        val sr = ((b[10].toInt() and 0xFF) shl 12) or ((b[11].toInt() and 0xFF) shl 4) or ((b[12].toInt() and 0xFF) shr 4)
        val bps = (((b[12].toInt() and 0x01) shl 4) or ((b[13].toInt() and 0xF0) shr 4)) + 1
        val total = ((b[13].toLong() and 0x0F) shl 32) or ((b[14].toLong() and 0xFF) shl 24) or
            ((b[15].toLong() and 0xFF) shl 16) or ((b[16].toLong() and 0xFF) shl 8) or (b[17].toLong() and 0xFF)
        val ms = if (sr > 0 && total > 0) total * 1000L / sr else null
        return Result("FLAC", ms, sr.takeIf { it > 0 }, bps)
    }
<<<<<<< ours
=======

    private fun be32(b: ByteArray, o: Int): Long =
        ((b[o].toLong() and 0xFF) shl 24) or ((b[o + 1].toLong() and 0xFF) shl 16) or
            ((b[o + 2].toLong() and 0xFF) shl 8) or (b[o + 3].toLong() and 0xFF)

    /** AIFF/AIFC: the COMM chunk holds channels, frame count, bit depth and the sample rate as an 80-bit extended float. */
    private fun probeAiff(raf: RandomAccessFile, length: Long): Result {
        var pos = 12L
        val hdr = ByteArray(8)
        var guard = 0
        while (pos + 8 <= length && guard++ < 64) {
            raf.seek(pos)
            if (raf.read(hdr) < 8) break
            val id = String(hdr, 0, 4, Charsets.ISO_8859_1)
            val size = be32(hdr, 4)
            if (id == "COMM") {
                val c = ByteArray(18)
                if (raf.read(c) < 18) break
                val ch = ((c[0].toInt() and 0xFF) shl 8) or (c[1].toInt() and 0xFF)
                val frames = be32(c, 2)
                val bits = ((c[6].toInt() and 0xFF) shl 8) or (c[7].toInt() and 0xFF)
                val exp = (((c[8].toInt() and 0x7F) shl 8) or (c[9].toInt() and 0xFF)) - 16383
                val mant = (be32(c, 10) shl 32) or be32(c, 14)          // top bit set: value = mant / 2^63 * 2^exp
                val rate = (mant.toULong().toDouble() / 9.223372036854775808E18 * Math.pow(2.0, exp.toDouble())).toLong().toInt()
                if (rate <= 0 || ch <= 0) break
                val ms = if (frames > 0) frames * 1000L / rate else null
                return Result("AIFF", ms, rate, bits.takeIf { it > 0 }, rate * bits * ch)
            }
            pos += 8 + size + (size and 1L)
        }
        return Result("AIFF", null, null, null)
    }
>>>>>>> theirs
}
