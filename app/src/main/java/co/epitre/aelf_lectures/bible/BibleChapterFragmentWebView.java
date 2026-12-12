package co.epitre.aelf_lectures.bible;

// ============================================================================
// LEGACY / REFERENCE IMPLEMENTATION — DO NOT WIRE INTO THE PAGER.
//
// This is the original WebView-based Bible chapter fragment, kept verbatim as
// reference material for the features that will be ported to Compose in a later
// iteration:
//   - pinch-to-zoom            (ReadingPinchToZoomListener)
//   - auto verse highlight on incoming link   (ARG_REFERENCE / chapter.js)
//   - automatic keyword underline from search  (ARG_HIGHLIGHT / mark.js)
//   - bookmark feature         (BibleBookmarkWebBridge + js/bookmarks.js + ActionMode)
//
// The active chapter fragment is now `BibleChapterFragment` (Compose). This
// class is intentionally left compilable but unreferenced so the JS/bridge/
// ActionMode logic above remains available while porting those features.
// ============================================================================

import android.os.Bundle;
import android.util.Log;
import android.view.ActionMode;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.webkit.WebView;

import androidx.annotation.NonNull;

import org.json.JSONArray;

import java.util.List;

import co.epitre.aelf_lectures.R;
import co.epitre.aelf_lectures.bible.data.bookmark.BibleBookmark;
import co.epitre.aelf_lectures.bible.data.bookmark.BibleBookmarkRepository;
import co.epitre.aelf_lectures.bible.data.bookmark.BibleBookmarkWebBridge;
import co.epitre.aelf_lectures.bible.data.bible.BibleBook;
import co.epitre.aelf_lectures.bible.data.bible.BibleBookChapter;
import co.epitre.aelf_lectures.components.AelfWebView;
import co.epitre.aelf_lectures.components.ReadingFragment;


public class BibleChapterFragmentWebView extends ReadingFragment implements AelfWebView.ContextMenuListener {
    private static final String TAG = "BibleChapterFragmentWebView";

    /**
     * The fragment arguments
     */
    public static final String ARG_HIGHLIGHT = "highlight";
    public static final String ARG_REFERENCE = "reference";
    public static final String ARG_BOOKMARK = "bookmark";
    public static final String ARG_BOOK_REF = "book_ref";
    public static final String ARG_CHAPTER = "chapter";

    private BibleBookmarkWebBridge webBridge;

    @Override
    protected void onWebViewCreated(@NonNull WebView webView) {
        super.onWebViewCreated(webView);
        if (getContext() != null) {
            webBridge = new BibleBookmarkWebBridge(getContext());
            webView.addJavascriptInterface(
                    webBridge,
                    BibleBookmarkWebBridge.INTERFACE_NAME
            );
            if (webView instanceof AelfWebView) {
                ((AelfWebView) webView).registerContextMenuListener(this);
            }
        }
    }

    @Override
    protected void onWebViewDestroyed(@NonNull WebView webView) {
        super.onWebViewDestroyed(webView);
        if (webView instanceof AelfWebView) {
            ((AelfWebView) webView).registerContextMenuListener(null);
        }
        webView.removeJavascriptInterface(BibleBookmarkWebBridge.INTERFACE_NAME);
        webBridge = null;
    }

    @Override
    public boolean onContextMenuCreate(ActionMode mode, Menu menu) {
        MenuInflater inflater = mode.getMenuInflater();
        inflater.inflate(R.menu.context_bible, menu);
        return true;
    }

    @Override
    public boolean onContextMenuPrepare(ActionMode mode, Menu menu) {
        // Remove "Translate" / "Traduire" if present
        for (int i = menu.size() - 1; i >= 0; i--) {
            MenuItem item = menu.getItem(i);
            CharSequence title = item.getTitle();
            if (title != null) {
                String titleStr = title.toString().toLowerCase();
                if (titleStr.contains("translate") || titleStr.contains("traduire")) {
                    menu.removeItem(item.getItemId());
                }
            }
        }

        // Remove "Select all" (android.R.id.selectAll) to place bookmark button on main bar
        MenuItem selectAllItem = menu.findItem(android.R.id.selectAll);
        if (selectAllItem != null) {
            selectAllItem.setVisible(false);
        }

        MenuItem saveItem = menu.findItem(R.id.action_bookmark_save);
        MenuItem deleteItem = menu.findItem(R.id.action_bookmark_delete);

        boolean isEditingExisting = webBridge != null && webBridge.isEditingExistingBookmark();

        if (saveItem != null) {
            saveItem.setTitle(isEditingExisting ? R.string.action_bookmark_save : R.string.action_bookmark_add);
            saveItem.setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS | MenuItem.SHOW_AS_ACTION_WITH_TEXT);
        }
        if (deleteItem != null) {
            deleteItem.setVisible(isEditingExisting);
            if (isEditingExisting) {
                deleteItem.setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS | MenuItem.SHOW_AS_ACTION_WITH_TEXT);
            }
        }

        return true;
    }

    @Override
    public boolean onContextMenuItemClicked(ActionMode mode, MenuItem item) {
        if (item.getItemId() == R.id.action_bookmark_save) {
            if (mWebView != null) {
                mWebView.evaluateJavascript("window.AelfBookmarks.saveCurrentSelection();", null);
            }
            mode.finish();
            return true;
        } else if (item.getItemId() == R.id.action_bookmark_delete) {
            if (mWebView != null) {
                mWebView.evaluateJavascript("window.AelfBookmarks.deleteCurrentBookmark();", null);
            }
            mode.finish();
            return true;
        }
        return false;
    }

    @Override
    public void onContextMenuDestroy(ActionMode mode) {
        if (mWebView != null) {
            mWebView.evaluateJavascript("window.AelfBookmarks.cancelEditing();", null);
        }
    }

    @Override
    protected void loadText() {
        // Get arguments
        Bundle args = getArguments();

        // Build content
        StringBuilder htmlString = new StringBuilder();
        String body = "";
        String highlight = "";
        String reference = "";
        String bookmark = "";
        String book_ref = "";
        String chapter = "";
        if (args != null) {
            highlight = args.getString(ARG_HIGHLIGHT, "");
            reference = args.getString(ARG_REFERENCE, "");
            bookmark = args.getString(ARG_BOOKMARK, "");
            book_ref = args.getString(ARG_BOOK_REF, "");
            chapter = args.getString(ARG_CHAPTER, "");
        }
        if (highlight == null) highlight = "";
        if (reference == null) reference = "";
        if (bookmark == null) bookmark = "";
        if (book_ref == null) book_ref = "";
        if (chapter == null) chapter = "";

        if (!book_ref.isEmpty() && !chapter.isEmpty()) {
            BibleBook book = BibleBook.getBook(book_ref);
            try {
                int pos = book.getChapterPosition(chapter);
                BibleBookChapter chapterObj = book.getChapter(pos);
                if (chapterObj != null) {
                    body = chapterObj.getContent();
                }
            } catch (Exception e) {
                Log.e(TAG, "Failed to load chapter content for " + book_ref + " " + chapter, e);
            }
        }

        if (body == null) {
            body = "";
        }

        // Fetch bookmarks for this chapter
        JSONArray bookmarksJsonArray = new JSONArray();
        if (getContext() != null && !book_ref.isEmpty() && !chapter.isEmpty()) {
            List<BibleBookmark> bookmarks = BibleBookmarkRepository.getInstance(getContext())
                    .getBookmarksForChapter(book_ref, chapter);
            for (BibleBookmark bm : bookmarks) {
                bookmarksJsonArray.put(bm.toJsonObject());
            }
        }

        if (!bookmark.isEmpty() || !reference.isEmpty()) {
            htmlString.append("<!DOCTYPE html><html class=\"target-pending\"><head>");
        } else {
            htmlString.append("<!DOCTYPE html><html><head>");
        }
        htmlString.append("<link href=\"css/common.css\" type=\"text/css\" rel=\"stylesheet\" media=\"screen\" />");
        htmlString.append("<link href=\"");
        htmlString.append(getThemeCss());
        htmlString.append("\" type=\"text/css\" rel=\"stylesheet\" media=\"screen\" />");
        htmlString.append("<style>");
        htmlString.append(getAccessibilityCss());
        htmlString.append("</style>");
        htmlString.append("</head><body>");
        htmlString.append(body);
        htmlString.append("<script>");
        htmlString.append("var highlight=").append(org.json.JSONObject.quote(highlight)).append(";\n");
        htmlString.append("var reference=").append(org.json.JSONObject.quote(reference)).append(";\n");
        htmlString.append("var target_bookmark=").append(org.json.JSONObject.quote(bookmark)).append(";\n");
        htmlString.append("var current_chapter=").append(org.json.JSONObject.quote(chapter)).append(";\n");
        htmlString.append("var current_book=").append(org.json.JSONObject.quote(book_ref)).append(";\n");
        htmlString.append("var current_bookmarks=").append(bookmarksJsonArray).append(";\n");
        htmlString.append("</script>");
        htmlString.append("<script src=\"js/mark.8.11.1.min.js\" charset=\"utf-8\"></script>\n");
        htmlString.append("<script src=\"js/chapter.js\" charset=\"utf-8\"></script>\n");
        htmlString.append("<script src=\"js/bookmarks.js\" charset=\"utf-8\"></script>\n");
        htmlString.append("</body></html>");

        // Build history URL
        StringBuilder UrlString = new StringBuilder();
        if (!book_ref.isEmpty()) {
            UrlString.append("aelf:bible/");
            UrlString.append(book_ref);
            UrlString.append("/");
            UrlString.append(chapter);
        }

        if (!reference.isEmpty()) {
            UrlString.append("#ref=");
            UrlString.append(reference);
        } else if (!bookmark.isEmpty()) {
            UrlString.append("#bookmark=");
            UrlString.append(bookmark);
        }

        // Load content
        this.setWebViewContent(htmlString.toString(), UrlString.toString());
    }
}
