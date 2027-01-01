package io.github.ilay33.airrepsstudio.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ilay33.airrepsstudio.R
import io.github.ilay33.airrepsstudio.ui.model.BudsCaseScene
import io.github.ilay33.airrepsstudio.ui.model.CaseScene
import io.github.ilay33.airrepsstudio.ui.model.EarbudShape
import io.github.ilay33.airrepsstudio.ui.model.HeadsetColor
import io.github.ilay33.airrepsstudio.ui.model.ScenePicture
import io.github.ilay33.airrepsstudio.ui.model.fadesAtEdges
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * First-connect welcome, ported from FlyEQ main commit
 * 8d279522fc3ef6d769b729191ebe5e2afa297ef5
 * (https://github.com/janhurn9400/FlyEQ, GPL-3.0, see LICENSE and
 * docs/PROVENANCE.md): the earbuds come out of their case
 * ([BudsCaseScene], 7.6 s, the lid to 118 degrees), or the headphones
 * out of their soft case ([CaseScene], 6.5 s), with the name above
 * them once there is something to see. Shown once per install - the
 * caller persists the shown flag as soon as it opens, so a swipe,
 * the button, or killing the app never brings it back on the next
 * connect. With the 3D toggle off, or if GL cannot draw, the old
 * PNG artwork rises instead and the text is there at once.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WelcomeSheet(
    deviceName: String?,
    headphones: Boolean,
    earbudShape: EarbudShape = EarbudShape.PRO_2,
    headsetColor: HeadsetColor = HeadsetColor.SILVER,
    onDismiss: () -> Unit,
) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val close: () -> Unit = { scope.launch { state.hide() }.invokeOnCompletion { onDismiss() } }
    val use3D by Appearance.use3D.collectAsStateWithLifecycle()
    var glFailed by remember { mutableStateOf(false) }
    val still = animationsOff()
    val way = remember { Animatable(if (still) 1f else 0f) }
    val text = remember { Animatable(if (still || !use3D) 1f else 0f) }
    if (!still) {
        LaunchedEffect(use3D, glFailed, headphones) {
            if (!use3D || glFailed) return@LaunchedEffect
            delay(if (headphones) 900 else 300)
            way.animateTo(
                1f,
                if (headphones) tween(6500, easing = CubicBezierEasing(0.3f, 0.25f, 0.65f, 1f))
                else tween((BudsCaseScene.SECONDS * 1000).toInt(), easing = LinearEasing),
            )
        }
        // The name comes once there is something to see.
        LaunchedEffect(use3D, glFailed, headphones) {
            if (!use3D || glFailed) {
                text.snapTo(1f)
                return@LaunchedEffect
            }
            delay(if (headphones) 3000 else 3800)
            text.animateTo(1f, tween(700))
        }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = state,
        containerColor = if (StudioDesign.dark) Color(0xFF14181A) else Color.White,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                Modifier.graphicsLayer {
                    alpha = text.value
                    translationY = (1 - text.value) * 16.dp.toPx()
                },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    stringResource(R.string.welcome_title),
                    color = StudioDesign.text, fontSize = 26.sp,
                    fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    if (deviceName.isNullOrBlank()) stringResource(R.string.welcome_body_generic)
                    else stringResource(R.string.welcome_body, deviceName),
                    color = StudioDesign.secondary, fontSize = 15.sp, lineHeight = 21.sp,
                    textAlign = TextAlign.Center,
                )
            }
            Spacer(Modifier.height(8.dp))
            if (!use3D || glFailed) {
                WelcomePngArtwork(still)
            } else {
                val low = LocalConfiguration.current.screenHeightDp < 640
                val place = Modifier.widthIn(max = if (low) 220.dp else 320.dp).fillMaxWidth()
                // Lit while it moves, a drawing again in the end.
                fun light() = ((1 - way.value) / 0.12f).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
                val failed: @Composable () -> Unit = { LaunchedEffect(Unit) { glFailed = true } }
                if (headphones) {
                    // Backwards: out of the case.
                    fun scene() = CaseScene(headsetColor, 1 - way.value, 1f, light(), 1f, 0.2f)
                    ScenePicture(place.aspectRatio(1f).fadesAtEdges { scene().fade }, instead = failed) { scene() }
                } else {
                    fun scene() = BudsCaseScene(earbudShape, way.value, light())
                    ScenePicture(place.aspectRatio(1f).fadesAtEdges { 0.12f }, instead = failed) { scene() }
                }
            }
            Spacer(Modifier.height(20.dp))
            ActionPill(
                stringResource(R.string.welcome_dismiss),
                close, primary = true, enabled = true,
            )
            Spacer(Modifier.height(16.dp))
        }
    }
}

/** Classic mode: the old PNG buds rising from behind the PNG case, no drawn-on lid. */
@Composable
private fun WelcomePngArtwork(still: Boolean) {
    var started by remember { mutableStateOf(still) }
    LaunchedEffect(Unit) { started = true }
    val progress by animateFloatAsState(
        targetValue = if (started) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (still) 0 else 1600,
            delayMillis = if (still) 0 else 650,
            easing = FastOutSlowInEasing,
        ),
        label = "welcome-rise",
    )
    Box(Modifier.fillMaxWidth().height(272.dp)) {
        Image(
            painterResource(R.drawable.airpro_buds),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.align(Alignment.TopCenter)
                .offset(y = (18f + (1f - progress) * 56f).dp)
                .size(width = 170.dp, height = 133.dp)
                .graphicsLayer(
                    alpha = 0.2f + 0.8f * progress,
                    scaleX = 0.84f + 0.16f * progress,
                    scaleY = 0.84f + 0.16f * progress,
                ),
        )
        Image(
            painterResource(R.drawable.airpro_case),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.align(Alignment.BottomCenter)
                .offset(y = (-36).dp)
                .size(width = 190.dp, height = 131.dp),
        )
    }
}
