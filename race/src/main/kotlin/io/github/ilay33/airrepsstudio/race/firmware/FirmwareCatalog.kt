package io.github.ilay33.airrepsstudio.race.firmware

import io.github.ilay33.airrepsstudio.race.sound.from

/**
 * Firmware package catalog (file names only, all models). Packages are
 * downloaded on demand from the AirReps Studio site and cached in app
 * storage; nothing is bundled, so the APK stays small (all packages
 * would be ~63 MB) and new packages need only a catalog update.
 */
object FirmwareCatalog {
    const val BASE_URL = "https://studio.airpodsreplicas.com/firmware/"
    /** Offered packages only: superseded, pulled, withheld and the
     * not-offered H23 tester build are not listed here (their tester /
     * withheld gates below stay, and [visiblePackages] still filters
     * them out of a live catalog that names them). */
    val packages: List<String> = listOf(
        "H20_V152.6.20.125_icloud_beta_fota.bin",
        "H20_V152.6.20.125_ultra_name_fota.bin",
        "H20_V152.6.20.126_icloud_beta_fota.bin",
        "H20_V152.6.20.126_ultra_chimes_fs.bin",
        "H20_V152.6.20.126_ultra_name_fota.bin",
        "H230_V152.6.230.5_icloud_beta_fota.bin",
        "H230_V152.6.230.5_ultra_chimes_fs.bin",
        "H230_V152.6.230.5_ultra_name_fota.bin",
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
        "S62_V31.6.62.15_ultra_chimes_L_fota.bin",
        "S62_V31.6.62.15_ultra_chimes_R_fota.bin",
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
        "V310.1.705.59_ultra_v1.8T6_TEST6_fota.bin",
        "V310.1.865.10_ultra_v1.8T7_TEST7_fota.bin",
        "V310.1.865.10_ultra_v1.8T6_TEST6_fota.bin",
        "V310.1.705.59_ultra_v1.8.0_fota.bin",
        "V310.1.705.59_ultra_v1.9.0_fota.bin",
        "V310.1.705.59_ultra_v1.8T12_TEST12_fota.bin",
        "S52_V130.6.52.128_ios27_TEST1_L_fota.bin",
        "S52_V130.6.52.128_ios27_TEST1_R_fota.bin",
        "S52_V130.6.52.128_sounds_fs.bin",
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

    /**
     * Boards the maker's own server has no file for, whatever version it
     * is asked about (Studio 2.5.3, checked 2026-12-29). Exactly as the
     * earbuds say it: Huilian product mode / HR board profile.
     */
    val makerHasNothingHuilianModes: Set<String> = setOf("H2S Ultra.", "H3slimC", "H3sProMax.")
    val makerHasNothingHrProfiles: Set<String> = setOf("A5G_HZ_G23_M05_ST", "A5G_BY_G25_M05_ST")
    fun makerHasNothing(huilianProductMode: String? = null, hrDeviceType: String? = null): Boolean =
        huilianProductMode?.trim() in makerHasNothingHuilianModes ||
            hrDeviceType?.trim()?.uppercase() in makerHasNothingHrProfiles

    /** Advisory a build carries (Studio 2.7.1): rough start / one owner. */
    enum class TesterAdvisory { ROUGH_START, ONE_OWNER }
    private val roughStartFiles: Set<String> = setOf(
        "S505_V310.6.505.190_icloud_beta_L_fota.bin",
        "S505_V310.6.505.190_icloud_beta_R_fota.bin")
    private val oneOwnerFiles: Set<String> = setOf(
        "S505_V310.6.505.190_ultra_chimes_TEST1_L_fota.bin",
        "S505_V310.6.505.190_ultra_chimes_TEST1_R_fota.bin")
    private val roughStartHeaderShas: Set<String> = setOf(
        "7d50a27fba3383dea640adb41f68256d1dd9a994e7c5a5ea5b886734af680284",
        "d2c859209d4ecf1031ed7837dc886820f81f51c0de78d2d0c56a022c134d9204")
    private val oneOwnerHeaderShas: Set<String> = setOf(
        "f9a3270c0170605d0744dc2039658553af7b090402148c653d7097091904efb7",
        "7ed9cc29c7fab6795165922d5181d8adf58cfb687c366efdb4c76d96f57ecbfb")
    fun testerAdvisory(name: String, headerSha256: String? = null): TesterAdvisory? = when {
        name in roughStartFiles || headerSha256?.lowercase() in roughStartHeaderShas ->
            TesterAdvisory.ROUGH_START
        name in oneOwnerFiles || headerSha256?.lowercase() in oneOwnerHeaderShas ->
            TesterAdvisory.ONE_OWNER
        else -> null
    }

    /** Tester builds a newer test build replaced (Studio supersededBy, v2.0.0):
     * not listed, still tester-gated by header SHA as a local file. Retained
     * next to the new builds: S705 v1.8T5 (with v1.8T6) and S865 v1.8T6 (with
     * v1.8T7); S705 v1.8T4 is now superseded by v1.8T5. Studio v2.2.0:
     * ULTRA v1.8.0 is recommended for S705; v1.7.0 stays recommended
     * only for S865. Studio v2.1.1: S705 v1.8T5 is
     * superseded by the v1.8.0 final and
     * both v1.8T9 RC1 builds are withdrawn; S705 v1.8T6, S865 v1.8T6
     * (visible again) and S865 v1.8T7 stay listed. Studio v2.3.1:
     * ULTRA v1.9.0 Test 1 works on its first real pair and takes the
     * place of Test 8, so S705 v1.8T8 is superseded (not listed, still
     * tester-gated by name and header SHA as a local file). Studio
     * v2.4.1-v2.4.5: finished ULTRA v1.9.0 (tester-gated, same code as
     * Test 1) supersedes v1.9.0 Test 1; v1.9.0 Test 2 was pulled and
     * is never listed; two-devices Test 12 supersedes Test 11 and
     * Test 10. All stay tester-gated by name and header SHA as local
     * or renamed files; v1.8.0 stays recommended for S705. Studio
     * v2.5.2 no longer offers the H23 iOS 27 tester build either, so
     * it joins this not-listed set (still tester-gated by name and
     * header SHA as a local file, Max warning kept). */
    val supersededFiles: Set<String> = setOf(
        "V310.1.705.59_ultra_v1.7T1_TEST1_fota.bin",
        "V310.1.705.59_ultra_v1.8T1_TEST1_fota.bin",
        "V310.1.865.10_ultra_v1.8.0_TEST1_fota.bin",
        "V310.1.865.10_ultra_v1.8T2_TEST2_fota.bin",
        "V310.1.865.10_ultra_v1.8T3_TEST3_fota.bin",
        "V310.1.705.59_ultra_v1.8T2_TEST2_fota.bin",
        "V310.1.705.59_ultra_v1.8T4_TEST4_fota.bin",
        "V310.1.865.10_ultra_v1.8T5_TEST5_fota.bin",
        "V310.1.705.59_ultra_v1.8T5_TEST5_fota.bin",
        "V310.1.705.59_ultra_v1.8T8_TEST8_fota.bin",
        "V310.1.705.59_ultra_v1.9T1_TEST1_fota.bin",
        "V310.1.705.59_ultra_v1.9T2_TEST2_fota.bin",
        "V310.1.705.59_ultra_v1.8T10_TEST10_fota.bin",
        "V310.1.705.59_ultra_v1.8T11_TEST11_fota.bin",
        "V310.1.705.59_ultra_v1.8T9_RC1_fota.bin",
        "V310.1.865.10_ultra_v1.8T9_RC1_fota.bin",
        "H23_V152.6.23.50_ios27_tester_fota.bin",
    )
    fun isSuperseded(name: String): Boolean = name in supersededFiles

    /** Withheld + superseded in one set: visiblePackages does one lookup per
     * name instead of two. Same membership as isWithheld || isSuperseded. */
    private val hiddenFiles: Set<String> = withheldFiles + supersededFiles

    /** 2 MB AB1562F/U/A projects (Studio updateWipesSounds, v1.21.1): installing
     * erases chimes for good; install refused, update check still shows. */
    val soundWipingProjects: Set<String> = setOf(
        "S25", "S30", "S32", "S52", "S230", "S400", "S410")
    fun updateWipesSounds(project: String?): Boolean {
        if (project == null) return false
        // Allocation-free trim + ASCII case fold (the codes are S+digits);
        // anything non-ASCII keeps the exact trim().uppercase() path.
        var from = 0
        var to = project.length
        while (from < to && project[from].isWhitespace()) from++
        while (to > from && project[to - 1].isWhitespace()) to--
        for (i in from until to) {
            if (project[i].code > 0x7F) return project.trim().uppercase() in soundWipingProjects
        }
        return soundWipingProjects.any { code ->
            code.length == to - from && code.indices.all { j ->
                val c = project[from + j]
                (if (c in 'a'..'z') c - 32 else c) == code[j]
            }
        }
    }
    fun soundWipingReason(project: String?): String =
        "Installing a " + (project?.uppercase() ?: "") +
            " package erases the sounds on these earbuds, and the app cannot " +
            "put them back yet. Nothing was written."
    fun isWithheldHeaderSha(sha256: String?): Boolean =
        // Every withheld SHA is 64 hex chars; anything else cannot match,
        // exactly or case-insensitively, so skip both lookups.
        sha256 != null && sha256.length == 64 && (sha256 in withheldHeaderShas ||
            withheldHeaderShas.any { it.equals(sha256, ignoreCase = true) })

    /**
     * Borrowed version (Studio borrowed-version gate): the earbuds report
     * a FOTA company (AE info `0x1C09`, e.g. `Airoha_L`) that names no
     * TigerBuilder project, while their firmware version (e.g.
     * `31.3.45.121`) borrows a TigerBuilder model's number. The version
     * therefore does not name their board: no update is offered, no
     * catalog package fits, and flashing is refused first, before the
     * sound-wiping and tester gates. A confirmed/picked project does
     * not lift this. No company read (null/blank) is not borrowed.
     */
    fun borrowsVersion(company: String?): Boolean =
        !company.isNullOrBlank() && FirmwareFileVerify.extractProjectCode(company) == null

    /** Refusal wording for borrowed-version earbuds; ends the chosen-file refusal. */
    fun borrowedVersionReason(company: String?): String =
        "These earbuds use a TigerBuilder model's version number but do not say " +
            "which board they are (${company?.trim().orEmpty()}), so that model's " +
            "firmware could leave them unusable and none is offered. Nothing was written."

    /** True when catalog package [name] fits earbuds of [deviceProject]; borrowed fits none. */
    fun catalogFits(name: String, deviceProject: String?, company: String?): Boolean =
        !borrowsVersion(company) && deviceProject != null &&
            FirmwareFileVerify.extractProjectCode(name) == deviceProject.uppercase()

    // Last-input memo for the catalog panel, which re-filters on every
    // recomposition: same list instance in, same filtered list out. Callers
    // replace the catalog list rather than mutating it (built-in list is
    // immutable, the live list is assigned whole), so identity is a safe key.
    @Volatile private var visibleCache: Pair<List<String>, List<String>>? = null

    /** [names] without withheld builds, memoized by list identity. */
    fun visiblePackages(names: List<String>): List<String> {
        visibleCache?.let { (input, output) -> if (input === names) return output }
        val output = names.filter { it !in hiddenFiles }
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
        "V310.1.705.59_ultra_v1.8T1_TEST1_fota.bin" to listOf("310.1.705.59"),
        "V310.1.705.59_ultra_v1.8T2_TEST2_fota.bin" to listOf("310.1.705.59"),
        "V310.1.705.59_ultra_v1.8T4_TEST4_fota.bin" to listOf("310.1.705.59"),
        "V310.1.705.59_ultra_v1.8T5_TEST5_fota.bin" to listOf("310.1.705.59"),
        "V310.1.705.59_ultra_v1.8T6_TEST6_fota.bin" to listOf("310.1.705.59"),
        "V310.1.865.10_ultra_v1.8T2_TEST2_fota.bin" to listOf("310.1.865.10"),
        "V310.1.865.10_ultra_v1.8T3_TEST3_fota.bin" to listOf("310.1.865.10"),
        "V310.1.865.10_ultra_v1.8T5_TEST5_fota.bin" to listOf("310.1.865.10"),
        "V310.1.865.10_ultra_v1.8T6_TEST6_fota.bin" to listOf("310.1.865.10"),
        "V310.1.865.10_ultra_v1.8T7_TEST7_fota.bin" to listOf("310.1.865.10"),
        "V310.1.705.59_ultra_v1.8T8_TEST8_fota.bin" to listOf("310.1.705.59"),
        // Studio v2.3.0: ULTRA v1.9.0 Test 1, tester; now works on its
        // first real pair (nods count, correction kept in the case);
        // still a test build, only if the iPhone misses nods.
        "V310.1.705.59_ultra_v1.9T1_TEST1_fota.bin" to listOf("310.1.705.59"),
        "V310.1.705.59_ultra_v1.8T10_TEST10_fota.bin" to listOf("310.1.705.59"),
        // Studio v2.4.1-v2.4.5, in testerHeaderShas order below:
        // finished v1.9.0 and Test 12 listed tester; Test 11 and the
        // pulled v1.9.0 Test 2 superseded, gated as local files only.
        "V310.1.705.59_ultra_v1.9.0_fota.bin" to listOf("310.1.705.59"),
        "V310.1.705.59_ultra_v1.8T12_TEST12_fota.bin" to listOf("310.1.705.59"),
        "V310.1.705.59_ultra_v1.8T11_TEST11_fota.bin" to listOf("310.1.705.59"),
        "V310.1.705.59_ultra_v1.9T2_TEST2_fota.bin" to listOf("310.1.705.59"),
        "V310.1.705.59_ultra_v1.8T9_RC1_fota.bin" to listOf("310.1.705.59"),
        "V310.1.865.10_ultra_v1.8T9_RC1_fota.bin" to listOf("310.1.865.10"),
        // Studio v2.7.1: 130.6.52.27 (.27) is experimental-eligible
        // like .128, .29 and .11; three real pairs in total (two from
        // .128, one from .11). Nobody has started from .27 or .29 yet.
        // Worst case an earbud may not start and cannot be repaired,
        // older chimes become the newer .128 set (save a copy first,
        // older cannot be restored, no way back to .11). Install
        // stays gated guide-only below; S52 generic install blocked.
        "S52_V130.6.52.128_ios27_TEST1_L_fota.bin" to listOf("130.6.52.128", "130.6.52.29", "130.6.52.27", "130.6.52.11"),
        "S52_V130.6.52.128_ios27_TEST1_R_fota.bin" to listOf("130.6.52.128", "130.6.52.29", "130.6.52.27", "130.6.52.11"),
        "H23_V152.6.23.50_ios27_tester_fota.bin" to listOf("152.6.23.41", "152.6.23.43", "152.6.23.44", "152.6.23.50"),
        "V310.1.605.27_ultra_chimes_TEST1_fota.bin" to listOf("310.1.605.27"),
        "H20_V152.6.20.126_ultra_name_ios27_TEST1_fota.bin" to listOf("152.6.20.126"),
        "H20_V152.6.20.125_ultra_name_ios27_TEST1_fota.bin" to listOf("152.6.20.125"),
        "H22_V152.6.22.131_ios27_TEST1_fota.bin" to listOf("152.6.22.131", "152.6.22.31"),
        "S505_V310.6.505.190_ultra_chimes_TEST1_L_fota.bin" to listOf("31.6.505.190", "310.6.505.190"),
        "S505_V310.6.505.190_ultra_chimes_TEST1_R_fota.bin" to listOf("31.6.505.190", "310.6.505.190"),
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
        "ffee981ea4ca5f32196e9d5ba049a6d7c116f67c3f16e52d0eafb731728b25c8" to listOf("310.1.705.59"),
        "a05d9d6027802330bb74b77ac5c634fedff375f10ebeab7cd889eb88f9c5ea90" to listOf("310.1.705.59"),
        "fe1ad86cd0f80b024c882ba10ab523166d7b990e516406d5b414642ad48eb9ca" to listOf("310.1.705.59"),
        "a847fa5cf9914775d2c90b6e66d34116a3b35e46a180e08b42bfa08078431b77" to listOf("310.1.705.59"),
        "aee67c0de073f11a3fa1e37ba98862373f300fd4f553b270847649bacdee2673" to listOf("310.1.705.59"),
        "9272d64f6100280ea36b8e7a2388e3bac035fb641ab146a8cef4349a2fa475c1" to listOf("310.1.865.10"),
        "06051d7419b27533b9c6c20092104f5cce02073b36ede348df4c167ff714f89d" to listOf("310.1.865.10"),
        "780a6ffc18caa71ad6ecb4ae6a436c24434750ec19edcc1da46292e762edd372" to listOf("310.1.865.10"),
        "3d1091ccbf361ab0eef0c7c9beb3e3c0b81b57c22cc411a8e0d5fc809cee25f4" to listOf("310.1.865.10"),
        "9817e91d6b6fa5b7f6a0882c47755da42a64ade6cc90050473f5719ffd93aa33" to listOf("310.1.865.10"),
        "488f2477f6175d64d696dbf45250aebd38273e355631f2f0ea3b90c5717801a7" to listOf("310.1.705.59"),
        "99d20bd4a277c9b6bdfc401fee69d8c0fec886afd7dc79af91b0847ed8fa85ef" to listOf("310.1.705.59"),
        "a41cd777bedb5b02f9ec87e61f17059ef660dd558c63026fbf07f0ab6dce76fb" to listOf("310.1.705.59"),
        "be4794aba0573ad33123b38a7eb958229ef80850deb47cf5a82f6548512da559" to listOf("310.1.705.59"),
        "dee00be7ce6b00052c7b1b14e5ba15d400b908d651a4989db939eb833c6304cb" to listOf("310.1.705.59"),
        "0c866fdc7e314d60280e48bd059c165b6b854e66015dcd19805f24d33eb66d11" to listOf("310.1.705.59"),
        "e1800e0cf00d6f91c6944d74f443713097f79142df9d5c1f7907780106d33c90" to listOf("310.1.705.59"),
        "d6802052b1fbfefd492444166ed8fceba6b4c097977a7e3febcd76ab4d76f42d" to listOf("310.1.705.59"),
        "c9c81640920de6ed2da1bb0709f1939fd4fd1a88710dc249dd27f5c5911f477c" to listOf("310.1.865.10"),
        "ef100cf8419495fc199467a852fd1449aea9eaf075bc187faffd35603fc88590" to listOf("130.6.52.128", "130.6.52.29", "130.6.52.27", "130.6.52.11"),
        "92e32e27f399bf7c3c28a9e87f0f595c0e7762d72b90764628953ea96eee836f" to listOf("130.6.52.128", "130.6.52.29", "130.6.52.27", "130.6.52.11"),
        "52235baa816f14d0df83137d6d2266169d079c6c71d1712eb0d70b99eeb005cd" to listOf("152.6.23.41", "152.6.23.43", "152.6.23.44", "152.6.23.50"),
        "632a20df730c561174b6da8e17eacabbf2bf4254ab5efcb00f8f6eb68df0d682" to listOf("310.1.605.27"),
        "9e088ab175442829ee215a0baaf5a19da0afe83033af2f4e9cc707ba2343caf4" to listOf("152.6.20.126"),
        "b636333389bbe572702c452fad3d33bdeda4a3edcd53da0b29ff6bf04285cc1a" to listOf("152.6.20.125"),
        "1d4ed55fc846d44e9ac60f76f5c6f0dc580c573fe67e9bc9827021974b252065" to listOf("152.6.22.131", "152.6.22.31"),
        "f9a3270c0170605d0744dc2039658553af7b090402148c653d7097091904efb7" to listOf("31.6.505.190", "310.6.505.190"),
        "7ed9cc29c7fab6795165922d5181d8adf58cfb687c366efdb4c76d96f57ecbfb" to listOf("31.6.505.190", "310.6.505.190"),
        "8fb737c482f33bde748db08155774adea88a29cd658e57c5ff8fb5dca5469239" to listOf("31.6.65.6"),
        "083220291ac8759539282754286fb81729e29f987fccf2872c86409c1bb89694" to listOf("31.6.65.6"),
        "9e5ed1ce9c7d60ef6b5031cf155ef04356a85ea15b2a53a12e0ca5aca11c173c" to listOf("31.6.45.153"),
        "469825706ca3d451aae2dd3b44577ec144464912240bbdd134360d3c93af2664" to listOf("31.6.45.153"),
        "eebd31d0c9e5c00b98200cd64d7e202ac24b20cb3f1ada0d53c5dd642584cccd" to listOf("31.6.235.138"),
        "5ceeab979532e408c210b606c421cac7cd9729af5335ffdf5f7a4d1d74f5dab6" to listOf("31.6.235.138"),
    )
    /**
     * Finished builds that only go on certain start versions (Studio
     * 2.6.0 `onlyFrom`): not tester builds, no tester confirmation,
     * but the start-version gate stays, by name and header SHA-256
     * (a renamed local file keeps it). The Pro 2 V5.2 TB iCloud
     * Connect build is finished - it works on all five real pairs
     * known - and still only goes on 505.190.
     */
    val onlyFromVersions: Map<String, List<String>> = mapOf(
        "S505_V310.6.505.190_icloud_beta_L_fota.bin" to listOf("31.6.505.190", "310.6.505.190"),
        "S505_V310.6.505.190_icloud_beta_R_fota.bin" to listOf("31.6.505.190", "310.6.505.190"),
    )
    val onlyFromHeaderShas: Map<String, List<String>> = mapOf(
        "7d50a27fba3383dea640adb41f68256d1dd9a994e7c5a5ea5b886734af680284" to listOf("31.6.505.190", "310.6.505.190"),
        "d2c859209d4ecf1031ed7837dc886820f81f51c0de78d2d0c56a022c134d9204" to listOf("31.6.505.190", "310.6.505.190"),
    )
    /** Tester + finished-but-limited: every build with start versions. */
    val limitedFromVersions: Map<String, List<String>> = testerFromVersions + onlyFromVersions
    val limitedHeaderShas: Map<String, List<String>> = testerHeaderShas + onlyFromHeaderShas
    fun isLimited(name: String): Boolean = name in limitedFromVersions
    /** Start versions for [name], or null when it goes on any base. */
    fun startVersions(name: String): List<String>? = limitedFromVersions[name]

    /** Studio v2.1.1 whole-file SHA-256 values where upstream gave one
     * (the S705 v1.8.0 final and the S52 sound image); header SHA-256
     * gating stays in [testerHeaderShas]. */
    val packageFileShas: Map<String, String> = mapOf(
        "V310.1.705.59_ultra_v1.8.0_fota.bin" to
            "04fc31377738504d032fe9cd23b4ea1c5cf8b62463665579ded4454118eb5881",
        "V310.1.705.59_ultra_v1.9.0_fota.bin" to
            "111d33475c1f503c7d0f7edac78993260f111855347c86abb21b3d6a2c34102c",
        "V310.1.705.59_ultra_v1.8T12_TEST12_fota.bin" to
            "7ef287718288837f97b3d062a6bba825df49e9954c298358084a53f3f6f3018b",
        "S52_V130.6.52.128_sounds_fs.bin" to
            "6fd07497d98eddeb085d1003996727090f2505183bd3ce4c6ed3f9acb65b1026",
    )

    /** S52 iOS 27 TEST1 dual pack (Studio v2.1.1, AB1562F): guide-only.
     * It is listed like other dual-file tester packs so the guided S52
     * flow can find/download it, but it must never be normally
     * installable: S52 stays in [soundWipingProjects], so the generic
     * UI install pill and the flash preflight both refuse it. The
     * guided flow is separate and consults [isS52GuidePackage]. */
    const val S52_GUIDE_CHIP = "AB1562F"
    val s52GuideFiles: Set<String> = setOf(
        "S52_V130.6.52.128_ios27_TEST1_L_fota.bin",
        "S52_V130.6.52.128_ios27_TEST1_R_fota.bin",
        "S52_V130.6.52.128_sounds_fs.bin")
    val s52GuideSoundFile = "S52_V130.6.52.128_sounds_fs.bin"
    // v2.7.1 adds .27 as experimental-eligible (tester-only, nobody
    // has started from .27 yet); install remains gated (guide-only +
    // sound-wiping), this list only names eligible bases.
    val s52GuideFromVersions: List<String> = listOf("130.6.52.128", "130.6.52.29", "130.6.52.27", "130.6.52.11")
    fun isS52GuidePackage(name: String): Boolean = name in s52GuideFiles
    fun isGuideOnlyPackage(name: String): Boolean = isS52GuidePackage(name)

    /** S62 longer-chimes TEST1 files: confirmed on two real pairs upstream, now a normal pack. */
    val confirmedTestFiles: Set<String> = setOf(
        "S62_V31.6.62.15_ultra_chimes_TEST1_L_fota.bin", "S62_V31.6.62.15_ultra_chimes_TEST1_R_fota.bin")
    /** Max tester builds: a Max can't be recovered from a failed flash (Studio advisory). */
    val maxUnrecoverableFiles: Set<String> = setOf(
        "H20_V152.6.20.126_ultra_name_ios27_TEST1_fota.bin",
        "H20_V152.6.20.125_ultra_name_ios27_TEST1_fota.bin",
        "H22_V152.6.22.131_ios27_TEST1_fota.bin",
        "H23_V152.6.23.50_ios27_tester_fota.bin")
    fun maxWarning(name: String): String? = if (name in maxUnrecoverableFiles)
        "⚠ Experimental Max tester build. A Max can't be recovered from a failed flash — only test it if you can accept that." else null

    private val maxProjects = setOf("H20", "H230", "H23", "H25")
    private val testBuild = Regex("TEST\\d", RegexOption.IGNORE_CASE)

    /** Max packages (H20/H230/H23 single-unit, H25 dual-cup): red unrecoverable-flash warning in the UI. */
    fun isMaxPackage(name: String): Boolean =
        FirmwareFileVerify.extractProjectCode(name) in maxProjects ||
            name.startsWith("H20_") || name.startsWith("H230_") || name.startsWith("H23_") || name.startsWith("H25_")
    private fun asciiEq(c: Char, lower: Char): Boolean = c == lower || c == lower - 32

    fun isTester(name: String): Boolean {
        if (name in confirmedTestFiles) return false
        if (name in testerFromVersions) return true
        // Allocation-free ASCII scan for TEST<digit> / tester: the catalog
        // panel calls this twice per row per recomposition, and
        // Regex.containsMatchIn allocates a Matcher per call. A non-ASCII
        // name falls back to the exact regex/contains checks, whose Unicode
        // case folding this scan does not reproduce.
        var nonAscii = false
        for (i in name.indices) {
            val c = name[i]
            if (c.code > 0x7F) {
                nonAscii = true
                continue
            }
            if (asciiEq(c, 't') && i + 4 < name.length &&
                asciiEq(name[i + 1], 'e') && asciiEq(name[i + 2], 's') &&
                asciiEq(name[i + 3], 't')) {
                val fifth = name[i + 4]
                if (fifth in '0'..'9') return true
                if (asciiEq(fifth, 'e') && i + 5 < name.length &&
                    asciiEq(name[i + 5], 'r')) return true
            }
        }
        return nonAscii && (testBuild.containsMatchIn(name) ||
            name.contains("tester", ignoreCase = true))
    }

    /**
     * Recommended builds like the Studio site (`recommended: true`): one
     * pick per project, shown first under a plain "Recommended" heading
     * and in the firmware status card - never as a row badge. Dual L/R
     * packs list both files. Tester, superseded and withheld builds are
     * excluded by construction in [recommendedFiles].
     */
    val recommendedByProject: Map<String, List<String>> = mapOf(
        "S705" to listOf("V310.1.705.59_ultra_v1.8.0_fota.bin"),
        "S865" to listOf("V310.1.865.10_ultra_v1.7.0_fota.bin"),
        "H25" to listOf("H25_V310.6.25.13_ultra_chimes_L_fota.bin",
            "H25_V310.6.25.13_ultra_chimes_R_fota.bin"),
        "H230" to listOf("H230_V152.6.230.5_ultra_chimes_fs.bin"),
        "H20" to listOf("H20_V152.6.20.126_ultra_chimes_fs.bin"),
        "S505" to listOf("S505_V310.6.505.190_ultra_chimes_L_fota.bin",
            "S505_V310.6.505.190_ultra_chimes_R_fota.bin"),
        "S45" to listOf("S45_V31.6.45.153_ultra_chimes_L_fota.bin",
            "S45_V31.6.45.153_ultra_chimes_R_fota.bin"),
        "S235" to listOf("S235_V31.6.235.138_ultra_chimes_L_fota.bin",
            "S235_V31.6.235.138_ultra_chimes_R_fota.bin"),
    )
    /** Site version name of each recommended pick, by project. */
    val recommendedVersions: Map<String, String> = mapOf(
        "S705" to "V310.1.705.59.ULTRA.v1.8.0",
        "S865" to "V310.1.865.10.ULTRA.v1.7.0",
        "H25" to "V310.6.25.13.ULTRA",
        "H230" to "V152.6.230.5.ULTRA_FS",
        "H20" to "V152.6.20.126.ULTRA_FS",
        "S505" to "V310.6.505.190.ULTRA",
        "S45" to "V31.6.45.153.ULTRA",
        "S235" to "V31.6.235.138.ULTRA",
    )
    val recommendedFiles: Set<String> = recommendedByProject.values.flatten()
        .filter { it in packages && !isTester(it) && !isSuperseded(it) && !isWithheld(it) }
        .toSet()
    fun isRecommended(name: String): Boolean = name in recommendedFiles
    /** Recommended pick for [project]; borrowed-version earbuds get no offer. */
    fun recommendedForProject(project: String?, company: String? = null): List<String> =
        if (borrowsVersion(company)) emptyList()
        else project?.let { recommendedByProject[it.uppercase()] }
            ?.filter { isRecommended(it) } ?: emptyList()
    fun recommendedVersionForProject(project: String?, company: String? = null): String? =
        if (borrowsVersion(company)) null
        else project?.let { recommendedVersions[it.uppercase()] }
    private val testerFirmwarePattern = Regex("""(?i)\.ULTRA\.v\d+\.\d+T\d+""")
    /** True when the installed firmware string is a tester build. */
    fun isTesterFirmware(deviceFirmware: String?): Boolean {
        val fw = deviceFirmware ?: return false
        // Finished S705 ULTRA v1.9.0 is tester-gated on the site even
        // though its name carries no TEST marker.
        return isTester(fw) || testerFirmwarePattern.containsMatchIn(fw) ||
            fw.contains(".ULTRA.v1.9.0", ignoreCase = true)
    }
    /** True when [deviceFirmware] already is the recommended pick; never for borrowed. */
    fun isRecommendedInstalled(
        project: String?, deviceFirmware: String?, company: String? = null,
    ): Boolean {
        val version = recommendedVersionForProject(project, company) ?: return false
        val fw = deviceFirmware ?: return false
        if (isTesterFirmware(fw)) return false
        return fw.contains(version.removeSuffix("_FS"), ignoreCase = true)
    }

    /**
     * True when [deviceFirmware] runs exactly a confirmed base version: the
     * version token must not be glued to more digits/dots on either side, so
     * base `310.1.705.59` does not match firmware `310.1.705.590` or
     * `1310.1.705.59`, while `V310.1.705.59.ULTRA.v1.7.0` still counts.
     */
    fun testerBaseMatches(from: List<String>, deviceFirmware: String?): Boolean {
        val fw = deviceFirmware ?: return false
        return from.any { base ->
            var at = fw.indexOf(base)
            var matched = false
            while (at >= 0 && !matched) {
                val beforeOk = at == 0 || (fw[at - 1] !in '0'..'9' && fw[at - 1] != '.')
                val end = at + base.length
                val afterOk = end == fw.length || (fw[end] !in '0'..'9' &&
                    !(fw[end] == '.' && end + 1 < fw.length && fw[end + 1] in '0'..'9'))
                matched = beforeOk && afterOk
                at = if (matched) -1 else fw.indexOf(base, at + 1)
            }
            matched
        }
    }

    /**
     * True when [deviceFirmware] already runs a base version this tester
     * build is confirmed from. Borrowed-version earbuds are never
     * allowed, even on a confirmed base: the version is not theirs.
     */
    fun testerAllowed(name: String, deviceFirmware: String?, company: String? = null): Boolean {
        if (borrowsVersion(company)) return false
        val from = testerFromVersions[name] ?: return false
        return testerBaseMatches(from, deviceFirmware)
    }

    /**
     * True when [deviceFirmware] runs a start version this build may
     * go on top of, tester or finished-but-limited (Studio 2.6.0
     * `runsStartVersion`). Builds without start versions: true.
     * Borrowed-version earbuds are never allowed.
     */
    fun limitedAllowed(name: String, deviceFirmware: String?, company: String? = null): Boolean {
        if (borrowsVersion(company)) return false
        val from = limitedFromVersions[name] ?: return true
        return testerBaseMatches(from, deviceFirmware)
    }

    /** Earbuds already have iCloud Connect (their version says so). */
    fun hasIcloudConnect(deviceFirmware: String?): Boolean =
        deviceFirmware?.contains("ICLOUD", ignoreCase = true) == true

    /**
     * Projects whose recommended pick itself brings iCloud Connect
     * (ULTRA on S705/S865), so suggesting it takes nothing away.
     */
    val recommendedHasIcloud: Set<String> = setOf("S705", "S865")

    /**
     * Studio 2.6.0 "chosen": they run a finished build with iCloud
     * Connect and the recommended pick would take it away, so the
     * pick is a way back, never suggested as an update.
     */
    fun chosenOverRecommended(
        project: String?, deviceFirmware: String?, company: String? = null,
    ): Boolean {
        if (borrowsVersion(company) || project == null) return false
        if (project.uppercase() in recommendedHasIcloud) return false
        if (recommendedForProject(project, company).isEmpty()) return false
        if (isRecommendedInstalled(project, deviceFirmware, company)) return false
        return hasIcloudConnect(deviceFirmware)
    }
}
