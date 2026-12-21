package co.epitre.aelf_lectures.bible.data.bookmark

/**
 * The standard set of bookmark highlight colors offered to the user.
 *
 * A bookmark stores only its [key]. Each color carries two values per theme:
 * - a **highlight** hex, painted behind the bookmarked text in the WebView; and
 * - an **icon** hex, used to tint the bookmark glyph in the list.
 *
 * The two themes need different values. In light mode the highlight is a pastel
 * (dark text on top) and the icon is a dark, saturated hue so it reads on the
 * cream background. In dark mode the highlight is a saturated mid-tone (light text on
 * top, WCAG AA contrast) and the icon is a light pastel so it reads on the dark
 * background.
 *
 * NOTE: the highlight hexes must stay in sync with the `.aelf-bm-{key}` rules
 * in `assets/css/theme-light.css` / `theme-dark.css`, which drive the actual
 * WebView highlight. The icon hexes are Compose-only. [YELLOW] is the default and matches the historical highlight
 * (`#FFE066` in light mode).
 */
enum class BibleBookmarkColor(
    val key: String,
    val label: String,
    val lightHighlightHex: String,
    val lightIconHex: String,
    val darkHighlightHex: String,
    val darkIconHex: String,
) {
    YELLOW("yellow", "Jaune", "#F6E06E", "#D4A000", "#8E6C07", "#FDE047"),
    ORANGE("orange", "Orange", "#F7C59F", "#D84315", "#AD4F11", "#FB923C"),
    PINK("pink", "Rose", "#F5B8CE", "#C2185B", "#C32564", "#F472B6"),
    PURPLE("purple", "Violet", "#D3C0F5", "#6A1B9A", "#8A3ECC", "#C084FC"),
    BLUE("blue", "Bleu", "#B3D9F7", "#1565C0", "#186CAD", "#7DD3FC"),
    GREEN("green", "Vert", "#B8E2B8", "#2E7D32", "#177A4C", "#6EE7B7");

    /** Highlight background hex for the WebView, per theme. */
    fun highlightHex(isDark: Boolean): String = if (isDark) darkHighlightHex else lightHighlightHex

    /** Icon tint hex for the list glyph, per theme. */
    fun iconHex(isDark: Boolean): String = if (isDark) darkIconHex else lightIconHex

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
