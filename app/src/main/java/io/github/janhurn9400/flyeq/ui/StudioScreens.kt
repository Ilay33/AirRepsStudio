package io.github.janhurn9400.flyeq.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NoiseAware
import androidx.compose.material.icons.rounded.NoiseControlOff
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.janhurn9400.flyeq.AppModel
import io.github.janhurn9400.flyeq.Connection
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
        DeviceArt(buds)
        Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 15.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            BatteryRing("L", buds.battery?.left?.percent)
            BatteryRing("CASE", buds.battery?.case?.percent)
            BatteryRing("R", buds.battery?.right?.percent)
        }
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
private fun InfoChip(label: String) {
    Text(label, Modifier.clip(CircleShape).background(Color.White.copy(alpha = .075f)).padding(horizontal = 9.dp, vertical = 6.dp),
        color = StudioDesign.secondary, fontSize = 10.sp, maxLines = 1)
}

@Composable
private fun SectionTitle(title: String) {
    Text(title, Modifier.padding(start = 2.dp, bottom = 9.dp), color = StudioDesign.secondary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun DeviceArt(buds: BudsState) {
    Box(Modifier.fillMaxWidth().height(155.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            // Draw in dp-scaled coordinates. Canvas coordinates are pixels, so
            // raw small constants made the device illustration nearly invisible.
            val unit = 1.dp.toPx()
            val mid = size.width * .50f
            val white = Color.White.copy(alpha = .91f)
            // Generic earbud silhouettes and a charging case, avoiding branded product artwork.
            val case = Path().apply {
                moveTo(mid - 53f * unit, 66f * unit); quadraticTo(mid - 53f * unit, 47f * unit, mid - 34f * unit, 47f * unit)
                lineTo(mid + 34f * unit, 47f * unit); quadraticTo(mid + 53f * unit, 47f * unit, mid + 53f * unit, 66f * unit)
                lineTo(mid + 49f * unit, 105f * unit); quadraticTo(mid, 120f * unit, mid - 49f * unit, 105f * unit); close()
            }
            drawPath(case, Color.White.copy(alpha = .09f))
            drawPath(case, StudioDesign.border, style = Stroke(1.4f * unit))
            drawLine(StudioDesign.accent.copy(alpha = .85f), Offset(mid - 44f * unit, 71f * unit), Offset(mid + 44f * unit, 71f * unit), 1.4f * unit)
            drawCircle(StudioDesign.accent.copy(alpha = .42f), 2.5f * unit, Offset(mid, 94f * unit))
            drawCircle(white, 12f * unit, Offset(mid - 39f * unit, 24f * unit)); drawRoundRect(white, Offset(mid - 45f * unit, 32f * unit), androidx.compose.ui.geometry.Size(12f * unit, 36f * unit), androidx.compose.ui.geometry.CornerRadius(6f * unit))
            drawCircle(white, 12f * unit, Offset(mid + 39f * unit, 24f * unit)); drawRoundRect(white, Offset(mid + 33f * unit, 32f * unit), androidx.compose.ui.geometry.Size(12f * unit, 36f * unit), androidx.compose.ui.geometry.CornerRadius(6f * unit))
        }
        Text("CONNECTED DEVICE", Modifier.align(Alignment.BottomCenter), color = StudioDesign.secondary, fontSize = 9.sp, letterSpacing = 1.5.sp)
    }
}

@Composable
private fun BatteryRing(label: String, percent: Int?) {
    Box(Modifier.size(68.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(52.dp)) {
            drawCircle(StudioDesign.capsule, style = Stroke(width = 3.dp.toPx()))
            if (percent != null) drawArc(StudioDesign.good, -90f, 360f * percent.coerceIn(0, 100) / 100f, false,
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(percent?.let { "$it%" } ?: "–", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text(label, color = StudioDesign.secondary, fontSize = 8.sp, letterSpacing = .5.sp)
        }
    }
}
