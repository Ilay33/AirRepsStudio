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

/**
 * How much a wish asks for, on this app's existing magnitude scale: slight was 1.5 dB, the default
 * 3 dB and strong 4.5 dB, so those stay ([SUBTLE]/[MODERATE]/[STRONG]) and [TINY] sits under slight
 * at 1 dB instead of taking over the old slight value. Upstream FlyEQ's parametric scale
 * (tiny 1.5 / subtle 2.5 / moderate 4 / strong 6) is not copied: these deltas are graphic-band peaks
 * and the panel's strength scale multiplies them again.
 */
enum class DescribeIntensity(val magnitudeDb: Double) {
    TINY(1.0), SUBTLE(1.5), MODERATE(3.0), STRONG(4.5)
}

/** Which way a wish wants a region moved; also the answer to [DescribeResult.asksDirection]. */
enum class DescribeDirection { MORE, LESS }

/** Where a matched phrase sits in the typed text, for highlighting it in context. */
data class DescribeSpan(val start: Int, val length: Int)

/**
 * One understood change: [deltaDb] is the signed peak change before the strength scale. [span] is
 * the region words in the typed text and [cues] the amount/direction words that went with them
 * ("a bit", "more"); both are null/empty when lowercasing changed the text length.
 */
data class DescribeIntent(
    val region: DescribeRegion,
    val deltaDb: Double,
    val intensity: DescribeIntensity = DescribeIntensity.MODERATE,
    val gentle: Boolean = false,
    val span: DescribeSpan? = null,
    val cues: List<DescribeSpan> = emptyList(),
)

/**
 * What "Describe your sound" understood, on-device only: a list of region changes and, when the text
 * names a factory preset ("I like Pure Voice but less shrill"), that preset as the starting base.
 */
data class DescribeResult(
    val intents: List<DescribeIntent>,
    val basePreset: EQPreset? = null,
    /**
     * The wish names this region and that it should change, but not which way ("a subtle change to
     * the bass"): the UI asks "more or less?" and parses again with that answer as `assuming`.
     * Only set when nothing concrete was understood, so a candidate is never half-guessed.
     */
    val asksDirection: DescribeRegion? = null,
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
        // Sibilance phrases first and longest: "harsh S sounds" is one complaint, so its span claims
        // the "harsh" inside it instead of counting harshness as a second change.
        Rule(DescribeRegion.SHRILL, listOf("harsh s sounds", "harsh s sound", "sharp s sounds", "sharp s sound",
            "scharfe s", "scharfes s", "harsh s", "sharp s", "das s", "the s", " s sounds", " s sound",
            " s-sounds", " s-sound", " s laut", " s laute", " s lauten", "sibilance", "sibilant", "fizzy", "fizz",
            "shrill", "harsh", "piercing", "sharp", "צורם", "צורמים", "צורמות", "חד מדי", "schrill", "scharf", "harsch",
            "zischel", "zisch"), -3.0),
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

    // Bare "S" references only count when the S stands alone, not inside "the sound" / "das sind".
    private val boundaryPhrases = setOf("harsh s sounds", "harsh s sound", "sharp s sounds", "sharp s sound",
        "scharfe s", "scharfes s", "harsh s", "sharp s", "das s", "the s", " s sounds", " s sound",
        " s-sounds", " s-sound", " s laut", " s laute", " s lauten")

    private val lessWords = listOf("less", "reduce", "lower", "cut", "too much", "too many", "overpowering", "dominates",
        "tame", "calm", "remove", "quieter", "softer", "lighter", "attenuat", "dial back", "ease off", "back off",
        "decrease", "excess", "too loud", "too strong", "too intense", "not so much", "not that much",
        "פחות", "להוריד", "להנמיך", "להחליש", "יותר מדי", "מדי", "too ",
        "weniger", "reduzier", "zu viel", "zuviel", "senken", "senk", "leiser", "zu laut", "zu stark", "zu krass",
        "zu heftig", "dämpfen", "zähmen", "runter", "nervt", "stört", "zurück", "absenken", "verringer",
        "abschwäch", "schwächer", "übermächtig", "nicht so viel", "nicht so stark", "weniger stark")
    private val moreWords = listOf("more", "increase", "raise", "boost", "not enough", "lacking", "lacks", "missing",
        "weak", "louder", "stronger", "add", "enhance", "emphasi", "extra ", "too quiet", "barely any", "hardly any",
        "underwhelming",
        "יותר", "להוסיף", "להגביר", "לחזק", "חסר", "חלש",
        "mehr", "erhöhen", "erhöh", "fehlt", "fehlen", "mangelt", "zu wenig", "schwach", "lauter", "stärker",
        "kräftiger", "anheb", "verstärk", "hochdreh", "aufdreh", "rauf", "zu leise", "nicht genug")

    // "turn the bass up", "dreh die Höhen runter": the small word after the verb says which way.
    private val turnVerbs = listOf("turn", "bring", "dial", "crank", "bump", "pull", "push", "tone",
        "dreh", "zieh", "schraub", "heb")
    private val turnUp = setOf("up", "hoch", "auf", "an")
    private val turnDown = setOf("down", "back", "ab", "runter")

    /**
     * How much, as whole words ("leicht" is not in "vielleicht"), English and German plus the Hebrew
     * amounts that were already here. Where two overlap the longer one counts ("quite a bit" over
     * "a bit", "ganz leicht" over "leicht"), per clause, so each part of a wish has its own amount.
     */
    private val amounts: List<Pair<String, DescribeIntensity>> = listOf(
        DescribeIntensity.TINY to listOf(
            "a tiny bit", "tiny bit", "tiny", "a teeny bit", "a wee bit", "a touch", "a tad", "tad", "a hair",
            "a smidge", "a smidgen", "a hint", "a pinch", "a dash", "ever so slightly", "very slightly",
            "very slight", "very subtle", "very subtly", "very gently", "minimal", "minimally",
            "einen hauch", "hauch", "einen tick", "einen ticken", "tick", "ticken", "eine spur", "ne spur",
            "eine nuance", "eine prise", "kaum merklich", "ganz leicht", "ganz leichte", "ganz leichten",
            "ganz sanft", "ganz dezent", "ganz kleines bisschen", "ein ganz kleines bisschen",
            "ein klitzekleines bisschen", "ein klein wenig", "klein wenig", "טיפה", "טיפונת", "ממש קצת",
        ),
        DescribeIntensity.SUBTLE to listOf(
            // common typos first, as upstream has them
            "a bitt", "bitt", "abit", "a litle", "a litte", "slighly", "slighty", "sligthly",
            "ein bischen", "bischen", "ein bißchen", "bißchen", "bisschn", "bissle", "bissel",
            "a bit", "a little", "a little bit", "little bit", "bit", "slightly", "slight", "somewhat",
            "some more", "a notch", "small", "minor", "mildly", "kinda", "kind of", "sort of", "subtle",
            "subtly", "not much more", "not much less", "not a lot more", "not a lot less", "not a lot",
            "ein bisschen", "bisschen", "ein bisserl", "bisserl", "bissl", "bissi", "bisschen was", "etwas",
            "leicht", "leichte", "leichten", "leichter", "leichtes", "ein wenig", "kleine", "kleinen",
            "nicht viel mehr", "קצת", "מעט",
        ),
        DescribeIntensity.MODERATE to listOf(
            "quite a bit", "a good bit", "a fair bit", "a decent amount", "quite", "noticeably", "noticeable",
            "moderately", "moderate", "ein gutes stück", "ein ganzes stück", "ziemlich", "spürbar", "merklich",
            "די הרבה",
        ),
        DescribeIntensity.STRONG to listOf(
            "alot", "a lot", "lots", "a ton", "tons", "loads", "much more", "much less", "much too", "far more",
            "far less", "far too", "way too", "way more", "way less", "way", "very", "super", "mega", "really",
            "extreme", "extremely", "massive", "massively", "heavily", "hugely", "huge", "big", "significantly",
            "considerably", "substantially", "drastically",
            "viel zu", "viel mehr", "viel weniger", "sehr", "extrem", "extreme", "extremen", "extremer",
            "richtig", "total", "voll", "übelst", "massiv", "massive", "massiven", "deutlich", "erheblich",
            "wesentlich", "ordentlich", "kräftig", "einiges", "drastisch", "gewaltig", "הרבה", "מאוד",
        ),
    ).flatMap { (size, list) -> list.map { it to size } }.sortedByDescending { it.first.length }

    /** Say that something should change, not which way. */
    private val changeWords = listOf("change", "adjust", "tweak", "alter", "modif", "fine-tune",
        "änder", "anpass", "justier", "לשנות", "שינוי", "תשנה", "לכוון")

    // "ohne zu übertreiben" / "sanft" / "not too much": keep it gentle, so the amount drops to subtle
    // (a tiny amount stays tiny). The "too much" inside "not too much" is not a reduce cue.
    private val gentleCues = listOf("ohne zu übertreiben", "ohne sie zu übertreiben", "nicht übertreiben",
        "nicht übertrieben", "sanft", "dezent", "nicht nervig", "nicht zu viel", "natürlich", "subtle",
        "not too much", "keep it natural", "gentle", "gently", "behutsam", "בעדינות", "לא להגזים", "בלי להגזים")

    // "not so / nicht so <quality>" softens one notch; explicit amounts ("not so much") do not.
    private val softenCues = listOf("nicht ganz so", "nicht so", "not quite so", "not so", "not as", "ned so")
    private val softenExclude = listOf("nicht so viel", "nicht so stark", "not so much", "not that much")

    /** A matched phrase in the padded lowercase text; spans shift by one back to the typed text. */
    private data class Match(val start: Int, val end: Int) {
        val length: Int get() = end - start
    }

    private fun occurrences(phrase: String, text: String, from: Int, to: Int): List<Match> {
        val out = ArrayList<Match>()
        var at = text.indexOf(phrase, from)
        while (at >= 0 && at + phrase.length <= to) {
            out.add(Match(at, at + phrase.length))
            at = text.indexOf(phrase, at + 1)
        }
        return out
    }

    /** Whole-word occurrences: a letter on either side means the phrase is part of another word. */
    private fun wholeWordOccurrences(phrase: String, text: String, from: Int, to: Int): List<Match> =
        occurrences(phrase, text, from, to).filter { m ->
            (m.start == 0 || !text[m.start - 1].isLetter()) &&
                (m.end >= text.length || !text[m.end].isLetter())
        }

    /** Amounts in one clause: longest whole-word phrase wins where phrases overlap. */
    private fun amountsIn(text: String, from: Int, to: Int): List<Pair<Match, DescribeIntensity>> {
        val found = ArrayList<Pair<Match, DescribeIntensity>>()
        for ((phrase, intensity) in amounts) {
            for (m in wholeWordOccurrences(phrase, text, from, to)) {
                if (found.any { it.first.start < m.end && m.start < it.first.end }) continue
                found.add(m to intensity)
            }
        }
        return found.sortedBy { it.first.start }
    }

    /** Expand a match to the whole word(s) it touches ("vocal" in "vocals", "reduzier" in "reduzieren"). */
    private fun wholeWord(m: Match, text: String): Match {
        var lo = m.start
        var hi = m.end
        while (lo < hi && !text[lo].isLetter()) lo++
        while (hi > lo && !text[hi - 1].isLetter()) hi--
        while (lo > 0 && text[lo - 1].isLetter()) lo--
        while (hi < text.length && text[hi].isLetter()) hi++
        return Match(lo, hi)
    }

    /** Clause ranges in the padded text, split on punctuation and joining words, in reading order. */
    private fun clauseRanges(text: String): List<IntRange> {
        val cuts = listOf(",", ";", "\n", " and ", " but ", " then ", " plus ",
            " und ", " aber ", " dann ", " jedoch ", " וגם ", " אבל ")
        val ranges = ArrayList<IntRange>()
        var start = 0
        var i = 0
        while (i < text.length) {
            val cut = cuts.firstOrNull { text.startsWith(it, i) }
            if (cut == null) {
                i++
            } else {
                if (i > start) ranges.add(start until i)
                i += cut.length
                start = i
            }
        }
        if (start < text.length) ranges.add(start until text.length)
        return ranges
    }

    /** "turn the bass up" in one clause: the direction word after a turn verb, if there is one. */
    private fun turnDirection(text: String, from: Int, to: Int): Pair<Match, DescribeDirection>? {
        val words = Regex("\\p{L}+").findAll(text.substring(from, to)).toList()
        for ((index, word) in words.withIndex()) {
            if (turnVerbs.none { word.value.startsWith(it) }) continue
            for (next in words.drop(index + 1).take(6)) {
                val direction = when (next.value) {
                    in turnUp -> DescribeDirection.MORE
                    in turnDown -> DescribeDirection.LESS
                    else -> null
                } ?: continue
                return Match(from + next.range.first, from + next.range.last + 1) to direction
            }
        }
        return null
    }

    /**
     * Parses [text]. [presetNames] maps factory presets to the names this model shows (e.g. the Max
     * calls raw 2 "Pure Voice"); the display names are always recognised too. [assuming] is the
     * answer to a previous result's [DescribeResult.asksDirection]: a wish that named a region and a
     * change but no direction is then read that way.
     */
    fun parse(
        text: String,
        presetNames: Map<EQPreset, String> = emptyMap(),
        assuming: DescribeDirection? = null,
    ): DescribeResult {
        val lowered = text.lowercase()
        // Spans only line up when lowercasing kept the length (German and Hebrew text does).
        val spansReliable = lowered.length == text.length
        val lower = " " + lowered + " "
        // This model's own names first: on the Max V3 raw 2 is "Pure Voice", not the display-name raw 1.
        val base = EQPreset.entries.firstOrNull { preset ->
            presetNames[preset]?.takeIf { it.isNotBlank() }?.let { lower.contains(it.lowercase()) } == true
        } ?: EQPreset.entries.firstOrNull { preset -> lower.contains(preset.displayName.lowercase()) }

        fun spanOf(m: Match): DescribeSpan? {
            if (!spansReliable) return null
            val whole = wholeWord(m, lower)
            // The padded text is the typed text shifted by one; clamp back into it.
            val start = (whole.start - 1).coerceIn(0, text.length)
            val end = (whole.end - 1).coerceIn(start, text.length)
            return DescribeSpan(start, end - start)
        }

        val clauses = clauseRanges(lower)
        val clauseAmounts = clauses.map { amountsIn(lower, it.first, it.last + 1) }
        val gentleClauses = clauses.indices.filter { i ->
            gentleCues.any { lower.indexOf(it, clauses[i].first) in clauses[i] }
        }.toSet()
        val softened = softenCues.any { lower.contains(it) } && softenExclude.none { lower.contains(it) }
        // Words already claimed by a longer phrase ("harsh" inside "harsh S sounds") do not count again.
        val claimed = ArrayList<Pair<Match, DescribeRegion>>()
        val found = linkedMapOf<DescribeRegion, DescribeIntent>()
        var asks: DescribeRegion? = null

        for ((index, clause) in clauses.withIndex()) {
            val from = clause.first
            val to = clause.last + 1
            val clauseText = lower.substring(from, to)
            // Region rules in priority order; within a rule the longest phrase wins, so a sibilance
            // phrase claims its words before plain "harsh" can fire on its own.
            var rule: Rule? = null
            var regionMatch: Match? = null
            for (candidate in rules) {
                val match = candidate.words
                    .flatMap { phrase ->
                        occurrences(phrase, lower, from, to).filter { m ->
                            phrase !in boundaryPhrases ||
                                m.end >= lower.length || !lower[m.end].isLetter()
                        }
                    }
                    .filter { m -> claimed.none { (c, region) ->
                        region != candidate.region && m.start >= c.start && m.end <= c.end
                    } }
                    .maxWithOrNull(compareBy<Match> { it.length }.thenBy { -it.start })
                    ?: continue
                rule = candidate
                regionMatch = match
                break
            }
            val matchedRule = rule ?: continue
            val match = regionMatch ?: continue
            // A clause that only names the liked preset ("i like pure voice") is not a vocals change.
            if (matchedRule.region == DescribeRegion.VOCALS && base != null &&
                listOfNotNull(presetNames[base], base.displayName).any { clauseText.contains(it.lowercase()) } &&
                !clauseText.contains("vocal") && !clauseText.contains("קולות")
            ) continue

            val amount = clauseAmounts[index].minByOrNull { kotlin.math.abs(it.first.start - match.start) }
            // Gentle in this clause, or said afterwards on its own ("more bass, gently") when this
            // clause names no amount of its own.
            val gentle = index in gentleClauses ||
                (gentleClauses.isNotEmpty() && clauseAmounts[index].isEmpty())
            var intensity = amount?.second ?: DescribeIntensity.MODERATE
            if (gentle && intensity != DescribeIntensity.TINY) intensity = DescribeIntensity.SUBTLE
            if (softened && intensity != DescribeIntensity.TINY) {
                intensity = if (intensity == DescribeIntensity.STRONG) {
                    DescribeIntensity.MODERATE
                } else {
                    DescribeIntensity.SUBTLE
                }
            }
            val magnitude = intensity.magnitudeDb

            // Direction: the nearest boost/reduce cue to the region words in this clause. The
            // "too much" inside a gentle "not too much" is masked out first.
            val masked = clauseText.replace("not too much", "            ")
                .replace("nicht zu viel", "             ")
            fun nearestCue(words: List<String>): Match? = words
                .flatMap { occurrences(it, masked, 0, masked.length) }
                .map { Match(from + it.start, from + it.end) }
                .minByOrNull { kotlin.math.abs(it.start - match.start) }
            val turn = turnDirection(lower, from, to)
            val moreCue = listOfNotNull(
                nearestCue(moreWords),
                turn?.takeIf { it.second == DescribeDirection.MORE }?.first,
            ).minByOrNull { kotlin.math.abs(it.start - match.start) }
            val lessCue = listOfNotNull(
                nearestCue(lessWords),
                turn?.takeIf { it.second == DescribeDirection.LESS }?.first,
            ).minByOrNull { kotlin.math.abs(it.start - match.start) }
            val direction = when {
                moreCue != null && lessCue != null ->
                    if (kotlin.math.abs(moreCue.start - match.start) <
                        kotlin.math.abs(lessCue.start - match.start)
                    ) DescribeDirection.MORE else DescribeDirection.LESS
                moreCue != null -> DescribeDirection.MORE
                lessCue != null -> DescribeDirection.LESS
                else -> null
            }

            val wantsChange = amount != null || gentle ||
                changeWords.any { clauseText.contains(it) }
            val delta = if (matchedRule.complaint != null) {
                // Complaint words carry their direction; "less shrill" must not flip to a boost.
                if (matchedRule.region == DescribeRegion.FLAT) 1.0
                else matchedRule.complaint * (magnitude / 3.0)
            } else when (direction) {
                DescribeDirection.LESS -> -magnitude
                DescribeDirection.MORE -> magnitude
                null -> when {
                    // A target plus a change but no direction asks, instead of guessing.
                    wantsChange && assuming == null -> {
                        if (asks == null) asks = matchedRule.region
                        continue
                    }
                    wantsChange && assuming == DescribeDirection.LESS -> -magnitude
                    // A bare noun ("bass") reads as wanting more of it; the preview shows it first.
                    else -> magnitude
                }
            }

            claimed.add(match to matchedRule.region)
            val cues = ArrayList<DescribeSpan>()
            amount?.let { spanOf(it.first)?.let(cues::add) }
            val directionCue = when {
                matchedRule.complaint != null -> lessCue ?: moreCue
                delta < 0 -> lessCue
                else -> moreCue
            }
            // A cue inside the amount phrase ("not much more") is already shown with the amount.
            if (directionCue != null &&
                (amount == null || directionCue.start < amount.first.start ||
                    directionCue.end > amount.first.end)
            ) {
                spanOf(directionCue)?.let { if (it !in cues) cues.add(it) }
            }
            val intent = DescribeIntent(
                region = matchedRule.region,
                deltaDb = delta,
                intensity = intensity,
                gentle = gentle,
                span = spanOf(match),
                cues = cues,
            )
            val previous = found[matchedRule.region]
            found[matchedRule.region] = if (previous == null) intent
                else previous.copy(deltaDb = previous.deltaDb + delta)
        }
        return DescribeResult(
            intents = found.values.toList(),
            basePreset = base,
            asksDirection = if (found.isEmpty()) asks else null,
        )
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
