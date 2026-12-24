package io.github.ilay33.airrepsstudio.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.ilay33.airrepsstudio.R
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ilay33.airrepsstudio.AppModel
import io.github.ilay33.airrepsstudio.race.BudsState
import io.github.ilay33.airrepsstudio.race.IdentityCheck
import kotlinx.coroutines.launch

/** Read-only QC summary, like the site's QC card. No serial/build values, no earbud writes. */
@Composable
internal fun QcCard(model: AppModel, buds: BudsState, connectedName: String?) {
    var result by remember { mutableStateOf<IdentityCheck.Result?>(null) }
    var busy by remember { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val battery = buds.battery
    fun level(p: Int?, charging: Boolean?) =
        if (p == null) "—" else "$p%${if (charging == true) " (charging)" else ""}"
    val batteryParts = listOf(
        battery?.left?.percent to battery?.left?.charging,
        battery?.right?.percent to battery?.right?.charging,
        battery?.case?.percent to battery?.case?.charging,
    )
    val batteryLabel = stringResource(R.string.panel_battery_lrc)
    val access = when (buds.writeAccess.name) {
        "VERIFIED" -> stringResource(R.string.panel_verified_driver)
        "EXPERIMENTAL" -> stringResource(R.string.panel_experimental)
        else -> stringResource(R.string.panel_read_only)
    }
    val qcDevice = stringResource(R.string.panel_qc_device, connectedName ?: "")
    val rows = listOf(
        stringResource(R.string.panel_model) to (model.detectedModel()?.name ?: stringResource(R.string.panel_not_identified)),
        stringResource(R.string.panel_chipset) to (buds.chip?.name ?: stringResource(R.string.panel_not_read)),
        stringResource(R.string.panel_firmware) to (buds.chip?.firmware ?: stringResource(R.string.panel_not_reported)),
        batteryLabel to batteryParts.joinToString(" / ") { (p, c) -> level(p, c) },
        stringResource(R.string.panel_listening_mode) to (buds.noiseControl?.logName ?: "—"),
        stringResource(R.string.panel_driver) to access,
        stringResource(R.string.panel_connection) to if (buds.isReady) stringResource(R.string.panel_connected) else stringResource(R.string.panel_not_connected),
    )
    StudioGlassSurface(Modifier.fillMaxWidth(), RoundedCornerShape(21.dp)) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Badge, null, tint = StudioDesign.accent, modifier = Modifier.size(19.dp))
                Spacer(Modifier.width(9.dp))
                Text(stringResource(R.string.panel_qc_card), color = StudioDesign.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(9.dp))
            rows.forEach { (label, value) ->
                if (label == batteryLabel) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(label, Modifier.weight(0.55f), color = StudioDesign.secondary, fontSize = 13.sp,
                            maxLines = 1, softWrap = false)
                        Row(Modifier.weight(1.85f), horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically) {
                            batteryParts.forEachIndexed { i, (percent, charging) ->
                                if (i > 0) Text(" / ", color = StudioDesign.text, fontSize = 13.sp,
                                    maxLines = 1, softWrap = false)
                                Text(percent?.let { "$it%" } ?: "—", color = StudioDesign.text, fontSize = 13.sp,
                                    maxLines = 1, softWrap = false)
                                if (charging == true) Icon(Icons.Rounded.Bolt, null,
                                    tint = StudioDesign.accent, modifier = Modifier.size(18.dp).padding(start = 1.dp))
                            }
                        }
                    }
                } else QcRow(label, value)
            }
            result?.let { r ->
                val present = r.records.count { it.present == true }
                QcRow(stringResource(R.string.panel_identity_records),
                    stringResource(R.string.panel_present_count, present, r.records.size))
                QcRow(stringResource(R.string.panel_apple_mode),
                    when { r.mode == 1 && (r.partnerMode == null || r.partnerMode == 1) -> stringResource(R.string.panel_on)
                        r.mode == 0 || r.partnerMode == 0 -> stringResource(R.string.panel_off); else -> stringResource(R.string.panel_unknown) })
                Text(identityVerdictText(r), color = StudioDesign.secondary, fontSize = 12.sp, lineHeight = 17.sp)
            }
            Spacer(Modifier.height(10.dp))
            val copyRecordsLabel = stringResource(R.string.panel_identity_records)
            val copyAppleLabel = stringResource(R.string.panel_apple_mode)
            val copyOn = stringResource(R.string.panel_on)
            val copyOff = stringResource(R.string.panel_off)
            val copyUnknown = stringResource(R.string.panel_unknown)
            val copyPresent = result?.let { stringResource(R.string.panel_present_count, it.records.count { r -> r.present == true }, it.records.size) }
            Row {
                Column(Modifier.weight(1f)) {
                    ActionPill(if (busy) stringResource(R.string.panel_checking) else stringResource(R.string.panel_run_qc), {
                        if (!busy) { busy = true; scope.launch {
                            result = runCatching { IdentityCheck.run(model.session) }.getOrNull()
                            busy = false } }
                    }, primary = false, enabled = buds.isReady && !busy, compact = true)
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    ActionPill(if (copied) stringResource(R.string.panel_copied) else stringResource(R.string.panel_copy_summary), {
                        val text = buildString {
                            appendLine("AirReps Studio QC")
                            connectedName?.let { appendLine(qcDevice) }
                            rows.forEach { (l, v) -> appendLine("$l: $v") }
                            result?.let { r ->
                                appendLine("$copyRecordsLabel: $copyPresent")
                                appendLine("$copyAppleLabel: ${if (r.mode == 1) copyOn else if (r.mode == 0) copyOff else copyUnknown}")
                            }
                        }.trim()
                        clipboard.setText(AnnotatedString(text)); copied = true
                    }, primary = true, enabled = true, compact = true)
                }
            }
            Spacer(Modifier.height(10.dp))
            // Shareable 1200x675 QC image; QcPngData has no serial/MAC/name fields.
            QcSharePngButton(QcPngData(
                modelName = model.detectedModel()?.name ?: "Not identified",
                chipset = buds.chip?.name ?: "Not read",
                firmware = buds.chip?.firmware ?: "Not reported",
                batteryLeft = battery?.left?.percent,
                batteryRight = battery?.right?.percent,
                batteryCase = battery?.case?.percent,
                listeningMode = buds.noiseControl?.logName ?: "—",
                driverCode = buds.writeAccess.name,
                connected = buds.isReady,
                identityPresent = result?.records?.count { it.present == true },
                identityTotal = result?.records?.size,
                appleModeOn = result?.let { r ->
                    when {
                        r.mode == 1 && (r.partnerMode == null || r.partnerMode == 1) -> true
                        r.mode == 0 || r.partnerMode == 0 -> false
                        else -> null
                    }
                },
                demo = model.isDemo,
            ))
        }
    }
}

/** One QC label/value line: value gets the width and shrinks so long
 *  firmware strings stay on a single line instead of wrapping mid-string. */
@Composable
private fun QcRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(0.8f), color = StudioDesign.secondary, fontSize = 13.sp,
            maxLines = 1, softWrap = false)
        Text(value, Modifier.weight(1.6f), color = StudioDesign.text,
            fontSize = when { value.length > 24 -> 10.5.sp; value.length > 18 -> 11.5.sp; else -> 13.sp },
            textAlign = TextAlign.End, maxLines = 1, softWrap = false)
    }
}

/** Localized identity verdict (race module keeps English verdict for logs/tests). */
@Composable
internal fun identityVerdictText(r: IdentityCheck.Result): String = stringResource(when {
    r.records.any { it.tooLong } -> R.string.panel_verdict_too_long
    r.records.any { it.present == false } -> R.string.panel_verdict_missing
    r.mode == 0 || r.partnerMode == 0 -> R.string.panel_verdict_apple_off
    r.records.any { it.present == null } -> R.string.panel_verdict_inconclusive
    else -> R.string.panel_verdict_all_present
})

@Composable
internal fun identityRecordLabel(key: Int, fallback: String): String = when (key) {
    0xFB00 -> stringResource(R.string.panel_apple_mode)
    0xFB01 -> stringResource(R.string.panel_rec_serial)
    0xFB17 -> stringResource(R.string.panel_rec_serial_left)
    0xFB18 -> stringResource(R.string.panel_rec_serial_right)
    0xFB02 -> stringResource(R.string.panel_model_number)
    0xFB07 -> stringResource(R.string.panel_rec_maker)
    0xFB19 -> stringResource(R.string.panel_rec_build)
    0xFB24 -> stringResource(R.string.panel_rec_extra)
    else -> fallback
}
