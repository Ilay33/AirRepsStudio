package io.github.ilay33.airrepsstudio.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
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
        }
    }
}
