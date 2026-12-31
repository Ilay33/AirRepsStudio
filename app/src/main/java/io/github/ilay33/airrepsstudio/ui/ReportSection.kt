package io.github.ilay33.airrepsstudio.ui

import android.content.Intent
import androidx.core.net.toUri
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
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
import io.github.ilay33.airrepsstudio.BuildConfig
import io.github.ilay33.airrepsstudio.R
import io.github.ilay33.airrepsstudio.race.device.CloneModels
import io.github.ilay33.airrepsstudio.race.device.IdentityCheck
import io.github.ilay33.airrepsstudio.race.help.ReportSubmission
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

// Hoisted: typing in the report fields recomposes this section per keystroke.
private val reportCategories = listOf(
    "connect" to R.string.panel_report_cat_connect,
    "firmware" to R.string.panel_report_cat_firmware,
    "settings" to R.string.panel_report_cat_settings,
    "sound" to R.string.panel_report_cat_sound,
    "app" to R.string.panel_report_cat_app,
    "other" to R.string.panel_report_cat_other,
)
private val reportCategoryRows = reportCategories.chunked(3)

/**
 * "Report a problem" (Advanced): category, description, optional contact and
 * an auto summary (model/chip/firmware/battery/listening/QC verdict — never
 * serial/MAC/custom name). The exact JSON is previewable; submission happens
 * ONLY on the explicit confirm tap. Copy/open-site fallbacks never send.
 */
@Composable
fun ReportSection(model: AppModel) {
    val buds by model.buds.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    // Saveable: switching tabs or rotating must not throw away a typed report.
    var category by rememberSaveable { mutableStateOf("other") }
    var saidModel by rememberSaveable { mutableStateOf("") }
    var shopName by rememberSaveable { mutableStateOf("") }
    var modelMenu by remember { mutableStateOf(false) }
    var description by rememberSaveable { mutableStateOf("") }
    var contact by rememberSaveable { mutableStateOf("") }
    var qcVerdict by remember { mutableStateOf<String?>(null) }
    var qcBusy by remember { mutableStateOf(false) }
    var showPreview by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var copied by remember { mutableStateOf(false) }
    val sentTemplate = stringResource(R.string.panel_report_sent, "%ID%")
    val errOffline = stringResource(R.string.panel_report_err_offline)
    val errNetwork = stringResource(R.string.panel_report_err_network)
    val errRate = stringResource(R.string.panel_report_err_rate)
    val errTooLarge = stringResource(R.string.panel_report_err_too_large)
    val errRejected = stringResource(R.string.panel_report_err_rejected)
    val errServer = stringResource(R.string.panel_report_err_server)
    val qcVerdictText = qcVerdict

    val detected = remember(buds) { model.detectedModel() }
    // Studio 2.7.0/2.7.1: with no earbuds connected, ask which model
    // (required for a connect report); unsure/unlisted may add the
    // shop name, and unlisted gets the kinds Studio works with.
    val hasDevice = detected != null || buds.chip != null || buds.lastKnownChip != null
    val askModel = category != "app" && !hasDevice && !model.isDemo
    val needModel = askModel && category == "connect"
    val askShopName = askModel && saidModel in
        setOf(ReportSubmission.MODEL_UNSURE, ReportSubmission.MODEL_UNLISTED)
    // Studio 2.5.2: after link loss, fall back to the last-known snapshot
    // (model/chip/firmware only) so the report still names the earbuds.
    val lastKnownChip = if (buds.chip == null) buds.lastKnownChip else null
    val summary = remember(buds, qcVerdictText, detected, askModel, saidModel, askShopName, shopName) { ReportSubmission.Summary(
        appVersion = BuildConfig.VERSION_NAME,
        platform = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}), " +
            "${Build.MANUFACTURER} ${Build.MODEL}",
        os = "Android ${Build.VERSION.RELEASE}",
        language = Locale.getDefault().toLanguageTag(),
        connected = buds.isReady,
        demo = model.isDemo,
        model = detected?.name,
        modelId = detected?.id ?: model.myModel(),
        chip = buds.chip?.name ?: lastKnownChip?.name,
        firmware = buds.chip?.firmware ?: lastKnownChip?.firmware,
        // Studio 2.4.3: Max H22 owners can include the headset firmware.
        // Read-only and gated to that board: only a value already known
        // here is added, nothing is read from or written to the headset.
        headsetFirmware = buds.chip?.firmware?.takeIf { fw ->
            model.isHeadphones() &&
                (fw.contains("H22") || buds.chip?.name?.contains("H22") == true ||
                    detected?.name?.contains("H22") == true)
        },
        batteryLeft = buds.battery?.left?.percent,
        batteryRight = buds.battery?.right?.percent,
        batteryCase = buds.battery?.case?.percent,
        listeningMode = buds.noiseControl?.logName,
        qcVerdict = qcVerdictText,
        lastKnown = lastKnownChip != null,
        saidModel = if (askModel) saidModel.ifEmpty { null } else null,
        saidName = if (askShopName) shopName.ifBlank { null } else null,
    ) }
    val summaryLines = remember(summary) { listOfNotNull(
        summary.model?.let { "Model: $it" },
        summary.chip?.let { "Chip: $it" },
        summary.firmware?.let { "Firmware: $it" },
        summary.headsetFirmware?.let { "Headset firmware: $it" },
        if (summary.batteryLeft != null || summary.batteryRight != null || summary.batteryCase != null)
            "Battery L/R/Case: ${summary.batteryLeft ?: "—"}% / ${summary.batteryRight ?: "—"}% / ${summary.batteryCase ?: "—"}%"
        else null,
        summary.listeningMode?.let { "Listening: $it" },
        qcVerdictText?.let { "QC: $it" },
        "App: ${summary.appVersion}${if (summary.demo) " (demo)" else ""}",
    ) }
    val valid = remember(category, description, contact, saidModel, needModel) {
        ReportSubmission.validate(category, description, contact,
            saidModel.ifEmpty { null }, needModel) == null
    }
    // Preview JSON only when shown; copy/submit still build it on tap.
    val previewJson = remember(showPreview, valid, category, description, contact, summary) {
        if (!showPreview || !valid) null else runCatching {
            ReportSubmission.payloadJson(category, description, contact, summary)
        }.getOrNull()
    }
    fun payloadJson(): String? = if (!valid) null else runCatching {
        ReportSubmission.payloadJson(category, description, contact, summary)
    }.getOrNull()

    Section(stringResource(R.string.panel_report_title)) {
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(R.string.panel_report_desc),
                color = StudioDesign.secondary, fontSize = 12.sp, lineHeight = 17.sp)
            Spacer(Modifier.height(10.dp))
            reportCategoryRows.forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { (id, label) ->
                        Column(Modifier.weight(1f)) {
                            ActionPill(stringResource(label), { category = id },
                                primary = category == id, enabled = !sending, compact = true)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
            if (askModel) {
                Box {
                    ActionPill(
                        when (saidModel) {
                            "" -> stringResource(R.string.panel_report_model_choose)
                            ReportSubmission.MODEL_UNSURE ->
                                stringResource(R.string.panel_report_model_unsure)
                            ReportSubmission.MODEL_UNLISTED ->
                                stringResource(R.string.panel_report_model_unlisted)
                            else -> saidModel
                        },
                        { modelMenu = true }, primary = false, enabled = !sending, compact = true)
                    DropdownMenu(expanded = modelMenu, onDismissRequest = { modelMenu = false }) {
                        CloneModels.all.forEach { m ->
                            DropdownMenuItem(text = { Text(m.name) },
                                onClick = { saidModel = m.name; modelMenu = false })
                        }
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.panel_report_model_unlisted)) },
                            onClick = { saidModel = ReportSubmission.MODEL_UNLISTED; modelMenu = false })
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.panel_report_model_unsure)) },
                            onClick = { saidModel = ReportSubmission.MODEL_UNSURE; modelMenu = false })
                    }
                }
                if (needModel && saidModel.isEmpty())
                    Text(stringResource(R.string.panel_report_model_need),
                        color = StudioDesign.secondary, fontSize = 12.sp)
                if (saidModel == ReportSubmission.MODEL_UNLISTED)
                    Text(stringResource(R.string.panel_report_model_other),
                        color = StudioDesign.secondary, fontSize = 12.sp, lineHeight = 17.sp)
                if (askShopName) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(shopName,
                        { shopName = it.take(ReportSubmission.MODEL_NAME_MAX) },
                        label = { Text(stringResource(R.string.panel_report_model_shop)) },
                        singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                Spacer(Modifier.height(8.dp))
            }
            OutlinedTextField(description, { description = it.take(ReportSubmission.DESCRIPTION_MAX) },
                label = { Text(stringResource(R.string.panel_report_description)) },
                modifier = Modifier.fillMaxWidth(), minLines = 3, maxLines = 6)
            Text(stringResource(R.string.panel_report_description_hint),
                color = StudioDesign.secondary, fontSize = 12.sp)
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(contact, { contact = it },
                label = { Text(stringResource(R.string.panel_report_contact)) },
                singleLine = true, modifier = Modifier.fillMaxWidth())
            Text(stringResource(R.string.panel_report_contact_hint),
                color = StudioDesign.secondary, fontSize = 12.sp)
            Spacer(Modifier.height(10.dp))
            Text(stringResource(R.string.panel_report_summary), color = StudioDesign.text,
                fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            summaryLines.forEach {
                Text(it, color = StudioDesign.secondary, fontSize = 12.sp, lineHeight = 17.sp)
            }
            Spacer(Modifier.height(8.dp))
            ActionPill(stringResource(R.string.panel_report_run_qc), {
                if (!qcBusy) { qcBusy = true; scope.launch {
                    qcVerdict = runCatching { IdentityCheck.run(model.session) }
                        .getOrNull()?.let { r ->
                            val present = r.records.count { it.present == true }
                            "identity $present/${r.records.size} present, apple mode " +
                                when { r.mode == 1 -> "on"; r.mode == 0 -> "off"; else -> "unknown" }
                        }
                    qcBusy = false
                } }
            }, primary = false, enabled = buds.isReady && !qcBusy && !sending, compact = true)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) {
                    ActionPill(stringResource(R.string.panel_report_preview),
                        { showPreview = !showPreview }, primary = false, enabled = valid, compact = true)
                }
                Column(Modifier.weight(1f)) {
                    ActionPill(
                        if (copied) stringResource(R.string.panel_report_copied)
                        else stringResource(R.string.panel_report_copy_json),
                        { payloadJson()?.let { clipboard.setText(AnnotatedString(it)); copied = true } },
                        primary = false, enabled = valid, compact = true)
                }
            }
            if (showPreview) {
                Spacer(Modifier.height(8.dp))
                Text(previewJson ?: stringResource(R.string.panel_report_err_invalid),
                    color = StudioDesign.text, fontSize = 10.sp, lineHeight = 14.sp,
                    fontFamily = FontFamily.Monospace)
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) {
                    ActionPill(stringResource(R.string.panel_report_copy_summary), {
                        val text = buildString {
                            appendLine("AirReps Studio report ($category)")
                            appendLine(ReportSubmission.redact(description.trim()).first)
                            summaryLines.forEach { appendLine(it) }
                        }.trim()
                        clipboard.setText(AnnotatedString(text)); copied = true
                    }, primary = false, enabled = description.isNotBlank(), compact = true)
                }
                Column(Modifier.weight(1f)) {
                    ActionPill(stringResource(R.string.panel_report_open_site), {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW,
                                "https://studio.airpodsreplicas.com/?report".toUri()))
                        }
                    }, primary = false, enabled = true, compact = true)
                }
            }
            Spacer(Modifier.height(8.dp))
            if (!valid && description.isNotBlank())
                Text(stringResource(R.string.panel_report_err_invalid),
                    color = StudioDesign.secondary, fontSize = 12.sp)
            ActionPill(
                if (sending) stringResource(R.string.panel_report_sending)
                else stringResource(R.string.panel_report_submit),
                { confirm = true }, primary = true, enabled = valid && !sending)
            status?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, color = StudioDesign.text, fontSize = 12.sp, lineHeight = 17.sp)
            }
        }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(stringResource(R.string.panel_report_confirm_title)) },
            text = { Text(stringResource(R.string.panel_report_confirm_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirm = false
                    if (!sending && valid) {
                        sending = true; status = null
                        scope.launch {
                            val result = withContext(Dispatchers.IO) {
                                ReportSubmission.submit(category, description, contact, summary)
                            }
                            status = when (result) {
                                is ReportSubmission.Result.Sent -> sentTemplate.replace("%ID%", result.id)
                                is ReportSubmission.Result.Failed -> when (result.reason) {
                                    ReportSubmission.Failure.OFFLINE -> errOffline
                                    ReportSubmission.Failure.NETWORK -> errNetwork
                                    ReportSubmission.Failure.RATE_LIMITED -> errRate
                                    ReportSubmission.Failure.TOO_LARGE -> errTooLarge
                                    ReportSubmission.Failure.REJECTED -> errRejected
                                    ReportSubmission.Failure.SERVER -> errServer
                                }
                            }
                            sending = false
                        }
                    }
                }) { Text(stringResource(R.string.panel_report_confirm_send)) }
            },
            dismissButton = {
                TextButton(onClick = { confirm = false }) {
                    Text(stringResource(R.string.panel_report_cancel))
                }
            },
        )
    }
}
