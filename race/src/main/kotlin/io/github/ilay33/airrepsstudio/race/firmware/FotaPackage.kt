package io.github.ilay33.airrepsstudio.race.firmware

import io.github.ilay33.airrepsstudio.race.protocol.hexCompact
import io.github.ilay33.airrepsstudio.race.protocol.u16
import io.github.ilay33.airrepsstudio.race.protocol.u8

import java.security.MessageDigest

/**
 * Airoha AB157x TWS FOTA package parsing and preflight, ported from AirReps
 * Studio `src/lib/fota.ts` (package format verified there against official
 * packages and FlyCC). Parsing never sends anything.
 */
data class FotaMover(val srcOffset: Long, val length: Long, val dstAddress: Long)

data class FotaPackageInfo(
    val fileSize: Int,
    val headerSha256: String,
    val computedSha256: String,
    val sha256Valid: Boolean,
    val compressionType: Int,
    val version: String?,
    val targetProject: String?,
    val targetChip: String?,
    val targetBoard: String?,
    val movers: List<FotaMover>,
    val regionShas: List<String>,
    val nvdmIncompatible: Boolean,
) {
    val isAB1571Compatible: Boolean get() = targetChip?.contains("AB1571", ignoreCase = true) == true
}

object FotaPackage {
    // Payload hashes of the withdrawn AB1562AE iCloud beta (Studio fota.ts).
    private val WITHDRAWN = setOf(
        "30a22cd1b4d8459f9d88e3fe0e55355bb6812d829367447621829b7cec6f264c",
        "777e22579b7ce0a12049111de61030ce1e58c5860b8db6882fc63293d84d2e4a",
        "7d50a27fba3383dea640adb41f68256d1dd9a994e7c5a5ea5b886734af680284",
        "d2c859209d4ecf1031ed7837dc886820f81f51c0de78d2d0c56a022c134d9204",
    )

    fun parse(data: ByteArray): FotaPackageInfo {
        val pkg = inspect(data)
        require(pkg.computedSha256 !in WITHDRAWN) {
            "This iCloud Connect beta was withdrawn after reports of device problems. Choose a current package."
        }
        return pkg
    }

    fun inspect(data: ByteArray): FotaPackageInfo {
        require(data.size >= 0x1100) { "File is too small to be a valid Airoha FOTA package." }
        val headerSha = data.hexCompact(0, 32)
        // Hash in place: no whole-package copy, no per-byte Formatter.
        val computed = MessageDigest.getInstance("SHA-256").apply {
            update(data, 0x100, data.size - 0x100)
        }.digest().hexCompact()
        var compression = -1
        var version: String? = null
        var targetChip: String? = null
        var targetBoard: String? = null
        var nvdmIncompatible = false
        val movers = mutableListOf<FotaMover>()
        val regionShas = mutableListOf<String>()
        fun u32(b: ByteArray, o: Int): Long =
            (b.u8(o).toLong()) or (b.u8(o + 1).toLong() shl 8) or
                (b.u8(o + 2).toLong() shl 16) or (b.u8(o + 3).toLong() shl 24)
        fun ascii(b: ByteArray): String {
            var end = b.size
            while (end > 0 && (b[end - 1].toInt() == 0 || b.u8(end - 1) == 0xFF)) end--
            return b.copyOfRange(0, end).filter { it in 0x20..0x7E }
                .toByteArray().toString(Charsets.US_ASCII).trim()
        }
        var off = 0x100
        while (off + 4 <= minOf(data.size, 0x1000)) {
            val type = data.u16(off)
            val len = data.u16(off + 2)
            if (type == 0xFFFF || type == 0 || off + 4 + len > 0x1000) break
            val v = data.copyOfRange(off + 4, off + 4 + len)
            when (type) {
                0x0011 -> if (v.isNotEmpty()) compression = v.u8(0)
                0x0013 -> version = ascii(v)
                0x0012 -> if (v.size >= 4) {
                    val count = u32(v, 0).toInt()
                    for (i in 0 until count) {
                        if (4 + (i + 1) * 12 > v.size) break
                        movers += FotaMover(u32(v, 4 + i * 12), u32(v, 8 + i * 12), u32(v, 12 + i * 12))
                    }
                }
                0x0014 -> if (v.size >= 4) {
                    val count = u32(v, 0).toInt()
                    for (i in 0 until count) {
                        if (4 + (i + 1) * 32 > v.size) break
                        regionShas += v.hexCompact(4 + i * 32, 4 + (i + 1) * 32)
                    }
                }
                0x0020 -> targetChip = ascii(v)
                0x0021 -> targetBoard = ascii(v)
                0x00F0 -> if (v.isNotEmpty()) nvdmIncompatible = v.u8(0) != 0
            }
            off += 4 + len
        }
        return FotaPackageInfo(
            fileSize = data.size,
            headerSha256 = headerSha,
            computedSha256 = computed,
            sha256Valid = headerSha == computed,
            compressionType = compression,
            version = version,
            targetProject = FirmwareFileVerify.extractProjectCode(version),
            targetChip = targetChip,
            targetBoard = targetBoard,
            movers = movers,
            regionShas = regionShas,
            nvdmIncompatible = nvdmIncompatible,
        )
    }

    /**
     * Airoha FOTA page CRC-8 (FlyCC `CRC8`): table CRC-8 poly 0x31, result
     * bit-reversed. Without the reversal every page write is rejected (0x0A).
     */
    private val CRC_TABLE = IntArray(256) { i ->
        var crc = i
        repeat(8) { crc = if (crc and 0x80 != 0) ((crc shl 1) xor 0x31) and 0xFF else (crc shl 1) and 0xFF }
        crc
    }
    private val NIBBLE_REVERSE = intArrayOf(0, 8, 4, 12, 2, 10, 6, 14, 1, 9, 5, 13, 3, 11, 7, 15)

    fun crc8Airoha(data: ByteArray): Int = crc8Airoha(data, 0, data.size)

    /** [crc8Airoha] over `[start, end)`; the guard CRCs flash pages in place, no 256-byte copy. */
    internal fun crc8Airoha(data: ByteArray, start: Int, end: Int): Int {
        var crc = 0
        for (i in start until end) crc = CRC_TABLE[(crc xor (data[i].toInt() and 0xFF)) and 0xFF]
        return (NIBBLE_REVERSE[crc shr 4] or (NIBBLE_REVERSE[crc and 0x0F] shl 4)) and 0xFF
    }
}
