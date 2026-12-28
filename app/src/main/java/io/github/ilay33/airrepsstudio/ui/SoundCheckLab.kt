package io.github.ilay33.airrepsstudio.ui

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NoiseControlOff
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ilay33.airrepsstudio.R
import io.github.ilay33.airrepsstudio.race.sound.SoundCheckMath
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private enum class BenchMode { IDLE, CHIME, SEQUENCE, REFERENCE, NOISE, SWEEP, TONE }
private enum class StereoChannel(val pan: Double) { LEFT(-1.0), CENTER(0.0), RIGHT(1.0) }
private enum class NoiseProfile { CABIN, CAFE, WHITE }

private data class BenchRequest(
    val mode: BenchMode,
    val channel: StereoChannel = StereoChannel.CENTER,
    val profile: NoiseProfile = NoiseProfile.CABIN,
    val toneHz: Double = 1_000.0,
    val sweepStart: Float = 0f,
)

/** Live master gain shared with the audio thread; always <= SAFE_MAX_GAIN. */
private class GainHolder {
    @Volatile var gain: Float =
        SoundCheckMath.volumeToSafeGain(SoundCheckMath.DEFAULT_VOLUME).toFloat()
}

private fun formatLiveHz(hz: Double): String =
    if (hz >= 1_000.0) {
        val khz = hz / 1_000.0
        String.format(Locale.US, if (khz >= 10.0) "%.1f kHz" else "%.2f kHz", khz)
    } else {
        "${hz.roundToInt()} Hz"
    }

/**
 * Studio's local WebAudio bench (SoundCheckCard / audioBench.ts), implemented
 * with Android media output. Local audio only: it never sends earbud control
 * commands, and master gain is hard-capped by [SoundCheckMath.SAFE_MAX_GAIN].
 */
@Composable
fun SoundCheckLabScreen(onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val gainHolder = remember { GainHolder() }
    val generation = remember { AtomicInteger(0) }
    var playback by remember { mutableStateOf<Job?>(null) }
    var mode by remember { mutableStateOf(BenchMode.IDLE) }
    var volume by remember { mutableFloatStateOf(SoundCheckMath.DEFAULT_VOLUME.toFloat()) }
    var lastAudible by remember { mutableFloatStateOf(SoundCheckMath.DEFAULT_VOLUME.toFloat()) }
    var chimeChannel by remember { mutableStateOf<StereoChannel?>(null) }
    var noiseProfile by remember { mutableStateOf<NoiseProfile?>(null) }
    var toneHz by remember { mutableStateOf<Double?>(null) }
    var referenceStep by remember { mutableIntStateOf(0) }
    var sweepProgress by remember { mutableFloatStateOf(0f) }
    var sweepHz by remember { mutableFloatStateOf(SoundCheckMath.SWEEP_MIN_HZ.toFloat()) }
    var scrubProgress by remember { mutableFloatStateOf(0f) }
    var scrubbing by remember { mutableStateOf(false) }
    val muted = volume == 0f
    val active = mode != BenchMode.IDLE

    fun setVolume(next: Float) {
        volume = next.coerceIn(0f, 1f)
        if (volume > 0f) lastAudible = volume
        gainHolder.gain = SoundCheckMath.volumeToSafeGain(volume.toDouble()).toFloat()
    }

    fun stop() {
        generation.incrementAndGet()
        playback?.cancel()
        playback = null
        mode = BenchMode.IDLE
        chimeChannel = null
        noiseProfile = null
        toneHz = null
    }

    fun start(request: BenchRequest) {
        val gen = generation.incrementAndGet()
        playback?.cancel()
        mode = request.mode
        chimeChannel = if (request.mode == BenchMode.CHIME || request.mode == BenchMode.SEQUENCE) {
            request.channel
        } else null
        noiseProfile = if (request.mode == BenchMode.NOISE) request.profile else null
        toneHz = if (request.mode == BenchMode.TONE) request.toneHz else null
        if (request.mode == BenchMode.REFERENCE) referenceStep = 0
        if (request.mode == BenchMode.SWEEP) {
            sweepProgress = request.sweepStart
            sweepHz = SoundCheckMath.sweepProgressToHz(request.sweepStart.toDouble()).toFloat()
        }
        playback = scope.launch(Dispatchers.IO) {
            try {
                renderBench(
                    request = request,
                    gain = { gainHolder.gain },
                    onSweep = { progress, hz ->
                        if (generation.get() == gen) {
                            sweepProgress = progress
                            sweepHz = hz.toFloat()
                        }
                    },
                    onStep = { step -> if (generation.get() == gen) referenceStep = step },
                    onChannel = { ch -> if (generation.get() == gen) chimeChannel = ch },
                )
            } finally {
                // Natural finish (chime / sequence / sweep) returns to idle;
                // a superseded job sees a newer generation and leaves state alone.
                if (generation.get() == gen) {
                    launch(Dispatchers.Main) {
                        if (generation.get() == gen) {
                            mode = BenchMode.IDLE
                            chimeChannel = null
                            noiseProfile = null
                            toneHz = null
                            playback = null
                        }
                    }
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            generation.incrementAndGet()
            playback?.cancel()
            playback = null
        }
    }

    val channelLabel = when (chimeChannel) {
        StereoChannel.LEFT -> stringResource(R.string.panel_sound_left)
        StereoChannel.RIGHT -> stringResource(R.string.panel_sound_right)
        else -> stringResource(R.string.panel_sound_center)
    }
    val noiseLabel = when (noiseProfile) {
        NoiseProfile.CABIN -> stringResource(R.string.panel_sound_cabin)
        NoiseProfile.CAFE -> stringResource(R.string.panel_sound_cafe)
        NoiseProfile.WHITE -> stringResource(R.string.panel_sound_white)
        null -> stringResource(R.string.panel_sound_ready)
    }
    val badgeText = when (mode) {
        BenchMode.IDLE -> stringResource(R.string.panel_sound_ready)
        BenchMode.CHIME -> stringResource(R.string.panel_sound_chime_badge, channelLabel)
        BenchMode.SEQUENCE -> stringResource(R.string.panel_sound_sequence)
        BenchMode.REFERENCE -> stringResource(R.string.panel_sound_ref_playing)
        BenchMode.NOISE -> noiseLabel
        BenchMode.SWEEP -> stringResource(R.string.panel_sound_sweep_badge, formatLiveHz(sweepHz.toDouble()))
        BenchMode.TONE -> stringResource(
            R.string.panel_sound_tone_badge, formatLiveHz(toneHz ?: 1_000.0),
        )
    }

    Column(Modifier.fillMaxSize().padding(bottom = 8.dp)) {
        TopAppBar(
            title = { Text(stringResource(R.string.panel_sound_title), color = StudioDesign.text) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        stringResource(R.string.panel_sound_back),
                        tint = StudioDesign.text,
                    )
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
        )
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Header + master safety volume (live, with mute like the site).
            StudioGlassSurface(Modifier.fillMaxWidth(), RoundedCornerShape(21.dp)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.GraphicEq, null, tint = StudioDesign.accent, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(9.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                stringResource(R.string.panel_sound_eyebrow).uppercase(),
                                color = StudioDesign.secondary, fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp,
                            )
                            Text(
                                stringResource(R.string.panel_sound_title),
                                color = StudioDesign.text, fontSize = 17.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        SoundBadge(badgeText, active)
                        if (active) {
                            Spacer(Modifier.width(8.dp))
                            SoundPill(stringResource(R.string.panel_stop), primary = false) { stop() }
                        }
                    }
                    Text(
                        stringResource(R.string.panel_sound_local),
                        color = StudioDesign.secondary, fontSize = 12.5.sp, lineHeight = 17.sp,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { setVolume(if (muted) lastAudible else 0f) }) {
                            Icon(
                                if (muted) Icons.Rounded.NoiseControlOff else Icons.AutoMirrored.Rounded.VolumeUp,
                                stringResource(
                                    if (muted) R.string.panel_sound_unmute else R.string.panel_sound_mute,
                                ),
                                tint = if (muted) StudioDesign.coral else StudioDesign.accent,
                            )
                        }
                        Column(Modifier.weight(1f)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(
                                    stringResource(R.string.panel_sound_output),
                                    color = StudioDesign.secondary, fontSize = 11.5.sp,
                                )
                                Text(
                                    "${(volume * 100).roundToInt()}%",
                                    color = StudioDesign.text, fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                            StudioLiquidSlider(volume, { setVolume(it) }, valueRange = 0f..1f)
                        }
                    }
                }
            }

            // 1. Stereo & balance chime L / C / R + sequence.
            SoundSection(
                Icons.Rounded.Headphones, StudioDesign.accent,
                stringResource(R.string.panel_sound_stereo_title),
                trailing = {
                    SoundPill(
                        if (mode == BenchMode.SEQUENCE) stringResource(R.string.panel_sound_playing)
                        else stringResource(R.string.panel_sound_sequence),
                        primary = mode == BenchMode.SEQUENCE,
                    ) {
                        if (mode == BenchMode.SEQUENCE) stop()
                        else start(BenchRequest(BenchMode.SEQUENCE, channel = StereoChannel.LEFT))
                    }
                },
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        Triple(StereoChannel.LEFT, "L", R.string.panel_sound_left),
                        Triple(StereoChannel.CENTER, "L+R", R.string.panel_sound_center),
                        Triple(StereoChannel.RIGHT, "R", R.string.panel_sound_right),
                    ).forEach { (channel, code, labelRes) ->
                        val playing = (mode == BenchMode.CHIME || mode == BenchMode.SEQUENCE) &&
                            chimeChannel == channel
                        Column(
                            Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (playing) StudioDesign.coral.copy(alpha = .16f)
                                    else StudioDesign.card,
                                )
                                .border(
                                    1.dp,
                                    if (playing) StudioDesign.coral.copy(alpha = .6f)
                                    else StudioDesign.border,
                                    RoundedCornerShape(14.dp),
                                )
                                .clickable { start(BenchRequest(BenchMode.CHIME, channel = channel)) }
                                .padding(vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Box(
                                Modifier.clip(RoundedCornerShape(8.dp))
                                    .background(
                                        if (playing) StudioDesign.coral
                                        else StudioDesign.text.copy(alpha = .10f),
                                    )
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                            ) {
                                Text(
                                    code,
                                    color = if (playing) Color.White else StudioDesign.secondary,
                                    fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                                )
                            }
                            Text(
                                stringResource(labelRes),
                                color = StudioDesign.text, fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
                Text(
                    stringResource(R.string.panel_sound_stereo_desc),
                    color = StudioDesign.secondary, fontSize = 12.sp, lineHeight = 16.sp,
                )
            }

            // 2. Live EQ reference loop (104 BPM synth).
            SoundSection(
                Icons.Rounded.MusicNote, StudioDesign.coral,
                stringResource(R.string.panel_sound_ref_title),
                trailing = { SoundBadge(stringResource(R.string.panel_sound_ref_badge), mode == BenchMode.REFERENCE) },
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.weight(1f)) {
                        ActionPill(
                            if (mode == BenchMode.REFERENCE) stringResource(R.string.panel_sound_ref_stop)
                            else stringResource(R.string.panel_sound_ref_play),
                            {
                                if (mode == BenchMode.REFERENCE) stop()
                                else start(BenchRequest(BenchMode.REFERENCE))
                            },
                            primary = mode != BenchMode.REFERENCE, enabled = true, compact = true,
                        )
                    }
                    val bassPulse = mode == BenchMode.REFERENCE &&
                        (referenceStep % 8 == 0 || referenceStep % 8 == 3)
                    val midPulse = mode == BenchMode.REFERENCE && referenceStep % 8 == 0
                    val airPulse = mode == BenchMode.REFERENCE && referenceStep % 2 == 0
                    PulseChip(stringResource(R.string.panel_sound_bass), bassPulse, StudioDesign.accent)
                    PulseChip(stringResource(R.string.panel_sound_mids), midPulse, StudioDesign.text)
                    PulseChip(stringResource(R.string.panel_sound_air), airPulse, StudioDesign.coral)
                }
                Text(
                    stringResource(R.string.panel_sound_ref_desc),
                    color = StudioDesign.secondary, fontSize = 12.sp, lineHeight = 16.sp,
                )
            }

            // 3. ANC & seal isolation noise profiles.
            SoundSection(
                Icons.Rounded.Waves, StudioDesign.accent,
                stringResource(R.string.panel_sound_noise_title),
                trailing = {
                    if (mode == BenchMode.NOISE) {
                        SoundBadge(stringResource(R.string.panel_sound_smooth), true)
                    }
                },
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        NoiseProfile.CABIN to Triple(Icons.Rounded.Air, R.string.panel_sound_cabin, R.string.panel_sound_cabin_tag),
                        NoiseProfile.CAFE to Triple(Icons.Rounded.Waves, R.string.panel_sound_cafe, R.string.panel_sound_cafe_tag),
                        NoiseProfile.WHITE to Triple(Icons.Rounded.Radio, R.string.panel_sound_white, R.string.panel_sound_white_tag),
                    ).forEach { (profile, spec) ->
                        val (icon, labelRes, tagRes) = spec
                        val playing = mode == BenchMode.NOISE && noiseProfile == profile
                        Column(
                            Modifier.weight(1f).heightIn(min = 86.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (playing) StudioDesign.accent.copy(alpha = .16f)
                                    else StudioDesign.card,
                                )
                                .border(
                                    1.dp,
                                    if (playing) StudioDesign.accent.copy(alpha = .6f)
                                    else StudioDesign.border,
                                    RoundedCornerShape(14.dp),
                                )
                                .clickable {
                                    if (playing) stop()
                                    else start(BenchRequest(BenchMode.NOISE, profile = profile))
                                }
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    Modifier.size(26.dp).clip(RoundedCornerShape(8.dp))
                                        .background(
                                            if (playing) StudioDesign.accent
                                            else StudioDesign.text.copy(alpha = .10f),
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        icon, null,
                                        tint = if (playing) Color.White else StudioDesign.secondary,
                                        modifier = Modifier.size(15.dp),
                                    )
                                }
                                Text(
                                    stringResource(tagRes).uppercase(),
                                    color = StudioDesign.secondary, fontSize = 9.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            Text(
                                stringResource(labelRes),
                                color = StudioDesign.text, fontSize = 13.sp,
                                fontWeight = FontWeight.Medium, lineHeight = 16.sp,
                            )
                            Text(
                                stringResource(
                                    when (profile) {
                                        NoiseProfile.CABIN -> R.string.panel_sound_cabin_detail
                                        NoiseProfile.CAFE -> R.string.panel_sound_cafe_detail
                                        NoiseProfile.WHITE -> R.string.panel_sound_white_detail
                                    },
                                ),
                                color = StudioDesign.secondary, fontSize = 10.5.sp,
                                lineHeight = 13.sp, maxLines = 3,
                            )
                        }
                    }
                }
                Text(
                    stringResource(R.string.panel_sound_noise_desc),
                    color = StudioDesign.secondary, fontSize = 12.sp, lineHeight = 16.sp,
                )
            }

            // 4. Log sweep with scrub + live Hz, and discrete tones.
            val displayHz = when {
                mode == BenchMode.TONE && toneHz != null -> toneHz!!
                mode == BenchMode.SWEEP -> sweepHz.toDouble()
                scrubbing -> SoundCheckMath.sweepProgressToHz(scrubProgress.toDouble())
                else -> null
            }
            SoundSection(
                Icons.Rounded.GraphicEq, StudioDesign.coral,
                stringResource(R.string.panel_sound_sweep_title),
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            displayHz?.let { formatLiveHz(it) } ?: "20 Hz – 20 kHz",
                            color = StudioDesign.text, fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        SoundPill(
                            if (mode == BenchMode.SWEEP) stringResource(R.string.panel_stop)
                            else stringResource(R.string.panel_sound_sweep),
                            primary = mode != BenchMode.SWEEP,
                        ) {
                            if (mode == BenchMode.SWEEP) stop()
                            else start(BenchRequest(BenchMode.SWEEP, sweepStart = 0f))
                        }
                    }
                },
            ) {
                StudioLiquidSlider(
                    value = if (mode == BenchMode.SWEEP && !scrubbing) sweepProgress else scrubProgress,
                    onValueChange = { scrubbing = true; scrubProgress = it },
                    valueRange = 0f..0.98f,
                    onValueChangeFinished = {
                        scrubbing = false
                        start(BenchRequest(BenchMode.SWEEP, sweepStart = scrubProgress))
                    },
                )
                BoxWithConstraints(Modifier.fillMaxWidth().height(16.dp)) {
                    listOf(20.0, 50.0, 100.0, 250.0, 1_000.0, 4_000.0, 10_000.0, 20_000.0)
                        .forEach { hz ->
                            val p = SoundCheckMath.hzToSweepProgress(hz).toFloat()
                            Text(
                                formatLiveHz(hz).removeSuffix(" Hz").let {
                                    if (hz >= 1_000.0) it else "$it Hz"
                                },
                                color = StudioDesign.secondary, fontSize = 9.sp,
                                modifier = Modifier.offset(
                                    x = (maxWidth * p - 14.dp).coerceIn(0.dp, maxWidth - 28.dp),
                                ),
                                maxLines = 1, softWrap = false,
                            )
                        }
                }
                Text(
                    stringResource(R.string.panel_sound_sweep_hint),
                    color = StudioDesign.secondary, fontSize = 11.5.sp,
                )
                FlowRow(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(
                        40.0 to R.string.panel_sound_tag_sub,
                        100.0 to R.string.panel_sound_tag_punch,
                        1_000.0 to R.string.panel_sound_tag_vocal,
                        4_000.0 to R.string.panel_sound_tag_presence,
                        10_000.0 to R.string.panel_sound_air,
                    ).forEach { (hz, tagRes) ->
                        val playing = mode == BenchMode.TONE && toneHz == hz
                        Row(
                            Modifier.clip(CircleShape)
                                .background(
                                    if (playing) StudioDesign.accent.copy(alpha = .20f)
                                    else StudioDesign.card,
                                )
                                .border(
                                    1.dp,
                                    if (playing) StudioDesign.accent.copy(alpha = .65f)
                                    else StudioDesign.border,
                                    CircleShape,
                                )
                                .clickable {
                                    if (playing) stop()
                                    else start(BenchRequest(BenchMode.TONE, toneHz = hz))
                                }
                                .padding(horizontal = 11.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                null,
                                tint = if (playing) StudioDesign.accent else StudioDesign.secondary,
                                modifier = Modifier.size(12.dp),
                            )
                            Text(
                                formatLiveHz(hz), color = StudioDesign.text,
                                fontSize = 11.5.sp, fontWeight = FontWeight.Medium,
                            )
                            Text(
                                stringResource(tagRes),
                                color = StudioDesign.secondary, fontSize = 11.sp,
                            )
                        }
                    }
                }
            }

            Text(
                stringResource(R.string.panel_sound_keep),
                color = StudioDesign.secondary, fontSize = 12.sp, lineHeight = 16.sp,
            )
            Spacer(Modifier.height(88.dp))
        }
    }
}

@Composable
private fun SoundSection(
    icon: ImageVector,
    tint: Color,
    title: String,
    trailing: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    StudioGlassSurface(Modifier.fillMaxWidth(), RoundedCornerShape(21.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, tint = tint, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    title.uppercase(), Modifier.weight(1f),
                    color = StudioDesign.secondary, fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp,
                )
                trailing()
            }
            content()
        }
    }
}

@Composable
private fun SoundBadge(text: String, active: Boolean) {
    Box(
        Modifier.clip(CircleShape)
            .background(
                if (active) StudioDesign.accent.copy(alpha = .20f) else StudioDesign.card,
            )
            .border(
                1.dp,
                if (active) StudioDesign.accent.copy(alpha = .55f) else StudioDesign.border,
                CircleShape,
            )
            .padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        Text(
            text,
            color = if (active) StudioDesign.accent else StudioDesign.secondary,
            fontSize = 11.5.sp, fontWeight = FontWeight.Medium, maxLines = 1,
        )
    }
}

@Composable
private fun SoundPill(text: String, primary: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.clip(CircleShape)
            .background(if (primary) StudioDesign.accent else StudioDesign.accent.copy(alpha = .22f))
            .border(1.dp, Color.White.copy(alpha = .14f), CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
    ) {
        Text(
            text,
            color = if (primary) Color.White else StudioDesign.accent,
            fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
        )
    }
}

@Composable
private fun PulseChip(text: String, pulsing: Boolean, tint: Color) {
    Box(
        Modifier.clip(CircleShape)
            .background(StudioDesign.card)
            .border(
                1.dp,
                if (pulsing) tint.copy(alpha = .65f) else StudioDesign.border,
                CircleShape,
            )
            .padding(horizontal = 9.dp, vertical = 5.dp),
    ) {
        Text(
            text,
            color = if (pulsing) tint else StudioDesign.secondary,
            fontSize = 11.sp, fontWeight = FontWeight.Medium,
        )
    }
}

// ---------------------------------------------------------------------------
// Local synthesis engine (no Bluetooth, master gain capped by SAFE_MAX_GAIN)
// ---------------------------------------------------------------------------

private enum class VoiceKind { SINE, TRIANGLE, NOISE_HP }

private class Voice(
    val startFrame: Long,
    val freq: Double,
    val endFreq: Double = freq,
    val freqRampSec: Double = 0.0,
    val peak: Double,
    val attackSec: Double,
    val durSec: Double,
    pan: Double,
    val kind: VoiceKind = VoiceKind.SINE,
    val hpHz: Double = 8_800.0,
    seed: Int = 0x7a75e1d,
) {
    val panLeft: Double
    val panRight: Double
    private var phase = 0.0
    private val random = Random(seed)
    private var hpPrevIn = 0.0
    private var hpPrevOut = 0.0
    private val decayRate: Double =
        if (durSec > attackSec && peak > 0.0008) ln(peak / 0.0008) / (durSec - attackSec) else 0.0

    init {
        val (l, r) = SoundCheckMath.panGains(pan)
        panLeft = l
        panRight = r
    }

    /** Sample at [frame], or null when the voice has ended. */
    fun sample(frame: Long, rate: Int): Double? {
        val t = (frame - startFrame).toDouble() / rate
        if (t < 0.0) return 0.0
        if (t >= durSec) return null
        val env = if (t < attackSec) peak * (t / attackSec)
        else peak * exp(-decayRate * (t - attackSec))
        val raw = when (kind) {
            VoiceKind.SINE, VoiceKind.TRIANGLE -> {
                val f = if (freqRampSec > 0.0 && t < freqRampSec) {
                    freq * (endFreq / freq).pow(t / freqRampSec)
                } else if (freqRampSec > 0.0) endFreq else freq
                phase += 2.0 * PI * f / rate
                if (kind == VoiceKind.SINE) sin(phase)
                else {
                    val x = (phase / (2.0 * PI)) % 1.0
                    if (x < 0.5) 4.0 * x - 1.0 else 3.0 - 4.0 * x
                }
            }
            VoiceKind.NOISE_HP -> {
                val white = random.nextDouble(-1.0, 1.0)
                val alpha = 1.0 / (1.0 + 2.0 * PI * hpHz / rate)
                val out = alpha * (hpPrevOut + white - hpPrevIn)
                hpPrevIn = white
                hpPrevOut = out
                out * 2.4
            }
        }
        return raw * env
    }
}

/** Site chime partials: A4 -> E5 + octave shimmer with a warm 110 Hz body cue. */
private fun chimeVoices(startFrame: Long, rate: Int, pan: Double): List<Voice> {
    fun at(delaySec: Double) = startFrame + (delaySec * rate).toLong()
    return listOf(
        Voice(at(0.0), 110.0, peak = 0.22, attackSec = 0.012, durSec = 0.26, pan = pan),
        Voice(at(0.0), 440.0, peak = 0.42, attackSec = 0.012, durSec = 0.55, pan = pan),
        Voice(at(0.0), 880.0, peak = 0.14, attackSec = 0.012, durSec = 0.42, pan = pan, kind = VoiceKind.TRIANGLE),
        Voice(at(0.14), 659.25, peak = 0.36, attackSec = 0.012, durSec = 0.62, pan = pan),
        Voice(at(0.14), 1_318.5, peak = 0.10, attackSec = 0.012, durSec = 0.46, pan = pan),
    )
}

/** One 16th-note step of the 104 BPM reference loop, mirroring audioBench.ts. */
private fun scheduleReferenceStep(step: Int, startFrame: Long, rate: Int, voices: MutableList<Voice>) {
    val stepSec = SoundCheckMath.REF_STEP_SEC
    SoundCheckMath.REF_BASS_HZ[step]?.let { bassHz ->
        val dur = stepSec * 2.6
        voices += Voice(startFrame, bassHz, peak = 0.36, attackSec = 0.015, durSec = dur, pan = 0.0)
        voices += Voice(
            startFrame, bassHz * 2, peak = 0.36 * 0.22, attackSec = 0.015,
            durSec = dur, pan = 0.0, kind = VoiceKind.TRIANGLE,
        )
    }
    if (step % 8 == 0 || step == 14 || step == 30) {
        voices += Voice(
            startFrame, 118.0, endFreq = 42.0, freqRampSec = 0.09,
            peak = if (step % 8 == 0) 0.42 else 0.24,
            attackSec = 0.006, durSec = 0.19, pan = 0.0,
        )
    }
    SoundCheckMath.REF_CHORDS[step]?.forEachIndexed { idx, freq ->
        val dur = stepSec * 7.6
        val pan = (idx - 2) * 0.24
        voices += Voice(startFrame, freq, peak = 0.085, attackSec = 0.025, durSec = dur, pan = pan)
        voices += Voice(
            startFrame, freq * 2, peak = 0.085 * 0.09, attackSec = 0.025,
            durSec = dur, pan = pan, kind = VoiceKind.TRIANGLE,
        )
    }
    SoundCheckMath.REF_PLUCK_HZ[step]?.let { pluckHz ->
        voices += Voice(
            startFrame, pluckHz, peak = 0.075, attackSec = 0.008, durSec = 0.28,
            pan = if (step % 4 == 2) 0.35 else -0.35,
        )
    }
    val openHat = step % 8 == 6
    if (step % 2 == 0 || openHat) {
        voices += Voice(
            startFrame, 0.0,
            peak = if (openHat) 0.14 else if (step % 4 == 2) 0.11 else 0.06,
            attackSec = 0.003, durSec = if (openHat) 0.11 else 0.036,
            pan = if (openHat) -0.22 else 0.22,
            kind = VoiceKind.NOISE_HP, hpHz = if (openHat) 7_200.0 else 8_800.0,
            seed = 0x7a75e1d + step,
        )
    }
    if (step % 8 == 4) {
        voices += Voice(
            startFrame, 0.0, peak = 0.11, attackSec = 0.003, durSec = 0.055,
            pan = 0.0, kind = VoiceKind.NOISE_HP, hpHz = 2_100.0, seed = 0x51a7c0de + step,
        )
    }
}

/** Decorrelated per-channel noise with the site's profile shaping (one-pole approximations). */
private class NoiseGen(private val profile: NoiseProfile, seed: Int, private val rate: Int) {
    private val random = Random(seed)
    private var brown = 0.0
    private var b0 = 0.0; private var b1 = 0.0; private var b2 = 0.0; private var b3 = 0.0
    private var b4 = 0.0; private var b5 = 0.0; private var b6 = 0.0
    private var lp = 0.0
    private var hpPrevIn = 0.0
    private var hpPrevOut = 0.0

    private fun lowPass(x: Double, hz: Double): Double {
        val a = 1.0 - exp(-2.0 * PI * hz / rate)
        lp += a * (x - lp)
        return lp
    }

    private fun highPass(x: Double, hz: Double): Double {
        val alpha = 1.0 / (1.0 + 2.0 * PI * hz / rate)
        val out = alpha * (hpPrevOut + x - hpPrevIn)
        hpPrevIn = x
        hpPrevOut = out
        return out
    }

    fun next(): Double {
        val white = random.nextDouble(-1.0, 1.0)
        return when (profile) {
            NoiseProfile.CABIN -> {
                brown = (brown + 0.025 * white) / 1.025
                lowPass((brown * 3.2).coerceIn(-0.95, 0.95), 260.0)
            }
            NoiseProfile.CAFE -> {
                b0 = 0.99886 * b0 + white * 0.0555179
                b1 = 0.99332 * b1 + white * 0.0750759
                b2 = 0.969 * b2 + white * 0.153852
                b3 = 0.8665 * b3 + white * 0.3104856
                b4 = 0.55 * b4 + white * 0.5329522
                b5 = -0.7616 * b5 - white * 0.016898
                val pink = (b0 + b1 + b2 + b3 + b4 + b5 + b6 + white * 0.5362) * 0.45
                b6 = white * 0.115926
                lowPass(highPass(pink, 140.0), 5_500.0)
            }
            NoiseProfile.WHITE -> lowPass(white * 0.85, 16_500.0)
        }
    }
}

private suspend fun renderBench(
    request: BenchRequest,
    gain: () -> Float,
    onSweep: (Float, Double) -> Unit,
    onStep: (Int) -> Unit,
    onChannel: (StereoChannel) -> Unit,
) {
    val rate = 48_000
    val minBuffer = AudioTrack.getMinBufferSize(
        rate, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT,
    )
    val track = AudioTrack.Builder()
        .setAudioAttributes(
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build(),
        )
        .setAudioFormat(
            AudioFormat.Builder().setSampleRate(rate)
                .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build(),
        )
        .setBufferSizeInBytes(maxOf(minBuffer, 4_096))
        .setTransferMode(AudioTrack.MODE_STREAM).build()
    try {
        track.play()
        val frameCount = 512
        val pcm = ShortArray(frameCount * 2)
        val voices = mutableListOf<Voice>()
        val noiseLeft: NoiseGen?
        val noiseRight: NoiseGen?
        val totalFrames: Long
        when (request.mode) {
            BenchMode.CHIME -> {
                voices += chimeVoices(0L, rate, request.channel.pan)
                totalFrames = (0.82 * rate).toLong()
                noiseLeft = null; noiseRight = null
            }
            BenchMode.SEQUENCE -> {
                listOf(StereoChannel.LEFT, StereoChannel.CENTER, StereoChannel.RIGHT)
                    .forEachIndexed { i, ch ->
                        voices += chimeVoices((i * 0.86 * rate).toLong(), rate, ch.pan)
                    }
                totalFrames = ((2 * 0.86 + 0.82) * rate).toLong()
                noiseLeft = null; noiseRight = null
            }
            BenchMode.SWEEP -> {
                val remaining = SoundCheckMath.SWEEP_DURATION_SEC *
                    (1.0 - request.sweepStart.coerceIn(0f, 0.98f))
                totalFrames = (maxOf(0.25, remaining) * rate).toLong()
                noiseLeft = null; noiseRight = null
            }
            BenchMode.NOISE -> {
                val (seedL, seedR) = when (request.profile) {
                    NoiseProfile.CABIN -> 0x101 to 0x102
                    NoiseProfile.CAFE -> 0x201 to 0x202
                    NoiseProfile.WHITE -> 0x301 to 0x302
                }
                noiseLeft = NoiseGen(request.profile, seedL, rate)
                noiseRight = NoiseGen(request.profile, seedR, rate)
                totalFrames = Long.MAX_VALUE
            }
            else -> {
                totalFrames = Long.MAX_VALUE
                noiseLeft = null; noiseRight = null
            }
        }
        val noiseLevel = when (request.profile) {
            NoiseProfile.CABIN -> 0.92
            NoiseProfile.CAFE -> 0.65
            NoiseProfile.WHITE -> 0.42
        }
        val toneTrim = when {
            request.toneHz in 2_000.0..6_000.0 -> 0.36
            request.toneHz >= 8_000.0 -> 0.42
            else -> 0.58
        }
        var frame = 0L
        var phase = 0.0
        var humPhase = 0.0
        var nextStepFrame = 0L
        var step = 0
        var lastChannel: StereoChannel? = null
        var buffers = 0
        while (currentCoroutineContext().isActive && frame < totalFrames) {
            val masterGain = gain().toDouble().coerceIn(0.0, SoundCheckMath.SAFE_MAX_GAIN)
            for (i in 0 until frameCount) {
                val f = frame + i
                if (f >= totalFrames) {
                    pcm[i * 2] = 0
                    pcm[i * 2 + 1] = 0
                    continue
                }
                val t = f.toDouble() / rate
                var left = 0.0
                var right = 0.0
                when (request.mode) {
                    BenchMode.CHIME, BenchMode.SEQUENCE -> {
                        if (request.mode == BenchMode.SEQUENCE) {
                            val ch = when {
                                t < 0.86 -> StereoChannel.LEFT
                                t < 1.72 -> StereoChannel.CENTER
                                else -> StereoChannel.RIGHT
                            }
                            if (ch != lastChannel) {
                                lastChannel = ch
                                onChannel(ch)
                            }
                        }
                        val segT = if (request.mode == BenchMode.SEQUENCE) t % 0.86 else t
                        val env = if (segT < 0.015) segT / 0.015
                        else exp(-ln(1.0 / 0.0008) * (segT - 0.015) / (0.78 - 0.015))
                        val iter = voices.iterator()
                        while (iter.hasNext()) {
                            val v = iter.next()
                            val s = v.sample(f, rate)
                            if (s == null) iter.remove()
                            else {
                                left += s * v.panLeft
                                right += s * v.panRight
                            }
                        }
                        left *= env
                        right *= env
                    }
                    BenchMode.REFERENCE -> {
                        if (f >= nextStepFrame) {
                            scheduleReferenceStep(step, nextStepFrame, rate, voices)
                            onStep(step)
                            step = (step + 1) % SoundCheckMath.REF_STEPS
                            nextStepFrame += (SoundCheckMath.REF_STEP_SEC * rate).toLong()
                        }
                        val iter = voices.iterator()
                        while (iter.hasNext()) {
                            val v = iter.next()
                            val s = v.sample(f, rate)
                            if (s == null) iter.remove()
                            else {
                                left += s * v.panLeft
                                right += s * v.panRight
                            }
                        }
                        val bus = 0.95 * if (t < 0.08) t / 0.08 else 1.0
                        left *= bus
                        right *= bus
                    }
                    BenchMode.NOISE -> {
                        val fade = if (t < 0.18) t / 0.18 else 1.0
                        humPhase += 2.0 * PI * 95.0 / rate
                        val hum = if (request.profile == NoiseProfile.CABIN) sin(humPhase) * 0.10 else 0.0
                        left = ((noiseLeft?.next() ?: 0.0) + hum) * noiseLevel * fade
                        right = ((noiseRight?.next() ?: 0.0) + hum) * noiseLevel * fade
                    }
                    BenchMode.SWEEP -> {
                        val progress = (request.sweepStart +
                            t / SoundCheckMath.SWEEP_DURATION_SEC).coerceIn(0.0, 1.0)
                        val hz = SoundCheckMath.sweepProgressToHz(progress)
                        phase += 2.0 * PI * hz / rate
                        val remainingSec = (totalFrames - f).toDouble() / rate
                        val env = 0.55 *
                            (if (t < 0.03) t / 0.03 else 1.0) *
                            (if (remainingSec < 0.05) remainingSec / 0.05 else 1.0)
                        left = sin(phase) * env
                        right = left
                    }
                    BenchMode.TONE -> {
                        phase += 2.0 * PI * request.toneHz / rate
                        val env = toneTrim * if (t < 0.04) t / 0.04 else 1.0
                        left = sin(phase) * env
                        right = left
                    }
                    BenchMode.IDLE -> Unit
                }
                pcm[i * 2] = (left * masterGain).coerceIn(-1.0, 1.0)
                    .times(Short.MAX_VALUE).toInt().toShort()
                pcm[i * 2 + 1] = (right * masterGain).coerceIn(-1.0, 1.0)
                    .times(Short.MAX_VALUE).toInt().toShort()
            }
            track.write(pcm, 0, pcm.size)
            frame += frameCount
            buffers++
            if (request.mode == BenchMode.SWEEP && buffers % 8 == 0) {
                val progress = (request.sweepStart +
                    frame.toDouble() / rate / SoundCheckMath.SWEEP_DURATION_SEC)
                    .coerceIn(0.0, 1.0)
                onSweep(
                    progress.toFloat(),
                    SoundCheckMath.sweepProgressToHz(progress),
                )
            }
        }
        if (request.mode == BenchMode.SWEEP && currentCoroutineContext().isActive) {
            onSweep(1f, SoundCheckMath.SWEEP_MAX_HZ)
        }
    } finally {
        runCatching { track.pause(); track.flush(); track.stop() }
        track.release()
    }
}
