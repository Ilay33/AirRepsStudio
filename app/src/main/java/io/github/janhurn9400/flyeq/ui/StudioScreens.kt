package io.github.janhurn9400.flyeq.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NoiseAware
import androidx.compose.material.icons.rounded.NoiseControlOff
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.janhurn9400.flyeq.AppModel
import io.github.janhurn9400.flyeq.Connection
import io.github.janhurn9400.flyeq.R
import io.github.janhurn9400.flyeq.race.BudsState
import io.github.janhurn9400.flyeq.race.EQPreset
import io.github.janhurn9400.flyeq.race.NoiseControl

@Composable
internal fun DisconnectedStudioScreen(
    connection: Connection,
    onConnect: () -> Unit,
    onShowAllDevices: () -> Unit,
) {
    val searching = connection is Connection.Connecting || connection is Connection.Reconnecting
    Box(
        Modifier.fillMaxSize().background(
            Brush.linearGradient(listOf(Color(0xFF092B32), Color(0xFF12333A), Color(0xFF402B31), Color(0xFF8C3F36)))
        )
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(Color(0xFF0B8994).copy(alpha = .20f), size.width * .65f, Offset(size.width * .05f, size.height * .13f))
            drawCircle(StudioDesign.coral.copy(alpha = .15f), size.width * .58f, Offset(size.width * .94f, size.height * .88f))
            drawRect(Color.Black.copy(alpha = .18f))
        }
        Column(
            Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 25.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.weight(1f, fill = false).height(22.dp))
            Box(
                Modifier.size(96.dp).clip(RoundedCornerShape(27.dp))
                    .background(Brush.linearGradient(listOf(StudioDesign.accent, Color(0xFF27515D), StudioDesign.coral)))
                    .border(1.dp, Color.White.copy(alpha = .32f), RoundedCornerShape(27.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Waves, null, Modifier.size(48.dp), tint = Color.White)
            }
            Spacer(Modifier.height(22.dp))
            Text("AirReps Studio", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(7.dp))
            Text(
                "Tune your earbuds over Bluetooth: battery, listening modes, EQ presets and device tools.",
                color = StudioDesign.secondary, fontSize = 15.sp, lineHeight = 21.sp,
                textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 12.dp),
            )
            Spacer(Modifier.height(26.dp))
            if (searching) {
                Text("Searching for paired earbuds…", color = Color.White, fontSize = 14.sp)
                Spacer(Modifier.height(14.dp))
            }
            Spacer(Modifier.weight(1f, fill = true).height(30.dp))
            SafetyNote(Icons.Rounded.Lock, "Only supported read and settings commands are sent. Firmware and flash memory stay untouched.")
            Spacer(Modifier.height(12.dp))
            SafetyNote(Icons.Rounded.Radio, "Your earbuds remain connected for audio; Studio uses a separate control channel.")
            Spacer(Modifier.height(25.dp))
            ActionPill("Connect earbuds", Icons.AutoMirrored.Rounded.BluetoothSearching, onConnect, primary = true, enabled = !searching)
            Spacer(Modifier.height(10.dp))
            ActionPill("Show all devices", Icons.Rounded.Search, onShowAllDevices, primary = false, enabled = !searching)
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun SafetyNote(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(icon, null, Modifier.size(20.dp).padding(top = 1.dp), tint = StudioDesign.accent)
        Text(text, color = StudioDesign.secondary, fontSize = 13.sp, lineHeight = 18.sp)
    }
}

@Composable
private fun ActionPill(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit, primary: Boolean, enabled: Boolean) {
    Row(
        Modifier.fillMaxWidth().height(54.dp).clip(CircleShape)
            .background(if (primary) StudioDesign.accent else Color.White.copy(alpha = .08f))
            .border(1.dp, Color.White.copy(alpha = if (primary) .12f else .22f), CircleShape)
            .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(19.dp), tint = Color.White.copy(alpha = if (enabled) 1f else .55f))
        Spacer(Modifier.width(10.dp))
        Text(text, color = Color.White.copy(alpha = if (enabled) 1f else .55f), fontSize = 16.sp,
            fontWeight = if (primary) FontWeight.SemiBold else FontWeight.Medium)
    }
}

@Composable
internal fun StudioControlsScreen(
    model: AppModel,
    connection: Connection,
    buds: BudsState,
    onFindMyBuds: () -> Unit,
    padding: PaddingValues,
) {
    val ready = buds.isReady && connection is Connection.Ready
    val profile = if (ready) model.connectedProfile()?.name ?: connection.name else "Earbuds"
    val chip = buds.chip?.shortName ?: "Chipset pending"
    val deviceModel = model.detectedModel()?.name ?: "Model not identified"
    Column(
        Modifier.fillMaxSize().background(StudioDesign.background).statusBarsPadding().padding(bottom = padding.calculateBottomPadding())
            .verticalScroll(rememberScrollState()).padding(horizontal = 18.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("AirReps Studio", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            Row(Modifier.clip(CircleShape).background(StudioDesign.good.copy(alpha = .16f)).padding(horizontal = 11.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(StudioDesign.good))
                Spacer(Modifier.width(7.dp))
                Text(if (ready) "Connected" else "Connecting", color = StudioDesign.good, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Text(profile, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(9.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            InfoChip(chip)
            InfoChip(deviceModel)
            buds.chip?.firmware?.takeIf { it.isNotBlank() }?.let { InfoChip("FW $it") }
        }
        Spacer(Modifier.height(16.dp))
        BatteryOverview(buds)
        SectionTitle("Listening Mode")
        val supportedModes = model.noiseModes()
        val modes = listOf(NoiseControl.OFF, NoiseControl.TRANSPARENCY, NoiseControl.ADAPTIVE, NoiseControl.ANC)
            .filter { it in supportedModes }
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(StudioDesign.card)
                .border(1.dp, StudioDesign.border, RoundedCornerShape(22.dp)).padding(5.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            modes.forEach { mode ->
                val selected = buds.noiseControl == mode
                val label = when (mode) {
                    NoiseControl.OFF -> "Off"
                    NoiseControl.TRANSPARENCY -> "Transparency"
                    NoiseControl.ADAPTIVE -> "Adaptive"
                    NoiseControl.ANC -> "Noise\nCancellation"
                }
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(17.dp))
                        .background(if (selected) StudioDesign.accent.copy(alpha = .78f) else Color.Transparent)
                        .clickable(enabled = AppModel.canWrite(buds), onClick = { model.setNoise(mode) })
                        .padding(horizontal = 3.dp, vertical = 9.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(if (mode == NoiseControl.OFF) Icons.Rounded.NoiseControlOff else Icons.Rounded.NoiseAware, null,
                        Modifier.size(18.dp), tint = Color.White.copy(alpha = if (selected) 1f else .76f))
                    Text(label, color = Color.White, fontSize = 10.sp, lineHeight = 12.sp, textAlign = TextAlign.Center, minLines = 2)
                }
            }
        }
        Spacer(Modifier.height(17.dp))
        SectionTitle("Equalizer")
        val presets = AppModel.availablePresets(buds)
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(StudioDesign.card)
            .border(1.dp, StudioDesign.border, RoundedCornerShape(22.dp))) {
            presets.forEachIndexed { index, preset ->
                val selected = buds.eqPreset == preset
                Row(
                    Modifier.fillMaxWidth().height(51.dp).clickable(enabled = AppModel.canWrite(buds), onClick = { model.setEQ(preset) })
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(if (selected) Icons.Rounded.Check else Icons.Rounded.GraphicEq, null, Modifier.size(19.dp),
                        tint = if (selected) StudioDesign.accent else StudioDesign.secondary)
                    Spacer(Modifier.width(13.dp))
                    Text(preset.displayName, color = Color.White, fontSize = 15.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
                    Spacer(Modifier.weight(1f))
                    if (selected) Icon(Icons.Rounded.MusicNote, null, Modifier.size(16.dp), tint = StudioDesign.good)
                }
                if (index != presets.lastIndex) Box(Modifier.fillMaxWidth().padding(start = 48.dp).height(.5.dp).background(StudioDesign.border))
            }
        }
        Spacer(Modifier.height(15.dp))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(19.dp)).background(StudioDesign.card)
                .border(1.dp, StudioDesign.border, RoundedCornerShape(19.dp)).padding(horizontal = 16.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Headphones, null, Modifier.size(22.dp), tint = StudioDesign.accent)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Find My Buds", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text("Not supported by this Android driver yet", color = StudioDesign.secondary, fontSize = 12.sp)
            }
            Icon(Icons.Rounded.Search, null, Modifier.size(18.dp), tint = StudioDesign.secondary)
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
internal fun StudioIdentityScreen(model: AppModel, connection: Connection, padding: PaddingValues, onShowLog: () -> Unit) {
    val buds by model.buds.collectAsStateWithLifecycle()
    val connectedName = when (connection) {
        is Connection.Ready -> connection.name
        is Connection.Connecting -> connection.name
        is Connection.Reconnecting -> connection.name
        else -> null
    }
    val deviceModel = model.detectedModel()?.name
    Column(
        Modifier.fillMaxSize().background(StudioDesign.background).statusBarsPadding()
            .padding(bottom = padding.calculateBottomPadding()).verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp),
        verticalArrangement = Arrangement.spacedBy(13.dp),
    ) {
        Text("Identity", Modifier.padding(top = 14.dp), color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Text("Read-only details reported by this device.", color = StudioDesign.secondary, fontSize = 14.sp)
        StudioIdentityPanel("Device") {
            StudioIdentityValue("Connection", if (buds.isReady) "Connected" else "Not connected")
            StudioIdentityValue("Device name", connectedName ?: "Unavailable")
            StudioIdentityValue("Model", deviceModel ?: "Not identified")
            StudioIdentityValue("Chipset", buds.chip?.name ?: "Not read")
            StudioIdentityValue("Firmware", buds.chip?.firmware ?: "Not reported")
            buds.buildInfo?.summary?.let { if (it.isNotBlank()) StudioIdentityValue("Build", it) }
            StudioIdentityValue("Serial number", "Unavailable from verified Android driver")
        }
        StudioIdentityPanel("Access") {
            val access = when {
                !buds.isReady -> "Read-only until connected"
                buds.writeAccess.name == "VERIFIED" -> "Verified driver"
                buds.writeAccess.name == "EXPERIMENTAL" -> "Experimental; writes restricted"
                else -> "Read-only"
            }
            StudioIdentityValue("Command access", access)
            Text("Identity changes and serial writes are not available here.", color = StudioDesign.secondary,
                fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 7.dp))
        }
        StudioIdentityPanel("Read-only diagnostics") {
            if (buds.isReady) DiagnosticsRow(model, enabled = true)
            else Text("Connect to read a diagnostic snapshot.", color = StudioDesign.secondary, fontSize = 13.sp)
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClick = onShowLog)
                    .padding(vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Terminal, null, tint = StudioDesign.accent)
                Spacer(Modifier.width(11.dp))
                Text("Open packet log", color = Color.White, fontSize = 14.sp)
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun StudioIdentityPanel(title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(21.dp)).background(StudioDesign.card)
        .border(1.dp, StudioDesign.border, RoundedCornerShape(21.dp)).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(if (title == "Read-only diagnostics") Icons.Rounded.BugReport else Icons.Rounded.Badge,
                null, tint = StudioDesign.accent, modifier = Modifier.size(19.dp))
            Spacer(Modifier.width(9.dp))
            Text(title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(9.dp))
        content()
    }
}

@Composable
private fun StudioIdentityValue(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.Top) {
        Text(label, Modifier.weight(1f), color = StudioDesign.secondary, fontSize = 13.sp)
        Text(value, Modifier.weight(1.15f), color = Color.White, fontSize = 13.sp, textAlign = TextAlign.End)
    }
}

@Composable
private fun InfoChip(label: String) {
    Text(label, Modifier.clip(CircleShape).background(Color.White.copy(alpha = .075f)).padding(horizontal = 9.dp, vertical = 6.dp),
        color = StudioDesign.secondary, fontSize = 10.sp, maxLines = 1)
}

@Composable
private fun SectionTitle(title: String) {
    Text(title, Modifier.padding(start = 2.dp, bottom = 9.dp), color = StudioDesign.secondary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
}

/** Exact Pro-style source artwork and relative positions used by iOS BatteryOverview. */
@Composable
private fun BatteryOverview(buds: BudsState) {
    val left = buds.battery?.left?.percent
    val right = buds.battery?.right?.percent
    val budsPercent = listOfNotNull(left, right).minOrNull()
    val casePercent = buds.battery?.case?.percent
    BoxWithConstraints(Modifier.fillMaxWidth().height(222.dp).padding(top = 18.dp)) {
        val budsCenter = maxWidth * .25f - 9.dp
        val caseCenter = maxWidth * .70f + 7.dp
        Image(
            painterResource(R.drawable.airpro_buds),
            contentDescription = "AirPods Pro style earbuds",
            contentScale = ContentScale.Fit,
            modifier = Modifier.offset(x = budsCenter - 52.dp, y = 21.5.dp).size(width = 104.dp, height = 82.dp),
        )
        Image(
            painterResource(R.drawable.airpro_case),
            contentDescription = "AirPods Pro style charging case",
            contentScale = ContentScale.Fit,
            modifier = Modifier.offset(x = caseCenter - 90.35.dp, y = 0.dp).size(width = 180.7.dp, height = 125.dp),
        )
        BatteryUnit("Earbuds", budsPercent, Modifier.offset(x = budsCenter - 42.dp, y = 136.dp))
        BatteryUnit("Case", casePercent, Modifier.offset(x = caseCenter - 42.dp, y = 136.dp))
    }
}

@Composable
private fun BatteryUnit(label: String, percent: Int?, modifier: Modifier = Modifier) {
    Column(modifier.size(width = 84.dp, height = 86.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.size(46.dp)) {
            drawCircle(Color(0xFF29292C), style = Stroke(width = 3.dp.toPx()))
            if (percent != null) drawArc(StudioDesign.good, -90f, 360f * percent.coerceIn(0, 100) / 100f, false,
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
        }
        Spacer(Modifier.height(4.dp))
        Text(percent?.let { "$it%" } ?: "–", color = Color(0xFF9A9A9D), fontSize = 16.sp,
            modifier = Modifier.semantics { contentDescription = "$label battery ${percent?.let { "$it percent" } ?: "unknown"}" })
    }
}
