package io.github.ilay33.airrepsstudio.ui

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.ilay33.airrepsstudio.ui.model.BudsModel
import io.github.ilay33.airrepsstudio.ui.model.HeadsetColor
import io.github.ilay33.airrepsstudio.ui.model.ModelPicture
import io.github.ilay33.airrepsstudio.ui.model.ModelPose

/**
 * FlyEQ's real 3D models (v0.9.25, GPL-3.0, see ui/model and
 * docs/PROVENANCE.md): the earbud pair and their case side by side, or
 * the Max headphones. Drag turns them, pinch zooms, double-tap puts
 * them back. If the device cannot draw them, [onFailure] fires and the
 * caller shows the old PNG artwork instead (Home toggle unchanged).
 * The case mesh carries FlyEQ's baked-in back lettering as shipped
 * upstream; it is kept as-is.
 */
@Composable
fun Buds3DView(
    headphones: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
    onFailure: () -> Unit = {},
    // Home only: exact L / R / Case ring centres. When given, the
    // left bud, right bud and case are drawn as separate models
    // centred on those points at the PNG artwork's sizes and
    // baselines, so the battery rings sit under them exactly as
    // they do in classic mode.
    centers: Triple<Dp, Dp, Dp>? = null,
) {
    var yaw by remember { mutableFloatStateOf(0f) }
    var pitch by remember { mutableFloatStateOf(0f) }
    var zoom by remember { mutableFloatStateOf(1f) }
    val headsetColor = remember(color) { nearestHeadsetColor(color) }
    val failed: @Composable () -> Unit = { LaunchedEffect(Unit) { onFailure() } }
    BoxWithConstraints(
        modifier
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, gestureZoom, _ ->
                    yaw += pan.x * 0.35f
                    pitch = (pitch + pan.y * 0.35f).coerceIn(-60f, 60f)
                    zoom = (zoom * gestureZoom).coerceIn(0.7f, 1.9f)
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = { yaw = 0f; pitch = 0f; zoom = 1f })
            },
    ) {
        if (headphones) {
            val model = remember(headsetColor) {
                BudsModel(BudsModel.Shape.HEADPHONES, color = headsetColor)
            }
            ModelPicture(
                model = model,
                modifier = Modifier.fillMaxSize()
                    .graphicsLayer(scaleX = zoom, scaleY = zoom),
                pose = { ModelPose(model.rest + yaw, pitch) },
                instead = failed,
            )
        } else if (centers != null) {
            // Shapes swapped against their names on purpose: FlyEQ's
            // halves rest with tips pointing at each other, but the
            // PNG artwork this replaces has stems inward and tips
            // outward. Mirroring each bud this way matches the PNG
            // pose exactly - left bud facing left, right bud facing
            // right, stems down - while positions, rings and labels
            // stay where they were.
            val left = remember(headsetColor) {
                BudsModel(BudsModel.Shape.RIGHT, color = headsetColor)
            }
            val right = remember(headsetColor) {
                BudsModel(BudsModel.Shape.LEFT, color = headsetColor)
            }
            val case = remember(headsetColor) {
                BudsModel(BudsModel.Shape.CASE, color = headsetColor)
            }
            Box(
                Modifier.fillMaxSize()
                    .graphicsLayer(scaleX = zoom, scaleY = zoom),
            ) {
                // Case keeps the PNG box (180.7x125dp at y 0). A single
                // 3D bud is wider than its PNG half, so at the PNG height
                // the two buds overlapped: draw each 80dp high instead,
                // bottom on the PNG baseline (21.5 + 98.4), centred on
                // its battery ring centre with a clear gap between them.
                ModelPicture(
                    model = left,
                    modifier = Modifier.offset(x = centers.first - 40.dp, y = 39.9.dp)
                        .size(width = 80.dp, height = 80.dp),
                    pose = { ModelPose(left.rest + yaw, pitch) },
                    instead = failed,
                )
                ModelPicture(
                    model = right,
                    modifier = Modifier.offset(x = centers.second - 40.dp, y = 39.9.dp)
                        .size(width = 80.dp, height = 80.dp),
                    pose = { ModelPose(right.rest + yaw, pitch) },
                    instead = failed,
                )
                ModelPicture(
                    model = case,
                    modifier = Modifier.offset(x = centers.third - 90.35.dp, y = 0.dp)
                        .size(width = 180.7.dp, height = 125.dp),
                    pose = { ModelPose(case.rest + yaw, pitch) },
                    instead = failed,
                )
            }
        } else {
            // Pair left, case right, like the PNG artwork. Each height
            // keeps its drawn square inside its half of the width:
            // pair frame/span 292/166, case 274/202 (see BudsModel).
            val pairHeight = minOf(maxHeight * 0.82f, maxWidth * 0.5f * 166f / 292f)
            val caseHeight = minOf(maxHeight * 0.98f, maxWidth * 0.5f * 202f / 274f)
            val pair = remember(headsetColor) {
                BudsModel(BudsModel.Shape.PAIR, color = headsetColor)
            }
            val case = remember(headsetColor) {
                BudsModel(BudsModel.Shape.CASE, color = headsetColor)
            }
            Row(
                Modifier.fillMaxSize()
                    .graphicsLayer(scaleX = zoom, scaleY = zoom),
            ) {
                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                    ModelPicture(
                        model = pair,
                        modifier = Modifier.fillMaxWidth().height(pairHeight),
                        pose = { ModelPose(pair.rest + yaw, pitch) },
                        instead = failed,
                    )
                }
                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                    ModelPicture(
                        model = case,
                        modifier = Modifier.fillMaxWidth().height(caseHeight),
                        pose = { ModelPose(case.rest + yaw, pitch) },
                        instead = failed,
                    )
                }
            }
        }
    }
}

/**
 * The FlyEQ tone set nearest to [color]. The anchors are the Max
 * colour tints the callers pass (reported values 0..9 in this order),
 * so a Max colour lands on its own tones; the near-white earbud tint
 * lands on silver, whose body stays white in the model anyway.
 */
private fun nearestHeadsetColor(color: Color): HeadsetColor {
    val anchors = listOf(
        HeadsetColor.SPACE_GRAY to Color(0xFF5A5A5E),
        HeadsetColor.SILVER to Color(0xFFD8D8DC),
        HeadsetColor.GREEN to Color(0xFF7A9B76),
        HeadsetColor.SKY_BLUE to Color(0xFF8FB8D8),
        HeadsetColor.PINK to Color(0xFFE8B4B8),
        HeadsetColor.MIDNIGHT to Color(0xFF2E3440),
        HeadsetColor.STARLIGHT to Color(0xFFE8DCC8),
        HeadsetColor.BLUE to Color(0xFF3A6EA5),
        HeadsetColor.ORANGE to Color(0xFFE07B39),
        HeadsetColor.PURPLE to Color(0xFF8E7CC3),
    )
    return anchors.minBy { (_, anchor) ->
        val r = color.red - anchor.red
        val g = color.green - anchor.green
        val b = color.blue - anchor.blue
        r * r + g * g + b * b
    }.first
}
