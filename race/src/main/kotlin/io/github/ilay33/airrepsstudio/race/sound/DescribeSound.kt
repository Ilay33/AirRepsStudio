package io.github.ilay33.airrepsstudio.race.sound

import io.github.ilay33.airrepsstudio.race.device.CloneModels
import io.github.ilay33.airrepsstudio.race.protocol.EQPreset

import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.roundToInt

/** Exact graphic-band gain: clamped to the graphic range and snapped to 0.1 dB steps. */
object GraphicGain {
    fun exact(value: Double): Double =
        if (value.isFinite()) ((value.coerceIn(GraphicEQ.MIN, GraphicEQ.MAX) * 10).roundToInt() / 10.0) else 0.0

    /** "+3.5" / "−2.0" / "0.0": one decimal, so an exact value reads as exact. */
    fun text(value: Double): String {
        val v = exact(value)
        val body = "%.1f".format(java.util.Locale.US, abs(v))
        return when {
            v > 0 -> "+$body"
            v < 0 -> "−$body"
            else -> body
        }
    }

    /** Parses typed gain text ("3.5", "-2", "+4,5"); null when it is not a number. Result is [exact]. */
    fun parse(text: String): Double? =
        text.trim().replace('−', '-').replace(',', '.').toDoubleOrNull()?.let(::exact)
}

/** A sound region a plain-words description can point at. The UI localises these. */
enum class DescribeRegion { BASS, PUNCH, MUDDY, VOCALS, SHRILL, TREBLE, WARM, THIN, DULL, FLAT }

/** One understood change: [deltaDb] is the signed peak change before the strength scale. */
data class DescribeIntent(val region: DescribeRegion, val deltaDb: Double)

/**
 * What "Describe your sound" understood, on-device only: a list of region changes and, when the text
 * names a factory preset ("I like Pure Voice but less shrill"), that preset as the starting base.
 */
data class DescribeResult(
    val intents: List<DescribeIntent>,
    val basePreset: EQPreset? = null,
) {
    val understood: Boolean get() = intents.isNotEmpty() || basePreset != null

    /**
     * The candidate EQ at [strength] (gentler < 1 < stronger). With a named base the curve starts flat
     * on that preset; otherwise it starts from [eq]'s current curve. Always a 10-band graphic EQ with
     * 0.1 dB gains, so the editor shows exactly what was understood.
     */
    fun applyTo(eq: CustomEQ, strength: Double = 1.0): CustomEQ {
        val start = when {
            basePreset != null -> List(GraphicEQ.frequencies.size) { 0.0 }
            GraphicEQ.matches(eq.bands) -> eq.bands.map { it.gain }
            else -> GraphicEQ.approximating(eq.bands).map { it.gain }
        }
        val gains = start.toMutableList()
        for (intent in intents) {
            val weights = DescribeSound.weights(intent.region)
            for (i in gains.indices) gains[i] += weights[i] * intent.deltaDb * strength
            if (intent.region == DescribeRegion.FLAT) {
                // "More natural/flat": pull what is there toward 0 dB instead of adding a shape.
                for (i in gains.indices) gains[i] *= (1.0 - 0.35 * strength).coerceIn(0.0, 1.0)
            }
        }
        return eq.copy(
            bands = GraphicEQ.bands(gains.map(GraphicGain::exact)),
            mode = EQMode.GRAPHIC,
            base = basePreset ?: eq.base,
        ).sanitized
    }
}

/**
 * Plain-words EQ parser (English, plus Hebrew and German keywords). No network, no model: keyword
 * clauses like "too much bass", "vocals are shrill", "more punch, less muddy" become region deltas.
 * A complaint word (shrill, muddy, dull…) already carries its correction direction, so
 * "less shrill" and "shrill" both cut the presence/treble.
 */
object DescribeSound {
    /** Share of a region's peak delta per graphic band (32 Hz … 16 kHz). */
    fun weights(region: DescribeRegion): DoubleArray = when (region) {
        DescribeRegion.BASS -> doubleArrayOf(1.0, 0.9, 0.6, 0.25, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0)
        DescribeRegion.PUNCH -> doubleArrayOf(0.3, 1.0, 0.7, 0.2, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0)
        DescribeRegion.MUDDY -> doubleArrayOf(0.0, 0.2, 0.6, 1.0, 0.7, 0.2, 0.0, 0.0, 0.0, 0.0)
        DescribeRegion.VOCALS -> doubleArrayOf(0.0, 0.0, 0.0, 0.2, 0.6, 1.0, 0.8, 0.3, 0.0, 0.0)
        DescribeRegion.SHRILL -> doubleArrayOf(0.0, 0.0, 0.0, 0.0, 0.0, 0.2, 0.5, 1.0, 0.9, 0.4)
        DescribeRegion.TREBLE -> doubleArrayOf(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.15, 0.4, 0.85, 1.0)
        DescribeRegion.WARM -> doubleArrayOf(0.7, 0.7, 0.4, 0.1, 0.0, 0.0, 0.0, -0.2, -0.5, -0.6)
        DescribeRegion.THIN -> doubleArrayOf(0.8, 0.8, 0.6, 0.4, 0.1, 0.0, 0.0, 0.0, 0.0, 0.0)
        DescribeRegion.DULL -> doubleArrayOf(0.0, 0.0, 0.0, 0.0, 0.1, 0.3, 0.6, 0.8, 0.9, 0.8)
        DescribeRegion.FLAT -> DoubleArray(10)
    }

    private data class Rule(val region: DescribeRegion, val words: List<String>, val complaint: Double?)

    // Order matters: "vocals shrill" must hit SHRILL before VOCALS. [complaint] is the signed peak
    // correction when the word itself is the problem; null means direction comes from more/less.
    private val rules = listOf(
        Rule(DescribeRegion.SHRILL, listOf("shrill", "harsh", "sibilant", "piercing", "sharp", "צורם", "צורמים", "צורמות", "חד מדי", "schrill", "scharf", "harsch"), -3.0),
        Rule(DescribeRegion.MUDDY, listOf("muddy", "boomy", "bloated", "muffled bass", "בוצי", "מהדהד", "matschig", "dröhnend", "wummernd"), -3.0),
        Rule(DescribeRegion.DULL, listOf("dull", "muffled", "veiled", "lifeless", "עמום", "חנוק", "dumpf", "matt"), 3.0),
        Rule(DescribeRegion.THIN, listOf("thin", "tinny", "no body", "דק", "רזה", "dünn", "blechern"), 3.0),
        Rule(DescribeRegion.PUNCH, listOf("punch", "kick", "slam", "פאנץ", "בעיטה", "druck", "kickbass"), null),
        Rule(DescribeRegion.BASS, listOf("bass", "low end", " sub ", "באס", "בס", "נמוכים", "bass", "tiefen"), null),
        Rule(DescribeRegion.VOCALS, listOf("vocal", "voice", "singing", "singer", " mid ", "mids", "קולות", "שירה", "זמר", "אמצע", "gesang", "stimme", "mitten"), null),
        Rule(DescribeRegion.TREBLE, listOf("treble", "highs", "bright", " air ", "sparkle", "גבוהים", "בהיר", "höhen", " hell ", "heller"), null),
        Rule(DescribeRegion.WARM, listOf("warm", "warmth", "חם", "חמימות", "warm", "wärme"), null),
        Rule(DescribeRegion.FLAT, listOf("flat", "natural", "neutral", "balanced", "טבעי", "מאוזן", "שטוח", "neutral", "ausgewogen", "flach"), 1.0),
    )

    private val lessWords = listOf("less", "reduce", "lower", "cut", "too much", "too many", "overpowering", "dominates",
        "פחות", "להוריד", "יותר מדי", "מדי", "too ", "weniger", "reduzier", "zu viel", "senken")
    private val moreWords = listOf("more", "increase", "raise", "boost", "not enough", "lacking", "missing", "weak", "needs",
        "יותר", "להוסיף", "חסר", "חלש", "mehr", "erhöhen", "fehlt", "zu wenig", "schwach")
    private val slightWords = listOf("a bit", "a little", "slightly", "bit ", "קצת", "מעט", "etwas", "ein bisschen", "leicht")
    private val strongWords = listOf("much more", "much less", "a lot", "very", "way", "really", "הרבה", "מאוד", "sehr", "deutlich")

    /**
     * Parses [text]. [presetNames] maps factory presets to the names this model shows (e.g. the Max
     * calls raw 2 "Pure Voice"); the display names are always recognised too.
     */
    fun parse(text: String, presetNames: Map<EQPreset, String> = emptyMap()): DescribeResult {
        val lower = " " + text.lowercase().trim() + " "
        // This model's own names first: on the Max V3 raw 2 is "Pure Voice", not the display-name raw 1.
        val base = EQPreset.entries.firstOrNull { preset ->
            presetNames[preset]?.takeIf { it.isNotBlank() }?.let { lower.contains(it.lowercase()) } == true
        } ?: EQPreset.entries.firstOrNull { preset -> lower.contains(preset.displayName.lowercase()) }
        val clauses = lower.split(',', ';', '\n')
            .flatMap { it.split(" and ", " but ", " וגם ", " אבל ", " und ", " aber ") }
        val found = linkedMapOf<DescribeRegion, Double>()
        for (clause in clauses) {
            val rule = rules.firstOrNull { r -> r.words.any { clause.contains(it) } } ?: continue
            // A clause that only names the liked preset ("i like pure voice") is not a vocals change.
            if (rule.region == DescribeRegion.VOCALS && base != null &&
                listOfNotNull(presetNames[base], base.displayName).any { clause.contains(it.lowercase()) } &&
                !clause.contains("vocal") && !clause.contains("קולות")
            ) continue
            val magnitude = when {
                slightWords.any { clause.contains(it) } -> 1.5
                strongWords.any { clause.contains(it) } -> 4.5
                else -> 3.0
            }
            val delta = if (rule.complaint != null) {
                // Complaint words carry their direction; "less shrill" must not flip to a boost.
                if (rule.region == DescribeRegion.FLAT) 1.0 else rule.complaint * (magnitude / 3.0)
            } else when {
                lessWords.any { clause.contains(it) } -> -magnitude
                moreWords.any { clause.contains(it) } -> magnitude
                // A bare noun ("bass") reads as wanting more of it; the preview shows it before keeping.
                else -> magnitude
            }
            found[rule.region] = (found[rule.region] ?: 0.0) + delta
        }
        return DescribeResult(found.map { (region, delta) -> DescribeIntent(region, delta) }, base)
    }
}

/**
 * Cross-model import estimate: a preset made for the Max V3 (over-ear) does not land the same on the
 * Pro 2 V5.3 (in-ear), and the other way round. This is a gentle, labelled estimate — a small tilt
 * plus pulling extreme gains in — never a measured correction.
 */
object PresetAdapt {
    enum class Family { MAX_V3, PRO2_V53, OTHER }

    /** Model family from a [CloneModels] id and/or the origin device name a preset carries. */
    fun family(modelId: String?, deviceName: String? = null): Family {
        val id = modelId?.lowercase().orEmpty()
        val name = deviceName?.lowercase().orEmpty()
        return when {
            id.contains("max-v3") || name.contains("max v3") -> Family.MAX_V3
            id.contains("pro2-v5.3") || name.contains("pro 2 v5.3") -> Family.PRO2_V53
            else -> Family.OTHER
        }
    }

    /** True when [preset] was made for the other known family than [myModelId]. */
    fun applies(preset: SharedPreset, myModelId: String?): Boolean {
        val from = family(preset.origin?.model, preset.origin?.device)
        val to = family(myModelId)
        return from != Family.OTHER && to != Family.OTHER && from != to
    }

    // Correction (dB) at the graphic frequencies when moving Max V3 -> Pro 2 V5.3: the over-ear seal
    // keeps sub-bass the in-ear loses, and its presence reads softer. The reverse move negates it.
    private val maxToPro = doubleArrayOf(1.5, 1.0, 0.5, 0.0, 0.0, 0.5, 0.5, 0.0, -0.5, -0.5)

    private fun correction(frequency: Double, sign: Double): Double {
        val freqs = GraphicEQ.frequencies
        if (frequency <= freqs.first()) return sign * maxToPro.first()
        if (frequency >= freqs.last()) return sign * maxToPro.last()
        val i = freqs.indices.first { freqs[it] >= frequency }
        val t = (log10(frequency) - log10(freqs[i - 1])) / (log10(freqs[i]) - log10(freqs[i - 1]))
        return sign * (maxToPro[i - 1] + t * (maxToPro[i] - maxToPro[i - 1]))
    }

    /**
     * The adapted preset, or [preset] unchanged when [applies] is false. The result is parametric so
     * 0.1 dB gains survive; the name gains an "(adapted)" suffix the caller may localise by passing
     * [nameSuffix] (empty keeps the name).
     */
    fun adapted(preset: SharedPreset, myModelId: String?, nameSuffix: String = ""): SharedPreset {
        if (!applies(preset, myModelId)) return preset
        val sign = if (family(preset.origin?.model, preset.origin?.device) == Family.MAX_V3) 1.0 else -1.0
        val bands = CustomEQ.from(preset).bands.map { band ->
            // Pull extremes in a little: the other form factor exaggerates them differently.
            val pulled = band.gain * 0.9
            band.copy(gain = GraphicGain.exact(pulled + correction(band.frequency, sign))).clamped
        }
        return preset.copy(
            name = if (nameSuffix.isEmpty()) preset.name else "${preset.name} $nameSuffix",
            curve = SharedPreset.Curve.Parametric(bands),
        ).validated()
    }
}
