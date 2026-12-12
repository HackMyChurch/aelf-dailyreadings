package co.epitre.aelf_lectures.bible.ui

/**
 * A (chapterStart, verseStart, chapterEnd, verseEnd) range parsed from a
 * reference string. verseStart/verseEnd are verse numbers (0 = the ref-less
 * prelude verse). verseEnd == [Int.MAX_VALUE] means "to the last verse".
 */
private data class RefRange(
    val chapterStart: Int,
    val verseStart: Int,
    val chapterEnd: Int,
    val verseEnd: Int,
)

/**
 * Returns the set of verse numbers in [chapterRef] that are covered by
 * [reference], matching the behavior of `chapter.js:
 * highlight_reference_for_chapter()`.
 *
 * The reference is a chapter/verse range string as produced by the office
 * (`Lecture.reference`) or search (`BibleSearchFragment`). Examples:
 * - `"5,2-8,15"` in chapter `"5"` → {2,3,4,5,6,7,8,15}
 * - `"3"` in chapter `"5"` → {}
 * - `"3-5"` in chapter `"4"` → all verses in chapter 4
 * - `"1,3-5;2,4"` in chapter `"1"` → {3,4,5}
 *
 * @param reference  the reference string (e.g. `"5,2-8,15"`); may be empty
 * @param chapterRef the current chapter ref (e.g. `"5"`); must start with a digit
 * @return the set of verse numbers to highlight in this chapter
 */
fun referenceVerseNumbers(reference: String, chapterRef: String): Set<Int> {
    if (reference.isEmpty() || chapterRef.isEmpty()) return emptySet()
    val chapterNum = chapterRef.takeWhile { it.isDigit() }.toIntOrNull()
        ?: return emptySet()
    val ranges = parseReference(reference)
    if (ranges.isEmpty()) return emptySet()

    return buildSet {
        for (r in ranges) {
            if (chapterNum < r.chapterStart || chapterNum > r.chapterEnd) continue
            val start = if (chapterNum == r.chapterStart) r.verseStart else 0
            val end = if (chapterNum == r.chapterEnd) minOf(r.verseEnd, 300) else 300
            addAll(start..end)
        }
    }
}

/**
 * Port of `chapter.js: parse_reference()`.
 *
 * A state machine that parses a reference string into chapter/verse ranges.
 * Supported formats:
 * - `5` → entire chapter 5
 * - `5,2` → verse 2 of chapter 5
 * - `5,2-8` → verses 2-8 of chapter 5
 * - `5,2,3,4` → verses 2, 3, 4 of chapter 5
 * - `1,3-5;2,4` → verses 3-5 of ch1, verse 4 of ch2
 */
private fun parseReference(reference: String): List<RefRange> {
    // Strip trailing letters (e.g. "5a" → "5"), matching JS `replace(/[a-z]*/g, "")`.
    val input = reference.replace(Regex("[a-z]*"), "")
    if (input.isEmpty()) return emptyList()

    val ranges = mutableListOf<RefRange>()
    var rest = input
    var state = 0 // 0=chapter_start, 1=verse_start, 2=verse_end, 3=chapter_end
    var current: RefRange? = null

    val chunkRe = Regex("^([0-9]+)(.?)(.*)$")
    loop@ while (rest.isNotEmpty()) {
        val m = chunkRe.find(rest) ?: break
        val num = m.groupValues[1].toInt()
        val sep = m.groupValues[2]
        rest = m.groupValues[3]

        when (state) {
            0 -> { // chapter_start
                val r = RefRange(num, 0, num, Int.MAX_VALUE)
                current = r
                when (sep) {
                    "" -> { ranges.add(r); current = null; rest = "" }
                    "," -> state = 1
                    "-" -> state = 3
                    else -> break@loop
                }
            }
            1 -> { // verse_start
                if (current == null) break@loop
                val c = current
                val r = c.copy(verseStart = num, verseEnd = num)
                current = r
                when (sep) {
                    "" -> { ranges.add(r); current = null; rest = "" }
                    ".", "," -> {
                        ranges.add(r)
                        current = RefRange(c.chapterStart, 0, c.chapterEnd, Int.MAX_VALUE)
                    }
                    ";" -> { ranges.add(r); current = null; state = 0 }
                    "-" -> state = 2
                    else -> break@loop
                }
            }
            2 -> { // verse_end
                if (current == null) break@loop
                val c = current
                val r = c.copy(verseEnd = num)
                current = r
                when (sep) {
                    "" -> { ranges.add(r); current = null; rest = "" }
                    ".", "," -> {
                        ranges.add(r)
                        current = RefRange(c.chapterStart, 0, c.chapterEnd, Int.MAX_VALUE)
                        state = 1
                    }
                    ";" -> { ranges.add(r); current = null; state = 0 }
                    else -> break@loop
                }
            }
            3 -> { // chapter_end
                if (current == null) break@loop
                val c = current
                val r = c.copy(chapterEnd = num, verseEnd = Int.MAX_VALUE)
                current = r
                when (sep) {
                    "" -> { ranges.add(r); current = null; rest = "" }
                    "," -> state = 2
                    "." -> {
                        ranges.add(r)
                        current = RefRange(num, 0, num, Int.MAX_VALUE)
                        state = 1
                    }
                    ";" -> { ranges.add(r); current = null; state = 0 }
                    else -> break@loop
                }
            }
            else -> break@loop
        }
    }

    current?.let { ranges.add(it) }
    return ranges
}
