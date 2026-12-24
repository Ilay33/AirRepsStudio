package io.github.ilay33.airrepsstudio.ui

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
        if (p == null) "—" else "$p%${if (charging == true) " ⚡" else ""}"
    val access = when (buds.writeAccess.name) {
        "VERIFIED" -> "Verified driver"
        "EXPERIMENTAL" -> "Experimental"
        else -> "Read-only"
    }
    val rows = listOf(
        "Model" to (model.detectedModel()?.name ?: "Not identified"),
        "Chipset" to (buds.chip?.name ?: "Not read"),
        "Firmware" to (buds.chip?.firmware ?: "Not reported"),
        "Battery L / R / Case" to listOf(
            level(battery?.left?.percent, battery?.left?.charging),
            level(battery?.right?.percent, battery?.right?.charging),
            level(battery?.case?.percent, battery?.case?.charging),
        ).joinToString(" / "),
        "Listening Mode" to (buds.noiseControl?.logName ?: "—"),
        "Driver" to access,
        "Connection" to if (buds.isReady) "Connected" else "Not connected",
    )
    StudioGlassSurface(Modifier.fillMaxWidth(), RoundedCornerShape(21.dp)) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Badge, null, tint = StudioDesign.accent, modifier = Modifier.size(19.dp))
                Spacer(Modifier.width(9.dp))
                Text("QC card", color = StudioDesign.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(9.dp))
            rows.forEach { (label, value) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.Top) {
                    Text(label, Modifier.weight(1f), color = StudioDesign.secondary, fontSize = 13.sp)
                    Text(value, Modifier.weight(1.15f), color = StudioDesign.text, fontSize = 13.sp, textAlign = TextAlign.End)
                }
            }
            result?.let { r ->
                val present = r.records.count { it.present == true }
                Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                    Text("Identity records", Modifier.weight(1f), color = StudioDesign.secondary, fontSize = 13.sp)
                    Text("$present / ${r.records.size} present", Modifier.weight(1.15f),
                        color = StudioDesign.text, fontSize = 13.sp, textAlign = TextAlign.End)
                }
                Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                    Text("Apple mode", Modifier.weight(1f), color = StudioDesign.secondary, fontSize = 13.sp)
                    Text(when { r.mode == 1 && (r.partnerMode == null || r.partnerMode == 1) -> "On"
                        r.mode == 0 || r.partnerMode == 0 -> "Off"; else -> "Unknown" },
                        Modifier.weight(1.15f), color = StudioDesign.text, fontSize = 13.sp, textAlign = TextAlign.End)
                }
                Text(r.verdict, color = StudioDesign.secondary, fontSize = 12.sp, lineHeight = 17.sp)
            }
            Spacer(Modifier.height(10.dp))
            Row {
                Column(Modifier.weight(1f)) {
                    ActionPill(if (busy) "Checking…" else "Run QC check", {
                        if (!busy) { busy = true; scope.launch {
                            result = runCatching { IdentityCheck.run(model.session) }.getOrNull()
                            busy = false } }
                    }, primary = false, enabled = buds.isReady && !busy)
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    ActionPill(if (copied) "Copied" else "Copy summary", {
                        val text = buildString {
                            appendLine("AirReps Studio QC")
                            connectedName?.let { appendLine("Device: $it") }
                            rows.forEach { (l, v) -> appendLine("$l: $v") }
                            result?.let { r ->
                                appendLine("Identity records: ${r.records.count { it.present == true }} / ${r.records.size} present")
                                appendLine("Apple mode: ${if (r.mode == 1) "On" else if (r.mode == 0) "Off" else "Unknown"}")
                            }
                        }.trim()
                        clipboard.setText(AnnotatedString(text)); copied = true
                    }, primary = true, enabled = true)
                }
            }
        }
    }
}
