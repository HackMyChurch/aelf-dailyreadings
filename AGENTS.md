# Project instructions for AI agents

## Code comments

Keep code comments terse: 1 line max. Only exception: deeply technical
explanations that genuinely need more space.

## Testing on the emulator (aelf-lectures app)

**Always navigate to Bible passages using deep links scoped to the package**, not by
tapping through the UI drawer. The `LecturesActivity` intent filter accepts
`https://www.aelf.org/bible/...` URLs:

```bash
adb shell am start -a android.intent.action.VIEW \
  -d "https://www.aelf.org/bible/Gn/1" co.epitre.aelf_lectures
```

- URL structure: `https://www.aelf.org/bible/{bookRef}/{chapterRef}`
  (e.g. `https://www.aelf.org/bible/Gn/1` for Genesis 1). There is NO part segment:
  `BibleBookFragment.newInstance` reads the bookRef from `chunks[2]` and the
  chapterRef from `chunks[3]`, so an extra segment (e.g. `/bible/1/Gn/1`) makes it
  look for a book named "1" and silently misroute.
- `bookRef` matching is **case-sensitive** (`BibleBookFragment` uses
  `equals`, not `equalsIgnoreCase`): use `Gn` for Genesis, `Si` for Sirach, etc.
  A wrong-case ref silently loads a different book or fails to route.
- Known test bookmarks live in `bible_bookmarks.db` (table `bible_bookmarks`):
  Genesis 1 has `test-y` (v1, 0–34), `test-o` (v2, 15–52), `test-b` (v3, 0–35);
  Sirach chapter 0 has `test-si0`. Pull the DB to inspect it:
  `adb exec-out run-as co.epitre.aelf_lectures cat databases/bible_bookmarks.db > bookmarks.db`
- If the app is already running, the intent is delivered to the top instance
  ("Activity not started" warning is normal); `adb shell am force-stop
  co.epitre.aelf_lectures` first for a cold start.
- Logcat tag used while debugging the Compose bible screen: `BibleBookmarkDebug`
  (no longer emitted in production code; re-add temporarily if needed).