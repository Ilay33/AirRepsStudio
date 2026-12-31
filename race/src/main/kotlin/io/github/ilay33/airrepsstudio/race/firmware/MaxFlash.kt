package io.github.ilay33.airrepsstudio.race.firmware

import io.github.ilay33.airrepsstudio.race.protocol.BudsSession
import io.github.ilay33.airrepsstudio.race.protocol.ExperimentalConfirmation
import io.github.ilay33.airrepsstudio.race.protocol.ExperimentalFamily
import io.github.ilay33.airrepsstudio.race.protocol.ExperimentalGate
import io.github.ilay33.airrepsstudio.race.protocol.OutgoingGuard
import io.github.ilay33.airrepsstudio.race.protocol.RaceFrame
import io.github.ilay33.airrepsstudio.race.protocol.RacePacket
import io.github.ilay33.airrepsstudio.race.protocol.RaceType
import io.github.ilay33.airrepsstudio.race.protocol.bytesOf
import io.github.ilay33.airrepsstudio.race.protocol.le32
import io.github.ilay33.airrepsstudio.race.protocol.u8
import io.github.ilay33.airrepsstudio.race.sound.from

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/**
 * AirPods Max TB flashing (single-unit AB1561M/AB1562/AB1563, projects H20/H230/H23),
 * ported from AirReps Studio v1.19.0 `flashSingleFota`/`runSingle1562Fota` + `flashGates.ts`
 * `planYfyFlash`. Not hardware-verified in this app: [BudsSession.flashMaxFirmware] only
 * runs it behind [ExperimentalGate] (explicit experimental confirmation + exact project
 * match) and [MaxPreflight] refuses held/tester/mismatched/dual-cup packages before
 * anything is written. A Max cannot be recovered from a failed flash (Studio advisory).
 *
 * The dual-cup H25 (separate chip per cup, left+right pair) is refused here: a single
 * image would update one cup. Pair flashing stays blocked until it can be verified.
 */
object MaxPreflight {
    val SINGLE_PROJECTS = setOf("H20", "H230", "H23")
    const val DUAL_CUP_PROJECT = "H25"
    val MAX_PROJECTS = SINGLE_PROJECTS + DUAL_CUP_PROJECT

    enum class Refusal {
        BORROWED_VERSION,
        NOT_CONFIRMED, UNKNOWN_DEVICE, UNKNOWN_PACKAGE, MISMATCH, DUAL_CUP_NEEDS_PAIR,
        SIDE_SPECIFIC, WITHHELD, TESTER_OTHER_VERSION, CHIP_MISMATCH, BATTERY, SOUND_WIPING,
    }

    sealed interface Plan {
        data class Ok(val project: String) : Plan
        data class Refused(val refusal: Refusal, val reason: String) : Plan
    }

    /** Airoha chip family from a chip string (Studio `classifyAirohaChipFamily`). */
    fun chipFamily(chip: String?): String {
        val u = chip?.uppercase() ?: return "unknown"
        return when {
            Regex("AB157[0-9X]|AB158[0-9X]").containsMatchIn(u) -> "AB157x"
            Regex("AB156[58]").containsMatchIn(u) -> "AB1568"
            Regex("AB156[123]").containsMatchIn(u) -> "AB1562"
            Regex("AB155[0-9]").containsMatchIn(u) -> "AB155x"
            else -> "unknown"
        }
    }

    fun isMaxProject(project: String?): Boolean = project?.uppercase() in MAX_PROJECTS

    /** Left/right hint in a file name (Studio `detectFotaSideHint`). */
    fun sideHint(fileName: String?): String? {
        val name = fileName ?: return null
        return when {
            Regex("""(?:^|[_\-\s.])(L|LEFT)(?:[_\-\s.]|$)""", RegexOption.IGNORE_CASE).containsMatchIn(name) -> "left"
            Regex("""(?:^|[_\-\s.])(R|RIGHT)(?:[_\-\s.]|$)""", RegexOption.IGNORE_CASE).containsMatchIn(name) -> "right"
            else -> null
        }
    }

    /**
     * Full preflight, enforced again inside the flasher. [identity] is the device project
     * the confirmation was given for; it must equal both the device and package projects.
     */
    fun plan(
        deviceProject: String?,
        deviceChip: String?,
        deviceFirmware: String?,
        pkg: FotaPackageInfo,
        fileName: String?,
        batteryPercent: Int?,
        confirmation: ExperimentalConfirmation?,
        minBatteryPercent: Int = 20,
        company: String? = null,
    ): Plan {
        // Borrowed version first, before sound-wiping and confirmation:
        // a confirmed project does not lift it (see FirmwareCatalog).
        if (FirmwareCatalog.borrowsVersion(company))
            return Plan.Refused(Refusal.BORROWED_VERSION,
                FirmwareCatalog.borrowedVersionReason(company))
        fun refused(r: Refusal, why: String) = Plan.Refused(r, "$why Nothing was written.")
        val device = deviceProject?.uppercase()
        val pack = pkg.targetProject?.uppercase()
            ?: FirmwareFileVerify.extractProjectCode(fileName)?.uppercase()
        if (FirmwareCatalog.updateWipesSounds(pack) || FirmwareCatalog.updateWipesSounds(device))
            return Plan.Refused(Refusal.SOUND_WIPING,
                FirmwareCatalog.soundWipingReason(pack ?: device))
        if (device == null) return refused(Refusal.UNKNOWN_DEVICE,
            "Headset project unknown — connect the Max first so the package can be checked against it.")
        if (pack == null) return refused(Refusal.UNKNOWN_PACKAGE,
            "Could not identify this package's project.")
        if (confirmation == null || !confirmation.confirmed ||
            confirmation.family != ExperimentalFamily.MAX || confirmation.identity != device
        ) return refused(Refusal.NOT_CONFIRMED,
            "Experimental Max flashing needs the explicit confirmation for this exact headset ($device).")
        if (FirmwareCatalog.isWithheldHeaderSha(pkg.headerSha256) ||
            (fileName != null && FirmwareCatalog.isWithheld(fileName))
        ) return refused(Refusal.WITHHELD,
            "This build is held back by AirReps Studio pending hardware confirmation and is not flashable.")
        // Start-version gate by header SHA (Studio 2.6.0): tester
        // and finished-but-limited builds keep it as local files.
        FirmwareCatalog.limitedHeaderShas[pkg.headerSha256.lowercase()]?.let { from ->
            if (!FirmwareCatalog.testerBaseMatches(from, deviceFirmware)) {
                return refused(Refusal.TESTER_OTHER_VERSION,
                    "This version only goes on a headset already running ${from.joinToString(" / ")}. " +
                        "This headset runs ${deviceFirmware ?: "unknown"}.")
            }
        }
        if (fileName != null &&
            ((FirmwareCatalog.isTester(fileName) &&
                !FirmwareCatalog.testerAllowed(fileName, deviceFirmware, company)) ||
                !FirmwareCatalog.limitedAllowed(fileName, deviceFirmware, company))
        ) return refused(Refusal.TESTER_OTHER_VERSION,
            "This version only goes on a headset already running a confirmed start version.")
        if (device == DUAL_CUP_PROJECT || pack == DUAL_CUP_PROJECT) {
            return refused(Refusal.DUAL_CUP_NEEDS_PAIR,
                "H25 has a separate chip in each ear cup and needs a matching left+right pair. " +
                    "A single image would update only one cup; pair flashing is not enabled yet.")
        }
        if (pack != device) return refused(Refusal.MISMATCH,
            "Project mismatch: package $pack != headset $device. Flashing it can brick the headset.")
        if (device !in SINGLE_PROJECTS) return refused(Refusal.MISMATCH,
            "Project $device is not a single-unit Max (H20/H230/H23).")
        sideHint(fileName)?.let { side ->
            return refused(Refusal.SIDE_SPECIFIC,
                "This file is for the $side side only and cannot be flashed as a single-unit image.")
        }
        // Chip: device must be AB1561/62/63 family; package must not target another family.
        if (chipFamily(deviceChip) != "AB1562") return refused(Refusal.CHIP_MISMATCH,
            "Headset chip ${deviceChip ?: "unknown"} is not the AB1561M/AB1562/AB1563 family this route is for.")
        val pkgFamily = chipFamily(pkg.targetChip)
        if (pkgFamily != "unknown" && pkgFamily != "AB1562") return refused(Refusal.CHIP_MISMATCH,
            "Target chip mismatch: package is for \"${pkg.targetChip}\", expected AB1561M/AB1562/AB1563.")
        if (!pkg.sha256Valid) return refused(Refusal.CHIP_MISMATCH,
            "FOTA package failed SHA-256 integrity check — file may be corrupt.")
        if (batteryPercent == null) return refused(Refusal.BATTERY,
            "Battery level could not be read. Wake the headset, refresh the battery reading and try again.")
        if (batteryPercent < minBatteryPercent) return refused(Refusal.BATTERY,
            "Battery too low ($batteryPercent%). Charge the headset above $minBatteryPercent% before flashing.")
        return Plan.Ok(device)
    }
}

/**
 * Single-unit AB1562 FOTA transfer (Studio `runSingle1562Fota`): partition query, start,
 * transaction, unlock, erase sectors, write 256 B pages (1 per command), integrity check,
 * ready state 0x0211, commit. Plain RACE frames throughout. No resume: an interrupted
 * copy is rewritten in full (safer than trusting staged pages on unverified hardware).
 * Every frame still passes [OutgoingGuard] in the session send path.
 */
class MaxFlash(
    private val channel: FotaChannel,
    private val onProgress: (FotaProgress) -> Unit,
) {
    private fun frame(cmd: Int, payload: ByteArray = ByteArray(0)): ByteArray =
        RaceFrame.encode(RaceType.COMMAND, cmd, payload)

    private suspend fun step(
        label: String, cmd: Int, payload: ByteArray, type: RaceType, timeoutMs: Long,
        match: (RacePacket) -> Boolean = { true },
    ): RacePacket = try {
        channel.request(frame(cmd, payload), timeoutMs) { it.id == cmd && it.type == type && match(it) }
    } catch (e: CancellationException) { throw e }
    catch (e: Exception) { throw IllegalStateException("$label: ${e.message}") }

    private fun okStatus(status: Int) = status == 0 || status == 0xD0 || status == 0xD1

    private fun requireOk(label: String, resp: RacePacket, single1562: Boolean = true) {
        if (resp.payload.isNotEmpty()) {
            val status = resp.payload.u8(0)
            val ok = if (single1562) okStatus(status) else status == 0
            if (!ok) throw IllegalStateException(
                "$label rejected by the headset (status 0x${status.toString(16)}).")
        }
    }

    suspend fun flashSingle(
        data: ByteArray,
        deviceProject: String?,
        deviceChip: String?,
        deviceFirmware: String?,
        fileName: String?,
        batteryPercent: Int?,
        confirmation: ExperimentalConfirmation?,
        company: String? = null,
    ): FotaPackageInfo {
        // Borrowed version refused before the package is even parsed.
        require(!FirmwareCatalog.borrowsVersion(company)) {
            FirmwareCatalog.borrowedVersionReason(company)
        }
        onProgress(FotaProgress(0, "Verifying FOTA package SHA-256…"))
        val pkg = FotaPackage.parse(data)
        when (val plan = MaxPreflight.plan(
            deviceProject, deviceChip, deviceFirmware, pkg, fileName, batteryPercent, confirmation,
            company = company,
        )) {
            is MaxPreflight.Plan.Refused -> throw IllegalStateException(plan.reason)
            is MaxPreflight.Plan.Ok -> Unit
        }
        onProgress(FotaProgress(3, "Querying Max FOTA flash partition…"))
        val partResp = step("Query FOTA partition", 0x1C00, bytesOf(0x01, 0xFF, 0x00),
            RaceType.INDICATION, 5000)
        require(partResp.payload.size >= 13) {
            "Query FOTA partition: short AB1562 reply (${partResp.payload.size} bytes). Nothing was written."
        }
        requireOk("Query FOTA partition", partResp, single1562 = false)
        require(partResp.payload.u8(1) >= 1) { "Headset reported zero FOTA partitions. Nothing was written." }
        val recipient = partResp.payload.u8(2)
        val storage = partResp.payload.u8(4)
        val partStart = u32(partResp.payload, 5)
        val partLen = u32(partResp.payload, 9)
        require(storage == 1 || partStart != 0L) { "Headset reported an empty FOTA partition. Nothing was written." }
        val eraseLen = ((data.size + SECTOR - 1) / SECTOR) * SECTOR
        require(partLen == 0L || eraseLen <= partLen) {
            "FOTA package (${data.size} B) exceeds the headset's FOTA partition ($partLen B). Nothing was written."
        }
        val sectors = eraseLen / SECTOR
        val pages = (data.size + 255) / 256

        onProgress(FotaProgress(5, "Entering single-unit Max FOTA mode…"))
        requireOk("FOTA start", step("FOTA start", 0x1C08, bytesOf(0x01, 0xFF), RaceType.INDICATION, 5000))
        requireOk("Start transaction",
            step("Start transaction", 0x1C0A, bytesOf(0x01, recipient), RaceType.INDICATION, 5000))
        requireOk("Unlock flash partition",
            step("Unlock flash partition", 0x0430, bytesOf(0x01, recipient, storage, 0x00),
                RaceType.INDICATION, 5000))

        for (i in 0 until sectors) {
            val addr = partStart + i * SECTOR
            val payload = bytesOf(0x01, recipient, storage) + le32(addr) + le32(SECTOR.toLong())
            retrying("Erase sector 0x${addr.toString(16)}", 0x0404, payload, RaceType.INDICATION, 8000, 4, addr) { n, why ->
                onProgress(FotaProgress(6 + (i * 14 / maxOf(1, sectors)),
                    "Headset busy erasing sector ${i + 1}/$sectors ($why) — retrying $n…"))
            }
            if (i % 8 == 0 || i + 1 == sectors) onProgress(FotaProgress(
                6 + ((i + 1) * 14 / maxOf(1, sectors)), "Erasing staging flash (${i + 1}/$sectors sectors)…"))
        }

        for (i in 0 until pages) {
            val addr = partStart + i * 256
            val page = ByteArray(256) { 0xFF.toByte() }
            data.copyOfRange(i * 256, minOf(data.size, (i + 1) * 256)).copyInto(page)
            val payload = bytesOf(storage, 1, FotaPackage.crc8Airoha(page)) + le32(addr) + page
            retrying("Write 0x${addr.toString(16)}", 0x0402, payload, RaceType.RESPONSE, 5000, 3, addr) { n, why ->
                onProgress(FotaProgress(20 + (i * 72 / maxOf(1, pages)),
                    "Headset busy at page ${i + 1}/$pages ($why) — retrying $n…"))
            }
            if (i % 16 == 0 || i + 1 == pages) onProgress(FotaProgress(
                20 + ((i + 1) * 72 / maxOf(1, pages)), "Writing firmware (${i + 1}/$pages pages)…"))
        }

        onProgress(FotaProgress(94, "Verifying staged firmware SHA-256…"))
        val check = step("Integrity check", 0x1C01, bytesOf(0x01, recipient, storage),
            RaceType.INDICATION, 30000)
        if (check.payload.isEmpty() || check.payload.u8(0) != 0) {
            throw IllegalStateException(
                "Headset rejected staged firmware integrity check " +
                    "(status 0x${(check.payload.firstOrNull()?.toInt()?.and(0xFF) ?: 0xFF).toString(16)}). " +
                    "Nothing was committed.")
        }
        requireOk("Write FOTA state 0x211",
            step("Write FOTA state 0x211", 0x1C06, bytesOf(0x01, recipient, 0x11, 0x02),
                RaceType.INDICATION, 5000))

        onProgress(FotaProgress(98, "Staged & verified. Committing — headset will reboot…"))
        channel.send(frame(0x1C02, bytesOf(0x01, recipient)))
        val started = System.currentTimeMillis()
        while (channel.connected) {
            channel.commitRejection()?.let { status ->
                throw IllegalStateException(
                    if (status == 21) "Commit rejected: headset battery is too low. Previous firmware is untouched."
                    else "Commit rejected by the headset (status 0x${status.toString(16)}). Previous firmware is untouched.")
            }
            if (System.currentTimeMillis() - started > COMMIT_WAIT_MS) {
                throw IllegalStateException("The headset accepted the install but didn't reboot within 10 minutes.")
            }
            onProgress(FotaProgress(99,
                "Installing — the headset finishes the update and reboots on its own " +
                    "(${(System.currentTimeMillis() - started) / 1000} s). Keep it near the phone."))
            delay(1000)
        }
        onProgress(FotaProgress(100, "Headset rebooted into the new firmware."))
        return pkg
    }

    private suspend fun retrying(
        label: String, cmd: Int, payload: ByteArray, type: RaceType, timeoutMs: Long,
        addrOffset: Int, addr: Long, onWait: (Int, String) -> Unit,
    ) {
        var lastWhy = ""
        for (attempt in 0..RETRY_WAITS.size) {
            if (attempt > 0) { onWait(attempt, lastWhy); delay(RETRY_WAITS[attempt - 1]) }
            try {
                val resp = channel.request(frame(cmd, payload), timeoutMs) { f ->
                    f.id == cmd && f.type == type &&
                        (f.payload.size < addrOffset + 4 || u32(f.payload, addrOffset) == addr)
                }
                val count = if (cmd == 0x0402 && resp.payload.size >= 3) resp.payload.u8(2) else 1
                if ((resp.payload.isEmpty() || okStatus(resp.payload.u8(0))) && count > 0) return
                lastWhy = if (count == 0) "write queue full (0 pages accepted)"
                    else "status 0x${resp.payload.u8(0).toString(16)}"
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                if (!channel.connected) throw IllegalStateException(
                    "Bluetooth link dropped mid-update — nothing was committed. Reconnect and start again.")
                lastWhy = e.message ?: "timeout"
            }
        }
        throw IllegalStateException("$label failed after ${RETRY_WAITS.size + 1} tries ($lastWhy). Nothing was committed.")
    }

    companion object {
        private const val SECTOR = 4096
        private const val COMMIT_WAIT_MS = 10 * 60_000L
        private val RETRY_WAITS = longArrayOf(500, 1500, 3500, 6000)
    }
}

private fun u32(b: ByteArray, o: Int): Long =
    b.u8(o).toLong() or (b.u8(o + 1).toLong() shl 8) or
        (b.u8(o + 2).toLong() shl 16) or (b.u8(o + 3).toLong() shl 24)
