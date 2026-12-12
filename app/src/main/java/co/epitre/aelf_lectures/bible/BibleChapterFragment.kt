package co.epitre.aelf_lectures.bible

import android.content.Context
import android.content.SharedPreferences
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.fragment.app.Fragment
import androidx.preference.PreferenceManager
import co.epitre.aelf_lectures.bible.data.bible.BibleBook
import co.epitre.aelf_lectures.bible.data.bible.BibleController
import co.epitre.aelf_lectures.bible.data.bible.BibleVerse
import co.epitre.aelf_lectures.bible.data.bookmark.BibleBookmarkRepository
import co.epitre.aelf_lectures.bible.ui.BibleChapterScreen
import co.epitre.aelf_lectures.bible.ui.ChapterContent
import co.epitre.aelf_lectures.bible.ui.ChapterVerse
import co.epitre.aelf_lectures.bible.ui.referenceVerseNumbers
import co.epitre.aelf_lectures.settings.SettingsActivity

/**
 * Compose rendering of a Bible chapter.
 *
 * Replaces the previous WebView-based implementation (kept as
 * [BibleChapterFragmentWebView] for reference). The chapter is rebuilt from the
 * database as a [ChapterContent] (title + verses) and rendered by
 * [BibleChapterScreen]: the light/dark CSS palette is reproduced in Compose,
 * the chapter text is selectable (verse numbers excluded), and the shared
 * text-zoom preference is honored live. Pinch-to-zoom scales the text and
 * persists the zoom, mirroring ReadingPinchToZoomListener. Existing bookmarks
 * are displayed as colored highlights over the verse text (read-only; creation
 * and editing come in a later iteration).
 *
 * Deferred to a later iteration (still in [BibleChapterFragmentWebView]):
 * auto verse highlight on incoming link, keyword underline from search, and
 * the bookmark creation / edition workflow.
 */
class BibleChapterFragment : Fragment() {

    /**
     * The fragment arguments.
     *
     * Note: [ARG_HIGHLIGHT], [ARG_REFERENCE] and [ARG_BOOKMARK] are still passed
     * by [BibleChapterPagerAdapter] for the deferred highlight / auto-scroll /
     * bookmark features; they are intentionally unused until those are ported.
     */
    companion object {
        const val ARG_HIGHLIGHT = "highlight"
        const val ARG_REFERENCE = "reference"
        const val ARG_BOOKMARK = "bookmark"
        const val ARG_BOOK_REF = "book_ref"
        const val ARG_CHAPTER = "chapter"

        private val lineBreaks = Regex("[\\r\\n]+")
    }

    private val bookRef: String
        get() = arguments?.getString(ARG_BOOK_REF, "") ?: ""
    private val chapter: String
        get() = arguments?.getString(ARG_CHAPTER, "") ?: ""
    private val targetBookmarkId: String
        get() = arguments?.getString(ARG_BOOKMARK, "") ?: ""
    private val targetReference: String
        get() = arguments?.getString(ARG_REFERENCE, "") ?: ""

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        val content = loadChapterContent()
        val repo = BibleBookmarkRepository.getInstance(requireContext())

        return ComposeView(requireContext()).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                // The chapter's bookmark highlights. Seeded with the stored
                // bookmarks and kept in sync with bookmark changes (e.g. a
                // bookmark just saved from the selection context menu).
                var bookmarks by remember { mutableStateOf(loadBookmarks()) }
                DisposableEffect(repo) {
                    val listener = object : BibleBookmarkRepository.OnBookmarkChangeListener {
                        override fun onBookmarksChanged() {
                            bookmarks = repo.getBookmarksForChapter(bookRef, chapter)
                        }
                    }
                    repo.registerListener(listener)
                    onDispose { repo.unregisterListener(listener) }
                }

                // Live reading zoom (a percentage). Seeded from the shared
                // preference and kept in sync with external changes (the
                // font-size setting). The screen holds its own copy for smooth
                // pinch re-layouts and reports changes back here to persist.
                val zoom = remember { mutableIntStateOf(readingPinchToZoomLevel()) }
                val prefs = remember {
                    PreferenceManager.getDefaultSharedPreferences(
                        requireContext().applicationContext,
                    )
                }
                // Reflect external font-size changes (e.g. from the settings
                // screen) while this chapter is open.
                DisposableEffect(prefs) {
                    val listener =
                        SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
                            if (key == SettingsActivity.KEY_PREF_DISP_FONT_SIZE) {
                                zoom.intValue = prefs.getInt(
                                    SettingsActivity.KEY_PREF_DISP_FONT_SIZE, 100,
                                )
                            }
                        }
                    prefs.registerOnSharedPreferenceChangeListener(listener)
                    onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
                }
                BibleChapterScreen(
                    chapter = content,
                    zoomLevel = zoom.intValue,
                    nightMode = isNightMode(),
                    bookmarks = bookmarks,
                    targetBookmarkId = targetBookmarkId,
                    referenceVerseNumbers = referenceVerseNumbers(targetReference, chapter),
                    pinchToZoomEnabled = prefs.getBoolean(
                        SettingsActivity.KEY_PREF_DISP_PINCH_TO_ZOOM, true,
                    ),
                    onZoomChanged = { newZoom ->
                        zoom.intValue = newZoom
                        prefs.edit()
                            .putInt(SettingsActivity.KEY_PREF_DISP_FONT_SIZE, newZoom)
                            .apply()
                    },
                    bookRef = bookRef,
                    chapterRef = chapter,
                    repository = BibleBookmarkRepository.getInstance(requireContext()),
                )
            }
        }
    }

    /**
     * Rebuild the chapter from the database.
     *
     * Collapses any line breaks the DB stores into single spaces, mirroring how
     * the WebView rendered the chapter (HTML collapses consecutive whitespace).
     */
    private fun loadChapterContent(): ChapterContent {
        val ref = bookRef
        val chapter = chapter
        if (ref.isEmpty() || chapter.isEmpty()) {
            return ChapterContent(title = "", verses = emptyList())
        }

        val book = BibleBook.getBook(ref)
        var chapterRef: String = chapter
        var title: String = chapter
        try {
            val pos = book.getChapterPosition(chapter)
            val chapterObj = book.getChapter(pos)
            chapterRef = chapterObj.getChapterRef()
            title = chapterObj.getChapterName()
        } catch (e: Exception) {
            e.printStackTrace()
        }

        val verses: List<BibleVerse> = try {
            BibleController.getInstance().getBookChapterVerses(ref, chapterRef)
        } catch (e: Exception) {
            e.printStackTrace()
            emptyList()
        }

        return ChapterContent(
            title = title,
            verses = verses.map { v ->
                ChapterVerse(
                    ref = v.ref ?: "",
                    text = (v.text ?: "").replace(lineBreaks, " "),
                )
            },
        )
    }

    /**
     * The bookmarks stored for this chapter (used to paint read-only highlight
     * spans over the verse text). Returns an empty list on any error.
     *
     * Queries with the raw [chapter] argument, exactly as the legacy WebView does
     * (it saves and reads bookmarks keyed by [ARG_CHAPTER]). The pager always
     * sets [ARG_CHAPTER] to [co.epitre.aelf_lectures.bible.data.bible.BibleBookChapter.getChapterRef],
     * so this matches the ref used when bookmarks are created.
     */
    private fun loadBookmarks(): List<co.epitre.aelf_lectures.bible.data.bookmark.BibleBookmark> {
        val ref = bookRef
        val chapter = chapter
        if (ref.isEmpty() || chapter.isEmpty()) {
            return emptyList()
        }
        return try {
            BibleBookmarkRepository.getInstance(requireContext())
                .getBookmarksForChapter(ref, chapter)
        } catch (e: Exception) {
            e.printStackTrace()
            emptyList()
        }
    }

    /**
     * The reading zoom level, expressed as a percentage (e.g. 100 = default size).
     * Read live so that changing the font-size preference takes effect immediately.
     */
    private fun readingPinchToZoomLevel(): Int {
        val context = context ?: return 100
        val prefs = PreferenceManager.getDefaultSharedPreferences(
            context.applicationContext,
        )
        return prefs.getInt(SettingsActivity.KEY_PREF_DISP_FONT_SIZE, 100)
    }

    private fun isNightMode(): Boolean {
        val activity = activity ?: return false
        return (activity as? co.epitre.aelf_lectures.base.BaseActivity)?.getNightMode() ?: false
    }

    /** Dismiss the soft keyboard when this fragment stops, as the legacy fragment did. */
    override fun onStop() {
        super.onStop()
        val activity = activity ?: return
        val imm = activity.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(activity.window?.decorView?.windowToken, 0)
    }
}
