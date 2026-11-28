package co.epitre.aelf_lectures.bible;

import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentStatePagerAdapter;

import java.util.List;

import co.epitre.aelf_lectures.bible.data.bible.BibleBookChapter;
import co.epitre.aelf_lectures.bible.data.bible.BibleBookEntry;

public class BibleChapterPagerAdapter extends FragmentStatePagerAdapter {
    private BibleBookEntry mBibleBookEntry;
    private int mHighlightChapterId;
    private String mHighlightQuery;
    private String mReference;
    private String mBookmark;
    private boolean mEdit;

    public BibleChapterPagerAdapter(@NonNull FragmentManager fm, @NonNull BibleBookEntry bibleBookEntry, int highlightChapterId, String highlightQuery, String reference) {
        this(fm, bibleBookEntry, highlightChapterId, highlightQuery, reference, null, false);
    }

    public BibleChapterPagerAdapter(@NonNull FragmentManager fm, @NonNull BibleBookEntry bibleBookEntry, int highlightChapterId, String highlightQuery, String reference, String bookmark) {
        this(fm, bibleBookEntry, highlightChapterId, highlightQuery, reference, bookmark, false);
    }

    public BibleChapterPagerAdapter(@NonNull FragmentManager fm, @NonNull BibleBookEntry bibleBookEntry, int highlightChapterId, String highlightQuery, String reference, String bookmark, boolean edit) {
        super(fm, BEHAVIOR_RESUME_ONLY_CURRENT_FRAGMENT);
        mBibleBookEntry = bibleBookEntry;
        mHighlightChapterId = highlightChapterId;
        mHighlightQuery = highlightQuery;
        mReference = reference;
        mBookmark = bookmark;
        mEdit = edit;
    }

    @NonNull
    @Override
    public Fragment getItem(int position) {
        BibleBookChapter chapter = mBibleBookEntry.getChapter(position);
        Fragment fragment = new BibleChapterFragment();

        Bundle args = new Bundle();
        if (position == mHighlightChapterId) {
            args.putString(BibleChapterFragment.ARG_HIGHLIGHT, mHighlightQuery);
            args.putString(BibleChapterFragment.ARG_REFERENCE, mReference);
            args.putString(BibleChapterFragment.ARG_BOOKMARK, mBookmark);
            args.putBoolean(BibleChapterFragment.ARG_EDIT, mEdit);
        }
        args.putString(BibleChapterFragment.ARG_BOOK_REF, mBibleBookEntry.getBookRef());
        args.putString(BibleChapterFragment.ARG_CHAPTER, chapter.getChapterRef());
        fragment.setArguments(args);
        return fragment;
    }

    private BibleBookChapter getChapter(int position) {
        List<BibleBookChapter> chapters = mBibleBookEntry.getChapters();

        // Handle empty state
        if (chapters.isEmpty()) {
            return null;
        }

        // Clamp position
        if (position < 0) {
            position = 0;
        }
        if (position >= chapters.size()) {
            position = chapters.size() - 1;
        }

        // Grab the chapter
        return chapters.get(position);
    }

    @Override
    public CharSequence getPageTitle(int position) {
        BibleBookChapter chapter = getChapter(position);
        if (chapter == null) {
            return "";
        }
        return chapter.getChapterName();
    }

    public String getRoute(int position) {
        BibleBookChapter chapter = getChapter(position);
        if (chapter == null) {
            return "";
        }
        return chapter.getRoute();
    }

    @Override
    public int getCount() {
        return mBibleBookEntry.getChapters().size();
    }
}
