package io.github.ilay33.airrepsstudio.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ilay33.airrepsstudio.AppModel
import io.github.ilay33.airrepsstudio.R
import io.github.ilay33.airrepsstudio.race.sound.CustomEQ
import io.github.ilay33.airrepsstudio.race.sound.CustomSlotContent
import io.github.ilay33.airrepsstudio.race.protocol.EQPreset
import io.github.ilay33.airrepsstudio.race.sound.EqMatch
import io.github.ilay33.airrepsstudio.race.sound.PEQBand
import io.github.ilay33.airrepsstudio.race.sound.SharedPreset
import io.github.ilay33.airrepsstudio.race.sound.SoundMatch
import io.github.ilay33.airrepsstudio.race.sound.from

/**
 * Additive match-% chip: how close a preset/EQ is to the EQ playing on the earbuds now ([EqMatch], 100 = the
 * same curve, 0 = far). Lightweight glass in Studio teal — translucent fill plus a teal border, no backdrop
 * sampling, so it is safe inside content (in-content controls must not sample the layer containing themselves).
 * Nothing is drawn when the percentage is unknown (e.g. the factory tuning has not been read yet).
 */
@Composable
fun EqMatchChip(percent: Int?, modifier: Modifier = Modifier) {
    if (percent == null) return
    val description = stringResource(R.string.panel_eq_match_current_desc, percent)
    Surface(
        shape = RoundedCornerShape(50),
        color = StudioDesign.accent.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, StudioDesign.accent.copy(alpha = 0.45f)),
        modifier = modifier.clearAndSetSemantics { contentDescription = description },
    ) {
        Text(
            stringResource(R.string.panel_eq_match_percent, percent),
            color = StudioDesign.accent,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

/** Match chip for one of the user's own EQs (its bands on its factory base) against the EQ playing now. */
@Composable
fun CurrentEqMatchChipForCustom(model: AppModel, eq: CustomEQ, modifier: Modifier = Modifier) =
    CurrentEqMatchChip(model, SoundMatch.Sound(eq.bands, eq.base), modifier)

/** Match chip for a shared/gallery preset against the EQ playing now. */
@Composable
fun CurrentEqMatchChipForShared(model: AppModel, preset: SharedPreset, modifier: Modifier = Modifier) {
    val eq = remember(preset) { CustomEQ.from(preset) }
    CurrentEqMatchChipForCustom(model, eq, modifier)
}

/** Match chip for absolute bands (e.g. a slot curve from another app, no factory base) against the EQ playing now. */
@Composable
fun CurrentEqMatchChipForBands(model: AppModel, bands: List<PEQBand>, modifier: Modifier = Modifier) =
    CurrentEqMatchChip(model, SoundMatch.Sound(bands, null), modifier)

/** Match chip for a factory preset (its stock curve as read from the buds) against the EQ playing now. */
@Composable
fun CurrentEqMatchChipForPreset(model: AppModel, preset: EQPreset, modifier: Modifier = Modifier) =
    EqMatchChip(rememberCurrentEqMatchPercent(model, candidate = null, candidatePreset = preset), modifier)

/** Match chip for a candidate EQ (bands + factory base) against the EQ playing now. */
@Composable
fun CurrentEqMatchChip(model: AppModel, candidate: SoundMatch.Sound, modifier: Modifier = Modifier) =
    EqMatchChip(rememberCurrentEqMatchPercent(model, candidate = candidate, candidatePreset = null), modifier)

/**
 * The candidate's match percentage against the EQ the buds are playing, following [AppModel.choice]: a factory
 * preset compares by its stock curve, an own EQ by its bands on its base, a foreign slot by its absolute bands,
 * and a live curve with no selection by the bands read from the buds. Hearing compensation and level trim are
 * not counted — this compares EQ curves, not the fitted playback. Null when either curve is unknown.
 */
@Composable
private fun rememberCurrentEqMatchPercent(model: AppModel, candidate: SoundMatch.Sound?, candidatePreset: EQPreset?): Int? {
    val buds by model.buds.collectAsStateWithLifecycle()
    val custom by model.customEQs.collectAsStateWithLifecycle()
    val active by model.activeCustomID.collectAsStateWithLifecycle()
    val pending by model.pendingEQ.collectAsStateWithLifecycle()
    val stock by model.stockCurves.collectAsStateWithLifecycle()
    return remember(buds, custom, active, pending, stock, candidate, candidatePreset) {
        val candidateResponse = candidatePreset?.let { stock[it]?.responseDB(SoundMatch.frequencies) }
        if (candidate == null && candidateResponse == null) return@remember null
        fun vsSound(current: SoundMatch.Sound): Int? =
            if (candidate != null) EqMatch.percent(current, candidate, stock)
            else EqMatch.percent(current, candidateResponse!!, stock)
        fun vsResponse(currentResponse: DoubleArray): Int? =
            if (candidate != null) EqMatch.percent(currentResponse, candidate, stock)
            else EqMatch.percent(currentResponse, candidateResponse!!)
        when (val choice = model.choice(buds)) {
            is AppModel.Choice.Preset -> stock[choice.preset]?.responseDB(SoundMatch.frequencies)?.let(::vsResponse)
            is AppModel.Choice.Custom -> custom.firstOrNull { it.id == choice.id }
                ?.let { vsSound(SoundMatch.Sound(it.bands, it.base)) }
            is AppModel.Choice.Slot -> (buds.customSlots?.firstOrNull { it.index == choice.index }
                ?.content as? CustomSlotContent.Bands)?.bands?.let { vsSound(SoundMatch.Sound(it, null)) }
            null -> buds.customEQ?.let { vsSound(SoundMatch.Sound(it, null)) }
        }
    }
}
