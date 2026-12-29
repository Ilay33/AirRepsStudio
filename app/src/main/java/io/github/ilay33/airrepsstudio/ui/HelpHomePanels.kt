package io.github.ilay33.airrepsstudio.ui

import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ilay33.airrepsstudio.AppModel
import io.github.ilay33.airrepsstudio.R
import io.github.ilay33.airrepsstudio.race.device.BatteryIndicators
import io.github.ilay33.airrepsstudio.race.device.CloneModels
import io.github.ilay33.airrepsstudio.race.protocol.BudsOption
import io.github.ilay33.airrepsstudio.race.protocol.BudsState
import io.github.ilay33.airrepsstudio.race.help.HelpCheck
import io.github.ilay33.airrepsstudio.race.protocol.NoiseControl

/**
 * Additive v2.0 panels: Home glance + Help (Controls, above the existing
 * battery/listening sections) and known fixes above the existing Report
 * form (Advanced). Read-only: everything shown comes from state the app
 * already has, nothing is sent to the earbuds. Logic in [HelpCheck].
 */

// Shared instances instead of allocating a shape/spacing on every recomposition.
private val PanelShape = RoundedCornerShape(21.dp)
private val GlanceSpacing = Arrangement.spacedBy(8.dp)

@Composable
internal fun HomeGlanceCard(buds: BudsState) {
    StudioGlassSurface(Modifier.fillMaxWidth(), PanelShape) {
        Column(Modifier.padding(16.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.panel_home_title),
                    Modifier.weight(1f),
                    color = StudioDesign.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                )
                Text(
                    stringResource(
                        if (buds.isReady) R.string.panel_home_connected
                        else R.string.panel_home_not_connected,
                    ),
                    color = if (buds.isReady) StudioDesign.good else StudioDesign.secondary,
                    fontSize = 12.sp, fontWeight = FontWeight.Medium,
                )
            }
            // Battery lives in BatteryOverview above (artwork + rings);
            // no second battery row here.
            Spacer(Modifier.height(8.dp))
            Text(
                buds.noiseControl?.let {
                    stringResource(R.string.panel_home_listening, noiseLabel(it))
                } ?: stringResource(R.string.panel_home_listening_unknown),
                color = StudioDesign.secondary, fontSize = 13.sp,
            )
            // Studio 2.5.3: S505 Adaptive is a second Transparency and does
            // not follow the noise; other boards keep the follows text.
            if (buds.noiseControl == NoiseControl.ADAPTIVE) {
                Text(
                    stringResource(
                        if (CloneModels.adaptiveIsFixed(buds.chip?.firmware))
                            R.string.panel_home_mode_adaptive_fixed
                        else R.string.panel_home_mode_adaptive_body),
                    color = StudioDesign.secondary, fontSize = 13.sp,
                )
            }
        }
    }
}

/** Battery without artwork, at the top of Controls. Home keeps artwork + rings. */
@Composable
internal fun ControlsBatteryCard(buds: BudsState) {
    val battery = BatteryIndicators.from(buds.battery)
    StudioGlassSurface(Modifier.fillMaxWidth(), PanelShape) {
        Row(Modifier.padding(16.dp), GlanceSpacing) {
            GlanceCell(R.string.panel_home_left, R.string.panel_home_left_unknown, battery.left, Modifier.weight(1f))
            GlanceCell(R.string.panel_home_right, R.string.panel_home_right_unknown, battery.right, Modifier.weight(1f))
            GlanceCell(R.string.panel_home_case, R.string.panel_home_case_unknown, battery.case, Modifier.weight(1f))
        }
    }
}

@Composable
private fun GlanceCell(labelRes: Int, unknownRes: Int, indicator: BatteryIndicators.Indicator, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(
            indicator.percent?.let { stringResource(labelRes, it) } ?: stringResource(unknownRes),
            color = StudioDesign.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
        )
        if (indicator.charging && indicator.percent != null) {
            Text(stringResource(R.string.panel_home_charging),
                color = StudioDesign.good, fontSize = 11.sp)
        }
    }
}

@Composable
internal fun HelpPanel(model: AppModel, expandSignal: Int = 0) {
    // No buds collection here: the header/problem list don't read it, so
    // collecting at this level recomposed the whole panel on every buds
    // emission even while collapsed. HelpCheckFindings collects instead,
    // and only while the check is actually shown.
    // Remember the place for about an hour across close/reopen (see
    // ChecklistPlace). Two keys: one boolean per key, so the check state
    // cannot share the expanded key without overwriting it.
    val context = LocalContext.current
    var expanded by remember { mutableStateOf(ChecklistPlace.loadOpen(context, "help")) }
    var showCheck by remember { mutableStateOf(ChecklistPlace.loadOpen(context, "helpCheck")) }
    fun setExpanded(open: Boolean) {
        expanded = open
        ChecklistPlace.saveOpen(context, "help", open)
    }
    fun setShowCheck(open: Boolean) {
        showCheck = open
        ChecklistPlace.saveOpen(context, "helpCheck", open)
    }
    // Home's "Help and questions" card bumps this to open the panel.
    androidx.compose.runtime.LaunchedEffect(expandSignal) {
        if (expandSignal > 0) setExpanded(true)
    }

    StudioGlassSurface(Modifier.fillMaxWidth(), PanelShape) {
        Column(Modifier.padding(16.dp)) {
            Row(
                Modifier.fillMaxWidth().clickable(role = Role.Button) { setExpanded(!expanded) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.panel_help_title),
                        color = StudioDesign.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Text(stringResource(R.string.panel_help_sub),
                        color = StudioDesign.secondary, fontSize = 12.sp, lineHeight = 17.sp)
                }
                Text(
                    stringResource(if (expanded) R.string.panel_help_hide else R.string.panel_help_show),
                    color = StudioDesign.accent, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                )
            }
            if (expanded) {
                Spacer(Modifier.height(10.dp))
                ProblemFixList()
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.panel_help_check_title),
                    color = StudioDesign.accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Text(stringResource(R.string.panel_help_check_sub),
                    color = StudioDesign.secondary, fontSize = 12.sp, lineHeight = 17.sp)
                Spacer(Modifier.height(8.dp))
                ActionPill(
                    stringResource(
                        if (showCheck) R.string.panel_help_check_hide
                        else R.string.panel_help_check_run,
                    ),
                    { setShowCheck(!showCheck) }, primary = false, enabled = true, compact = true,
                )
                if (showCheck) {
                    Spacer(Modifier.height(8.dp))
                    HelpCheckFindings(model)
                }
                Spacer(Modifier.height(10.dp))
                Text(stringResource(R.string.panel_help_still),
                    color = StudioDesign.secondary, fontSize = 12.sp, lineHeight = 17.sp)
            }
        }
    }
}

/**
 * The guided-check rows. Collects buds only while shown (StateFlow replays
 * its current value on collection, so opening the check shows the same
 * findings as before), and recomputes findings only when an input they
 * actually read changes — not on every unrelated buds emission.
 */
@Composable
private fun HelpCheckFindings(model: AppModel) {
    val buds by model.buds.collectAsStateWithLifecycle()
    val wearRaw = buds.settings?.value(BudsOption.WEAR_DETECTION)
        ?.takeIf { BudsOption.WEAR_DETECTION.supportsReportedValue(it) }
    val wearDetection = wearRaw?.let { it == BudsOption.WEAR_DETECTION.onValue }
    val findings = remember(
        buds.isReady, buds.isSilent, buds.battery, wearDetection, buds.noiseControl,
    ) {
        HelpCheck.findings(
            HelpCheck.Input(
                isReady = buds.isReady,
                isSilent = buds.isSilent,
                battery = buds.battery,
                wearDetection = wearDetection,
                noiseControl = buds.noiseControl,
            ),
        )
    }
    findings.forEach { finding ->
        // Finding ids are unique per list (see HelpCheck.findings).
        key(finding.id) { FindingRow(finding) }
    }
}

/** Known fixes above the existing Report form; the form itself is untouched. */
@Composable
internal fun ReportKnownFixes() {
    StudioGlassSurface(Modifier.fillMaxWidth(), PanelShape) {
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(R.string.panel_report_known_title),
                color = StudioDesign.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text(stringResource(R.string.panel_report_known_sub),
                color = StudioDesign.secondary, fontSize = 12.sp, lineHeight = 17.sp)
            Spacer(Modifier.height(10.dp))
            ProblemFixList()
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.panel_report_known_footer),
                color = StudioDesign.secondary, fontSize = 12.sp, lineHeight = 17.sp)
        }
    }
}

@Composable
private fun ProblemFixList() {
    HelpCheck.problems.forEachIndexed { index, problem ->
        key(problem) {
            if (index > 0) Spacer(Modifier.height(10.dp))
            Text(problemTitle(problem), color = StudioDesign.text,
                fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(2.dp))
            Text(problemFix(problem), color = StudioDesign.secondary,
                fontSize = 12.sp, lineHeight = 17.sp)
        }
    }
    // Rename (incl. Bluetrum) + BES/Realtek + Huilian known fixes.
    HelpNotes()
}

@Composable
private fun FindingRow(finding: HelpCheck.Finding) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.Top,
    ) {
        if (finding.severity == HelpCheck.Severity.OK) {
            Icon(Icons.Rounded.Check, null, tint = StudioDesign.good, modifier = Modifier.size(15.dp))
        } else {
            Text(
                if (finding.severity == HelpCheck.Severity.ATTENTION) "!" else "—",
                color = if (finding.severity == HelpCheck.Severity.ATTENTION)
                    StudioDesign.coral else StudioDesign.secondary.copy(alpha = .6f),
                fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(15.dp),
            )
        }
        Spacer(Modifier.width(7.dp))
        Column(Modifier.weight(1f)) {
            Text(findingText(finding), color = StudioDesign.text, fontSize = 13.sp, lineHeight = 18.sp)
            Text(
                stringResource(
                    when (finding.severity) {
                        HelpCheck.Severity.OK -> R.string.panel_help_check_ok
                        HelpCheck.Severity.ATTENTION -> R.string.panel_help_check_attention
                        HelpCheck.Severity.UNKNOWN -> R.string.panel_help_check_unknown
                    },
                ),
                color = StudioDesign.secondary, fontSize = 11.sp,
            )
        }
    }
}

@Composable
private fun noiseLabel(mode: NoiseControl): String = stringResource(
    when (mode) {
        NoiseControl.OFF -> R.string.panel_home_mode_off
        NoiseControl.ANC -> R.string.panel_home_mode_anc
        NoiseControl.TRANSPARENCY -> R.string.panel_home_mode_transparency
        NoiseControl.ADAPTIVE -> R.string.panel_home_mode_adaptive
    },
)

@Composable
private fun problemTitle(problem: HelpCheck.ProblemId): String = stringResource(
    when (problem) {
        HelpCheck.ProblemId.ONE_BUD_QUIET -> R.string.panel_help_problem_one_bud
        HelpCheck.ProblemId.ANC_WEAK -> R.string.panel_help_problem_anc
        HelpCheck.ProblemId.WONT_CONNECT -> R.string.panel_help_problem_connect
        HelpCheck.ProblemId.BATTERY_DRAINS -> R.string.panel_help_problem_drains
        HelpCheck.ProblemId.SOUND_WRONG -> R.string.panel_help_problem_sound
    },
)

@Composable
private fun problemFix(problem: HelpCheck.ProblemId): String = stringResource(
    when (problem) {
        HelpCheck.ProblemId.ONE_BUD_QUIET -> R.string.panel_help_fix_one_bud
        HelpCheck.ProblemId.ANC_WEAK -> R.string.panel_help_fix_anc
        HelpCheck.ProblemId.WONT_CONNECT -> R.string.panel_help_fix_connect
        HelpCheck.ProblemId.BATTERY_DRAINS -> R.string.panel_help_fix_drains
        HelpCheck.ProblemId.SOUND_WRONG -> R.string.panel_help_fix_sound
    },
)

@Composable
private fun findingText(finding: HelpCheck.Finding): String = when (finding.id) {
    HelpCheck.FindingId.NOT_CONNECTED -> stringResource(R.string.panel_help_finding_not_connected)
    HelpCheck.FindingId.SILENT -> stringResource(R.string.panel_help_finding_silent)
    HelpCheck.FindingId.BATTERY_LOW ->
        stringResource(R.string.panel_help_finding_battery_low, finding.value ?: 0)
    HelpCheck.FindingId.BATTERY_GAP ->
        stringResource(R.string.panel_help_finding_battery_gap, finding.value ?: 0)
    HelpCheck.FindingId.BATTERY_UNKNOWN -> stringResource(R.string.panel_help_finding_battery_unknown)
    HelpCheck.FindingId.WEAR_OFF -> stringResource(R.string.panel_help_finding_wear_off)
    HelpCheck.FindingId.WEAR_UNKNOWN -> stringResource(R.string.panel_help_finding_wear_unknown)
    HelpCheck.FindingId.LISTENING_OFF -> stringResource(R.string.panel_help_finding_listening_off)
    HelpCheck.FindingId.LISTENING_UNKNOWN -> stringResource(R.string.panel_help_finding_listening_unknown)
    HelpCheck.FindingId.ALL_GOOD -> stringResource(R.string.panel_help_finding_all_good)
}
