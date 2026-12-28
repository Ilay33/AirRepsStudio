package io.github.ilay33.airrepsstudio.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import io.github.ilay33.airrepsstudio.R
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ilay33.airrepsstudio.AppModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Advanced Lab, exactly like the site: Firmware Dumper, NVKEY Inspector, Packet Console. */
@Composable
fun LabSection(model: AppModel, ready: Boolean, onShowLog: () -> Unit) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var status by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var keyText by remember { mutableStateOf("0xFB02") }
    var nvResult by remember { mutableStateOf<String?>(null) }

    Section("Advanced Lab") {
        Column(Modifier.padding(16.dp)) {
            Text("For modders: flash dumps, raw NVKEYs and live packets.",
                color = StudioDesign.secondary, fontSize = 13.sp)
            Spacer(Modifier.height(14.dp))
            Text("Firmware Dumper", color = StudioDesign.text, fontSize = 16.sp)
            Text("Read-only. Back up a flash region to a .bin in app storage; nothing on the earbuds changes.",
                color = StudioDesign.secondary, fontSize = 12.sp)
            Spacer(Modifier.height(8.dp))
            val presets = listOf(
                Triple("Chimes & Voice Prompts (ROFS)", 0x0046F000, 0x00030000),
                Triple("NVDM / Settings & ANC Backup", 0x007E0000, 0x00020000),
                Triple("Bootloader & Partition Table", 0x00000000, 0x00014000),
                Triple("Full 8 MB Flash Image", 0x00000000, 0x00800000),
            )
            presets.forEach { (label, addr, len) ->
                ActionPill("Dump $label", {
                    if (!busy) { busy = true; status = "Reading $label…"
                        scope.launch {
                            runCatching {
                                val bytes = model.session.dumpFlash(addr, len) { done, total ->
                                    status = "Reading $label… $done/$total pages"
                                }
                                val file = withContext(Dispatchers.IO) {
                                    val dir = File(context.getExternalFilesDir(null), "dumps").apply { mkdirs() }
                                    File(dir, "${label.substringBefore(' ')}_dump.bin").also { it.writeBytes(bytes) }
                                }
                                status = "Dump complete: ${file.absolutePath} (${bytes.size / 1024} KB)"
                            }.onFailure { status = "Dump failed: ${it.message}" }
                            busy = false
                        } }
                }, primary = false, enabled = ready && !busy)
                Spacer(Modifier.height(8.dp))
            }
            status?.let { Text(it, color = StudioDesign.text, fontSize = 12.sp) }
            Spacer(Modifier.height(16.dp))
            Text("NVKEY Inspector", color = StudioDesign.text, fontSize = 16.sp)
            Text("RACE 0x0A00 read. Serial/identity values are masked in logs.",
                color = StudioDesign.secondary, fontSize = 12.sp)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth()) {
                OutlinedTextField(keyText, { keyText = it }, label = { Text("Key (hex)") },
                    singleLine = true, modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            ActionPill("Read NVKEY", {
                val key = keyText.trim().removePrefix("0x").removePrefix("0X").toIntOrNull(16)
                if (key == null || key !in 0..0xFFFF) nvResult = "Invalid hex key"
                else scope.launch {
                    nvResult = runCatching {
                        val v = model.session.readNVKey(key, 3000)
                        if (key in setOf(0xF203,0xF202,0x3901,0xFB00,0xFB01,0xFB17,0xFB18,0xFB02,0xFB07,0xFB19,0xFB24)) "${v.size} bytes (hidden)" else "${v.size} bytes: " + v.joinToString(" ") { "%02X".format(it) } +
                            v.decodeToString().takeIf { s -> s.all { it.code in 32..126 } }?.let { "  ($it)" }.orEmpty()
                    }.getOrElse { "Read failed: ${it.message}" }
                }
            }, primary = false, enabled = ready)
            nvResult?.let { Spacer(Modifier.height(8.dp)); Text(it, color = StudioDesign.text, fontSize = 12.sp) }
            Spacer(Modifier.height(16.dp))
            Text("Packet Console", color = StudioDesign.text, fontSize = 16.sp)
            Spacer(Modifier.height(8.dp))
            // Studio v2.1.1 test builds: each panel shows only on its exact firmware.
            TestBuildLabPanels(model, ready)
            IdentityWritePanel(model, ready)
            LabPacketConsolePanel(model, ready)
            LabCustomDumpPanel(model, ready)
        }
    }
}

/**
 * Gated serial/NVKEY write (experimental): one identity record, both buds,
 * typed acknowledgement + confirm + backup file before writing. The session
 * re-reads both buds, stops on mismatch, and verifies by read-back; the guard
 * only allows the exact record shapes. Serials are shown masked (last 2).
 */
@Composable
private fun IdentityWritePanel(model: AppModel, ready: Boolean) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val keys = listOf(
        0xFB01 to R.string.panel_labwrite_key_serial,
        0xFB17 to R.string.panel_labwrite_key_serial_left,
        0xFB18 to R.string.panel_labwrite_key_serial_right,
        0xFB02 to R.string.panel_labwrite_key_model,
        0xFB07 to R.string.panel_labwrite_key_maker,
        0xFB19 to R.string.panel_labwrite_key_build,
        0xFB24 to R.string.panel_labwrite_key_extra,
    )
    var selected by remember { mutableStateOf(0) }
    val key = keys[selected].first
    val keyId = "%04X".format(key)
    var currentKey by remember { mutableStateOf<Int?>(null) }
    var currentMasked by remember { mutableStateOf<String?>(null) }
    var newValue by remember { mutableStateOf("") }
    var ack by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    val verifiedText = stringResource(R.string.panel_labwrite_verified, "%PATH%")
    val backupText = stringResource(R.string.panel_labwrite_backup_saved, "%PATH%")
    val failedText = stringResource(R.string.panel_labwrite_failed, "%MSG%")
    val invalidText = stringResource(R.string.panel_labwrite_invalid)
    val maskedTemplate = stringResource(R.string.panel_labwrite_current_masked, "%LAST%", -1)
    val lenTemplate = stringResource(R.string.panel_labwrite_current_len, -1)

    fun mask(k: Int, bytes: ByteArray): String =
        if (k in setOf(0xFB01, 0xFB17, 0xFB18)) {
            val text = String(bytes, Charsets.US_ASCII)
            maskedTemplate.replace("-1", bytes.size.toString()).replace("%LAST%", text.takeLast(2))
        } else lenTemplate.replace("-1", bytes.size.toString())

    fun bytesFor(k: Int, raw: String): ByteArray? {
        val clean = raw.trim().uppercase()
        if (k == 0xFB24) {
            if (clean.length !in listOf(2, 4) || clean.any { it !in '0'..'9' && it !in 'A'..'F' }) return null
            return ByteArray(clean.length / 2) { clean.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
        }
        val bytes = clean.toByteArray(Charsets.US_ASCII)
        // Maker text may contain a space inside ("Apple Inc.").
        val printable = bytes.all {
            (it.toInt() and 0xFF) in (if (k == 0xFB07) 0x20 else 0x21)..0x7E
        }
        // Serials: never offer an over-long restore/write (SerialRestore caps
        // L/R at 12 unless the connected project is S865, 18 there).
        val project = io.github.ilay33.airrepsstudio.race.firmware.FirmwareFileVerify
            .extractProjectCode(model.buds.value.chip?.firmware)
        val ok = printable && when (k) {
            0xFB01, 0xFB17, 0xFB18 ->
                io.github.ilay33.airrepsstudio.race.device.SerialRestore
                    .isSerialRestorable(clean, k, project)
            0xFB02 -> clean.matches(Regex("A[0-9]{4}"))
            0xFB07 -> bytes.size in 1..10
            0xFB19 -> bytes.size in 1..8
            else -> false
        }
        return if (ok) bytes else null
    }
    val newBytes = bytesFor(key, newValue)
    val canWrite = ready && !busy && newBytes != null && currentKey == key &&
        ack.trim() == "WRITE $keyId"

    Spacer(Modifier.height(16.dp))
    Text(stringResource(R.string.panel_labwrite_title), color = StudioDesign.text,
        fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    Text(stringResource(R.string.panel_labwrite_desc),
        color = StudioDesign.secondary, fontSize = 12.sp, lineHeight = 17.sp)
    Spacer(Modifier.height(8.dp))
    keys.chunked(4).forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { (k, label) ->
                Column(Modifier.weight(1f)) {
                    ActionPill(stringResource(label), {
                        selected = keys.indexOfFirst { it.first == k }
                        ack = ""; result = null
                    }, primary = k == key, enabled = !busy, compact = true)
                }
            }
            repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
        }
        Spacer(Modifier.height(8.dp))
    }
    if (!ready) Text(stringResource(R.string.panel_labwrite_not_ready),
        color = StudioDesign.secondary, fontSize = 12.sp)
    currentMasked?.takeIf { currentKey == key }?.let {
        Text(stringResource(R.string.panel_labwrite_current, it),
            color = StudioDesign.text, fontSize = 12.sp)
        Spacer(Modifier.height(8.dp))
    }
    ActionPill(stringResource(R.string.panel_labwrite_read_current), {
        if (!busy) { busy = true; scope.launch {
            runCatching { model.session.labReadIdentity(key) }
                .onSuccess { (agent, _) -> currentKey = key; currentMasked = mask(key, agent); result = null }
                .onFailure { result = failedText.replace("%MSG%", it.message ?: "?") }
            busy = false
        } }
    }, primary = false, enabled = ready && !busy)
    Spacer(Modifier.height(8.dp))
    OutlinedTextField(newValue, { newValue = it },
        label = { Text(stringResource(R.string.panel_labwrite_new_value)) },
        singleLine = true, modifier = Modifier.fillMaxWidth())
    Text(stringResource(when (key) {
        0xFB01, 0xFB17, 0xFB18 -> R.string.panel_labwrite_hint_serial
        0xFB02 -> R.string.panel_labwrite_hint_model
        0xFB07 -> R.string.panel_labwrite_hint_maker
        0xFB19 -> R.string.panel_labwrite_hint_build
        else -> R.string.panel_labwrite_hint_extra
    }), color = StudioDesign.secondary, fontSize = 12.sp)
    // Studio v2.3.1: say how long a serial/maker record has to be; a
    // shorter value is filled up with spaces when written.
    io.github.ilay33.airrepsstudio.race.device.IdentityCheck.expectedLength(
        key,
        io.github.ilay33.airrepsstudio.race.firmware.FirmwareFileVerify
            .extractProjectCode(model.buds.value.chip?.firmware),
    )?.let { expected ->
        Text(stringResource(R.string.panel_labwrite_pad_hint, expected),
            color = StudioDesign.secondary, fontSize = 12.sp, lineHeight = 17.sp)
    }
    if (newValue.isNotBlank() && newBytes == null)
        Text(invalidText, color = Color(0xFFF2555A), fontSize = 12.sp)
    Spacer(Modifier.height(8.dp))
    OutlinedTextField(ack, { ack = it },
        label = { Text(stringResource(R.string.panel_labwrite_ack_label, keyId)) },
        singleLine = true, modifier = Modifier.fillMaxWidth())
    Spacer(Modifier.height(8.dp))
    ActionPill(stringResource(R.string.panel_labwrite_write), { confirm = true },
        primary = true, enabled = canWrite)
    result?.let {
        Spacer(Modifier.height(8.dp))
        Text(it, color = StudioDesign.text, fontSize = 12.sp, lineHeight = 17.sp)
    }
    if (confirm && newBytes != null) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(stringResource(R.string.panel_labwrite_confirm_title, keyId)) },
            text = {
                Text(stringResource(R.string.panel_labwrite_confirm_body, keyId,
                    currentMasked ?: "?", mask(key, newBytes)))
            },
            confirmButton = {
                TextButton(onClick = {
                    confirm = false
                    if (!busy) { busy = true; scope.launch {
                        var backupPath: String? = null
                        runCatching {
                            model.session.labWriteIdentity(key, newBytes) { backup ->
                                val stamp = java.text.SimpleDateFormat("yyyyMMdd-HHmmss", java.util.Locale.US)
                                    .format(java.util.Date())
                                val dir = File(context.getExternalFilesDir(null), "lab-backups")
                                    .apply { mkdirs() }
                                val file = File(dir, "$keyId-$stamp.json")
                                file.writeText(
                                    "{\"key\":\"$keyId\",\"agentHex\":\"${backup.agentHex}\" ," +
                                        "\"partnerHex\":\"${backup.partnerHex}\"}")
                                backupPath = file.absolutePath
                                result = backupText.replace("%PATH%", file.absolutePath)
                            }
                        }.onSuccess {
                            result = verifiedText.replace("%PATH%", backupPath ?: "?")
                            ack = ""; newValue = ""
                            runCatching { model.session.labReadIdentity(key) }
                                .onSuccess { (agent, _) -> currentKey = key; currentMasked = mask(key, agent) }
                        }.onFailure {
                            result = failedText.replace("%MSG%", it.message ?: "?") +
                                (backupPath?.let { path -> "\n" + backupText.replace("%PATH%", path) } ?: "")
                        }
                        busy = false
                    } }
                }) { Text(stringResource(R.string.panel_labwrite_confirm_write)) }
            },
            dismissButton = {
                TextButton(onClick = { confirm = false }) {
                    Text(stringResource(R.string.panel_labwrite_cancel))
                }
            },
        )
    }
}
