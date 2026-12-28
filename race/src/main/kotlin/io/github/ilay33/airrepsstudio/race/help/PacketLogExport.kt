package io.github.ilay33.airrepsstudio.race.help

import io.github.ilay33.airrepsstudio.race.protocol.LogEntry
import io.github.ilay33.airrepsstudio.race.protocol.hex

/** Safe-by-default text export for packet logs. Raw frame bytes are deliberately omitted. */
object PacketLogExport {
    // Also JSON/quoted forms (`"serial":"…"`, `serialNumber=…`, `SN: "… …"`):
    // an optional quote around the key and a quoted value (spaces included).
    private val assignments = Regex(
        "(?i)(\\b(?:SN|S/N|SERIAL(?:\\s*(?:NUMBER|NO\\.?))?|MAC(?:\\s*ADDRESS)?|BT\\s+ADDRESS)\\b\"?\\s*[:=]\\s*)" +
            "(?:\"[^\"]*\"|'[^']*'|[^\\s,;|]+)")
    private val macAddress = Regex("(?i)\\b(?:(?:[0-9a-f]{2}[:-]){5}[0-9a-f]{2}|(?:[0-9a-f]{4}\\.){2}[0-9a-f]{4})\\b")

    fun redact(line: String): String {
        // Fast path: neither pattern can match without a trigger — an
        // assignment word (SN/S/N/SERIAL/MAC/BT ADDRESS, ASCII case-insensitive
        // like the (?i) regexes) or MAC-shaped separators. Most log
        // lines have neither, so both regex engines stay off the packet path.
        if (!mayMatch(line)) return line
        return line
            .replace(assignments) { "${it.groupValues[1]}[REDACTED]" }
            .replace(macAddress, "[REDACTED ADDRESS]")
    }

    private fun mayMatch(line: String): Boolean {
        fun lower(c: Char): Char = if (c in 'A'..'Z') c + 32 else c
        fun wordAt(at: Int, word: String): Boolean {
            if (at + word.length > line.length) return false
            for (i in word.indices) if (lower(line[at + i]) != word[i]) return false
            return true
        }
        fun hex(c: Char): Boolean = c in '0'..'9' || c in 'a'..'f' || c in 'A'..'F'
        for (i in line.indices) {
            when (lower(line[i])) {
                's' -> if (wordAt(i, "sn") || wordAt(i, "s/n") || wordAt(i, "serial")) return true
                'm' -> if (wordAt(i, "mac")) return true
                'b' -> if (wordAt(i, "bt")) return true // BT + any whitespace + ADDRESS
            }
            // A MAC has five separators three apart; four in a row is a
            // superset trigger that timestamps (2026-12-25T16:14:36) miss.
            if ((line[i] == ':' || line[i] == '-') && i >= 2 && i + 9 < line.length &&
                hex(line[i - 1]) && hex(line[i - 2]) &&
                (line[i + 3] == ':' || line[i + 3] == '-') &&
                (line[i + 6] == ':' || line[i + 6] == '-') &&
                (line[i + 9] == ':' || line[i + 9] == '-') &&
                hex(line[i + 1]) && hex(line[i + 2]) && hex(line[i + 4]) && hex(line[i + 5]) &&
                hex(line[i + 7]) && hex(line[i + 8])) return true
            // Dotted MAC (0123.4567.89ab): dots five apart, hex around them.
            if (line[i] == '.' && i >= 4 && i + 10 < line.length &&
                hex(line[i - 1]) && hex(line[i - 4]) && line[i + 5] == '.' &&
                hex(line[i + 1]) && hex(line[i + 4]) && hex(line[i + 6]) && hex(line[i + 10])) return true
        }
        return false
    }

    fun text(entries: List<LogEntry>): String = buildString(entries.size * 80) {
        entries.forEachIndexed { i, entry ->
            if (i > 0) append('\n')
            append(redact("${java.time.Instant.ofEpochMilli(entry.time)} ${entry.direction.name} ${entry.text}"))
        }
    }
}
