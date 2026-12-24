package io.github.ilay33.airrepsstudio.race

/**
 * Firmware package catalog (file names only, all models). Packages are
 * downloaded on demand from the AirReps Studio site and cached in app
 * storage; nothing is bundled, so the APK stays small (all packages
 * would be ~63 MB) and new packages need only a catalog update.
 */
object FirmwareCatalog {
    const val BASE_URL = "https://studio.airpodsreplicas.com/firmware/"
    val packages: List<String> = listOf(
        "H20_V152.6.20.125_icloud_beta_fota.bin",
        "H20_V152.6.20.125_ultra_name_fota.bin",
        "H20_V152.6.20.126_icloud_beta_fota.bin",
        "H20_V152.6.20.126_ultra_chimes_fs.bin",
        "H20_V152.6.20.126_ultra_name_fota.bin",
        "H230_V152.6.230.5_icloud_beta_fota.bin",
        "H230_V152.6.230.5_ultra_chimes_fs.bin",
        "H230_V152.6.230.5_ultra_name_fota.bin",
        "H23_V152.6.23.50_ios27_tester_fota.bin",
        "H25_V310.6.25.13_ultra_chimes_L_fota.bin",
        "H25_V310.6.25.13_ultra_chimes_R_fota.bin",
        "HR_M03_EQ2_V012_iOS27_fota.bin",
        "HRplus_V007_iOS27_fota.bin",
        "S235_V31.6.235.138_icloud_beta_L_fota.bin",
        "S235_V31.6.235.138_icloud_beta_R_fota.bin",
        "S235_V31.6.235.138_ultra_chimes_L_fota.bin",
        "S235_V31.6.235.138_ultra_chimes_R_fota.bin",
        "S45_V31.6.45.153_icloud_beta_L_fota.bin",
        "S45_V31.6.45.153_icloud_beta_R_fota.bin",
        "S45_V31.6.45.153_ultra_chimes_L_fota.bin",
        "S45_V31.6.45.153_ultra_chimes_R_fota.bin",
        "S505_V310.6.505.190_ultra_chimes_L_fota.bin",
        "S505_V310.6.505.190_ultra_chimes_R_fota.bin",
        "S62_V31.6.62.15_icloud_beta_L_fota.bin",
        "S62_V31.6.62.15_icloud_beta_R_fota.bin",
        "S62_V31.6.62.15_ultra_chimes_L_fota.bin",
        "S62_V31.6.62.15_ultra_chimes_R_fota.bin",
        "S65_V31.6.65.6_icloud_beta_L_fota.bin",
        "S65_V31.6.65.6_icloud_beta_R_fota.bin",
        "S65_V31.6.65.6_ultra_chimes_L_fota.bin",
        "S65_V31.6.65.6_ultra_chimes_R_fota.bin",
        "V310.1.605.27_fota.bin",
        "V310.1.605.27_ultra_fota.bin",
        "V310.1.705.59_fota.bin",
        "V310.1.705.59_ultra_fota.bin",
        "V310.1.705.59_ultra_v1.7.0_fota.bin",
        "V310.1.865.10_arcade_fota.bin",
        "V310.1.865.10_fota.bin",
        "V310.1.865.10_popup_patched_fota.bin",
        "V310.1.865.10_ultra_fota.bin",
        "V310.1.865.10_ultra_v1.7.0_fota.bin",
        "H22_V152.6.22.131_ios27_TEST1_fota.bin",
        "S505_V310.6.505.190_icloud_beta_L_fota.bin",
        "S505_V310.6.505.190_icloud_beta_R_fota.bin",
        "V310.1.605.27_ultra_chimes_TEST1_fota.bin",
        "V310.1.705.59_ultra_v1.7T1_TEST1_fota.bin",
        "V310.1.865.10_ultra_v1.8.0_TEST1_fota.bin",
        "huilian_a10_stock.up",
        "huilian_a10_ultra_chimes.up",
        "huilian_a6pro_stock.up",
        "huilian_a6pro_ultra_chimes.up",
        "huilian_a8_stock.up",
        "huilian_a8_ultra_chimes.up",
        "huilian_h2spro_stock.up",
        "huilian_h2spro_ultra_chimes.up",
        "huilian_h2sultra_stock.up",
        "huilian_h2sultra_ultra_chimes.up",
    )

    fun urlFor(name: String): String = BASE_URL + name

    /**
     * Builds held back by AirReps Studio (`WITHHELD_FIRMWARES` in models.ts):
     * in public/firmware but not offered, awaiting hardware confirmation.
     * Never listed, and flashing a local copy is refused by header SHA-256.
     */
    val withheldFiles: Set<String> = setOf(
        "S62_V31.6.62.15_icloud_beta_L_fota.bin", "S62_V31.6.62.15_icloud_beta_R_fota.bin",
        "S65_V31.6.65.6_icloud_beta_L_fota.bin", "S65_V31.6.65.6_icloud_beta_R_fota.bin",
    )
    val withheldHeaderShas: Set<String> = setOf(
        "f4490e67494b610fef4c6704f8671edc2d05f5e3553bab62d54e2eaf194f6a88",
        "6d2c6ee4bdbcf97542406b3c10953f2617da2429214403cb9cc8b3d874a8fc10",
        "93389634ef34ba950d3e76d2fb01366a6404c0851ea552f707d1c1697bd1b8b4",
        "3bd6bce5eddcb6494722b7fadd6fdedf0e4d78af27cede6b9d5538d6fd2e3850",
    )
    fun isWithheld(name: String): Boolean = name in withheldFiles
    fun isWithheldHeaderSha(sha256: String?): Boolean =
        sha256 != null && withheldHeaderShas.any { it.equals(sha256, ignoreCase = true) }

    // Last-input memo for the catalog panel, which re-filters on every
    // recomposition: same list instance in, same filtered list out. Callers
    // replace the catalog list rather than mutating it (built-in list is
    // immutable, the live list is assigned whole), so identity is a safe key.
    @Volatile private var visibleCache: Pair<List<String>, List<String>>? = null

    /** [names] without withheld builds, memoized by list identity. */
    fun visiblePackages(names: List<String>): List<String> {
        visibleCache?.let { (input, output) -> if (input === names) return output }
        val output = names.filter { !isWithheld(it) }
        visibleCache = names to output
        return output
    }

    @Volatile private var groupCache: Pair<List<String>, Map<String?, List<String>>>? = null

    /** Visible packages grouped by project code, memoized by list identity. */
    fun visibleByProject(names: List<String>): Map<String?, List<String>> {
        groupCache?.let { (input, output) -> if (input === names) return output }
        val output = visiblePackages(names).groupBy { FirmwareFileVerify.extractProjectCode(it) }
        groupCache = names to output
        return output
    }

    /**
     * Tester builds (`tester.fromVersions` in models.ts): nobody has confirmed
     * them on real hardware. Offered only to earbuds already running a listed
     * base version, with their own confirmation before flashing.
     */
    val testerFromVersions: Map<String, List<String>> = mapOf(
        "V310.1.705.59_ultra_v1.7T1_TEST1_fota.bin" to listOf("310.1.705.59"),
        "V310.1.865.10_ultra_v1.8.0_TEST1_fota.bin" to listOf("310.1.865.10"),
        "V310.1.605.27_ultra_chimes_TEST1_fota.bin" to listOf("310.1.605.27"),
        "H20_V152.6.20.126_ultra_name_ios27_TEST1_fota.bin" to listOf("152.6.20.126"),
        "H20_V152.6.20.125_ultra_name_ios27_TEST1_fota.bin" to listOf("152.6.20.125"),
        "H22_V152.6.22.131_ios27_TEST1_fota.bin" to listOf("152.6.22.131", "152.6.22.31"),
        "S505_V310.6.505.190_ultra_chimes_TEST1_L_fota.bin" to listOf("31.6.505.190", "310.6.505.190"),
        "S505_V310.6.505.190_ultra_chimes_TEST1_R_fota.bin" to listOf("31.6.505.190", "310.6.505.190"),
        "S505_V310.6.505.190_icloud_beta_L_fota.bin" to listOf("31.6.505.190", "310.6.505.190"),
        "S505_V310.6.505.190_icloud_beta_R_fota.bin" to listOf("31.6.505.190", "310.6.505.190"),
        "S65_V31.6.65.6_ultra_chimes_TEST1_L_fota.bin" to listOf("31.6.65.6"),
        "S65_V31.6.65.6_ultra_chimes_TEST1_R_fota.bin" to listOf("31.6.65.6"),
        "S45_V31.6.45.153_ultra_chimes_TEST1_L_fota.bin" to listOf("31.6.45.153"),
        "S45_V31.6.45.153_ultra_chimes_TEST1_R_fota.bin" to listOf("31.6.45.153"),
        "S235_V31.6.235.138_ultra_chimes_TEST1_L_fota.bin" to listOf("31.6.235.138"),
        "S235_V31.6.235.138_ultra_chimes_TEST1_R_fota.bin" to listOf("31.6.235.138"),
    )
    val testerHeaderShas: Map<String, List<String>> = mapOf(
        "024bcc9d01ffc6c06d8424b3b3bd31a81b1615c3190000b96c100240bc983a44" to listOf("310.1.705.59"),
        "788f82d29a00b65fb585c2f7f0fade5b8bc1e2a96d990b59c88fbc7d5173b926" to listOf("310.1.865.10"),
        "632a20df730c561174b6da8e17eacabbf2bf4254ab5efcb00f8f6eb68df0d682" to listOf("310.1.605.27"),
        "9e088ab175442829ee215a0baaf5a19da0afe83033af2f4e9cc707ba2343caf4" to listOf("152.6.20.126"),
        "b636333389bbe572702c452fad3d33bdeda4a3edcd53da0b29ff6bf04285cc1a" to listOf("152.6.20.125"),
        "1d4ed55fc846d44e9ac60f76f5c6f0dc580c573fe67e9bc9827021974b252065" to listOf("152.6.22.131", "152.6.22.31"),
        "f9a3270c0170605d0744dc2039658553af7b090402148c653d7097091904efb7" to listOf("31.6.505.190", "310.6.505.190"),
        "7ed9cc29c7fab6795165922d5181d8adf58cfb687c366efdb4c76d96f57ecbfb" to listOf("31.6.505.190", "310.6.505.190"),
        "7d50a27fba3383dea640adb41f68256d1dd9a994e7c5a5ea5b886734af680284" to listOf("31.6.505.190", "310.6.505.190"),
        "d2c859209d4ecf1031ed7837dc886820f81f51c0de78d2d0c56a022c134d9204" to listOf("31.6.505.190", "310.6.505.190"),
        "8fb737c482f33bde748db08155774adea88a29cd658e57c5ff8fb5dca5469239" to listOf("31.6.65.6"),
        "083220291ac8759539282754286fb81729e29f987fccf2872c86409c1bb89694" to listOf("31.6.65.6"),
        "9e5ed1ce9c7d60ef6b5031cf155ef04356a85ea15b2a53a12e0ca5aca11c173c" to listOf("31.6.45.153"),
        "469825706ca3d451aae2dd3b44577ec144464912240bbdd134360d3c93af2664" to listOf("31.6.45.153"),
        "eebd31d0c9e5c00b98200cd64d7e202ac24b20cb3f1ada0d53c5dd642584cccd" to listOf("31.6.235.138"),
        "5ceeab979532e408c210b606c421cac7cd9729af5335ffdf5f7a4d1d74f5dab6" to listOf("31.6.235.138"),
    )
    /** S62 longer-chimes TEST1 files: confirmed on two real pairs upstream, now a normal pack. */
    val confirmedTestFiles: Set<String> = setOf(
        "S62_V31.6.62.15_ultra_chimes_TEST1_L_fota.bin", "S62_V31.6.62.15_ultra_chimes_TEST1_R_fota.bin")
    /** Max tester builds: a Max can't be recovered from a failed flash (Studio advisory). */
    val maxUnrecoverableFiles: Set<String> = setOf(
        "H20_V152.6.20.126_ultra_name_ios27_TEST1_fota.bin",
        "H20_V152.6.20.125_ultra_name_ios27_TEST1_fota.bin",
        "H22_V152.6.22.131_ios27_TEST1_fota.bin")
    fun maxWarning(name: String): String? = if (name in maxUnrecoverableFiles)
        "⚠ Experimental Max tester build. A Max can't be recovered from a failed flash — only test it if you can accept that." else null

    /** Max packages (H20/H230/H23 single-unit, H25 dual-cup): red unrecoverable-flash warning in the UI. */
    fun isMaxPackage(name: String): Boolean =
        FirmwareFileVerify.extractProjectCode(name) in setOf("H20", "H230", "H23", "H25") ||
            name.startsWith("H20_") || name.startsWith("H230_") || name.startsWith("H23_") || name.startsWith("H25_")
    fun isTester(name: String): Boolean = name !in confirmedTestFiles &&
        (name in testerFromVersions || "TEST1" in name || name.contains("tester", ignoreCase = true))

    /** True when [deviceFirmware] already runs a base version this tester build is confirmed from. */
    fun testerAllowed(name: String, deviceFirmware: String?): Boolean {
        val from = testerFromVersions[name] ?: return false
        val fw = deviceFirmware ?: return false
        return from.any { fw.contains(it) }
    }
}
