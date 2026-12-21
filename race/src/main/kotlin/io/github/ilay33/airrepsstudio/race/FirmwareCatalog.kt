package io.github.ilay33.airrepsstudio.race

/**
 * Firmware package catalog (file names only, all models). Packages are
 * downloaded on demand from the AirReps Studio site and cached in app
 * storage; nothing is bundled, so the APK stays small (all 51 packages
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
}
