package io.github.ilay33.airrepsstudio.ui.share

import io.github.ilay33.airrepsstudio.ui.FilledTonalButton
import io.github.ilay33.airrepsstudio.ui.TextButton

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.ilay33.airrepsstudio.AppModel
import io.github.ilay33.airrepsstudio.R
import io.github.ilay33.airrepsstudio.race.sound.PresetLibrary

/** "Transfer to another device": all own EQs as one QR code (if small enough) and as a `.flyeqlib` file. */
@Composable
fun TransferSendDialog(model: AppModel, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val library = remember { model.libraryForTransfer() }
    val link = remember(library) { library?.qrLink() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.transfer_title)) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (library == null) return@Column
                Text(pluralStringResource(R.plurals.transfer_count, library.presets.size, library.presets.size),
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (link != null) {
                    Box(Modifier.size(250.dp).clip(RoundedCornerShape(18.dp)).background(Color.White).padding(14.dp)) {
                        QRCode(link, Color.Black, Modifier.size(222.dp), logo = false)
                    }
                    Text(stringResource(R.string.transfer_scan_hint), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                } else {
                    Text(stringResource(R.string.transfer_too_many), style = MaterialTheme.typography.bodySmall)
                }
                FilledTonalButton(onClick = {
                    runCatching { library.fileData() }.getOrNull()?.let { shareFile(context, it, "studio-EQs.${PresetLibrary.FILE_EXTENSION}", "application/json") }
                }) {
                    Icon(Icons.Rounded.Share, null, Modifier.size(18.dp))
                    Text(stringResource(R.string.transfer_file), modifier = Modifier.padding(start = 8.dp))
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.done)) } },
    )
}

/**
 * Settings backup: the app's own preferences only ("ui" appearance/language, "customEQs", "profiles").
 * No earbud data, no credentials. Typed values so Int/Float/Long/Boolean/StringSet survive the round trip.
 */
object SettingsBackup {
    const val VERSION = 1
    val PREFS = listOf("ui", "customEQs", "profiles")

    fun exportJson(context: android.content.Context): String {
        val prefs = org.json.JSONObject()
        for (name in PREFS) {
            val entries = org.json.JSONObject()
            for ((key, value) in context.getSharedPreferences(name, 0).all) {
                val entry = when (value) {
                    is String -> org.json.JSONObject().put("t", "s").put("v", value)
                    is Boolean -> org.json.JSONObject().put("t", "b").put("v", value)
                    is Int -> org.json.JSONObject().put("t", "i").put("v", value)
                    is Long -> org.json.JSONObject().put("t", "l").put("v", value)
                    is Float -> org.json.JSONObject().put("t", "f").put("v", value.toDouble())
                    is Set<*> -> org.json.JSONObject().put("t", "set")
                        .put("v", org.json.JSONArray(value.filterIsInstance<String>()))
                    else -> continue
                }
                entries.put(key, entry)
            }
            prefs.put(name, entries)
        }
        return org.json.JSONObject()
            .put("app", "AirRepsStudio").put("kind", "settings-backup")
            .put("version", VERSION).put("prefs", prefs).toString(2)
    }

    /** Validates the whole file first; only then replaces the three preference files. Returns entry count. */
    fun importJson(context: android.content.Context, text: String): Int {
        val root = org.json.JSONObject(text)
        require(root.optString("kind") == "settings-backup") { "not a settings backup" }
        require(root.optInt("version", -1) == VERSION) { "unsupported backup version" }
        val prefs = root.getJSONObject("prefs")
        val parsed = LinkedHashMap<String, Map<String, Any>>()
        var count = 0
        val names = prefs.keys()
        while (names.hasNext()) {
            val name = names.next()
            require(name in PREFS) { "unknown preferences: $name" }
            val entries = prefs.getJSONObject(name)
            val values = LinkedHashMap<String, Any>()
            val keys = entries.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val entry = entries.getJSONObject(key)
                values[key] = when (entry.getString("t")) {
                    "s" -> entry.getString("v")
                    "b" -> entry.getBoolean("v")
                    "i" -> entry.getInt("v")
                    "l" -> entry.getLong("v")
                    "f" -> entry.getDouble("v").toFloat()
                    "set" -> entry.getJSONArray("v").let { arr ->
                        (0 until arr.length()).map { arr.getString(it) }.toSet()
                    }
                    else -> throw IllegalArgumentException("unknown value type")
                }
                count++
            }
            parsed[name] = values
        }
        require(parsed.isNotEmpty()) { "empty backup" }
        for ((name, values) in parsed) {
            val editor = context.getSharedPreferences(name, 0).edit().clear()
            for ((key, value) in values) when (value) {
                is String -> editor.putString(key, value)
                is Boolean -> editor.putBoolean(key, value)
                is Int -> editor.putInt(key, value)
                is Long -> editor.putLong(key, value)
                is Float -> editor.putFloat(key, value)
                is Set<*> -> @Suppress("UNCHECKED_CAST") editor.putStringSet(key, value as Set<String>)
            }
            check(editor.commit()) { "could not write $name" }
        }
        return count
    }
}
