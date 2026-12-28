package io.github.ilay33.airrepsstudio.ui

import android.content.Intent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import io.github.ilay33.airrepsstudio.AppModel
import io.github.ilay33.airrepsstudio.R
import io.github.ilay33.airrepsstudio.race.help.LabCustomDump
import io.github.ilay33.airrepsstudio.race.help.LabPacketConsole
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Advanced Lab additions (additive panels inside the existing Lab section):
 * packet console + custom flash dump. The console sends only frames the
 * existing OutgoingGuard/PEQSlots allowlist already permits; writes need the
 * identity-write gates (typed ack + experimental confirm, re-checked in the
 * session). Private NVKEY/serial values are masked in preview and result.
 */
@Composable
fun LabPacketConsolePanel(model: AppModel, ready: Boolean) {
    val scope = rememberCoroutineScope()
    var frameText by remember { mutableStateOf("05 5A 02 00 00 0D") }
    var ack by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    val parsed = remember(frameText) { LabPacketConsole.parse(frameText) }
    val ok = (parsed as? LabPacketConsole.ParseResult.Ok)?.parsed
    val isWrite = ok?.kind == LabPacketConsole.Kind.WRITE
    val canSend = ready && !busy && ok != null && ok.allowed &&
        (!isWrite || ack.trim() == ok.ackText)
    val noAnswerText = stringResource(R.string.panel_labpacket_no_answer)
    val failedTemplate = stringResource(R.string.panel_labpacket_failed, "%MSG%")
    val resultTemplate = stringResource(R.string.panel_labpacket_result, "%REQ%", "%RES%")

    fun send(confirmed: Boolean) {
        val frame = ok ?: return
        if (busy) return
        busy = true
        scope.launch {
            runCatching {
                model.session.labSendPacket(frame.frame,
                    writeConfirmed = confirmed, typedAck = ack)
            }.onSuccess { r ->
                val response = when {
                    r.timedOut -> noAnswerText
                    r.responseHex != null -> "${r.responseDescribe ?: ""}\n${r.responseHex}"
                    else -> noAnswerText
                }
                result = resultTemplate
                    .replace("%REQ%", "${r.describe}\n${r.requestHex}")
                    .replace("%RES%", response)
                ack = ""
            }.onFailure {
                result = failedTemplate.replace("%MSG%", it.message ?: "?")
            }
            busy = false
        }
    }

    Spacer(Modifier.height(16.dp))
    Text(stringResource(R.string.panel_labpacket_title), color = StudioDesign.text,
        fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    Text(stringResource(R.string.panel_labpacket_desc),
        color = StudioDesign.secondary, fontSize = 12.sp, lineHeight = 17.sp)
    Spacer(Modifier.height(8.dp))
    OutlinedTextField(frameText, { frameText = it; ack = "" },
        label = { Text(stringResource(R.string.panel_labpacket_frame_label)) },
        modifier = Modifier.fillMaxWidth(), minLines = 2)
    Text(stringResource(R.string.panel_labpacket_frame_hint),
        color = StudioDesign.secondary, fontSize = 12.sp)
    when (parsed) {
        is LabPacketConsole.ParseResult.Err -> if (frameText.isNotBlank()) {
            Text(stringResource(when (parsed.error) {
                LabPacketConsole.ParseError.EMPTY -> R.string.panel_labpacket_err_empty
                LabPacketConsole.ParseError.INVALID_CHARACTERS -> R.string.panel_labpacket_err_chars
                LabPacketConsole.ParseError.ODD_HEX -> R.string.panel_labpacket_err_odd
                LabPacketConsole.ParseError.TOO_LARGE -> R.string.panel_labpacket_err_large
                LabPacketConsole.ParseError.NOT_A_FRAME -> R.string.panel_labpacket_err_frame
                LabPacketConsole.ParseError.NOT_COMMAND -> R.string.panel_labpacket_err_command
            }), color = Color(0xFFF2555A), fontSize = 12.sp)
        }
        is LabPacketConsole.ParseResult.Ok -> {
            val p = parsed.parsed
            Spacer(Modifier.height(8.dp))
            Text(p.describe, color = StudioDesign.text, fontSize = 12.sp)
            Text(p.maskedHex, color = StudioDesign.secondary, fontSize = 11.sp,
                fontFamily = FontFamily.Monospace, lineHeight = 15.sp)
            Text(stringResource(when {
                !p.allowed -> R.string.panel_labpacket_blocked
                p.kind == LabPacketConsole.Kind.READ_ONLY -> R.string.panel_labpacket_allowed_read
                else -> R.string.panel_labpacket_allowed_write
            }, p.guardReason),
                color = if (p.allowed) StudioDesign.text else Color(0xFFF2555A), fontSize = 12.sp)
        }
    }
    if (!ready) Text(stringResource(R.string.panel_labpacket_not_ready),
        color = StudioDesign.secondary, fontSize = 12.sp)
    if (ok != null && isWrite && ok.allowed) {
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(ack, { ack = it },
            label = { Text(stringResource(R.string.panel_labpacket_ack_label, ok.ackText)) },
            singleLine = true, modifier = Modifier.fillMaxWidth())
    }
    Spacer(Modifier.height(8.dp))
    ActionPill(stringResource(
        if (isWrite) R.string.panel_labpacket_send_write else R.string.panel_labpacket_send_read),
        { if (isWrite) confirm = true else send(confirmed = false) },
        primary = true, enabled = canSend)
    result?.let {
        Spacer(Modifier.height(8.dp))
        Text(it, color = StudioDesign.text, fontSize = 11.sp,
            fontFamily = FontFamily.Monospace, lineHeight = 15.sp)
    }
    if (confirm && ok != null) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(stringResource(R.string.panel_labpacket_confirm_title)) },
            text = {
                Text(stringResource(R.string.panel_labpacket_confirm_body,
                    ok.describe, ok.maskedHex))
            },
            confirmButton = {
                TextButton(onClick = { confirm = false; send(confirmed = true) }) {
                    Text(stringResource(R.string.panel_labpacket_confirm_send))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirm = false }) {
                    Text(stringResource(R.string.panel_labwrite_cancel))
                }
            },
        )
    }
}

/** Custom read-only flash dump: user start/length within the existing dumper bounds, capped. */
@Composable
fun LabCustomDumpPanel(model: AppModel, ready: Boolean) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var startText by remember { mutableStateOf("0x00000000") }
    var lengthText by remember { mutableStateOf("0x00010000") }
    var busy by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var status by remember { mutableStateOf<String?>(null) }
    var savedFile by remember { mutableStateOf<File?>(null) }
    val start = LabCustomDump.parseHex(startText)
    val length = LabCustomDump.parseHex(lengthText)
    val error = if (start == null || length == null) LabCustomDump.Error.INVALID_HEX
        else LabCustomDump.validate(start, length)
    val progressTemplate = stringResource(R.string.panel_labdump_progress, -1, -2)
    val doneTemplate = stringResource(R.string.panel_labdump_done, "%PATH%", -1)
    val failedTemplate = stringResource(R.string.panel_labdump_failed, "%MSG%")
    val shareTitle = stringResource(R.string.panel_labdump_share_title)

    Spacer(Modifier.height(16.dp))
    Text(stringResource(R.string.panel_labdump_title), color = StudioDesign.text,
        fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    Text(stringResource(R.string.panel_labdump_desc),
        color = StudioDesign.secondary, fontSize = 12.sp, lineHeight = 17.sp)
    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            OutlinedTextField(startText, { startText = it },
                label = { Text(stringResource(R.string.panel_labdump_start_label)) },
                singleLine = true, modifier = Modifier.fillMaxWidth())
        }
        Column(Modifier.weight(1f)) {
            OutlinedTextField(lengthText, { lengthText = it },
                label = { Text(stringResource(R.string.panel_labdump_length_label)) },
                singleLine = true, modifier = Modifier.fillMaxWidth())
        }
    }
    Text(stringResource(R.string.panel_labdump_hint),
        color = StudioDesign.secondary, fontSize = 12.sp)
    if (error != null && (startText.isNotBlank() || lengthText.isNotBlank())) {
        Text(stringResource(when (error) {
            LabCustomDump.Error.INVALID_HEX -> R.string.panel_labdump_err_hex
            LabCustomDump.Error.START_NOT_ALIGNED -> R.string.panel_labdump_err_start_align
            LabCustomDump.Error.LENGTH_NOT_ALIGNED -> R.string.panel_labdump_err_length_align
            LabCustomDump.Error.LENGTH_NOT_POSITIVE -> R.string.panel_labdump_err_length_positive
            LabCustomDump.Error.TOO_LARGE -> R.string.panel_labdump_err_too_large
            LabCustomDump.Error.OUT_OF_BOUNDS -> R.string.panel_labdump_err_bounds
            LabCustomDump.Error.PRIVATE_REGION -> R.string.panel_labdump_err_private
        }), color = Color(0xFFF2555A), fontSize = 12.sp)
    }
    Spacer(Modifier.height(8.dp))
    ActionPill(stringResource(R.string.panel_labdump_dump), {
        if (!busy && start != null && length != null && error == null) {
            busy = true; savedFile = null; progress = null; status = null
            scope.launch {
                runCatching {
                    val bytes = model.session.dumpFlash(start.toInt(), length.toInt()) { done, total ->
                        progress = done to total
                    }
                    val file = withContext(Dispatchers.IO) {
                        val dir = File(context.getExternalFilesDir(null), "dumps")
                            .apply { mkdirs() }
                        File(dir, LabCustomDump.fileName(start, length))
                            .also { it.writeBytes(bytes) }
                    }
                    savedFile = file
                    status = doneTemplate.replace("-1", (bytes.size / 1024).toString())
                        .replace("%PATH%", file.absolutePath)
                }.onFailure {
                    status = failedTemplate.replace("%MSG%", it.message ?: "?")
                }
                busy = false
            }
        }
    }, primary = false, enabled = ready && !busy && error == null)
    progress?.let { (done, total) ->
        if (busy) {
            Spacer(Modifier.height(8.dp))
            Text(progressTemplate.replace("-1", done.toString()).replace("-2", total.toString()) +
                if (total > 0) " (${done * 100 / total}%)" else "",
                color = StudioDesign.text, fontSize = 12.sp)
        }
    }
    status?.let {
        Spacer(Modifier.height(8.dp))
        Text(it, color = StudioDesign.text, fontSize = 12.sp, lineHeight = 17.sp)
    }
    if (savedFile != null) {
        Spacer(Modifier.height(8.dp))
        ActionPill(stringResource(R.string.panel_labdump_share), {
            val file = savedFile ?: return@ActionPill
            scope.launch {
                runCatching {
                    val shareFile = withContext(Dispatchers.IO) {
                        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
                        File(dir, file.name).also { file.copyTo(it, overwrite = true) }
                    }
                    val uri = FileProvider.getUriForFile(
                        context, "${context.packageName}.files", shareFile)
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "application/octet-stream"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(intent, shareTitle))
                }.onFailure {
                    status = failedTemplate.replace("%MSG%", it.message ?: "?")
                }
            }
        }, primary = false, enabled = !busy)
    }
}
