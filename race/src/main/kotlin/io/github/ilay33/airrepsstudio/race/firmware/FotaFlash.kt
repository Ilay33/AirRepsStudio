package io.github.ilay33.airrepsstudio.race.firmware

import io.github.ilay33.airrepsstudio.race.protocol.RaceFrame
import io.github.ilay33.airrepsstudio.race.protocol.RaceID
import io.github.ilay33.airrepsstudio.race.protocol.RacePacket
import io.github.ilay33.airrepsstudio.race.protocol.RaceType
import io.github.ilay33.airrepsstudio.race.protocol.bytesOf
import io.github.ilay33.airrepsstudio.race.protocol.le16
import io.github.ilay33.airrepsstudio.race.protocol.le32
import io.github.ilay33.airrepsstudio.race.protocol.u16
import io.github.ilay33.airrepsstudio.race.protocol.u8
import io.github.ilay33.airrepsstudio.race.sound.from

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import java.security.MessageDigest

data class FotaProgress(val percent: Int, val message: String)

/** Channel BudsSession provides: serialized request/response plus raw send. */
interface FotaChannel {
    val connected: Boolean
    suspend fun request(frame: ByteArray, timeoutMillis: Long, match: (RacePacket) -> Boolean): RacePacket
    fun send(frame: ByteArray)
    /** Non-zero commit rejection status if the buds sent one, else null. */
    fun commitRejection(): Int?
}

/**
 * AB157x dual-bud TWS FOTA, ported from AirReps Studio `flashTwsFota`
 * (which mirrors FlyCC's stage queue). Same package to both buds.
 * Preflight refuses before anything is written: package SHA-256, AB1571
 * target chip, project match, both batteries known and >= min, partner
 * present. Staging is erased/programmed/read back on both buds and
 * integrity-checked before commit; commit waits for the reboot.
 * Interrupted transfers resume: staging sectors already holding this exact
 * package (0x0431 SHA-256) are kept, the rest erased/programmed; a resumed
 * copy that fails verification is rewritten in full. See [FotaResume].
 */
class FotaFlash(
    private val channel: FotaChannel,
    private val onProgress: (FotaProgress) -> Unit,
) {
    private var fotaStarted = false

    private fun frame(cmd: Int, payload: ByteArray = ByteArray(0)): ByteArray =
        RaceFrame.encode(RaceType.COMMAND, cmd, payload,
            if (fotaStarted) RaceFrame.START_FOTA else RaceFrame.START)

    private suspend fun step(label: String, cmd: Int, payload: ByteArray, type: RaceType, timeoutMs: Long): RacePacket {
        try {
            return channel.request(frame(cmd, payload), timeoutMs) { it.id == cmd && it.type == type }
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) { throw IllegalStateException("$label: ${e.message}") }
    }

    private fun requireOk(label: String, resp: RacePacket) {
        if (resp.payload.isNotEmpty() && resp.payload.u8(0) != 0) {
            throw IllegalStateException("$label rejected by the earbuds (status 0x${resp.payload.u8(0).toString(16)}).")
        }
    }

    private val retryWaits = longArrayOf(600, 2000, 5000, 9000)

    private suspend fun retrying(
        label: String, cmd: Int, frame: ByteArray, type: RaceType, timeoutMs: Long,
        addrOffset: Int, addr: Long, onWait: (Int, String) -> Unit,
    ) {
        var lastWhy = ""
        for (attempt in 0..retryWaits.size) {
            if (attempt > 0) { onWait(attempt, lastWhy); delay(retryWaits[attempt - 1]) }
            try {
                val resp = channel.request(frame, timeoutMs) { f ->
                    if (f.id != cmd || f.type != type) false
                    else if (f.payload.size < addrOffset + 4) true
                    else u32(f.payload, addrOffset) == addr
                }
                val pagesAccepted = cmd != 0x0402 || (resp.payload.size >= 3 && resp.payload.u8(2) > 0)
                if ((resp.payload.isEmpty() || resp.payload.u8(0) == 0) && pagesAccepted) return
                lastWhy = if (resp.payload.isNotEmpty() && resp.payload.u8(0) != 0)
                    "status 0x${resp.payload.u8(0).toString(16)}" else "write queue full (0 pages accepted)"
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                if (!channel.connected) waitForReconnect(label)
                lastWhy = e.message ?: "timeout"
            }
        }
        throw IllegalStateException("$label failed after ${retryWaits.size + 1} tries ($lastWhy).")
    }

    private suspend fun retryingRelay(
        label: String, frame: () -> ByteArray, addr: Long, onWait: (Int, String) -> Unit,
    ): Boolean {
        var lastWhy = ""
        for (attempt in 0..retryWaits.size) {
            if (attempt > 0) { onWait(attempt, lastWhy); delay(retryWaits[attempt - 1]) }
            try {
                val resp = channel.request(frame(), 9000) { f ->
                    if (f.id != RaceID.RELAY) false
                    else if (f.type == RaceType.RESPONSE) f.payload.size == 1 && f.payload.u8(0) != 0
                    else if (f.type != RaceType.INDICATION) false
                    else f.payload.size >= 8 && f.payload.u16(6) == 0x0402 &&
                        (f.payload.size < 15 || u32(f.payload, 11) == addr)
                }
                val p = resp.payload
                if (resp.type == RaceType.RESPONSE) return false
                val status = if (p.size > 8) p.u8(8) else 0xFF
                val count = if (p.size > 10) p.u8(10) else 0
                if (p.u8(3) == RaceType.RESPONSE.raw && status == 0 && count > 0) return true
                lastWhy = if (status != 0) "status 0x${status.toString(16)}" else "relay queue full"
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                if (!channel.connected) waitForReconnect(label)
                lastWhy = e.message ?: "timeout"
            }
        }
        throw IllegalStateException("$label failed after ${retryWaits.size + 1} tries ($lastWhy).")
    }

    /**
     * A bud dropped mid-transfer: wait for the link to come back (nothing is
     * committed meanwhile) instead of failing at once. Timeout = fail safe.
     */
    private suspend fun waitForReconnect(label: String) {
        val started = System.currentTimeMillis()
        while (!channel.connected) {
            val waited = System.currentTimeMillis() - started
            if (waited > RECONNECT_WAIT_MS) throw IllegalStateException(LINK_DROPPED)
            onProgress(FotaProgress(50,
                "Waiting for the earbuds to reconnect… (${waited / 1000} s, $label). " +
                    "Nothing is committed yet; keep both buds out of the case, near the phone."))
            delay(1000)
        }
    }

    private suspend fun writeState(state: Int) {
        val label = "Write FOTA state 0x${state.toString(16)}"
        requireOk(label, step(label, 0x1C06, le16(state), RaceType.RESPONSE, 5000))
    }

    private suspend fun writeTwsState(state: Int) {
        val label = "Write TWS FOTA state 0x${state.toString(16)}"
        requireOk(label, step(label, 0x1C13, le16(state) + le16(state), RaceType.INDICATION, 5000))
    }
    /** Thrown when a resumed copy can't be finished: caller rewrites in full. */
    private class ResumeRetry : Exception()

    suspend fun flash(
        data: ByteArray, deviceFirmware: String?,
        batteryLeft: Int?, batteryRight: Int?, minBatteryPercent: Int = 20,
        company: String? = null, fileName: String? = null,
    ): FotaPackageInfo = try {
        flashInternal(data, deviceFirmware, batteryLeft, batteryRight, minBatteryPercent, company, fileName, allowResume = true)
    } catch (_: ResumeRetry) {
        // Continued copy failed: reject it and write everything again, like a
        // first attempt (fresh instance = fresh FOTA head state, preflight rerun).
        ResumeRecords.rejectStagedCopy(data, PAIR)
        onProgress(FotaProgress(3,
            "The part that was already there could not be continued. Writing everything again…"))
        FotaFlash(channel, onProgress)
            .flashInternal(data, deviceFirmware, batteryLeft, batteryRight, minBatteryPercent, company, fileName, allowResume = false)
    }

    private suspend fun flashInternal(
        data: ByteArray, deviceFirmware: String?,
        batteryLeft: Int?, batteryRight: Int?, minBatteryPercent: Int,
        company: String?,
        fileName: String?,
        allowResume: Boolean,
    ): FotaPackageInfo {
        // Borrowed version first, before package parsing and every other
        // gate (held/tester/sound-wiping): the version does not name
        // these earbuds' board, so no file may be written to them.
        require(!FirmwareCatalog.borrowsVersion(company)) {
            FirmwareCatalog.borrowedVersionReason(company)
        }
        onProgress(FotaProgress(0, "Verifying FOTA package SHA-256…"))
        val pkg = FotaPackage.parse(data)
        require(pkg.sha256Valid) { "FOTA package failed SHA-256 integrity check — file may be corrupt." }
        require(!FirmwareCatalog.isWithheldHeaderSha(pkg.headerSha256)) {
            "This build is held back by AirReps Studio pending hardware confirmation and is not flashable. Nothing was written."
        }
        // Start-version gate by header SHA (Studio 2.6.0): tester
        // builds and finished-but-limited ones (onlyFrom, e.g. the
        // Pro 2 V5.2 TB iCloud Connect build) keep it as local or
        // renamed files.
        FirmwareCatalog.limitedHeaderShas[pkg.headerSha256.lowercase()]?.let { from ->
            require(FirmwareCatalog.testerBaseMatches(from, deviceFirmware)) {
                "This version only goes on earbuds already running ${from.joinToString(" / ")}. " +
                    "Your earbuds run ${deviceFirmware ?: "unknown"}. Nothing was written."
            }
        }
        // Name check too, like MaxPreflight: a TEST/tester-named file
        // whose header SHA is not cataloged still needs a confirmed
        // base (unknown tester builds are never allowed), and a
        // finished-but-limited file keeps its start versions.
        require(fileName == null ||
            ((!FirmwareCatalog.isTester(fileName) ||
                FirmwareCatalog.testerAllowed(fileName, deviceFirmware, company)) &&
                FirmwareCatalog.limitedAllowed(fileName, deviceFirmware, company))) {
            "This version only goes on earbuds already running a confirmed start version. " +
                "Your earbuds run ${deviceFirmware ?: "unknown"}. Nothing was written."
        }
        require(!FirmwareCatalog.updateWipesSounds(pkg.targetProject) &&
            !FirmwareCatalog.updateWipesSounds(FirmwareFileVerify.extractProjectCode(deviceFirmware))) {
            FirmwareCatalog.soundWipingReason(pkg.targetProject
                ?: FirmwareFileVerify.extractProjectCode(deviceFirmware))
        }
        require(pkg.isAB1571Compatible) {
            "Target chip mismatch: package is for \"${pkg.targetChip ?: "unknown"}\", expected AB1571*."
        }
        val deviceProject = FirmwareFileVerify.extractProjectCode(deviceFirmware)
        require(deviceProject != null) { "Earbuds project unknown — connect first. Nothing was written." }
        require(pkg.targetProject == deviceProject) {
            "Project mismatch: package ${pkg.targetProject ?: "unknown"} != device $deviceProject. Nothing was written."
        }
        require(batteryLeft != null && batteryRight != null) {
            "Battery level could not be read (L: ${batteryLeft ?: "unknown"}, R: ${batteryRight ?: "unknown"}). Nothing was written."
        }
        require(batteryLeft >= minBatteryPercent && batteryRight >= minBatteryPercent) {
            "Battery too low (L: $batteryLeft%, R: $batteryRight%). Charge both earbuds above $minBatteryPercent% before flashing."
        }
        val peer = waitForPeer() ?: throw IllegalStateException(
            "Both buds must be connected. Take both out of the case and wait until both batteries show. Nothing was written.")

        onProgress(FotaProgress(2, "Querying FOTA flash partitions…"))
        val partResp = step("Query FOTA partition", 0x1C14, bytesOf(0), RaceType.INDICATION, 5000)
        requireOk("Query FOTA partition", partResp)
        require(partResp.payload.size >= 20) { "Query FOTA partition: short reply (${partResp.payload.size} bytes)." }
        val storage = partResp.payload.u8(2)
        val agentStart = u32(partResp.payload, 3)
        val agentLen = u32(partResp.payload, 7)
        val partnerStart = u32(partResp.payload, 12).takeIf { it != 0L } ?: agentStart
        val partnerLen = u32(partResp.payload, 16)
        fun startFor(role: Int) = if (role == 0) agentStart else partnerStart
        require(storage == 1 || agentStart != 0L) { "Earbuds reported an empty FOTA partition." }
        val eraseLen = ((data.size + SECTOR - 1) / SECTOR) * SECTOR
        val sectors = eraseLen / SECTOR
        if (agentLen - SECTOR > 0 && eraseLen > agentLen - SECTOR)
            throw IllegalStateException("FOTA package exceeds the agent earbud's FOTA partition size.")
        if (partnerLen - SECTOR > 0 && eraseLen > partnerLen - SECTOR)
            throw IllegalStateException("FOTA package exceeds the partner earbud's FOTA partition size.")

        onProgress(FotaProgress(3, "Entering TWS FOTA mode…"))
        val partnerDst = peer
        try {
            fotaStarted = true
            val startResp = step("FOTA start", 0x1C08, bytesOf(3, 1), RaceType.INDICATION, 5000)
            if (startResp.payload.isNotEmpty() && startResp.payload.u8(0) != 0) fotaStarted = false
        } catch (e: CancellationException) { throw e } catch (_: Exception) {}
        try {
            step("Query transmit interval", 0x1C1C, bytesOf(1, 0), RaceType.INDICATION, 3000)
        } catch (e: CancellationException) { throw e } catch (_: Exception) {}

        suspend fun queryErased(role: Int): BooleanArray? {
            val q = ByteArray(10)
            q[0] = storage.toByte(); q[1] = role.toByte()
            le32(startFor(role)).copyInto(q, 2); le32(eraseLen.toLong()).copyInto(q, 6)
            return try {
                val r = channel.request(frame(0x0433, q), 6000) { f ->
                    f.id == 0x0433 && f.type == RaceType.INDICATION &&
                        f.payload.size >= 3 && f.payload.u8(2) == role
                }
                val p = r.payload
                if (p.u8(0) != 0 || p.size < 13) null
                else {
                    val bitmapLen = p.u16(11)
                    BooleanArray(sectors) { i ->
                        val idx = 13 + (i shr 3)
                        val byte = if (idx < 13 + bitmapLen && idx < p.size) p.u8(idx) else 0
                        byte and (0x80 shr (i and 7)) != 0
                    }
                }
            } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
        }
        onProgress(FotaProgress(4, "Checking which flash sectors are already blank…"))
        val agentErased = queryErased(0)
        val partnerErased = queryErased(1)

        onProgress(FotaProgress(4, "Starting FOTA transaction…"))
        requireOk("Start transaction", step("Start transaction", 0x1C0A, ByteArray(0), RaceType.RESPONSE, 5000))
        requireOk("Start TWS transaction", step("Start TWS transaction", 0x1C10, ByteArray(0), RaceType.INDICATION, 5000))
        writeState(0x0300); writeTwsState(0x0300)

        fun dualEraseFrame(aAddr: Long?, pAddr: Long?): ByteArray {
            val payload = ByteArray(18)
            payload[0] = storage.toByte()
            le32(if (aAddr == null) 0 else SECTOR.toLong()).copyInto(payload, 1)
            le32(aAddr ?: 0).copyInto(payload, 5)
            payload[9] = storage.toByte()
            le32(if (pAddr == null) 0 else SECTOR.toLong()).copyInto(payload, 10)
            le32(pAddr ?: 0).copyInto(payload, 14)
            return frame(0x0432, payload)
        }
        data class Page(val addr: Long, val data: ByteArray)
        fun pagesFor(base: Long): List<Page> {
            val out = mutableListOf<Page>()
            var off = 0
            while (off < data.size) {
                val page = ByteArray(256) { 0xFF.toByte() }
                data.copyInto(page, 0, off, minOf(off + 256, data.size))
                if (page.any { it.toInt() != -1 }) out += Page(base + off, page)
                off += 256
            }
            return out
        }
        val pages = pagesFor(agentStart)
        val partnerPages = pagesFor(partnerStart)
        fun pageProgramFrame(batch: List<Page>, fotaHead: Boolean): ByteArray {
            val payload = ByteArray(2 + batch.size * 261)
            payload[0] = storage.toByte(); payload[1] = batch.size.toByte()
            batch.forEachIndexed { i, p ->
                val o = 2 + i * 261
                payload[o] = FotaPackage.crc8Airoha(p.data).toByte()
                le32(p.addr).copyInto(payload, o + 1)
                p.data.copyInto(payload, o + 5)
            }
            return RaceFrame.encode(RaceType.COMMAND, 0x0402, payload,
                if (fotaHead) RaceFrame.START_FOTA else RaceFrame.START)
        }
        var sha0431 = true
        suspend fun deviceSha(role: Int, off: Int, len: Int): String? {
            if (!sha0431) return null
            val base = startFor(role)
            val q = ByteArray(10)
            q[0] = storage.toByte(); q[1] = role.toByte()
            le32(base + off).copyInto(q, 2); le32(len.toLong()).copyInto(q, 6)
            repeat(2) {
                try {
                    val r = channel.request(frame(0x0431, q), maxOf(5000L, (len / 65536 + 1) * 1000L)) { f ->
                        f.id == 0x0431 && f.type == RaceType.INDICATION &&
                            (f.payload.size < 7 || (f.payload.u8(2) == role && u32(f.payload, 3) == base + off))
                    }
                    if (r.payload.u8(0) == 0 && r.payload.size >= 43) {
                        return r.payload.copyOfRange(11, 43).joinToString("") { "%02x".format(it) }
                    }
                } catch (e: CancellationException) { throw e } catch (_: Exception) {}
            }
            sha0431 = false
            return null
        }
        fun hash(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        fun fileHash(off: Int, len: Int) = hash(data.copyOfRange(off, off + len))
        val ffHashes = mutableMapOf<Int, String>()
        fun ffHash(len: Int) = ffHashes.getOrPut(len) { hash(ByteArray(len) { 0xFF.toByte() }) }
        // sector states: 0 = already file, 1 = blank, 2 = dirty
        suspend fun classify(role: Int, onBlock: (Int) -> Unit): IntArray? {
            val out = mutableListOf<Int>()
            var b = 0
            while (b < data.size) {
                onBlock(b)
                val blockLen = minOf(BLOCK, data.size - b)
                val h = deviceSha(role, b, blockLen) ?: return null
                val n = (blockLen + SECTOR - 1) / SECTOR
                when (h) {
                    fileHash(b, blockLen) -> repeat(n) { out += 0 }
                    ffHash(blockLen) -> repeat(n) { out += 1 }
                    else -> {
                        var o = b
                        while (o < b + blockLen) {
                            val len = minOf(SECTOR, data.size - o)
                            val sh = deviceSha(role, o, len) ?: return null
                            out += when (sh) { fileHash(o, len) -> 0; ffHash(len) -> 1; else -> 2 }
                            o += SECTOR
                        }
                    }
                }
                b += BLOCK
            }
            return out.toIntArray()
        }
        suspend fun sectorState(role: Int, off: Int): Int? {
            val len = minOf(SECTOR, data.size - off)
            val h = deviceSha(role, off, len) ?: return null
            return when (h) { fileHash(off, len) -> 0; ffHash(len) -> 1; else -> 2 }
        }
        /**
         * What an interrupted attempt with this same file left behind, per bud.
         * The first sector holds the package's own SHA-256, so it only matches
         * when this exact file was being written. When neither bud has it,
         * nothing is resumed and both are written in full. `quick` classify:
         * after the first dirty sector in a block the rest count as dirty
         * (always safe: erased and written again).
         */
        suspend fun interruptedStates(scan: (String) -> (Int) -> Unit): Pair<IntArray?, IntArray?> {
            val agentFirst = sectorState(0, 0) ?: return null to null
            val partnerFirst = sectorState(1, 0)
            if (partnerFirst == null) sha0431 = true
            if (agentFirst != 0 && partnerFirst != 0) return null to null
            suspend fun quick(role: Int, who: String): IntArray? {
                val out = mutableListOf<Int>()
                var b = 0
                while (b < data.size) {
                    scan(who)(b)
                    val blockLen = minOf(BLOCK, data.size - b)
                    val h = deviceSha(role, b, blockLen) ?: return null
                    val n = (blockLen + SECTOR - 1) / SECTOR
                    when (h) {
                        fileHash(b, blockLen) -> repeat(n) { out += 0 }
                        ffHash(blockLen) -> repeat(n) { out += 1 }
                        else -> {
                            var restDirty = false
                            var o = b
                            while (o < b + blockLen) {
                                if (restDirty) out += 2 else {
                                    val st = sectorState(role, o) ?: return null
                                    out += st
                                    if (st == 2) restDirty = true
                                }
                                o += SECTOR
                            }
                        }
                    }
                    b += BLOCK
                }
                return out.toIntArray()
            }
            val agent = if (agentFirst == 2) null else quick(0, "agent")
            val partner = if (partnerFirst == null || partnerFirst == 2) null else quick(1, "partner")
            return agent to partner
        }
        var resumed = false
        fun canStartOver() = resumed && channel.connected

        var agentMatches: Boolean? = null
        var repairedSectors = 0
        for (pass in 1..MAX_PASSES) {
            val tag = if (pass > 1) "Pass $pass: " else ""
            if (pass > 1) { writeState(0x0300); writeTwsState(0x0300) }
            fun scan(who: String) = { b: Int ->
                onProgress(FotaProgress(5, "${tag}Checking $who flash contents (${b * 100 / data.size}%)…"))
            }
            val found = when {
                pass > 1 -> classify(0, scan("agent")) to classify(1, scan("partner"))
                allowResume && ResumeRecords.mayResume(data, PAIR) -> interruptedStates(::scan)
                else -> null to null
            }
            var agentState = found.first
                ?: IntArray(sectors) { i -> if (pass == 1 && agentErased?.getOrNull(i) == true) 1 else 2 }
            var partnerState = found.second
                ?: IntArray(sectors) { i -> if (pass == 1 && partnerErased?.getOrNull(i) == true) 1 else 2 }
            if (pass == 1) {
                // Answers missed while looking must not switch off read-back.
                sha0431 = true
                val kept = agentState.count { it == 0 } + partnerState.count { it == 0 }
                resumed = ResumeRecords.mayContinueFrom(data, PAIR, kept)
                // Agent only relays writes to partner sectors erased in this
                // transaction, so blank sectors are erased again as well:
                // anything not proven "file" is redone.
                if (!resumed) {
                    agentState = IntArray(sectors) { 2 }
                    partnerState = IntArray(sectors) { 2 }
                } else {
                    val share = maxOf(1, kept * 100 / (sectors * 2))
                    onProgress(FotaProgress(5,
                        "Resuming: $share% of this update is already on the earbuds. Continuing from there…"))
                }
            }
            val agentTodo = agentState.indices.filter { agentState[it] != 0 }
                .map { agentStart + it * SECTOR }
            val partnerTodo = partnerState.indices.filter { partnerState[it] != 0 }
                .map { partnerStart + it * SECTOR }
            val eraseCmds = maxOf(agentTodo.size, partnerTodo.size)
            val skipped = sectors - eraseCmds
            if (pass > 1) repairedSectors += agentTodo.size
            var paceMs = ERASE_PACE_MS
            for (c in 0 until eraseCmds) {
                val aAddr = agentTodo.getOrNull(c)
                val pAddr = partnerTodo.getOrNull(c)
                val done = skipped + c
                try {
                    retrying("Erase sector 0x${(aAddr ?: pAddr)!!.toString(16)}", 0x0432,
                        dualEraseFrame(aAddr, pAddr), RaceType.INDICATION, 8000, 6, aAddr ?: 0) { n, why ->
                        paceMs = ERASE_PACE_BUSY_MS
                        onProgress(FotaProgress(5 + done * 10 / sectors,
                            "${tag}Earbuds busy at sector ${done + 1}/$sectors ($why) — retrying $n/${retryWaits.size}…"))
                    }
                } catch (e: CancellationException) { throw e }
                catch (e: Exception) {
                    // Continuing can need an erase on one bud only, which not
                    // every firmware may accept: rewrite in full instead.
                    if (canStartOver() && (aAddr == null || pAddr == null)) throw ResumeRetry()
                    throw IllegalStateException("${e.message} Sectors erased so far are kept — " +
                        "put both buds in the case for 5 s, take them out, reconnect and start again to resume.")
                }
                if (c % 8 == 0 || c + 1 == eraseCmds) {
                    onProgress(FotaProgress(5 + (done + 1) * 10 / sectors,
                        "${tag}Erasing staging flash on both buds (${done + 1}/$sectors)…" +
                            if (skipped > 0) " · $skipped already blank or correct" else ""))
                }
                if (paceMs > 0) delay(paceMs)
            }
            writeState(0x0301); writeTwsState(0x0301); writeState(0x0310)
            val erasedAgent = agentTodo.map { ((it - agentStart) / SECTOR).toInt() }.toSet()
            val todo = pages.filter { ((it.addr - agentStart) / SECTOR).toInt() in erasedAgent }
            var written = 0
            var i = 0
            while (i < todo.size) {
                val batch = todo.subList(i, minOf(i + PAGES_PER_WRITE, todo.size))
                retrying("Write 0x${batch[0].addr.toString(16)}", 0x0402,
                    pageProgramFrame(batch, fotaHead = true), RaceType.RESPONSE, 5000, 3, batch[0].addr) { n, why ->
                    onProgress(FotaProgress(15 + written * 40 / maxOf(1, todo.size),
                        "${tag}Earbuds busy at page ${written + 1}/${todo.size} ($why) — retrying $n/${retryWaits.size}…"))
                }
                written += batch.size
                if ((i / PAGES_PER_WRITE) % 8 == 0 || written == todo.size) {
                    onProgress(FotaProgress(15 + written * 40 / maxOf(1, todo.size),
                        "${tag}Writing firmware to the first bud ($written/${todo.size} pages)…"))
                }
                i += PAGES_PER_WRITE
            }
            onProgress(FotaProgress(55, "${tag}Reading back the first bud to confirm every page landed…"))
            val h = deviceSha(0, 0, data.size)
            agentMatches = if (h == null) null else h == fileHash(0, data.size)
            if (agentMatches != false) break
            if (pass == MAX_PASSES) {
                if (canStartOver()) throw ResumeRetry()
                throw IllegalStateException(
                "The agent bud's flash still differs from the firmware file after $MAX_PASSES erase-and-write passes. " +
                    "Put both buds in the case for 5 s, take them out, reconnect and start again.")
            }
        }
        val dstCandidates = listOf(partnerDst, AWS_PEER_TYPE to 0x06, 0 to 2).distinct()
        var dstIdx = 0
        suspend fun relayBatch(batch: List<Page>, onWait: (Int, String) -> Unit) {
            val inner = pageProgramFrame(batch, fotaHead = false)
            while (true) {
                val dst = dstCandidates[dstIdx]
                val ok = retryingRelay("Partner write 0x${batch[0].addr.toString(16)}", {
                    frame(RaceID.RELAY, bytesOf(dst.first, dst.second) + inner)
                }, batch[0].addr, onWait)
                if (ok) return
                if (++dstIdx >= dstCandidates.size) throw IllegalStateException(
                    "Partner write: the first bud refused to relay to the second bud on every known address " +
                        "(${dstCandidates.joinToString(", ") { "${it.first}/${it.second}" }}).")
            }
        }
        suspend fun partnerMatchesNow(): Boolean? {
            val h = deviceSha(1, 0, data.size) ?: return null
            return h == fileHash(0, data.size)
        }
        var partnerMatches = partnerMatchesNow()
        var relayedPages = 0
        var rpass = 1
        while (partnerMatches != true && rpass <= MAX_PASSES) {
            val tag = if (rpass > 1) "Partner pass $rpass: " else ""
            writeState(0x0310)
            val st = classify(1) { b ->
                onProgress(FotaProgress(55, "${tag}Checking the second bud's flash (${b * 100 / data.size}%)…"))
            } ?: IntArray(sectors) { if (rpass == 1) 1 else 2 }
            for (idx in st.indices) {
                if (st[idx] != 2) continue
                val pAddr = partnerStart + idx * SECTOR
                retrying("Erase partner sector 0x${pAddr.toString(16)}", 0x0432,
                    dualEraseFrame(null, pAddr), RaceType.INDICATION, 8000, 6, 0) { _, _ -> }
                delay(ERASE_PACE_MS)
            }
            val todo = partnerPages.filter { st[((it.addr - partnerStart) / SECTOR).toInt()] != 0 }
            var written = 0
            var i = 0
            while (i < todo.size) {
                val batch = todo.subList(i, minOf(i + PAGES_PER_WRITE, todo.size))
                relayBatch(batch) { n, why ->
                    onProgress(FotaProgress(56 + written * 36 / maxOf(1, todo.size),
                        "${tag}Second bud busy at page ${written + 1}/${todo.size} ($why) — retrying $n/${retryWaits.size}…"))
                }
                written += batch.size; relayedPages += batch.size
                if ((i / PAGES_PER_WRITE) % 8 == 0 || written == todo.size) {
                    onProgress(FotaProgress(56 + written * 36 / maxOf(1, todo.size),
                        "${tag}Writing firmware to the second bud through the first ($written/${todo.size} pages)…"))
                }
                i += PAGES_PER_WRITE
            }
            onProgress(FotaProgress(92, "${tag}Reading back the second bud…"))
            partnerMatches = partnerMatchesNow()
            if (partnerMatches == null) break
            rpass++
        }
        if (partnerMatches == false) {
            if (canStartOver()) throw ResumeRetry()
            throw IllegalStateException(
                "The second bud's flash still differs from the firmware file after $MAX_PASSES relay passes. " +
                    "Put both buds in the case for 5 s, take them out, reconnect and start again.")
        }
        val readBack = "Read-back: first bud ${if (agentMatches == null) "not checked" else "matches the file"}" +
            ", second bud ${if (partnerMatches == null) "not checked" else "matches the file"}" +
            (if (relayedPages > 0) " ($relayedPages pages relayed)" else "") +
            (if (repairedSectors > 0) ", $repairedSectors sector(s) re-done" else "") + "."

        onProgress(FotaProgress(94, "Verifying staged firmware SHA-256 on both buds…"))
        val partnerCheck = step("Second bud integrity check", 0x1C01, bytesOf(1, 1, storage), RaceType.INDICATION, 30000)
        if (partnerCheck.payload.isEmpty() || partnerCheck.payload.u8(0) != 0) {
            if (canStartOver()) throw ResumeRetry()
            throw IllegalStateException(
                "The second bud rejected its staged firmware — installing now would leave the buds on mismatched firmware. $readBack")
        }
        writeTwsState(0x0311)
        val check = step("Integrity check", 0x1C01, bytesOf(1, 0, storage), RaceType.INDICATION, 30000)
        if (check.payload.isEmpty() || check.payload.u8(0) != 0) {
            if (canStartOver()) throw ResumeRetry()
            throw IllegalStateException(
                if (agentMatches == true)
                    "The earbuds refused this firmware build even though their flash matches the file byte-for-byte. $readBack"
                else "Earbuds rejected the staged firmware integrity check. $readBack")
        }
        ResumeRecords.acceptStagedCopy(data, PAIR)
        writeState(0x0311)
        val queryStateResp = try {
            step("Query TWS state", 0x1C12, ByteArray(0), RaceType.INDICATION, 3000)
        } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
        if (queryStateResp != null && queryStateResp.payload.size >= 5 && queryStateResp.payload.u8(0) == 0) {
            val agentState = queryStateResp.payload.u16(1)
            val partnerState = queryStateResp.payload.u16(3)
            if (agentState != 0x0311 || partnerState != 0x0311) throw IllegalStateException(
                "Earbuds did not latch FOTA ready state before commit (agent 0x${agentState.toString(16)}, " +
                    "partner 0x${partnerState.toString(16)}, expected 0x311/0x311). " +
                    "Nothing was committed — put both buds in the case for 5 s, reconnect, and retry.")
        }

        onProgress(FotaProgress(98, "Staged & verified on both buds. Committing — earbuds will reboot…"))
        channel.send(frame(0x1C11))
        val started = System.currentTimeMillis()
        while (channel.connected) {
            channel.commitRejection()?.let { status ->
                throw IllegalStateException(
                    if (status == 1) "Commit rejected by the earbuds (status 0x1 — the FOTA session timed out or a bud lost sync). " +
                        "Your earbuds are still safe on their previous firmware; flash again to resume and commit."
                    else "Commit rejected by the earbuds (status 0x${status.toString(16)}). Your previous firmware is untouched.")
            }
            if (System.currentTimeMillis() - started > COMMIT_WAIT_MS)
                throw IllegalStateException("The earbuds accepted the install but didn't reboot within 10 minutes.")
            onProgress(FotaProgress(99,
                "Installing — the buds finish the update and reboot on their own " +
                    "(${(System.currentTimeMillis() - started) / 1000} s). Keep them out of the case."))
            delay(1000)
        }
        onProgress(FotaProgress(100, "Earbuds rebooted into the new firmware."))
        return pkg
    }

    private suspend fun waitForPeer(): Pair<Int, Int>? {
        // A dropped bud gets time to come back before we fail safe (no commit).
        repeat(60) { i ->
            if (i == 4) onProgress(FotaProgress(1,
                "Waiting for the second bud… take both buds out of the case, near the phone."))
            if (!channel.connected) return null
            try {
                val resp = channel.request(frame(RaceID.TARGETS), 1500) { it.id == RaceID.TARGETS }
                val p = resp.payload
                var o = 0
                while (o + 1 < p.size) {
                    if (p.u8(o) == AWS_PEER_TYPE) return p.u8(o) to p.u8(o + 1)
                    o += 2
                }
            } catch (e: CancellationException) { throw e } catch (_: Exception) {}
            if (i < 59) delay(1000)
        }
        return null
    }

    companion object {
        private const val SECTOR = 4096
        private const val BLOCK = 16 * SECTOR
        private const val PAGES_PER_WRITE = 2
        private const val ERASE_PACE_MS = 40L
        private const val ERASE_PACE_BUSY_MS = 250L
        private const val MAX_PASSES = 3
        private const val COMMIT_WAIT_MS = 10 * 60_000L
        private const val AWS_PEER_TYPE = 5
        private const val PAIR = "pair"
        private const val RECONNECT_WAIT_MS = 60_000L
        private const val LINK_DROPPED =
            "Bluetooth link dropped mid-update — nothing was committed. Reconnect both earbuds and retry."
    }
}

private fun u32(b: ByteArray, o: Int): Long =
    b.u8(o).toLong() or (b.u8(o + 1).toLong() shl 8) or
        (b.u8(o + 2).toLong() shl 16) or (b.u8(o + 3).toLong() shl 24)

