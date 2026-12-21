package io.github.ilay33.airrepsstudio.race

/** Safe-by-default text export for packet logs. Raw frame bytes are deliberately omitted. */
object PacketLogExport {
    private val assignments = Regex("(?i)(\\b(?:SN|S/N|SERIAL(?: NUMBER)?|MAC(?: ADDRESS)?|BT ADDRESS)\\s*[:=]\\s*)([^\\s,;|]+)")
    private val macAddress = Regex("(?i)\\b(?:[0-9a-f]{2}[:-]){5}[0-9a-f]{2}\\b")

    fun redact(line: String): String = line
        .replace(assignments) { "${it.groupValues[1]}[REDACTED]" }
        .replace(macAddress, "[REDACTED ADDRESS]")

    fun text(entries: List<LogEntry>): String = entries.joinToString("\n") { entry ->
        redact("${java.time.Instant.ofEpochMilli(entry.time)} ${entry.direction.name} ${entry.text}")
    }
}
