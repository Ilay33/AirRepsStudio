package io.github.ilay33.airrepsstudio.race.help

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/**
 * "Report a problem" submission, wire-compatible with AirReps Studio's
 * `src/report/schema.ts` (`airreps-studio-report-v1`): multipart/form-data to
 * https://reports.airpodsreplicas.com/reports with a `report` JSON part
 * (report.json) and an empty `website` honeypot; the Turnstile field is
 * optional/soft upstream and is omitted. No serial, MAC or custom Bluetooth
 * name is ever put in the payload; typed text is redacted for MAC/serial-like
 * patterns. Nothing here sends on its own — the UI submits only after an
 * explicit confirm tap.
 */
object ReportSubmission {
    const val ENDPOINT = "https://reports.airpodsreplicas.com/reports"
    const val SCHEMA = "airreps-studio-report-v1"
    val CATEGORIES = listOf("connect", "firmware", "settings", "sound", "app", "other")
    const val DESCRIPTION_MIN = 3
    const val DESCRIPTION_MAX = 4000
    const val CONTACT_MAX = 120
    /** Studio 2.7.0: what the owner says the earbuds are, when none connected. */
    const val MODEL_UNSURE = "not sure"
    const val MODEL_UNLISTED = "not in the list"
    const val MODEL_NAME_MAX = 80
    private val REPORT_ID = Regex("""AR-[23456789ABCDEFGHJKMNPQRSTVWXYZ]{6}""")

    /** Auto-collected summary; every field is identifier-free by construction. */
    data class Summary(
        val appVersion: String,
        val platform: String,
        val os: String,
        val language: String,
        val connected: Boolean,
        val demo: Boolean,
        val model: String? = null,
        val modelId: String? = null,
        val chip: String? = null,
        val firmware: String? = null,
        /** Max H22 headset firmware, only when that board is recognised; read-only. */
        val headsetFirmware: String? = null,
        val batteryLeft: Int? = null,
        val batteryRight: Int? = null,
        val batteryCase: Int? = null,
        val listeningMode: String? = null,
        val qcVerdict: String? = null,
        /**
         * Model/chip/firmware are the last-known snapshot from before the
         * link dropped (Studio 2.5.2), not a live reading. Still only
         * model/chip/firmware - never serial, MAC or custom name.
         */
        val lastKnown: Boolean = false,
        /** Owner-chosen model name / [MODEL_UNSURE] / [MODEL_UNLISTED] (Studio 2.7.0). */
        val saidModel: String? = null,
        /** What the shop called them, only with unsure/unlisted; redacted + capped. */
        val saidName: String? = null,
    )

    enum class Failure { OFFLINE, NETWORK, RATE_LIMITED, TOO_LARGE, REJECTED, SERVER }

    sealed class Result {
        data class Sent(val id: String) : Result()
        data class Failed(val reason: Failure, val status: Int? = null, val detail: String? = null) : Result()
    }

    /**
     * Validation error key for the form, or null when it may be sent.
     * [needModel] (Studio 2.7.0): a connect report with no earbuds
     * connected must say which model, or that the owner is not sure.
     */
    fun validate(
        category: String, description: String, contact: String,
        saidModel: String? = null, needModel: Boolean = false,
    ): String? = when {
        category !in CATEGORIES -> "category"
        needModel && saidModel.isNullOrBlank() -> "model"
        description.trim().length < DESCRIPTION_MIN -> "description-short"
        description.length > DESCRIPTION_MAX -> "description-long"
        contact.trim().length > CONTACT_MAX || contact.any { it == '\n' || it == '\r' } -> "contact"
        else -> null
    }

    /** Shop name as sent: redacted, control-stripped, collapsed, capped; null when empty. */
    fun cleanSaidName(raw: String?): Pair<String?, Int> {
        if (raw.isNullOrBlank()) return null to 0
        val stripped = raw.filter { !it.isISOControl() }
        val (clean, masked) = redact(stripped.replace(whitespaceRun, " ").trim())
        return clean.take(MODEL_NAME_MAX).ifEmpty { null } to masked
    }

    private val macPattern =
        Regex("""(?i)\b[0-9a-f]{2}(?:[:\-_][0-9a-f]{2}){5}\b""")
    private val serialPattern =
        Regex("""\b(?=[A-Za-z0-9]*[0-9])(?=[A-Za-z0-9]*[A-Za-z])[A-Za-z0-9]{10,18}\b""")
    private val whitespaceRun = Regex("""\s+""")
    private val okTrue = Regex(""""ok"\s*:\s*true""")

    /** Redact MAC/serial-like tokens; returns the text and how many were masked. */
    fun redact(text: String): Pair<String, Int> {
        var masked = 0
        var out = macPattern.replace(text) { masked++; "[redacted]" }
        out = serialPattern.replace(out) { masked++; "[redacted]" }
        return out to masked
    }

    fun buildPayload(
        category: String,
        description: String,
        contact: String,
        summary: Summary,
        now: Instant = Instant.now(),
    ): JsonObject {
        val needModel = category == "connect" && summary.model == null &&
            summary.chip == null && summary.firmware == null && !summary.demo
        require(validate(category, description, contact, summary.saidModel, needModel) == null) {
            "invalid report" }
        val (cleanDescription, maskedDesc) = redact(description.trim())
        val (cleanSaidName, maskedName) = cleanSaidName(summary.saidName)
        val masked = maskedDesc + maskedName
        val saidModel = summary.saidModel?.trim()?.take(MODEL_NAME_MAX)?.ifEmpty { null }
        val cleanContact = redact(contact.replace(whitespaceRun, " ").trim()).first
        val hasDevice = summary.chip != null || summary.model != null || summary.firmware != null
        return buildJsonObject {
            put("schema", SCHEMA)
            put("createdAt", DateTimeFormatter.ISO_INSTANT.format(now.truncatedTo(ChronoUnit.SECONDS)))
            put("locale", "en")
            put("category", category)
            put("description", cleanDescription.take(DESCRIPTION_MAX))
            if (cleanContact.isNotEmpty()) put("contact", cleanContact.take(CONTACT_MAX))
            putJsonObject("context") { put("source", "android-app") }
            putJsonObject("diagnostics") {
                putJsonObject("app") {
                    put("version", summary.appVersion.ifBlank { "unknown" }.take(40))
                    put("commit", null as String?)
                    put("mode", "android")
                    put("path", "advanced")
                    put("tab", "advanced")
                }
                putJsonObject("platform") {
                    put("userAgent", "AirRepsStudio Android ${summary.appVersion} (${summary.platform})".take(600))
                    put("browser", "android-app")
                    put("os", summary.os.take(200))
                    put("language", summary.language.take(40))
                    put("viewport", "")
                    put("touch", true)
                    put("online", true)
                    put("secureContext", true)
                    put("webSerial", false)
                    put("webBluetooth", true)
                }
                putJsonObject("connection") {
                    put("state", if (summary.connected) "connected" else "disconnected")
                    if (summary.demo) put("transport", "demo") else put("transport", null as String?)
                    put("transportName", if (summary.demo) "demo" else "bluetooth-spp")
                    put("demo", summary.demo)
                    put("connectedForSec", null as Int?)
                    put("lastError", null as String?)
                    if (hasDevice) put("lastFamily", "yfy") else put("lastFamily", null as String?)
                    put("bridge", null as String?)
                    put("firmwareUpdateInProgress", false)
                }
                if (!hasDevice) {
                    put("device", null as String?)
                } else {
                    putJsonObject("device") {
                        put("family", "yfy")
                        put("model", summary.model)
                        put("modelId", summary.modelId)
                        put("modelNumber", null as String?)
                        put("chip", summary.chip)
                        putJsonObject("firmware") {
                            put("primary", summary.firmware)
                            summary.headsetFirmware?.let { put("headset", it) }
                        }
                        put("bluetoothName", null as String?)
                        putJsonObject("identifiers") {}
                        putJsonObject("battery") {
                            put("left", summary.batteryLeft)
                            put("right", summary.batteryRight)
                            put("case", summary.batteryCase)
                        }
                        put("linked", summary.connected)
                        putJsonObject("flags") {
                            if (summary.lastKnown) put("lastKnown", true)
                            summary.listeningMode?.let { put("listeningMode", it) }
                            summary.qcVerdict?.let { put("qcVerdict", it.take(300)) }
                            put("demo", summary.demo)
                        }
                    }
                }
                saidModel?.let { put("saidModel", it) }
                cleanSaidName?.let { put("saidName", it) }
                put("settings", null as String?)
                putJsonArray("log") {}
                putJsonArray("errors") {}
                putJsonObject("redaction") {
                    put("version", 1)
                    put("masked", masked)
                }
            }
            putJsonArray("attachments") {}
        }
    }

    private val pretty = Json { prettyPrint = true }
    fun payloadJson(payload: JsonObject): String = pretty.encodeToString(JsonObject.serializer(), payload)

    /** String-only API for the app UI (no serialization types leak across modules). */
    fun payloadJson(category: String, description: String, contact: String, summary: Summary): String =
        payloadJson(buildPayload(category, description, contact, summary))

    fun submit(category: String, description: String, contact: String, summary: Summary): Result =
        submit(buildPayload(category, description, contact, summary))

    /** Multipart body: `report` JSON file part + empty `website` honeypot. No Turnstile field (soft upstream). */
    fun multipartBody(payload: JsonObject, boundary: String): ByteArray {
        val out = ByteArrayOutputStream()
        fun write(text: String) = out.write(text.toByteArray(Charsets.UTF_8))
        write("--$boundary\r\n")
        write("Content-Disposition: form-data; name=\"report\"; filename=\"report.json\"\r\n")
        write("Content-Type: application/json\r\n\r\n")
        write(Json.encodeToString(JsonObject.serializer(), payload))
        write("\r\n--$boundary\r\n")
        write("Content-Disposition: form-data; name=\"website\"\r\n\r\n")
        write("\r\n--$boundary--\r\n")
        return out.toByteArray()
    }

    /** Blocking POST (call from IO). 45 s connect/read timeouts, like upstream. */
    fun submit(payload: JsonObject, endpoint: String = ENDPOINT): Result {
        val boundary = "----AirRepsStudio" + System.nanoTime().toString(16)
        val body = multipartBody(payload, boundary)
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 45_000
                readTimeout = 45_000
                doOutput = true
                setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "AirRepsStudio-Android")
                setFixedLengthStreamingMode(body.size)
            }
            conn.outputStream.use { it.write(body) }
            val status = conn.responseCode
            val text = runCatching {
                (if (status in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader()?.use { it.readText() } ?: ""
            }.getOrDefault("")
            val id = REPORT_ID.find(text)?.value
            when {
                status in 200..299 && id != null && okTrue.containsMatchIn(text) -> Result.Sent(id)
                status == 429 -> Result.Failed(Failure.RATE_LIMITED, status)
                status == 413 -> Result.Failed(Failure.TOO_LARGE, status)
                status >= 500 || status in 200..299 -> Result.Failed(Failure.SERVER, status)
                else -> Result.Failed(Failure.REJECTED, status)
            }
        } catch (e: java.net.UnknownHostException) {
            Result.Failed(Failure.OFFLINE, detail = e.message?.take(200))
        } catch (e: Exception) {
            Result.Failed(Failure.NETWORK, detail = e.message?.take(200))
        } finally {
            conn?.disconnect()
        }
    }
}
