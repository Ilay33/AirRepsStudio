package io.github.ilay33.airrepsstudio.widget

import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import io.github.ilay33.airrepsstudio.MainActivity
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import io.github.ilay33.airrepsstudio.R
import io.github.ilay33.airrepsstudio.studio
import io.github.ilay33.airrepsstudio.race.protocol.NoiseControl

/**
 * Quick Settings tile for noise control: each tap goes noise cancelling → transparency → off. Shows the last mode
 * the buds reported; the tap connects for a moment if the app is not running ([BudsActionService]).
 */
class NoiseTileService : TileService() {
    override fun onStartListening() {
        val state = WidgetState.load(this)
        val tile = qsTile ?: return
        tile.icon = Icon.createWithResource(this, R.drawable.ic_airreps_glyph)
        tile.label = getString(R.string.app_name)
        val noise = when (state.noise) {
            NoiseControl.OFF -> "Off"
            NoiseControl.ANC -> "ANC"
            NoiseControl.TRANSPARENCY -> "Transparency"
            NoiseControl.ADAPTIVE -> "Adaptive"
            null -> getString(R.string.tile_unknown)
        }
        tile.subtitle = tileBatterySummary(state.left, state.right, state.case)
        if (Build.VERSION.SDK_INT >= 30) {
            tile.stateDescription = buildString {
                append(noise)
                append(". Left "); append(state.left.text())
                append(". Right "); append(state.right.text())
                append(". Case "); append(state.case.text())
            }
        }
        tile.state = when (state.noise) {
            null -> Tile.STATE_INACTIVE
            NoiseControl.OFF -> Tile.STATE_INACTIVE
            else -> Tile.STATE_ACTIVE
        }
        tile.updateTile()
    }

    override fun onClick() {
        if (!BudsActionService.hasBluetoothPermission(this)) {
            openApp()
            return
        }
        // Shown right away; the buds confirm by reading back, and the tile redraws from what they report.
        qsTile?.let { t ->
            val state = WidgetState.load(this)
            val next = studio.nextNoise(state.noise)
            t.subtitle = tileBatterySummary(state.left, state.right, state.case)
            t.state = if (next == NoiseControl.OFF) Tile.STATE_INACTIVE else Tile.STATE_ACTIVE
            t.updateTile()
        }
        BudsActionService.start(this, BudsActionService.intent(this, BudsActionService.ACTION_NOISE_NEXT))
    }

    /** Opens studio (it asks for the Bluetooth permission) and closes the panel. */
    private fun openApp() {
        val intent = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE))
        } else {
            @Suppress("DEPRECATION", "StartActivityAndCollapseDeprecated")
            startActivityAndCollapse(intent)
        }
    }
}
