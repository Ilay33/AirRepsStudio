package io.github.ilay33.airrepsstudio.ui

import android.content.Context
import androidx.core.content.edit
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ilay33.airrepsstudio.AppModel
import io.github.ilay33.airrepsstudio.R
import io.github.ilay33.airrepsstudio.race.protocol.BudsState
import io.github.ilay33.airrepsstudio.race.firmware.FirmwareCatalog
import io.github.ilay33.airrepsstudio.race.firmware.FirmwareFileVerify
import io.github.ilay33.airrepsstudio.race.device.IdentityCheck

/**
 * Site-parity notices (Studio v1.19.0): post-flash checklist, Apple-mode hint and
 * tester-result reminder. Pure UI plus one read-only NVKEY read; nothing here
 * writes to the earbuds. Dismissals and the pending tester build live in
 * SharedPreferences and hold nothing about the device.
 */
internal object StudioParityPrefs {
    private const val FILE = "studio_parity"
    private const val KEY_APPLE_DISMISSED = "appleModeHintDismissed"
    private const val KEY_TESTER_BUILD = "testerResultBuild"
    private const val KEY_TESTER_AT = "testerResultAt"

    /** Two weeks, like the site: long enough to try a build, short enough to stay fresh. */
    const val TESTER_KEEP_MS = 14L * 24 * 60 * 60 * 1000

    private fun prefs(context: Context) =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun appleHintDismissed(context: Context): Boolean =
        prefs(context).getBoolean(KEY_APPLE_DISMISSED, false)

    fun dismissAppleHint(context: Context) {
        prefs(context).edit { putBoolean(KEY_APPLE_DISMISSED, true) }
    }

    /** Call once a tester build flashed successfully. A newer one replaces the older question. */
    fun rememberTesterInstall(context: Context, build: String, now: Long = System.currentTimeMillis()) {
        prefs(context).edit { putString(KEY_TESTER_BUILD, build); putLong(KEY_TESTER_AT, now) }
    }

    fun clearTesterResult(context: Context) {
        prefs(context).edit { remove(KEY_TESTER_BUILD); remove(KEY_TESTER_AT) }
    }

    /** The tester build to ask about, or null when none, dismissed, stale or no longer a tester build. */
    fun pendingTesterBuild(context: Context, now: Long = System.currentTimeMillis()): String? {
        val p = prefs(context)
        val build = p.getString(KEY_TESTER_BUILD, null)?.takeIf { it.isNotBlank() } ?: return null
        val at = p.getLong(KEY_TESTER_AT, 0L)
        if (at <= 0L || at > now || now - at > TESTER_KEEP_MS) return null
        return build.takeIf { FirmwareCatalog.isTester(it) }
    }
}

@Composable
private fun ParityBanner(
    icon: ImageVector,
    title: String,
    body: String,
    actions: @Composable () -> Unit,
) {
    StudioGlassSurface(Modifier.fillMaxWidth(), RoundedCornerShape(21.dp)) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Icon(icon, null, tint = StudioDesign.accent, modifier = Modifier.size(19.dp))
                Spacer(Modifier.width(9.dp))
                Column(Modifier.weight(1f)) {
                    Text(title, color = StudioDesign.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))
                    Text(body, color = StudioDesign.secondary, fontSize = 13.sp, lineHeight = 18.sp)
                }
            }
            Spacer(Modifier.height(10.dp))
            actions()
        }
    }
}

@Composable
private fun BannerActions(primaryLabel: String?, onPrimary: (() -> Unit)?, onDismiss: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (primaryLabel != null && onPrimary != null) {
            Column(Modifier.weight(1f)) {
                ActionPill(primaryLabel, onPrimary, primary = true, enabled = true, compact = true)
            }
        }
        Column(Modifier.weight(1f)) {
            ActionPill(stringResource(R.string.panel_dismiss), onDismiss,
                primary = false, enabled = true, compact = true)
        }
    }
}

/**
 * Says Apple mode is off, until it is switched on or the hint is put away.
 * Reads 0xFB00 once per connection (read-only; the session log masks private
 * NVKEY replies) and only where Apple mode hides features (Studio 2.6.0
 * `appleModeWorthAHint`): S705/S865 ULTRA. The Pro 2 V5.2 TB (S505) check
 * is offered on the Device page, never hinted unasked. A missing or
 * unreadable record shows nothing, like the site.
 */
@Composable
internal fun AppleModeHintBanner(model: AppModel, buds: BudsState, onOpenIdentity: () -> Unit) {
    val context = LocalContext.current
    var dismissed by remember { mutableStateOf(StudioParityPrefs.appleHintDismissed(context)) }
    var appleModeOff by remember { mutableStateOf<Boolean?>(null) }
    val firmware = buds.chip?.firmware
    val project = FirmwareFileVerify.extractProjectCode(firmware)
    val repairAvailable = !buds.borrowsVersion && IdentityCheck.appleModeWorthAHint(project, firmware)
    LaunchedEffect(buds.isReady, firmware, dismissed) {
        appleModeOff = null
        if (dismissed || model.isDemo || !buds.isReady || !repairAvailable) return@LaunchedEffect
        val bytes = runCatching { model.session.readNVKey(0xFB00, 1200) }.getOrNull()
        appleModeOff = bytes?.firstOrNull()?.let { (it.toInt() and 0xFF) == 0 }
    }
    if (dismissed || appleModeOff != true) return
    ParityBanner(
        icon = Icons.Rounded.Badge,
        title = stringResource(R.string.panel_apple_hint_title),
        body = stringResource(R.string.panel_apple_hint_body),
    ) {
        BannerActions(stringResource(R.string.panel_apple_hint_open), onOpenIdentity) {
            StudioParityPrefs.dismissAppleHint(context)
            dismissed = true
        }
    }
}

/**
 * Asks how an installed tester build went, for 14 days after it flashed,
 * until dismissed. [refreshKey] changes on connect/disconnect so a build
 * remembered right before the earbuds reboot is picked up without a restart.
 */
@Composable
internal fun TesterResultReminderBanner(refreshKey: Any?) {
    val context = LocalContext.current
    var build by remember { mutableStateOf(StudioParityPrefs.pendingTesterBuild(context)) }
    LaunchedEffect(refreshKey) { build = StudioParityPrefs.pendingTesterBuild(context) }
    val pending = build ?: return
    ParityBanner(
        icon = Icons.Rounded.Bolt,
        title = stringResource(R.string.panel_tester_title, pending),
        body = stringResource(R.string.panel_tester_body),
    ) {
        BannerActions(null, null) {
            StudioParityPrefs.clearTesterResult(context)
            build = null
        }
    }
}

/**
 * What to expect after a successful YFY flash, shown in the Firmware success
 * state. [headset] is a single-unit Max (no case; Smart Case step instead),
 * [chimePackOnly] a ROFS-only chime pack whose version stays the same.
 */
@Composable
internal fun PostFlashChecklist(headset: Boolean = false, chimePackOnly: Boolean = false) {
    val steps = buildList {
        add(stringResource(
            if (headset) R.string.panel_postflash_reconnect_headset
            else R.string.panel_postflash_reconnect))
        add(stringResource(
            if (chimePackOnly) R.string.panel_postflash_chime
            else R.string.panel_postflash_check_version))
        if (!headset) add(stringResource(R.string.panel_postflash_case))
        add(stringResource(R.string.panel_postflash_identity))
        if (!chimePackOnly) add(stringResource(R.string.panel_postflash_settings))
        add(stringResource(R.string.panel_postflash_repair))
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (headset) {
            StudioGlassSurface(Modifier.fillMaxWidth(), RoundedCornerShape(21.dp)) {
                Column(Modifier.padding(16.dp)) {
                    Text(stringResource(R.string.panel_postflash_max_title),
                        color = Color(0xFFFFB340), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))
                    Text(stringResource(R.string.panel_postflash_max_case),
                        color = StudioDesign.secondary, fontSize = 13.sp, lineHeight = 18.sp)
                }
            }
        }
        StudioGlassSurface(Modifier.fillMaxWidth(), RoundedCornerShape(21.dp)) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Check, null, tint = StudioDesign.accent,
                        modifier = Modifier.size(19.dp))
                    Spacer(Modifier.width(9.dp))
                    Text(stringResource(R.string.panel_postflash_title),
                        color = StudioDesign.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(8.dp))
                steps.forEachIndexed { index, step ->
                    Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.Top) {
                        Text("${index + 1}.", color = StudioDesign.accent, fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold, modifier = Modifier.width(24.dp))
                        Text(step, color = StudioDesign.secondary, fontSize = 13.sp, lineHeight = 18.sp)
                    }
                }
            }
        }
    }
}
