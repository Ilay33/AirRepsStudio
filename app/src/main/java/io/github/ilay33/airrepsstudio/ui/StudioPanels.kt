package io.github.ilay33.airrepsstudio.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ilay33.airrepsstudio.AppModel
import io.github.ilay33.airrepsstudio.R
import io.github.ilay33.airrepsstudio.race.protocol.BudsState
import io.github.ilay33.airrepsstudio.race.firmware.FirmwareCatalog
import io.github.ilay33.airrepsstudio.race.firmware.FotaProgress
import io.github.ilay33.airrepsstudio.race.firmware.NodCorrection
import io.github.ilay33.airrepsstudio.race.firmware.S52Sounds
import io.github.ilay33.airrepsstudio.race.firmware.TestBuilds
import io.github.ilay33.airrepsstudio.race.firmware.TwoDevices
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Studio panels: guided S52 panel (Firmware), test-build Lab
 * panels (nod v1.8T8/v1.9 family / two devices v1.8T12), and help notes.
 * Logic/safety stays in race (S52Sounds, TestBuilds, BudsSession gates);
 * this file only wires buttons to those APIs. Glass cards, scroll titles
 * untouched.
 */

@Composable
private fun NoteText(text: String) {
    Text(text, color = StudioDesign.secondary, fontSize = 12.sp, lineHeight = 17.sp)
}

@Composable
private fun BodyText(text: String) {
    Text(text, color = StudioDesign.text, fontSize = 13.sp, lineHeight = 18.sp)
}

/** Rename + BES/Realtek + Huilian/HR-on-iPhone + duplicate-entry notes, shared by Help and Report known fixes. */
@Composable
internal fun HelpNotes() {
    Spacer(Modifier.height(10.dp))
    Text(stringResource(R.string.panel_help_empty_list_title), color = StudioDesign.text,
        fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(2.dp))
    NoteText(stringResource(R.string.panel_help_empty_list_body))
    Spacer(Modifier.height(10.dp))
    Text(stringResource(R.string.panel_help_rename_title), color = StudioDesign.text,
        fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(2.dp))
    NoteText(stringResource(R.string.panel_help_rename_body))
    Spacer(Modifier.height(10.dp))
    Text(stringResource(R.string.panel_help_bes_title), color = StudioDesign.text,
        fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(2.dp))
    NoteText(stringResource(R.string.panel_help_bes_body))
    Spacer(Modifier.height(10.dp))
    Text(stringResource(R.string.panel_help_huilian_title), color = StudioDesign.text,
        fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(2.dp))
    NoteText(stringResource(R.string.panel_help_huilian_body))
    Spacer(Modifier.height(10.dp))
    Text(stringResource(R.string.panel_help_huilian_recovery_title), color = StudioDesign.text,
        fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(2.dp))
    NoteText(stringResource(R.string.panel_help_huilian_recovery_body))
    Spacer(Modifier.height(10.dp))
    Text(stringResource(R.string.panel_help_hr_iphone_title), color = StudioDesign.text,
        fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(2.dp))
    NoteText(stringResource(R.string.panel_help_hr_iphone_body))
    Spacer(Modifier.height(10.dp))
    Text(stringResource(R.string.panel_help_duplicate_title), color = StudioDesign.text,
        fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(2.dp))
    NoteText(stringResource(R.string.panel_help_duplicate_body))
    Spacer(Modifier.height(10.dp))
    Text(stringResource(R.string.panel_help_max_h22_title), color = StudioDesign.text,
        fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(2.dp))
    NoteText(stringResource(R.string.panel_help_max_h22_body))
    Spacer(Modifier.height(10.dp))
    Text(stringResource(R.string.panel_help_no_update_title), color = StudioDesign.text,
        fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(2.dp))
    NoteText(stringResource(R.string.panel_help_no_update_body))
    Spacer(Modifier.height(10.dp))
    Text(stringResource(R.string.panel_help_airoha_title), color = StudioDesign.text,
        fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(2.dp))
    NoteText(stringResource(R.string.panel_help_airoha_body))
    Spacer(Modifier.height(10.dp))
    Text(stringResource(R.string.panel_help_two_devices_title), color = StudioDesign.text,
        fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(2.dp))
    NoteText(stringResource(R.string.panel_help_two_devices_body))
    Spacer(Modifier.height(10.dp))
    Text(stringResource(R.string.panel_help_tried_title), color = StudioDesign.text,
        fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(2.dp))
    NoteText(stringResource(R.string.panel_help_tried_body))
}

/**
 * Guided S52 (Pro 2 V5.2 TB, AB1562F) flow. Check both earbuds and
 * chime-only restore run through [io.github.ilay33.airrepsstudio.race.protocol.BudsSession]
 * S52 APIs with the pinned sound image downloaded from the Studio site and
 * SHA-256 verified before anything is read or written. Installing the
 * iOS 27 TEST1 dual pack is deliberately gated here: the existing flash
 * path refuses S52 (sound-wiping project, AB1571-only target check, one
 * package for both buds) and race has no guide-only dual-file flash API
 * yet, so there is no safe install to wire. Generic S52 install in the
 * catalog stays blocked the same way.
 */
@Composable
internal fun S52GuidedPanel(model: AppModel, buds: BudsState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var progress by remember { mutableStateOf<FotaProgress?>(null) }
    var check by remember { mutableStateOf<S52Sounds.Check?>(null) }
    var confirmRestore by remember { mutableStateOf(false) }
    val downloadingText = stringResource(R.string.panel_s52_downloading)
    val shaOkText = stringResource(R.string.panel_s52_sha_ok)
    val failedTemplate = stringResource(R.string.panel_s52_failed, "%MSG%")
    val completeText = stringResource(R.string.panel_s52_complete)
    val refusedTemplate = stringResource(R.string.panel_s52_refused, "%MSG%")

    suspend fun soundImage(): ByteArray = withContext(Dispatchers.IO) {
        val name = FirmwareCatalog.s52GuideSoundFile
        require(FirmwareCatalog.isS52GuidePackage(name)) { "Not a guide package" }
        val dir = File(context.filesDir, "firmware").apply { mkdirs() }
        val file = File(dir, name)
        val cached = if (file.exists()) file.readBytes() else null
        if (cached != null && runCatching { S52Sounds.requireSoundImage(cached) }.isSuccess) {
            return@withContext cached
        }
        val conn = java.net.URL(FirmwareCatalog.urlFor(name))
            .openConnection() as java.net.HttpURLConnection
        conn.connectTimeout = 15000; conn.readTimeout = 30000
        val bytes = conn.inputStream.use { it.readNBytes(4 * 1024 * 1024) }
        // Pinned SHA-256 (catalog + engine agree) before caching or use.
        val expected = FirmwareCatalog.packageFileShas[name]
        require(expected == null || S52Sounds.sha256Hex(bytes) == expected) {
            "Sound image SHA-256 mismatch. Nothing was written."
        }
        S52Sounds.requireSoundImage(bytes)
        val tmp = File(dir, "$name.tmp")
        try { tmp.writeBytes(bytes); tmp.renameTo(file) } finally { tmp.delete() }
        bytes
    }

    fun runCheck() {
        if (busy) return
        busy = true; status = downloadingText; progress = null
        scope.launch {
            runCatching {
                val image = soundImage()
                status = shaOkText
                model.session.checkS52Sounds(image) { progress = it }
            }.onSuccess { result ->
                check = result
                status = when {
                    result.complete -> completeText
                    else -> result.refusal?.let { refusedTemplate.replace("%MSG%", it) }
                }
            }.onFailure {
                status = failedTemplate.replace("%MSG%", it.message ?: "?")
            }
            progress = null; busy = false
        }
    }

    fun runRestore() {
        if (busy) return
        busy = true; status = downloadingText; progress = null
        scope.launch {
            runCatching {
                val image = soundImage()
                status = shaOkText
                val result = model.session.restoreS52Sounds(image) { progress = it }
                // Compare again after writing: both buds re-checked read-only.
                val after = model.session.checkS52Sounds(image) { progress = it }
                result to after
            }.onSuccess { (result, after) ->
                check = after
                status = when {
                    after.complete -> completeText
                    else -> after.refusal?.let { refusedTemplate.replace("%MSG%", it) }
                        ?: if (result.alreadyThere) completeText else null
                }
            }.onFailure {
                status = failedTemplate.replace("%MSG%", it.message ?: "?")
            }
            progress = null; busy = false
        }
    }

    StudioGlassSurface(Modifier.fillMaxWidth(), RoundedCornerShape(21.dp)) {
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(R.string.panel_s52_title), color = StudioDesign.text,
                fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            NoteText(stringResource(R.string.panel_s52_sub))
            Spacer(Modifier.height(4.dp))
            NoteText(stringResource(R.string.panel_s52_second_pair))
            Spacer(Modifier.height(4.dp))
            // Studio v2.1.5: .11 experimental-eligible like .128; warning
            // always visible, install below stays gated/disabled.
            NoteText(stringResource(R.string.panel_s52_11_warning))
            Spacer(Modifier.height(8.dp))
            ActionPill(
                stringResource(if (open) R.string.panel_s52_hide else R.string.panel_s52_see_how),
                { open = !open }, primary = false, enabled = true, compact = true,
            )
            if (open) {
                Spacer(Modifier.height(10.dp))
                BodyText(stringResource(R.string.panel_s52_step1))
                BodyText(stringResource(R.string.panel_s52_step2))
                BodyText(stringResource(R.string.panel_s52_step3))
                BodyText(stringResource(R.string.panel_s52_step4))
                Spacer(Modifier.height(6.dp))
                NoteText(stringResource(R.string.panel_chime_note))
                if (!buds.isReady) {
                    Spacer(Modifier.height(8.dp))
                    NoteText(stringResource(R.string.panel_s52_not_connected))
                }
                Spacer(Modifier.height(10.dp))
                ActionPill(
                    if (busy) stringResource(R.string.panel_s52_checking)
                    else stringResource(R.string.panel_s52_check_both),
                    { runCheck() }, primary = true, enabled = buds.isReady && !busy, compact = true,
                )
                Spacer(Modifier.height(8.dp))
                // Install step: gated with reason (see KDoc). Never the generic pill.
                ActionPill(stringResource(R.string.panel_s52_install_gated), {},
                    primary = false, enabled = false, compact = true)
                Spacer(Modifier.height(6.dp))
                NoteText(stringResource(
                    R.string.panel_s52_install_gated_reason,
                    FirmwareCatalog.s52GuideFromVersions.joinToString(" / "),
                    FirmwareCatalog.S52_GUIDE_CHIP,
                ))
                Spacer(Modifier.height(8.dp))
                val canRestore = buds.isReady && !busy &&
                    check != null && check?.refusal == null && check?.complete == false
                ActionPill(stringResource(R.string.panel_s52_write_back),
                    { confirmRestore = true }, primary = true, enabled = canRestore, compact = true)
                Spacer(Modifier.height(8.dp))
                ActionPill(stringResource(R.string.panel_s52_chime_only),
                    { confirmRestore = true }, primary = false, enabled = canRestore, compact = true)
                progress?.let { p ->
                    Spacer(Modifier.height(8.dp))
                    BodyText("${p.percent}% — ${p.message}")
                }
                check?.let { result ->
                    Spacer(Modifier.height(8.dp))
                    result.earbuds.forEach { e ->
                        BodyText(stringResource(
                            R.string.panel_s52_earbud,
                            stringResource(if (e.sideLeft) R.string.battery_left else R.string.battery_right),
                            stringResource(when (e.found) {
                                S52Sounds.Found.PRESENT -> R.string.panel_s52_found_present
                                S52Sounds.Found.MISSING -> R.string.panel_s52_found_missing
                                S52Sounds.Found.DAMAGED -> R.string.panel_s52_found_damaged
                                S52Sounds.Found.OTHER -> R.string.panel_s52_found_other
                            }),
                        ))
                    }
                    result.lines().forEach { line -> NoteText(line) }
                }
                status?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = StudioDesign.text, fontSize = 13.sp, lineHeight = 18.sp)
                }
            }
        }
    }
    if (confirmRestore) {
        GlassDialog(onDismiss = { confirmRestore = false }) {
            Text(stringResource(R.string.panel_s52_restore_confirm_title),
                color = StudioDesign.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            NoteText(stringResource(R.string.panel_s52_restore_confirm_body))
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) {
                    ActionPill(stringResource(R.string.panel_s52_cancel),
                        { confirmRestore = false }, primary = false, enabled = true, compact = true)
                }
                Column(Modifier.weight(1f)) {
                    ActionPill(stringResource(R.string.panel_s52_restore_go),
                        { confirmRestore = false; runRestore() },
                        primary = true, enabled = !busy, compact = true)
                }
            }
        }
    }
}

/** Lab test-build panels; each shows only on its exact firmware. */
@Composable
internal fun TestBuildLabPanels(model: AppModel, ready: Boolean) {
    val buds by model.buds.collectAsStateWithLifecycle()
    val firmware = buds.chip?.firmware
    if (TestBuilds.isNodFirmware(firmware)) NodPanel(model, ready, firmware)
    if (TestBuilds.isTwoDevicesFirmware(firmware)) TwoDevicesPanel(model, ready)
}

@Composable
private fun NodPanel(model: AppModel, ready: Boolean, firmware: String?) {
    val canSave = TestBuilds.savesNods(firmware)
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    // Stored values first, else the Studio starting values
    // (upright off, left -35, right +15).
    val initial = remember { model.storedNod() ?: NodCorrection.DEFAULT }
    var upright by remember { mutableStateOf(initial.upright) }
    var left by remember { mutableStateOf(initial.left) }
    var right by remember { mutableStateOf(initial.right) }
    var report by remember { mutableStateOf<NodCorrection.Report?>(null) }
    var status by remember { mutableStateOf<String?>(null) }
    val saveAgainHint by model.nodSaveAgainHint.collectAsStateWithLifecycle()
    val failedTemplate = stringResource(R.string.panel_s52_failed, "%MSG%")
    val noReportsText = stringResource(R.string.panel_no_reports)

    fun run(block: suspend () -> NodCorrection.Report) {
        if (busy) return
        busy = true; status = null
        scope.launch {
            runCatching { block() }
                .onSuccess { r ->
                    report = r; upright = r.upright; left = r.left; right = r.right
                }
                .onFailure {
                    status = if (it.message?.contains("took the command but sent no") == true) {
                        noReportsText
                    } else {
                        failedTemplate.replace("%MSG%", it.message ?: "?")
                    }
                }
            busy = false
        }
    }

    Spacer(Modifier.height(16.dp))
    Text(stringResource(R.string.panel_nod_title), color = StudioDesign.text,
        fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    NoteText(stringResource(R.string.panel_nod_sub))
    if (canSave) NoteText(stringResource(R.string.panel_nod_sub_save))
    if (canSave && saveAgainHint) {
        NoteText(stringResource(R.string.panel_nod_save_again))
    }
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f)) {
            ActionPill(stringResource(R.string.panel_nod_refresh),
                { run { model.session.nodState() } },
                primary = false, enabled = ready && !busy, compact = true)
        }
        Column(Modifier.weight(1f)) {
            ActionPill(
                stringResource(R.string.panel_nod_upright) + ": " +
                    stringResource(if (upright) R.string.panel_on else R.string.panel_off),
                { upright = !upright }, primary = upright, enabled = !busy, compact = true,
            )
        }
    }
    Spacer(Modifier.height(8.dp))
    AngleStepper(stringResource(R.string.panel_nod_left, left), left, !busy) { left = it }
    AngleStepper(stringResource(R.string.panel_nod_right, right), right, !busy) { right = it }
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f)) {
            ActionPill(stringResource(R.string.panel_nod_apply),
                { run {
                    val r = model.session.setNod(
                        upright = upright, left = left, right = right)
                    model.storeNod(NodCorrection.Setting(upright, left, right))
                    r
                } },
                primary = true, enabled = ready && !busy, compact = true)
        }
        Column(Modifier.weight(1f)) {
            ActionPill(stringResource(R.string.panel_nod_off),
                { run {
                    val r = model.session.setNod(upright = false, left = 0, right = 0)
                    model.storeNod(NodCorrection.OFF)
                    r
                } },
                primary = false, enabled = ready && !busy, compact = true)
        }
    }
    if (canSave) {
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                ActionPill(stringResource(R.string.panel_nod_save),
                    { run {
                        val r = model.session.saveNod()
                        model.storeNod(r.setting)
                        r
                    } },
                    primary = true, enabled = ready && !busy, compact = true)
            }
            Column(Modifier.weight(1f)) {
                ActionPill(stringResource(R.string.panel_nod_clear),
                    { run {
                        val r = model.session.clearNod()
                        model.storeNod(NodCorrection.OFF)
                        r
                    } },
                    primary = false, enabled = ready && !busy, compact = true)
            }
        }
    }
    report?.let { r ->
        Spacer(Modifier.height(8.dp))
        BodyText(stringResource(
            R.string.panel_nod_report,
            stringResource(if (r.sideLeft) R.string.battery_left else R.string.battery_right),
            stringResource(if (r.upright) R.string.panel_on else R.string.panel_off),
            r.left, r.right,
            stringResource(if (r.settled) R.string.panel_nod_settled else R.string.panel_nod_not_settled),
            r.changed,
        ))
        if (canSave) r.savedOwn?.let { own ->
            val other = r.savedOther
            BodyText(stringResource(when {
                own.failed || other?.failed == true -> R.string.panel_nod_saved_failed
                own.any && own.same && other?.any == true && other.same ->
                    R.string.panel_nod_saved_both
                else -> R.string.panel_nod_saved_missing
            }))
        }
    }
    status?.let {
        Spacer(Modifier.height(8.dp))
        Text(it, color = Color(0xFFF2555A), fontSize = 13.sp, lineHeight = 18.sp)
    }
}

@Composable
private fun AngleStepper(label: String, value: Int, enabled: Boolean, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1.4f)) { BodyText(label) }
        Column(Modifier.weight(1f)) {
            ActionPill("−5°", {
                onChange((value - NodCorrection.STEP_DEGREES)
                    .coerceAtLeast(-NodCorrection.MAX_DEGREES))
            }, primary = false, enabled = enabled && value > -NodCorrection.MAX_DEGREES, compact = true)
        }
        Column(Modifier.weight(1f)) {
            ActionPill("+5°", {
                onChange((value + NodCorrection.STEP_DEGREES)
                    .coerceAtMost(NodCorrection.MAX_DEGREES))
            }, primary = false, enabled = enabled && value < NodCorrection.MAX_DEGREES, compact = true)
        }
    }
}

@Composable
private fun TwoDevicesPanel(model: AppModel, ready: Boolean) {
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val log by model.session.twoDevicesLog.collectAsStateWithLifecycle()
    var busy by remember { mutableStateOf(false) }
    var round by remember { mutableStateOf<Int?>(null) }
    var status by remember { mutableStateOf<String?>(null) }
    var copied by remember { mutableStateOf(false) }
    val failedTemplate = stringResource(R.string.panel_s52_failed, "%MSG%")
    val noReportsText = stringResource(R.string.panel_no_reports)

    fun run(block: suspend () -> TwoDevices.Line) {
        if (busy) return
        busy = true; status = null; copied = false
        scope.launch {
            runCatching { block() }
                .onFailure {
                    status = if (it.message?.contains("took the command but sent no") == true) {
                        noReportsText
                    } else {
                        failedTemplate.replace("%MSG%", it.message ?: "?")
                    }
                }
            busy = false
        }
    }

    Spacer(Modifier.height(16.dp))
    Text(stringResource(R.string.panel_two_title), color = StudioDesign.text,
        fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    NoteText(stringResource(R.string.panel_two_sub))
    Spacer(Modifier.height(4.dp))
    NoteText(stringResource(R.string.panel_two_guided))
    Spacer(Modifier.height(8.dp))
    TwoDevices.ROUNDS.keys.sorted().chunked(2).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { r ->
                val switches = TwoDevices.ROUNDS.getValue(r)
                Column(Modifier.weight(1f)) {
                    ActionPill(
                        stringResource(R.string.panel_two_round, r) +
                            " (${TwoDevices.switchesInWords(switches)})",
                        { round = r; run { model.session.setTwoDevicesRound(r) } },
                        primary = round == r, enabled = ready && !busy, compact = true,
                    )
                }
            }
            if (row.size == 1) Spacer(Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f)) {
            ActionPill(stringResource(R.string.panel_two_ask),
                { run { model.session.twoDevicesState() } },
                primary = false, enabled = ready && !busy, compact = true)
        }
        Column(Modifier.weight(1f)) {
            ActionPill(
                stringResource(if (copied) R.string.panel_two_copied else R.string.panel_two_copy),
                {
                    clipboard.setText(AnnotatedString(
                        log.joinToString("\n") { TwoDevices.lineInWords(it) }))
                    copied = true
                },
                primary = false, enabled = log.isNotEmpty(), compact = true,
            )
        }
        Column(Modifier.weight(1f)) {
            ActionPill(stringResource(R.string.panel_two_clear),
                { model.session.clearTwoDevicesLog(); copied = false },
                primary = false, enabled = log.isNotEmpty(), compact = true)
        }
    }
    Spacer(Modifier.height(8.dp))
    ActionPill(stringResource(R.string.panel_two_play_didnt_move),
        {
            model.session.markTwoDevicesPlayDidntMove()
            run { model.session.twoDevicesState() }
        },
        primary = false, enabled = ready && !busy, compact = true)
    Spacer(Modifier.height(8.dp))
    if (log.isEmpty()) {
        NoteText(stringResource(R.string.panel_two_log_empty))
    } else {
        log.takeLast(30).forEach { line ->
            Text(TwoDevices.lineInWords(line), color = StudioDesign.secondary,
                fontSize = 11.sp, lineHeight = 15.sp, fontFamily = FontFamily.Monospace)
        }
    }
    status?.let {
        Spacer(Modifier.height(8.dp))
        Text(it, color = Color(0xFFF2555A), fontSize = 13.sp, lineHeight = 18.sp)
    }
}
