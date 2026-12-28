package io.github.ilay33.airrepsstudio.ui

import androidx.compose.foundation.clickable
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
import io.github.ilay33.airrepsstudio.Connection
import io.github.ilay33.airrepsstudio.R
import io.github.ilay33.airrepsstudio.race.device.CloneModels
import io.github.ilay33.airrepsstudio.race.device.ExtraSetting
import io.github.ilay33.airrepsstudio.race.help.SetupGuide

/**
 * Setup guide (additive panel on Identity): capability checklist for the
 * connected/selected model plus setup steps, from existing app state only.
 * Read-only — it sends nothing to the earbuds. Logic lives in
 * [SetupGuide] (race module, unit-tested); this is presentation only.
 */
@Composable
internal fun SetupGuidePanel(model: AppModel, connection: Connection) {
    val buds by model.buds.collectAsStateWithLifecycle()
    val connectedProfileID by model.connectedProfileID.collectAsStateWithLifecycle()
    val newEarbuds by model.newEarbuds.collectAsStateWithLifecycle()
    // Recompose when the picked model changes; myModel() reads this flow.
    model.cloneModels.collectAsStateWithLifecycle()
    // Remember the place for about an hour across close/reopen (see ChecklistPlace).
    val context = LocalContext.current
    var expanded by remember { mutableStateOf(ChecklistPlace.loadOpen(context, "setupGuide")) }
    fun setExpanded(open: Boolean) {
        expanded = open
        ChecklistPlace.saveOpen(context, "setupGuide", open)
    }

    val cloneModel = CloneModels.model(model.myModel()) ?: model.detectedModel()
    val input = SetupGuide.Input(
        model = cloneModel,
        extraSettings = buds.settings?.let { ExtraSetting.read(it.raw, buds.deviceInfo) },
        link = when (connection) {
            is Connection.Ready -> SetupGuide.LinkState.READY
            is Connection.Connecting, is Connection.Reconnecting -> SetupGuide.LinkState.CONNECTING
            Connection.Searching -> SetupGuide.LinkState.SEARCHING
            Connection.NoPermission -> SetupGuide.LinkState.NO_PERMISSION
            Connection.BluetoothOff -> SetupGuide.LinkState.BLUETOOTH_OFF
            Connection.Starting, Connection.Unsupported -> SetupGuide.LinkState.OTHER
        },
        budsReady = buds.isReady,
        battery = buds.battery,
        hasConnectedProfile = connectedProfileID != null,
        hasNewEarbuds = newEarbuds != null,
    )

    StudioGlassSurface(Modifier.fillMaxWidth(), RoundedCornerShape(21.dp)) {
        Column(Modifier.padding(16.dp)) {
            Row(
                Modifier.fillMaxWidth().clickable(role = Role.Button) { setExpanded(!expanded) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.panel_setup_title),
                        color = StudioDesign.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        cloneModel?.let { "${it.name} · ${it.builder}" }
                            ?: stringResource(R.string.panel_not_identified),
                        color = StudioDesign.secondary, fontSize = 12.sp,
                    )
                }
                Text(
                    stringResource(if (expanded) R.string.panel_setup_hide else R.string.panel_setup_show),
                    color = StudioDesign.accent, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                )
            }
            if (expanded) {
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.panel_setup_sub),
                    color = StudioDesign.secondary, fontSize = 12.sp, lineHeight = 17.sp)
                Spacer(Modifier.height(10.dp))
                Text(stringResource(R.string.panel_setup_steps),
                    color = StudioDesign.accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                SetupGuide.steps(input).forEach { step ->
                    GuideRow(
                        label = stepLabel(step.id),
                        detail = if (step.id == SetupGuide.StepId.BATTERY) {
                            buds.battery?.let { "L ${it.left.percent}% · R ${it.right.percent}% · ${it.case.percent}%" }
                        } else null,
                        stateText = when (step.state) {
                            SetupGuide.StepState.DONE -> stringResource(R.string.panel_setup_done)
                            SetupGuide.StepState.TODO -> stringResource(R.string.panel_setup_todo)
                            SetupGuide.StepState.UNKNOWN -> stringResource(R.string.panel_unknown)
                        },
                        good = step.state == SetupGuide.StepState.DONE,
                        dim = step.state == SetupGuide.StepState.UNKNOWN,
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(stringResource(R.string.panel_setup_capabilities),
                    color = StudioDesign.accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                SetupGuide.capabilities(input).forEach { cap ->
                    GuideRow(
                        label = capabilityLabel(cap.id),
                        detail = cap.modes?.let { stringResource(R.string.panel_setup_modes, it) }
                            ?: cap.on?.let { stringResource(if (it) R.string.panel_on else R.string.panel_off) },
                        stateText = when (cap.state) {
                            SetupGuide.CapabilityState.SUPPORTED -> stringResource(R.string.panel_setup_supported)
                            SetupGuide.CapabilityState.NOT_LISTED -> stringResource(R.string.panel_setup_not_listed)
                            SetupGuide.CapabilityState.UNKNOWN -> stringResource(R.string.panel_unknown)
                        },
                        good = cap.state == SetupGuide.CapabilityState.SUPPORTED,
                        dim = cap.state != SetupGuide.CapabilityState.SUPPORTED,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.panel_setup_footer),
                    color = StudioDesign.secondary, fontSize = 11.sp, lineHeight = 15.sp)
            }
        }
    }
}

@Composable
private fun GuideRow(label: String, detail: String?, stateText: String, good: Boolean, dim: Boolean) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (good) {
            Icon(Icons.Rounded.Check, null, tint = StudioDesign.good, modifier = Modifier.size(15.dp))
        } else {
            Text("—", color = StudioDesign.secondary.copy(alpha = .6f), fontSize = 13.sp,
                modifier = Modifier.width(15.dp))
        }
        Spacer(Modifier.width(7.dp))
        Text(
            if (detail == null) label else "$label · $detail",
            Modifier.weight(1f),
            color = if (dim) StudioDesign.secondary else StudioDesign.text,
            fontSize = 13.sp,
        )
        Text(stateText, color = if (good) StudioDesign.good else StudioDesign.secondary, fontSize = 12.sp)
    }
}

@Composable
private fun capabilityLabel(id: SetupGuide.CapabilityId): String = when (id) {
    SetupGuide.CapabilityId.LISTENING_MODES -> stringResource(R.string.panel_listening_mode)
    SetupGuide.CapabilityId.HEAD_TRACKING -> stringResource(R.string.panel_cap_head_tracking)
    SetupGuide.CapabilityId.GESTURES -> stringResource(R.string.panel_setup_gestures)
    SetupGuide.CapabilityId.EQ -> "EQ"
    SetupGuide.CapabilityId.CUSTOM_EQ -> stringResource(R.string.panel_cap_custom_eq)
    SetupGuide.CapabilityId.ANC_BALANCE -> stringResource(R.string.panel_cap_anc_balance)
    SetupGuide.CapabilityId.FIRMWARE_FLASHING -> stringResource(R.string.panel_setup_firmware_flashing)
    SetupGuide.CapabilityId.FIND_MY -> stringResource(R.string.panel_find_my)
    SetupGuide.CapabilityId.IOS_POPUP -> stringResource(R.string.panel_ios_popup)
    SetupGuide.CapabilityId.MULTIPOINT -> stringResource(R.string.panel_multipoint)
}

@Composable
private fun stepLabel(id: SetupGuide.StepId): String = when (id) {
    SetupGuide.StepId.PERMISSIONS -> stringResource(R.string.panel_setup_step_permissions)
    SetupGuide.StepId.PAIRING -> stringResource(R.string.panel_setup_step_pairing)
    SetupGuide.StepId.PROFILE -> stringResource(R.string.panel_setup_step_profile)
    SetupGuide.StepId.MODEL -> stringResource(R.string.panel_setup_step_model)
    SetupGuide.StepId.BATTERY -> stringResource(R.string.panel_setup_step_battery)
    SetupGuide.StepId.CASE_OPEN -> stringResource(R.string.panel_setup_step_case)
}
