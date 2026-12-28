package io.github.ilay33.airrepsstudio.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import io.github.ilay33.airrepsstudio.R
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ilay33.airrepsstudio.race.device.CloneModel
import io.github.ilay33.airrepsstudio.race.device.CloneModels
import io.github.ilay33.airrepsstudio.race.firmware.FirmwareCatalog
import io.github.ilay33.airrepsstudio.race.firmware.FirmwareFileVerify

/**
 * Models drawer, like the Studio site's: every supported model grouped by
 * chipset family, with its chip, known capabilities and how many firmware
 * packages the catalog has for it. Data comes from [CloneModels] (the same
 * table model detection uses) plus the live catalog names; tapping a model
 * selects its group in the Firmware package selector.
 */

// AirPods 3 V1E TB is in the Firmware selector and upstream Studio's model
// list (AB1562E, project S45) but not in CloneModels; shown without invented
// capability claims.
private val extraModels = listOf(
    CloneModel("tb-3-v1e", "AirPods 3 V1E TB", "TigerBuilder", listOf("AB1562E"), "FlyCC",
        listOf(), firmwareProjects = listOf(45)),
)

/** Firmware selector chip label for a model, or null when the catalog has no group for it. */
private fun firmwareGroup(m: CloneModel): String? = when (m.id) {
    "tb-pro3-v7" -> "Pro 3 V7 TB"
    "tb-pro2-v5.3" -> "Pro 2 V5.3 TB"
    "tb-pro2-v5.2" -> "Pro 2 V5.2 TB"
    "tb-4-v3" -> "AirPods 4 V3 TB"
    "tb-4-v2" -> "AirPods 4 V2 TB"
    "tb-3-v1e" -> "AirPods 3 V1E TB"
    "tb-2-v3e" -> "AirPods 2 V3E TB"
    "tb-max-v3", "tb-max-v3p", "tb-max-v2-metal" -> "Max V3 / V2 TB"
    "hr-pro2-v5.3", "hr-pro2-v5.2" -> "Pro 2 HR"
    else -> if (m.builder == "Huilian") "Huilian" else null
}

@Composable
private fun featureLabel(key: String): String = when (key) {
    CloneModels.F.eq -> "EQ"
    CloneModels.F.customEQ -> stringResource(R.string.panel_cap_custom_eq)
    CloneModels.F.anc -> stringResource(R.string.panel_cap_anc)
    CloneModels.F.touch -> stringResource(R.string.panel_cap_touch)
    CloneModels.F.pressureSensitivity -> stringResource(R.string.panel_cap_press)
    CloneModels.F.headTracking -> stringResource(R.string.panel_cap_head_tracking)
    CloneModels.F.ancBalance -> stringResource(R.string.panel_cap_anc_balance)
    else -> key
}

private val allCaps = listOf(
    CloneModels.F.eq, CloneModels.F.customEQ, CloneModels.F.anc, CloneModels.F.touch,
    CloneModels.F.pressureSensitivity, CloneModels.F.headTracking, CloneModels.F.ancBalance,
)

// Hoisted so recomposition allocates none of these per card / per frame.
private val allCapRows = allCaps.chunked(2)
private val drawerBuilders = listOf("TigerBuilder", "Huilian", "HR", "Jenny")
private val modelCardShape = RoundedCornerShape(16.dp)
private val allModels by lazy { CloneModels.all + extraModels }

/** Catalog packages for a model group, same matching as the Firmware selector filter. */
private val groupProjects = mapOf(
    "Pro 3 V7 TB" to setOf("S865"),
    "Pro 2 V5.3 TB" to setOf("S705"),
    "Pro 2 V5.2 TB" to setOf("S505"),
    "AirPods 4 V3 TB" to setOf("S605"),
    "AirPods 4 V2 TB" to setOf("S62", "S65"),
    "AirPods 3 V1E TB" to setOf("S45"),
    "AirPods 2 V3E TB" to setOf("S235"),
    "Max V3 / V2 TB" to setOf("H20", "H230", "H23", "H25"),
)

/**
 * Package count per firmware group, computed in one catalog pass.
 * Previously every model card re-filtered the whole catalog (withheld /
 * superseded checks) and re-scanned it on each recomposition.
 */
private fun packageCounts(catalogNames: List<String>): Map<String, Int> {
    val counts = HashMap<String, Int>()
    fun inc(group: String) { counts[group] = (counts[group] ?: 0) + 1 }
    for (name in catalogNames) {
        if (FirmwareCatalog.isWithheld(name) || FirmwareCatalog.isSuperseded(name)) continue
        if (name.startsWith("HR")) inc("Pro 2 HR")
        if (name.startsWith("huilian")) inc("Huilian")
        val project = FirmwareFileVerify.extractProjectCode(name) ?: continue
        for ((group, projects) in groupProjects) {
            if (project in projects) inc(group)
        }
    }
    return counts
}

@Composable
internal fun ModelsDrawer(
    catalogNames: List<String>,
    activeGroup: String,
    currentModelId: String?,
    onSelectGroup: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val counts = remember(catalogNames) { packageCounts(catalogNames) }
    val grouped = remember { drawerBuilders.map { builder -> builder to allModels.filter { it.builder == builder } } }
    GlassDialog(onDismiss) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.panel_models), color = StudioDesign.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.panel_models_sub),
                    color = StudioDesign.secondary, fontSize = 12.sp, lineHeight = 16.sp)
            }
        }
        Column(
            Modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            grouped.forEach { (builder, group) ->
                if (group.isEmpty()) return@forEach
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(builder, color = StudioDesign.accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    group.forEach { m ->
                        ModelCard(m, counts, activeGroup, m.id == currentModelId, onSelectGroup)
                    }
                }
            }
            Text(stringResource(R.string.panel_models_footer),
                color = StudioDesign.secondary, fontSize = 11.sp, lineHeight = 15.sp)
        }
        ActionPill(stringResource(R.string.panel_done), onDismiss, primary = false, enabled = true)
    }
}

@Composable
private fun ModelCard(
    m: CloneModel,
    counts: Map<String, Int>,
    activeGroup: String,
    isCurrent: Boolean,
    onSelectGroup: (String) -> Unit,
) {
    val group = remember(m.id) { firmwareGroup(m) }
    val count = group?.let { counts[it] } ?: 0
    val features = remember(m.features) { m.features.toSet() }
    val selected = group != null && group == activeGroup
    Column(
        Modifier.fillMaxWidth().clip(modelCardShape)
            .background(StudioDesign.glassFill)
            .border(1.dp, if (isCurrent || selected) StudioDesign.accent.copy(alpha = .55f) else StudioDesign.glassEdge,
                modelCardShape)
            .clickable(enabled = group != null, role = Role.Button) { group?.let(onSelectGroup) }
            .padding(13.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(m.name, Modifier.weight(1f), color = StudioDesign.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            if (isCurrent) Badge(stringResource(R.string.panel_connected))
            if (selected) Badge(stringResource(R.string.panel_selected))
        }
        Text(
            buildString {
                append(m.builder)
                if (m.chips.isNotEmpty()) append(" · " + m.chips.joinToString(" / "))
                if (m.firmwareProjects.isNotEmpty()) append(" · " + m.firmwareProjects.joinToString(" / ") { "S$it" })
                if (m.app != "none") append(" · " + m.app)
            },
            color = StudioDesign.secondary, fontSize = 12.sp,
        )
        if (m.features.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                allCapRows.forEach { pair ->
                    Row(Modifier.fillMaxWidth()) {
                        pair.forEach { cap ->
                            val on = cap in features
                            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                                if (on) {
                                    Icon(Icons.Rounded.Check, null, tint = StudioDesign.good, modifier = Modifier.size(13.dp))
                                } else {
                                    Text("—", color = StudioDesign.secondary.copy(alpha = .6f), fontSize = 12.sp)
                                }
                                Spacer(Modifier.width(5.dp))
                                Text(featureLabel(cap),
                                    color = if (on) StudioDesign.text else StudioDesign.secondary.copy(alpha = .6f),
                                    fontSize = 12.sp)
                            }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
        Text(
            when {
                group == null -> stringResource(R.string.panel_no_fw_group)
                count == 0 -> stringResource(R.string.panel_no_packages)
                else -> pluralStringResource(R.plurals.panel_fw_packages, count, count)
            },
            color = if (group == null) StudioDesign.secondary else StudioDesign.accent,
            fontSize = 12.sp, fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun Badge(label: String) {
    Text(label, Modifier.clip(CircleShape).background(StudioDesign.accent.copy(alpha = .22f))
        .padding(horizontal = 8.dp, vertical = 3.dp),
        color = StudioDesign.accent, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.width(6.dp))
}
