package io.github.ilay33.airrepsstudio.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ilay33.airrepsstudio.AppModel
import io.github.ilay33.airrepsstudio.Connection
import io.github.ilay33.airrepsstudio.R
import io.github.ilay33.airrepsstudio.race.protocol.LogEntry
import io.github.ilay33.airrepsstudio.race.help.PacketLogExport
import io.github.ilay33.airrepsstudio.ui.share.shareFile

/** Filterable live event view. Export is redacted and omits raw bytes by default. */
@Composable
fun LogScreen(model: AppModel, onBack: () -> Unit) {
    val log by model.log.collectAsStateWithLifecycle()
    val buds by model.buds.collectAsStateWithLifecycle()
    val connection by model.connection.collectAsStateWithLifecycle()
    val list = rememberLazyListState()
    val context = LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    var direction by rememberSaveable { mutableStateOf<LogEntry.Direction?>(null) }
    val redactCache = remember { HashMap<String, String>() }
    val timeCache = remember { HashMap<String, String>() }
    val timeFormat = remember { java.text.SimpleDateFormat("HH:mm:ss.SSS", java.util.Locale.ROOT) }
    // Redaction and the timestamp are formatted once per entry, not on
    // every recomposition of a visible row.
    val safeLog = remember(log) {
        if (redactCache.size > 600) { redactCache.clear(); timeCache.clear() }
        log.map {
            Triple(
                it,
                redactCache.getOrPut(it.id) { PacketLogExport.redact(it.text) },
                timeCache.getOrPut(it.id) { timeFormat.format(java.util.Date(it.time)) },
            )
        }
    }
    val filtered = remember(safeLog, query, direction) {
        // Soft hyphens (U+00AD) are dropped on both sides, like the gallery search.
        val q = query.replace("\u00AD", "")
        safeLog.filter { (entry, safeText, _) ->
            (direction == null || entry.direction == direction) &&
                (q.isBlank() || safeText.replace("\u00AD", "").contains(q, ignoreCase = true))
        }
    }
    LaunchedEffect(log.size, query, direction) { if (filtered.isNotEmpty()) list.animateScrollToItem(filtered.lastIndex) }

    Scaffold(
        containerColor = StudioDesign.background,
        topBar = { BackTopBar(stringResource(R.string.panel_packet_log), onBack) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
            val connectionLabel = stringResource(when (connection) {
                Connection.Starting -> R.string.panel_log_starting
                Connection.NoPermission -> R.string.panel_log_bt_permission
                Connection.BluetoothOff -> R.string.panel_log_bt_off
                Connection.Unsupported -> R.string.panel_log_bt_unavailable
                Connection.Searching -> R.string.panel_log_searching
                is Connection.Connecting -> R.string.panel_log_connecting
                is Connection.Ready -> R.string.panel_connected
                is Connection.Reconnecting -> R.string.panel_log_reconnecting
            })
            val chipLabel = buds.chip?.name ?: stringResource(
                if (buds.chipUnknown) R.string.panel_log_unidentified else R.string.panel_not_read)
            StudioGlassSurface(Modifier.fillMaxWidth().padding(bottom = 10.dp), androidx.compose.foundation.shape.RoundedCornerShape(18.dp)) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 11.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(stringResource(R.string.panel_log_session_diagnostics), color = StudioDesign.text,
                        style = androidx.compose.material3.MaterialTheme.typography.titleSmall)
                    Text(stringResource(R.string.panel_log_summary, connectionLabel, chipLabel, buds.writeAccess.name.lowercase(), log.size),
                        color = StudioDesign.secondary, style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
                    Text(stringResource(R.string.panel_log_readonly_summary), color = StudioDesign.accent,
                        style = androidx.compose.material3.MaterialTheme.typography.labelSmall)
                }
            }
            StudioGlassSurface(Modifier.fillMaxWidth().heightIn(max = 72.dp), androidx.compose.foundation.shape.RoundedCornerShape(18.dp)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Search, contentDescription = null, tint = StudioDesign.accent)
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.weight(1f).padding(start = 10.dp),
                        singleLine = true,
                        textStyle = androidx.compose.ui.text.TextStyle(color = StudioDesign.text),
                        decorationBox = { inner ->
                            if (query.isEmpty()) Text(stringResource(R.string.panel_log_search_hint), color = StudioDesign.secondary)
                            inner()
                        },
                    )
                    IconButton(onClick = {
                        val export = PacketLogExport.text(filtered.map { it.first }).toByteArray(Charsets.UTF_8)
                        shareFile(context, export, "AirReps-Studio-packet-log.txt", "text/plain")
                    }, enabled = filtered.isNotEmpty()) {
                        Icon(Icons.Rounded.Share, contentDescription = stringResource(R.string.panel_log_export_desc), tint = StudioDesign.accent)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DirectionFilters.forEach { value ->
                    val label = value?.name ?: stringResource(R.string.panel_all)
                    val selected = direction == value
                    androidx.compose.material3.FilterChip(
                        selected = selected,
                        onClick = { direction = value },
                        label = { Text(label) },
                    )
                }
            }
            Text(stringResource(R.string.panel_log_events_export, filtered.size), color = StudioDesign.secondary,
                style = androidx.compose.material3.MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(bottom = 7.dp))
            if (filtered.isEmpty()) {
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(if (log.isEmpty()) R.string.panel_log_empty else R.string.panel_log_no_match), color = StudioDesign.secondary)
                }
            } else SelectionContainer {
                LazyColumn(state = list, modifier = Modifier.fillMaxSize()) {
                    items(filtered, key = { it.first.id }, contentType = { "log-entry" }) { (event, safeText, timeText) ->
                        LogRow(event.direction, timeText, safeText)
                    }
                }
            }
        }
    }
}

private val DirectionFilters = listOf(null, LogEntry.Direction.TX, LogEntry.Direction.RX, LogEntry.Direction.INFO)

/** One packet-log row; stable primitive parameters let unchanged rows skip recomposition. */
@Composable
private fun LogRow(direction: LogEntry.Direction, timeText: String, safeText: String) {
    StudioGlassSurface(Modifier.fillMaxWidth().padding(vertical = 4.dp), androidx.compose.foundation.shape.RoundedCornerShape(14.dp)) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(timeText,
                    style = androidx.compose.material3.MaterialTheme.typography.labelSmall, color = StudioDesign.secondary)
                Text(direction.name, style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
                    color = when (direction) {
                        LogEntry.Direction.TX -> StudioDesign.accent
                        LogEntry.Direction.RX -> StudioDesign.good
                        LogEntry.Direction.INFO -> StudioDesign.coral
                    })
            }
            Text(safeText, color = androidx.compose.ui.graphics.Color.White,
                style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace, modifier = Modifier.padding(top = 4.dp))
        }
    }
}
