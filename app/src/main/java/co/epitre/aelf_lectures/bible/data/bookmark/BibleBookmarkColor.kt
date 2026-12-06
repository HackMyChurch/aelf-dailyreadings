package co.epitre.aelf_lectures.bible.data.bookmark

/**
 * The standard set of bookmark highlight colors offered to the user.
 *
 * A bookmark stores only its [key]; the [hex] value is what the WebView / UI
 * applies as the highlight background. [YELLOW] is the default and matches the
 * historical hard-coded highlight color (`#FFE066`).
 */
enum class BibleBookmarkColor(
    val key: String,
    val label: String,
    val hex: String,
) {
    YELLOW("yellow", "Jaune", "#FFE066"),
    GREEN("green", "Vert", "#B6E6B6"),
    BLUE("blue", "Bleu", "#B3D4FC"),
    PINK("pink", "Rose", "#FFC9DE"),
    ORANGE("orange", "Orange", "#FFD6A5"),
    PURPLE("purple", "Violet", "#DCC9F5"),
    RED("red", "Rouge", "#FFB4B4");

    companion object {
        /** Default color for new bookmarks (matches the legacy yellow highlight). */
        val DEFAULT = YELLOW

        /** The full list of colors proposed to the user, in display order. */
        val ALL: List<BibleBookmarkColor> = entries.toList()

        /**
         * Resolves a persisted [key] to a [BibleBookmarkColor].
         * Unknown or missing keys fall back to [DEFAULT] so old rows keep rendering yellow.
         */
        fun fromKey(key: String?): BibleBookmarkColor {
            if (key.isNullOrBlank()) return DEFAULT
            return entries.find { it.key.equals(key, ignoreCase = true) } ?: DEFAULT
        }
    }
}
