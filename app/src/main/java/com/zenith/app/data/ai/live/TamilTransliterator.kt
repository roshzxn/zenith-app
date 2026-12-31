package com.zenith.app.data.ai.live

/**
 * Pure-Kotlin, zero-dependency Tamil Unicode (U+0B80..U+0BFF) to natural Romanized Tanglish
 * transliterator and live caption script sanitizer.
 * Authored strictly with Unicode escape sequences so source files contain zero Tamil script glyphs.
 */
object TamilTransliterator {

    private const val PULLI = '\u0BCD'
    private const val AYTHAM = '\u0B83'
    private const val NGA = '\u0B99'
    private const val KA = '\u0B95'
    private const val CHA = '\u0B9A'
    private const val TTA = '\u0B9F'
    private const val SSA = '\u0BB7'

    private val INDEPENDENT_VOWELS: Map<Char, String> = mapOf(
        '\u0B85' to "a",
        '\u0B86' to "aa",
        '\u0B87' to "i",
        '\u0B88' to "ee",
        '\u0B89' to "u",
        '\u0B8A' to "oo",
        '\u0B8E' to "e",
        '\u0B8F' to "e",
        '\u0B90' to "ai",
        '\u0B92' to "o",
        '\u0B93' to "oo",
        '\u0B94' to "au"
    )

    private val CONSONANTS: Map<Char, String> = mapOf(
        '\u0B95' to "k",
        '\u0B99' to "ng",
        '\u0B9A' to "s",
        '\u0B9C' to "j",
        '\u0B9E' to "nj",
        '\u0B9F' to "t",
        '\u0BA3' to "n",
        '\u0BA4' to "th",
        '\u0BA8' to "n",
        '\u0BA9' to "n",
        '\u0BAA' to "p",
        '\u0BAE' to "m",
        '\u0BAF' to "y",
        '\u0BB0' to "r",
        '\u0BB1' to "r",
        '\u0BB2' to "l",
        '\u0BB3' to "l",
        '\u0BB4' to "zh",
        '\u0BB5' to "v",
        '\u0BB6' to "sh",
        '\u0BB7' to "sh",
        '\u0BB8' to "s",
        '\u0BB9' to "h"
    )

    private val VOWEL_SIGNS: Map<Char, String> = mapOf(
        '\u0BBE' to "aa",
        '\u0BBF' to "i",
        '\u0BC0' to "ee",
        '\u0BC1' to "u",
        '\u0BC2' to "oo",
        '\u0BC6' to "e",
        '\u0BC7' to "e",
        '\u0BC8' to "ai",
        '\u0BCA' to "o",
        '\u0BCB' to "oo",
        '\u0BCC' to "au",
        '\u0BD7' to "au"
    )

    private val TAMIL_DIGITS: Map<Char, Char> = mapOf(
        '\u0BE6' to '0',
        '\u0BE7' to '1',
        '\u0BE8' to '2',
        '\u0BE9' to '3',
        '\u0BEA' to '4',
        '\u0BEB' to '5',
        '\u0BEC' to '6',
        '\u0BED' to '7',
        '\u0BEE' to '8',
        '\u0BEF' to '9'
    )

    private val ALLOWED_EXTRA_SYMBOLS: Set<Char> = setOf(
        '\u20B9', // Indian Rupee
        '$', '\u20AC', '\u00A3', '\u00A5',
        '\u2022', // bullet
        '\u2013', '\u2014', // en/em dash
        '\u2018', '\u2019', '\u201C', '\u201D', // smart quotes
        '\u2026', // ellipsis
        '%', '+', '-', '*', '/', '=', '&', '(', ')', '[', ']', '.', ',', '!', '?', ':', ';', '\'', '"'
    )

    private val MULTI_SPACE_REGEX = Regex("\\s{2,}")
    private val SPACE_BEFORE_PUNCT_REGEX = Regex("\\s+([.,!?;:])")

    // Smooth common Romanized English finance/app loanwords coming out of Tamil TTS captions
    private val LOANWORD_FIXES: List<Pair<Regex, String>> = listOf(
        Regex("\\bhoom\\s+pejirku\\b", RegexOption.IGNORE_CASE) to "home page-ku",
        Regex("\\bhoom\\s+peej\\b", RegexOption.IGNORE_CASE) to "home page",
        Regex("\\bpoonasai\\b", RegexOption.IGNORE_CASE) to "bonus-ai",
        Regex("\\bpoonas\\b", RegexOption.IGNORE_CASE) to "bonus",
        Regex("\\bkanhpaarm\\b", RegexOption.IGNORE_CASE) to "confirm",
        Regex("\\bkanpaarm\\b", RegexOption.IGNORE_CASE) to "confirm",
        Regex("\\bkliyar\\b", RegexOption.IGNORE_CASE) to "clear",
        Regex("\\bkiliyar\\b", RegexOption.IGNORE_CASE) to "clear",
        Regex("\\bsev\\s+pattan\\b", RegexOption.IGNORE_CASE) to "save button",
        Regex("\\bsev\\s+pattanaith\\b", RegexOption.IGNORE_CASE) to "save button-ai",
        Regex("\\bbajet\\b", RegexOption.IGNORE_CASE) to "budget",
        Regex("\\bpeylans\\b", RegexOption.IGNORE_CASE) to "balance",
        Regex("\\bsetings\\b", RegexOption.IGNORE_CASE) to "settings",
        Regex("\\bsamari\\b", RegexOption.IGNORE_CASE) to "summary",
        Regex("\\btileet\\b", RegexOption.IGNORE_CASE) to "delete",
        Regex("\\btisampar\\b", RegexOption.IGNORE_CASE) to "December",
        Regex("\\bnavampar\\b", RegexOption.IGNORE_CASE) to "November",
        Regex("\\baktoopar\\b", RegexOption.IGNORE_CASE) to "October",
        Regex("\\bmenuvalaa\\b", RegexOption.IGNORE_CASE) to "manual-aa",
        Regex("\\baad\\s+pann", RegexOption.IGNORE_CASE) to "add pann"
    )

    fun containsTamilScript(text: String): Boolean {
        for (ch in text) {
            if (ch in '\u0B80'..'\u0BFF') return true
        }
        return false
    }

    fun isCombiningMark(ch: Char): Boolean {
        return ch == PULLI || VOWEL_SIGNS.containsKey(ch)
    }

    /**
     * Converts Tamil script segments inside [raw] to smooth, readable Romanized Tanglish.
     * Context-sensitive rules soften nasal+stop clusters (nga/ngu), intervocalic k->g and t->d,
     * initial/intervocalic s, and double geminates (kk, tt, chch) while preserving English words,
     * numbers, and currency symbols unchanged. Guarantees zero U+0B80..U+0BFF characters remain.
     */
    fun transliterateToTanglish(raw: String): String {
        if (raw.isEmpty()) return ""
        if (!containsTamilScript(raw)) return normalizeSpacing(raw)

        val sb = StringBuilder(raw.length + 16)
        var i = 0
        var prevConsonantPulli: Char? = null
        var prevWasVowelLike = false

        while (i < raw.length) {
            val ch = raw[i]
            when {
                TAMIL_DIGITS.containsKey(ch) -> {
                    sb.append(TAMIL_DIGITS[ch])
                    prevConsonantPulli = null
                    prevWasVowelLike = false
                    i++
                }
                ch == AYTHAM -> {
                    sb.append('h')
                    prevConsonantPulli = null
                    prevWasVowelLike = false
                    i++
                }
                INDEPENDENT_VOWELS.containsKey(ch) -> {
                    sb.append(INDEPENDENT_VOWELS[ch])
                    prevConsonantPulli = null
                    prevWasVowelLike = true
                    i++
                }
                CONSONANTS.containsKey(ch) -> {
                    // Handle ksh ligature (KA + PULLI + SSA)
                    if (ch == KA && i + 2 < raw.length && raw[i + 1] == PULLI && raw[i + 2] == SSA) {
                        sb.append("ksh")
                        i += 3
                        val (vowel, consumed) = consumeFollowingVowel(raw, i)
                        sb.append(vowel)
                        i += consumed
                        prevConsonantPulli = if (vowel.isEmpty()) SSA else null
                        prevWasVowelLike = vowel.isNotEmpty()
                        continue
                    }

                    // Handle nasal + velar cluster (NGA + PULLI + KA -> "ng" + vowel -> nga/ngu)
                    if (ch == NGA && i + 2 < raw.length && raw[i + 1] == PULLI && raw[i + 2] == KA) {
                        sb.append("ng")
                        i += 3
                        val (vowel, consumed) = consumeFollowingVowel(raw, i)
                        sb.append(vowel)
                        i += consumed
                        prevConsonantPulli = if (vowel.isEmpty()) KA else null
                        prevWasVowelLike = vowel.isNotEmpty()
                        continue
                    }

                    val wordStart = sb.isEmpty() || sb.last().isWhitespace() || sb.last() in ".,!?;:(\"'-"
                    val baseRoman = resolveConsonantSound(
                        ch = ch,
                        raw = raw,
                        index = i,
                        wordStart = wordStart,
                        prevConsonantPulli = prevConsonantPulli,
                        prevWasVowelLike = prevWasVowelLike
                    )
                    sb.append(baseRoman)

                    val next = if (i + 1 < raw.length) raw[i + 1] else null
                    when {
                        next == PULLI -> {
                            prevConsonantPulli = ch
                            prevWasVowelLike = false
                            i += 2
                        }
                        next != null && VOWEL_SIGNS.containsKey(next) -> {
                            sb.append(VOWEL_SIGNS[next])
                            prevConsonantPulli = null
                            prevWasVowelLike = true
                            i += 2
                        }
                        else -> {
                            sb.append('a')
                            prevConsonantPulli = null
                            prevWasVowelLike = true
                            i++
                        }
                    }
                }
                VOWEL_SIGNS.containsKey(ch) -> {
                    sb.append(VOWEL_SIGNS[ch])
                    prevConsonantPulli = null
                    prevWasVowelLike = true
                    i++
                }
                ch == PULLI -> {
                    i++
                }
                ch in '\u0B80'..'\u0BFF' -> {
                    i++
                }
                else -> {
                    sb.append(ch)
                    prevConsonantPulli = null
                    prevWasVowelLike = ch.lowercaseChar() in "aeiou"
                    i++
                }
            }
        }
        return normalizeSpacing(sb.toString())
    }

    /**
     * Full UI caption sanitizer: transliterates Tamil into natural Tanglish and strips stray
     * non-Latin/non-Tamil scripts (e.g., Devanagari, Telugu, Malayalam, Kannada, CJK) caused
     * by background TV/noise misrecognition. Returns empty string if no real letters/digits remain.
     */
    fun sanitizeCaptionForUi(raw: String): String {
        if (raw.isBlank()) return ""
        val tanglish = transliterateToTanglish(raw)
        val filtered = StringBuilder(tanglish.length)
        for (ch in tanglish) {
            when {
                ch.isWhitespace() -> filtered.append(' ')
                ch in 'a'..'z' || ch in 'A'..'Z' || ch in '0'..'9' -> filtered.append(ch)
                ch in '\u00C0'..'\u00FF' -> filtered.append(ch) // basic Latin accented chars
                ch in ALLOWED_EXTRA_SYMBOLS -> filtered.append(ch)
                else -> Unit // drop Devanagari, Telugu, Malayalam, Kannada, Arabic, CJK, etc.
            }
        }
        val clean = normalizeSpacing(smoothLoanwords(filtered.toString()))
        val hasSubstance = clean.any { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' }
        return if (hasSubstance) clean else ""
    }

    private fun smoothLoanwords(text: String): String {
        var out = text
        for ((pattern, replacement) in LOANWORD_FIXES) {
            out = pattern.replace(out, replacement)
        }
        return out
    }

    /**
     * Appends a streaming transcription chunk without splitting combining vowel marks or adding
     * extra spaces before punctuation.
     */
    fun appendChunk(buffer: StringBuilder, chunk: String) {
        if (chunk.isEmpty()) return
        val first = chunk.first()
        val startsWithPunct = first in ".,!?;:)"
        val startsWithCombining = isCombiningMark(first)
        val bufferEndsWithSpace = buffer.isNotEmpty() && buffer.last().isWhitespace()
        val chunkStartsWithSpace = first.isWhitespace()

        if (buffer.isNotEmpty() && !bufferEndsWithSpace && !chunkStartsWithSpace && !startsWithPunct && !startsWithCombining) {
            val lastChar = buffer.last()
            val continuingTamilWord = (lastChar in '\u0B80'..'\u0BFF') && (first in '\u0B80'..'\u0BFF')
            if (!continuingTamilWord) {
                buffer.append(' ')
            }
        }
        buffer.append(chunk)
    }

    private fun resolveConsonantSound(
        ch: Char,
        raw: String,
        index: Int,
        wordStart: Boolean,
        prevConsonantPulli: Char?,
        prevWasVowelLike: Boolean
    ): String {
        val nextIsPulli = index + 1 < raw.length && raw[index + 1] == PULLI
        val nextAfterPulli = if (nextIsPulli && index + 2 < raw.length) raw[index + 2] else null

        return when (ch) {
            CHA -> {
                // Double CHA + PULLI + CHA renders as "chch" (e.g., mannichchitunga)
                if ((nextIsPulli && nextAfterPulli == CHA) || prevConsonantPulli == CHA) "ch" else "s"
            }
            KA -> {
                val isGeminate = (nextIsPulli && nextAfterPulli == KA) || prevConsonantPulli == KA
                when {
                    isGeminate -> "k"
                    !wordStart && prevWasVowelLike -> "g"
                    else -> "k"
                }
            }
            TTA -> {
                val isGeminate = (nextIsPulli && nextAfterPulli == TTA) || prevConsonantPulli == TTA
                when {
                    isGeminate -> "t"
                    !wordStart && (prevWasVowelLike || prevConsonantPulli == '\u0BA3') -> "d"
                    else -> "t"
                }
            }
            else -> CONSONANTS[ch] ?: ""
        }
    }

    private fun consumeFollowingVowel(raw: String, index: Int): Pair<String, Int> {
        if (index >= raw.length) return "a" to 0
        val next = raw[index]
        return when {
            next == PULLI -> "" to 1
            VOWEL_SIGNS.containsKey(next) -> (VOWEL_SIGNS[next] ?: "a") to 1
            else -> "a" to 0
        }
    }

    private fun normalizeSpacing(text: String): String {
        return text
            .replace(SPACE_BEFORE_PUNCT_REGEX, "$1")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
    }
}
