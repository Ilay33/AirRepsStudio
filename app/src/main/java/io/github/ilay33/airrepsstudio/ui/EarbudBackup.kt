package io.github.ilay33.airrepsstudio.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ilay33.airrepsstudio.AppModel
import io.github.ilay33.airrepsstudio.R
import io.github.ilay33.airrepsstudio.race.device.BackupItem
import io.github.ilay33.airrepsstudio.race.protocol.BudsOption
import io.github.ilay33.airrepsstudio.race.protocol.BudsState
import io.github.ilay33.airrepsstudio.race.device.EarbudSettingsBackup
import io.github.ilay33.airrepsstudio.race.protocol.EQPreset
import io.github.ilay33.airrepsstudio.race.device.ExtraSetting
import io.github.ilay33.airrepsstudio.race.protocol.NoiseControl
import io.github.ilay33.airrepsstudio.race.device.RestoreItemResult
import io.github.ilay33.airrepsstudio.race.device.RestoreStatus
import io.github.ilay33.airrepsstudio.ui.share.readLimited
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Earbud-settings backup & restore (Studio SettingsBackupCard, in Advanced/App
 * next to the app-settings backup): export reads the settings off the buds into
 * a JSON file (and keeps a copy in app storage for the post-flash offer),
 * import validates the whole file, shows current → backup, and only then
 * writes, item by item with read-back. No serial/identity/raw NVKEY data.
 */
@Composable
internal fun EarbudBackupSection(model: AppModel, buds: BudsState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val stored by model.storedEarbudBackup.collectAsStateWithLifecycle()
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var pendingJson by remember { mutableStateOf<String?>(null) }
    var restoreBackup by remember { mutableStateOf<EarbudSettingsBackup?>(null) }
    val exportedText = stringResource(R.string.panel_earbud_exported)
    val exportFailedText = stringResource(R.string.panel_earbud_export_failed)
    val importFailedText = stringResource(R.string.panel_earbud_import_failed)
    val invalidText = stringResource(R.string.panel_earbud_invalid)
    val connectFirstText = stringResource(R.string.panel_earbud_connect_first)

    val exportFile = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val json = pendingJson
        pendingJson = null
        if (uri == null || json == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use {
                        it.write(json.toByteArray(Charsets.UTF_8))
                    } ?: error("no output stream")
                }.isSuccess
            }
            status = if (ok) exportedText else exportFailedText
        }
    }
    val importFile = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            busy = true
            val text = withContext(Dispatchers.IO) {
                readLimited(context, uri, 256 * 1024)?.toString(Charsets.UTF_8)
            }
            val backup = text?.let { runCatching { EarbudSettingsBackup.parse(it) }.getOrNull() }
            busy = false
            when {
                text == null -> status = importFailedText
                backup == null -> status = invalidText
                else -> {
                    // The imported file becomes the stored backup too, so a
                    // later flash can offer it; restoring still needs the
                    // confirm dialog below.
                    model.saveStoredEarbudBackup(backup)
                    if (buds.isReady) restoreBackup = backup else status = connectFirstText
                }
            }
        }
    }

    Section(stringResource(R.string.panel_earbud_backup_title)) {
        Column {
            Text(stringResource(R.string.panel_earbud_backup_desc),
                Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                color = StudioDesign.secondary, fontSize = 13.sp, lineHeight = 18.sp)
            stored?.let {
                Text(stringResource(R.string.panel_earbud_stored,
                    it.createdAt.take(10), it.project ?: it.model ?: ""),
                    Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    color = StudioDesign.secondary, fontSize = 12.sp)
            }
            ListItem(
                onClick = {
                    if (busy) return@ListItem
                    busy = true
                    scope.launch {
                        val backup = runCatching { model.captureEarbudBackup(saveStored = true) }.getOrNull()
                        busy = false
                        if (backup == null) status = exportFailedText
                        else {
                            pendingJson = backup.toJson()
                            exportFile.launch("airreps-earbud-settings.json")
                        }
                    }
                },
                enabled = buds.isReady && !busy,
                leadingContent = { Icon(Icons.Rounded.Upload, null) },
                supportingContent = { Text(stringResource(R.string.panel_earbud_export_desc)) },
                colors = transparentItem(),
            ) { Text(stringResource(R.string.panel_earbud_export)) }
            ListItem(
                onClick = { if (!busy) importFile.launch(arrayOf("application/json", "*/*")) },
                enabled = !busy,
                leadingContent = { Icon(Icons.Rounded.Download, null) },
                supportingContent = { Text(stringResource(R.string.panel_earbud_import_desc)) },
                colors = transparentItem(),
            ) { Text(stringResource(R.string.panel_earbud_import)) }
            if (stored != null) {
                ListItem(
                    onClick = { if (!busy && buds.isReady) restoreBackup = stored },
                    enabled = buds.isReady && !busy,
                    leadingContent = { Icon(Icons.Rounded.Download, null) },
                    colors = transparentItem(),
                ) { Text(stringResource(R.string.panel_earbud_restore_stored)) }
            }
            status?.let {
                Text(it, Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    color = StudioDesign.secondary, fontSize = 13.sp)
            }
        }
    }
    restoreBackup?.let { backup ->
        EarbudRestoreDialog(model, backup) { restoreBackup = null }
    }
}

/**
 * Post-flash restore offer (Studio PostFlashRestore): after a successful flash
 * with a stored backup, shown on Controls and Firmware until restored or
 * dismissed. Nothing is written until the confirm dialog is accepted.
 */
@Composable
internal fun PostFlashRestoreBanner(model: AppModel, buds: BudsState) {
    val pending by model.postFlashRestorePending.collectAsStateWithLifecycle()
    val stored by model.storedEarbudBackup.collectAsStateWithLifecycle()
    val profiles by model.profiles.collectAsStateWithLifecycle()
    val connectedId by model.connectedProfileID.collectAsStateWithLifecycle()
    var showRestore by remember { mutableStateOf(false) }
    // Name an update reset, in part or whole (Studio 2.5.3): offered again
    // even when the Bluetooth name still matches the saved one.
    val pendingName = profiles.firstOrNull { it.id == connectedId }?.pendingNameRestore
    if (pendingName != null) {
        StudioGlassSurface(Modifier.fillMaxWidth(), RoundedCornerShape(21.dp)) {
            Column(Modifier.padding(16.dp)) {
                Text(stringResource(R.string.panel_name_restore_title),
                    color = StudioDesign.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Text(stringResource(R.string.panel_name_restore_body, pendingName),
                    color = StudioDesign.secondary, fontSize = 13.sp, lineHeight = 18.sp)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f)) {
                        ActionPill(stringResource(R.string.panel_name_restore_btn),
                            { model.setBluetoothName(pendingName) {} },
                            primary = true, enabled = buds.isReady, compact = true)
                    }
                    Column(Modifier.weight(1f)) {
                        ActionPill(stringResource(R.string.panel_name_restore_keep),
                            { model.keepPendingName() }, primary = false, enabled = true, compact = true)
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
    }
    if (!pending || stored == null) return
    StudioGlassSurface(Modifier.fillMaxWidth(), RoundedCornerShape(21.dp)) {
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(R.string.panel_postflash_restore_title),
                color = StudioDesign.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text(stringResource(R.string.panel_postflash_restore_body, stored!!.createdAt.take(10)),
                color = StudioDesign.secondary, fontSize = 13.sp, lineHeight = 18.sp)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) {
                    ActionPill(stringResource(R.string.panel_postflash_restore_btn),
                        { showRestore = true }, primary = true, enabled = buds.isReady, compact = true)
                }
                Column(Modifier.weight(1f)) {
                    ActionPill(stringResource(R.string.panel_dismiss),
                        { model.dismissPostFlashRestore() }, primary = false, enabled = true, compact = true)
                }
            }
            if (!buds.isReady) {
                Spacer(Modifier.height(6.dp))
                Text(stringResource(R.string.panel_earbud_connect_first),
                    color = StudioDesign.secondary, fontSize = 12.sp)
            }
        }
    }
    if (showRestore) {
        stored?.let { backup -> EarbudRestoreDialog(model, backup) { showRestore = false } }
    }
}

/** Confirm dialog: fresh current → backup list, then per-item results. */
@Composable
internal fun EarbudRestoreDialog(model: AppModel, backup: EarbudSettingsBackup, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val buds by model.buds.collectAsStateWithLifecycle()
    val canWrite = AppModel.canWrite(buds)
    var attempt by remember { mutableIntStateOf(0) }
    var preview by remember(backup, attempt) { mutableStateOf<AppModel.EarbudRestorePreview?>(null) }
    var loadFailed by remember(backup, attempt) { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var results by remember(backup, attempt) { mutableStateOf<List<RestoreItemResult>?>(null) }
    LaunchedEffect(backup, attempt) {
        preview = runCatching { model.previewEarbudRestore(backup) }.getOrNull()
        loadFailed = preview == null
    }
    GlassDialog(onDismiss = { if (!busy) onDismiss() }) {
        Text(stringResource(R.string.panel_earbud_restore_title),
            color = StudioDesign.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text(stringResource(R.string.panel_earbud_restore_meta,
            backup.createdAt.take(10), backup.project ?: backup.model ?: ""),
            color = StudioDesign.secondary, fontSize = 12.sp)
        if (!canWrite) {
            Text(stringResource(R.string.panel_earbud_read_only),
                color = Color(0xFFFFB340), fontSize = 13.sp, lineHeight = 18.sp)
        }
        if (model.earbudBackupProjectMismatch(backup)) {
            Text(stringResource(R.string.panel_earbud_mismatch),
                color = Color(0xFFFFB340), fontSize = 13.sp, lineHeight = 18.sp)
        } else if (model.earbudBackupMatch(backup) ==
            io.github.ilay33.airrepsstudio.race.device.BackupMatch.NAME_ONLY) {
            // Studio 2.1.4: only the name matches — not proof it is theirs.
            Text(stringResource(R.string.panel_earbud_name_only),
                color = Color(0xFFFFB340), fontSize = 13.sp, lineHeight = 18.sp)
        }
        val currentResults = results
        val currentPreview = preview
        when {
            currentResults != null -> {
                Text(stringResource(R.string.panel_earbud_results),
                    color = StudioDesign.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                    for (result in currentResults) {
                        Text(
                            backupItemTitle(result.item) + " — " + restoreStatusText(result) +
                                (result.error?.let { " ($it)" } ?: ""),
                            color = when (result.status) {
                                RestoreStatus.FAILED -> Color(0xFFF2555A)
                                RestoreStatus.RESTORED -> StudioDesign.good
                                else -> StudioDesign.secondary
                            },
                            fontSize = 13.sp, lineHeight = 18.sp,
                            modifier = Modifier.padding(vertical = 2.dp),
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (currentResults.any { it.status == RestoreStatus.FAILED }) {
                        Column(Modifier.weight(1f)) {
                            ActionPill(stringResource(R.string.panel_earbud_retry),
                                { attempt++ }, primary = true, enabled = !busy)
                        }
                    }
                    Column(Modifier.weight(1f)) {
                        ActionPill(stringResource(R.string.panel_done),
                            onDismiss, primary = false, enabled = !busy)
                    }
                }
            }
            loadFailed -> {
                Text(stringResource(R.string.panel_earbud_preview_failed),
                    color = Color(0xFFF2555A), fontSize = 13.sp, lineHeight = 18.sp)
                ActionPill(stringResource(R.string.panel_cancel), onDismiss, primary = false, enabled = true)
            }
            currentPreview == null -> {
                Text(stringResource(R.string.panel_checking),
                    color = StudioDesign.secondary, fontSize = 13.sp)
                ActionPill(stringResource(R.string.panel_cancel), onDismiss, primary = false, enabled = true)
            }
            else -> {
                val changes = currentPreview.changes
                if (changes.isEmpty()) {
                    Text(stringResource(R.string.panel_earbud_no_changes),
                        color = StudioDesign.secondary, fontSize = 13.sp, lineHeight = 18.sp)
                } else {
                    Text(stringResource(R.string.panel_earbud_restore_intro, changes.size),
                        color = StudioDesign.secondary, fontSize = 13.sp, lineHeight = 18.sp)
                    Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                        for (change in changes) {
                            Text(
                                backupItemTitle(change.item) + ": " +
                                    backupValueText(change.item, change.current) + " → " +
                                    backupValueText(change.item, change.backup) +
                                    if (change.supported) "" else
                                        " (" + stringResource(R.string.panel_earbud_unsupported) + ")",
                                color = StudioDesign.text, fontSize = 13.sp, lineHeight = 18.sp,
                                modifier = Modifier.padding(vertical = 2.dp),
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f)) {
                        ActionPill(stringResource(R.string.panel_cancel),
                            onDismiss, primary = false, enabled = !busy)
                    }
                    Column(Modifier.weight(1f)) {
                        ActionPill(
                            if (busy) stringResource(R.string.panel_earbud_restoring)
                            else stringResource(R.string.panel_earbud_restore_btn),
                            {
                                if (busy) return@ActionPill
                                busy = true
                                scope.launch {
                                    results = runCatching { model.restoreEarbudBackup(backup) }
                                        .getOrElse {
                                            listOf(RestoreItemResult(
                                                BackupItem.ListeningMode, RestoreStatus.FAILED,
                                                model.message(it)))
                                        }
                                    busy = false
                                }
                            },
                            primary = true,
                            enabled = !busy && canWrite && changes.any { it.supported },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun restoreStatusText(result: RestoreItemResult): String = stringResource(when (result.status) {
    RestoreStatus.RESTORED -> R.string.panel_earbud_status_restored
    RestoreStatus.UNCHANGED -> R.string.panel_earbud_status_unchanged
    RestoreStatus.SKIPPED -> R.string.panel_earbud_status_skipped
    RestoreStatus.FAILED -> R.string.panel_earbud_status_failed
    RestoreStatus.NOT_ATTEMPTED -> R.string.panel_earbud_status_not_attempted
})

@Composable
private fun backupItemTitle(item: BackupItem): String = when (item) {
    is BackupItem.Option -> backupOptionTitle(item.option)
    BackupItem.ListeningMode -> stringResource(R.string.panel_listening_mode)
    BackupItem.EqPreset -> stringResource(R.string.panel_earbud_eq_preset)
    BackupItem.ChimeVolume -> stringResource(R.string.panel_chime_volume)
    BackupItem.AncGain -> stringResource(R.string.panel_dsp_gain_title)
    BackupItem.A2dpLatency -> stringResource(R.string.panel_dsp_latency_title)
}

@Composable
private fun backupOptionTitle(option: BudsOption): String = stringResource(when (option) {
    BudsOption.WEAR_DETECTION -> R.string.option_wear_detection
    BudsOption.ANC_FILTER -> R.string.option_anc_filter
    BudsOption.GAME_MODE -> R.string.option_game_mode
    BudsOption.WIND_NOISE -> R.string.option_wind_noise
    BudsOption.HEAD_TRACKING -> R.string.panel_head_tracking
    BudsOption.CONVERSATION_AWARENESS -> R.string.option_conversation
    BudsOption.PRESS_SENSITIVITY_LEFT -> R.string.panel_press_left
    BudsOption.PRESS_SENSITIVITY_RIGHT -> R.string.panel_press_right
    BudsOption.PRESS_TIMING -> R.string.panel_press_speed
    BudsOption.WIND_SENSITIVITY -> R.string.option_wind_sensitivity
    BudsOption.END_CALL -> R.string.option_end_call
    BudsOption.CONNECTION_POPUP -> R.string.panel_ios_popup
    BudsOption.HEY_SIRI -> R.string.extra_hey_siri
    BudsOption.CASE_CHIME -> R.string.extra_case_chime
    BudsOption.DOUBLE_TAP_LEFT -> R.string.extra_double_tap_left
    BudsOption.DOUBLE_TAP_RIGHT -> R.string.extra_double_tap_right
    BudsOption.PRESS_AND_HOLD_LEFT -> R.string.extra_press_hold_left
    BudsOption.PRESS_AND_HOLD_RIGHT -> R.string.extra_press_hold_right
    BudsOption.TRIPLE_TAP_LEFT -> R.string.extra_triple_tap_left
    BudsOption.TRIPLE_TAP_RIGHT -> R.string.extra_triple_tap_right
    BudsOption.FIVE_TAPS_LEFT -> R.string.extra_five_taps_left
    BudsOption.FIVE_TAPS_RIGHT -> R.string.extra_five_taps_right
    BudsOption.TOUCH_WHILE_WORN -> R.string.extra_touch_while_worn
    BudsOption.IN_EAR_SENSITIVITY_LEFT -> R.string.panel_in_ear_left
    BudsOption.IN_EAR_SENSITIVITY_RIGHT -> R.string.panel_in_ear_right
    BudsOption.HEAD_GESTURES -> R.string.panel_head_gestures
    BudsOption.MULTIPOINT -> R.string.panel_multipoint
    BudsOption.MULTIPOINT_SWITCHING -> R.string.panel_switching_mode
    BudsOption.ADAPTIVE_ANC -> R.string.extra_adaptive_anc
    BudsOption.VIVID_TRANSPARENCY -> R.string.extra_vivid_transparency
    BudsOption.LEFT_RIGHT_ADAPT -> R.string.panel_auto_switch_lr
    BudsOption.DIGITAL_CROWN -> R.string.extra_digital_crown
    BudsOption.ANC_BUTTON -> R.string.extra_anc_button
    BudsOption.MAX_COLOR -> R.string.panel_max_color
})

@Composable
private fun backupValueText(item: BackupItem, values: List<Int>?): String {
    if (values == null) return stringResource(R.string.panel_earbud_current_unknown)
    return when (item) {
        is BackupItem.Option -> backupOptionValueText(item.option, values[0])
        BackupItem.ListeningMode -> when (NoiseControl.of(values[0])) {
            NoiseControl.OFF -> stringResource(R.string.panel_off)
            NoiseControl.ANC -> "ANC"
            NoiseControl.TRANSPARENCY -> stringResource(R.string.panel_earbud_transparency)
            NoiseControl.ADAPTIVE -> stringResource(R.string.panel_earbud_adaptive)
            null -> values[0].toString()
        }
        BackupItem.EqPreset -> EQPreset.of(values[0])?.displayName ?: values[0].toString()
        BackupItem.ChimeVolume -> stringResource(R.string.panel_earbud_chime_level, values[0])
        BackupItem.AncGain -> stringResource(R.string.panel_earbud_gain_value,
            values[0] / 100.0, values[1] / 100.0)
        BackupItem.A2dpLatency -> stringResource(R.string.panel_earbud_latency_value, values[0], values[1])
    }
}

@Composable
private fun backupNamedValue(value: Int, names: List<String>): String =
    names.getOrNull(value)?.let { extraValue(ExtraSetting.Value.Named(it)) } ?: value.toString()

@Composable
private fun backupOptionValueText(option: BudsOption, value: Int): String {
    val onText = stringResource(R.string.panel_on)
    val offText = stringResource(R.string.panel_off)
    fun onOff(on: Boolean): String = if (on) onText else offText
    return when (option) {
        BudsOption.WEAR_DETECTION, BudsOption.GAME_MODE, BudsOption.WIND_NOISE,
        BudsOption.HEY_SIRI, BudsOption.CASE_CHIME, BudsOption.TOUCH_WHILE_WORN,
        BudsOption.ADAPTIVE_ANC, BudsOption.VIVID_TRANSPARENCY -> onOff(value == 1)
        BudsOption.CONNECTION_POPUP -> onOff(value == 0)
        BudsOption.CONVERSATION_AWARENESS, BudsOption.MULTIPOINT -> onOff(value == 1)
        BudsOption.LEFT_RIGHT_ADAPT -> onOff(value and 1 == 1)
        BudsOption.HEAD_TRACKING -> stringResource(when (value) {
            3 -> R.string.panel_fixed
            2 -> R.string.panel_head_tracked
            else -> R.string.panel_off
        })
        BudsOption.ANC_FILTER -> stringResource(when (value) {
            2 -> R.string.anc_indoor
            3 -> R.string.anc_meditation
            else -> R.string.anc_traffic
        })
        BudsOption.WIND_SENSITIVITY -> stringResource(when (value) {
            1 -> R.string.wind_medium
            2 -> R.string.wind_high
            else -> R.string.wind_low
        })
        BudsOption.END_CALL -> stringResource(
            if (value == 1) R.string.end_call_twice else R.string.end_call_once)
        BudsOption.MULTIPOINT_SWITCHING -> extraValue(
            ExtraSetting.Value.Named(if (value == 1) "Normal" else "Smart"))
        BudsOption.HEAD_GESTURES -> when (value) {
            0x10 -> extraValue(ExtraSetting.Value.Named("On, nod to accept"))
            0x11 -> extraValue(ExtraSetting.Value.Named("On, shake to accept"))
            else -> onOff(false)
        }
        BudsOption.DOUBLE_TAP_LEFT, BudsOption.DOUBLE_TAP_RIGHT -> backupNamedValue(value, ExtraSetting.DOUBLE_TAP)
        BudsOption.PRESS_AND_HOLD_LEFT, BudsOption.PRESS_AND_HOLD_RIGHT -> backupNamedValue(value, ExtraSetting.PRESS_AND_HOLD)
        BudsOption.TRIPLE_TAP_LEFT, BudsOption.TRIPLE_TAP_RIGHT -> backupNamedValue(value, ExtraSetting.TRIPLE_TAP)
        BudsOption.FIVE_TAPS_LEFT, BudsOption.FIVE_TAPS_RIGHT -> backupNamedValue(value, ExtraSetting.FIVE_TAPS)
        BudsOption.PRESS_SENSITIVITY_LEFT, BudsOption.PRESS_SENSITIVITY_RIGHT,
        BudsOption.IN_EAR_SENSITIVITY_LEFT, BudsOption.IN_EAR_SENSITIVITY_RIGHT -> "$value %"
        BudsOption.PRESS_TIMING -> stringResource(R.string.panel_earbud_press_timing,
            stringResource(when (value and 0x0F) {
                1 -> R.string.panel_speed_slow
                2 -> R.string.panel_speed_slowest
                else -> R.string.panel_speed_default
            }),
            stringResource(when (value shr 4) {
                1 -> R.string.panel_hold_shorter
                2 -> R.string.panel_hold_shortest
                else -> R.string.panel_hold_default
            }))
        BudsOption.DIGITAL_CROWN -> backupNamedValue(value, ExtraSetting.DIGITAL_CROWN_NAMES)
        BudsOption.ANC_BUTTON -> backupNamedValue(value, ExtraSetting.ANC_BUTTON_NAMES)
        BudsOption.MAX_COLOR -> value.toString()
    }
}
