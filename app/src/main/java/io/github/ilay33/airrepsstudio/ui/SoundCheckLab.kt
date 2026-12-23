package io.github.ilay33.airrepsstudio.ui

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.ilay33.airrepsstudio.race.SoundCheckMath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/** Studio's local WebAudio bench, implemented with Android media output; it never sends earbud control commands. */
@Composable
fun SoundCheckLabScreen(onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var selected by remember { mutableIntStateOf(0) }
    var volume by remember { mutableFloatStateOf(0.18f) }
    var playing by remember { mutableStateOf(false) }
    var playback by remember { mutableStateOf<Job?>(null) }
    val modes = listOf("Tone", "L / R check", "Log sweep", "Noise")
    val frequencies = listOf(40, 100, 1_000, 4_000, 10_000)
    var frequencyIndex by remember { mutableIntStateOf(2) }
    DisposableEffect(Unit) { onDispose { playback?.cancel(); playback = null } }

    Column(Modifier.fillMaxSize().padding(bottom = 8.dp)) {
        TopAppBar(
            title = { Text("Sound Check Lab") },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
        )
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(
                Modifier.fillMaxWidth().clipStudioCard().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.GraphicEq, null, tint = StudioDesign.accent)
                Text("Acoustic bench", color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Text("Local test audio only. No Bluetooth control or device settings are changed.", color = StudioDesign.secondary)
            }
            Column(Modifier.fillMaxWidth().clipStudioCard().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Test", color = Color.White, style = MaterialTheme.typography.titleMedium)
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    modes.forEachIndexed { i, label ->
                        androidx.compose.material3.FilterChip(selected == i, { selected = i }, enabled = !playing, label = { Text(label) })
                    }
                }
                if (selected == 0) {
                    Text("${frequencies[frequencyIndex]} Hz", color = StudioDesign.secondary)
                    Slider(frequencyIndex.toFloat(), { frequencyIndex = it.toInt().coerceIn(frequencies.indices) }, enabled = !playing, valueRange = 0f..(frequencies.lastIndex).toFloat(), steps = frequencies.size - 2)
                }
                Text("Output level · ${(volume * 100).toInt()}%", color = StudioDesign.secondary)
                StudioLiquidSlider(volume, { volume = it }, enabled = !playing, valueRange = 0f..0.7f)
                Button(
                    onClick = {
                        if (playing) {
                            playback?.cancel(); playback = null; playing = false
                        } else {
                            val playbackMode = selected
                            val playbackFrequency = frequencies[frequencyIndex]
                            val playbackVolume = volume
                            playing = true
                            playback = scope.launch(Dispatchers.IO) {
                                val rate = 48_000
                                val minBuffer = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT)
                                val track = AudioTrack.Builder()
                                    .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                                    .setAudioFormat(AudioFormat.Builder().setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                                    .setBufferSizeInBytes(maxOf(minBuffer, 4096))
                                    .setTransferMode(AudioTrack.MODE_STREAM).build()
                                try {
                                    track.play()
                                    val frameCount = 512
                                    val pcm = ShortArray(frameCount * 2)
                                    var phase = 0.0
                                    var elapsed = 0L
                                    var brown = 0.0
                                    val random = Random.Default
                                    val gain = SoundCheckMath.volumeToSafeGain(playbackVolume.toDouble()).toFloat()
                                    while (currentCoroutineContext().isActive) {
                                        for (i in 0 until frameCount) {
                                            val t = (elapsed + i).toDouble() / rate
                                            val hz = when (playbackMode) {
                                                0 -> playbackFrequency.toDouble()
                                                2 -> SoundCheckMath.sweepProgressToHz((t % 12.0) / 12.0)
                                                else -> 1_000.0
                                            }
                                            phase += 2.0 * PI * hz / rate
                                            val sample = when (playbackMode) {
                                                3 -> { brown = (brown + random.nextDouble(-1.0, 1.0) * 0.025) / 1.025; brown * 0.7 }
                                                else -> sin(phase)
                                            }.toFloat() * gain
                                            val channelMode = if (playbackMode == 1) ((t.toInt() % 2)) else -1
                                            pcm[i * 2] = if (channelMode == 1) 0 else (sample * Short.MAX_VALUE).toInt().toShort()
                                            pcm[i * 2 + 1] = if (channelMode == 0) 0 else (sample * Short.MAX_VALUE).toInt().toShort()
                                        }
                                        track.write(pcm, 0, pcm.size)
                                        elapsed += frameCount
                                    }
                                } finally {
                                    runCatching { track.pause(); track.flush(); track.stop() }
                                    track.release()
                                    launch(Dispatchers.Main) { playing = false }
                                }
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) {
                    Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null)
                    Text(if (playing) "Stop test" else "Play test", Modifier.padding(start = 8.dp))
                }
            }
            Text("Keep the level comfortable. Output follows Android's media route and volume settings.", color = StudioDesign.secondary, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(88.dp))
        }
    }
}

@Composable
private fun Modifier.clipStudioCard(): Modifier = this.then(
    Modifier.background(StudioDesign.card, androidx.compose.foundation.shape.RoundedCornerShape(24.dp))
)
