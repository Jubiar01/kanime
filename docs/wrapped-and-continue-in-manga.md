# AnimeKiri Wrapped and Continue in Manga

Integration plan • Proposed first release • Android app

Ship two independent features. Start collecting accurate activity first, so users build up a recap while the dashboard and chapter mappings are developed. Continue in Manga should work even when statistics are disabled. Neither feature needs a new server in the first release.

## Existing integration points

Paths below are relative to `app/src/main/java/com/kanime/app/`.

| Existing code | How to use it |
| --- | --- |
| `ui/screens/PlayerDialog.kt` and `ui/viewmodel/AnimeViewModel.kt` | Observe actual playback and episode changes. Progress saves can happen repeatedly and during seeks. |
| `data/api/WatchHistoryStore.kt` | Reuse `EpisodeProgress.isWatched` and watched keys for completion. Keep the separate near-end resume rule unchanged. Recent history holds 60 titles and positions cover 250 episodes. Neither records elapsed viewing time. |
| `data/model/Anime.kt` | Use season-specific catalog IDs, episode count, status, genres and studios. The season field alone cannot identify a sequel. |
| `ui/screens/MangaReader.kt` and `data/manga/ReadingHistory.kt` | `RecordReading` saves successfully rendered pages. `ReadingEntry.finished` identifies the last page. Reuse `ReadingSeries.key` and chapter slot keys. |
| `ui/screens/DetailScreen.kt` and `ui/screens/MangaTab.kt` | Reuse the Manga tab, AniList relations, series picker, language selection, catalog and reader opening path. |
| `data/manga/MangaFallback.kt` | Keep existing edition and alternate-source handling after confirming the intended manga and chapter. |

## 1. AnimeKiri Wrapped

### Experience

Add a **Your stats** action to the Library header in `WatchlistScreen.kt`. Open a Compose screen with a year selector, three totals, a monthly calendar, current and longest streaks, and ranked genres and studios. Tapping a day shows minutes, episodes and chapters. Use text labels and accessible day descriptions alongside heatmap colors.

Show **Tracking since [date]** on partial years. For an empty year show a short explanation and a link back to the library. Let users preview a year-to-date card at any time. Label completed years with the calendar year.

### Metric rules

| Metric | Proposed definition |
| --- | --- |
| Hours watched | Actual elapsed playing time, including rewatches, offline playback, picture-in-picture and local Watch Together playback. Ten minutes at 2× counts as ten minutes. Exclude pauses, buffering, seeks and remote participants. |
| Episodes completed | Count each anime and episode once per calendar year when playback satisfies the existing watched rule. Replaying in a later year can count again. |
| Chapters read | Count each series and chapter slot once per year when its last page renders and settles. Changing translation or source within the same slot adds no extra chapter. |
| Favorite genres and studios | Rank by minutes watched. Credit each distinct tag with the title's full time. Use the single studio field when the list is empty. Omit unknown tags. Display ranks since tags overlap. |
| Watching streak | Qualify a local day at 5 minutes of playback. An active streak may end today or yesterday. Compute current streak across year boundaries and longest streak within the selected year. |
| Monthly heatmap | Shade days by viewing minutes with bands of 0, 1–29, 30–59, 60–119 and 120+. Add a reading marker for days with completed chapters, including reading-only days. |

Manual watched/read edits still affect the library and continuation eligibility. Exclude them from Wrapped so backlog cleanup cannot create a year of fictional activity. Explain this in the dashboard. Keep historical activity when a user marks an item unwatched. Provide an explicit stats reset.

### Data and capture

1. Add `data/stats/ActivityDatabase.kt`, `ActivityRepository.kt` and `PlaybackTracker.kt`. Follow the existing SQLiteOpenHelper and serialized IO pattern in ReadingHistory. Use a separate database with versioned migrations. Expose immutable summaries through a ViewModel and StateFlow.
2. Store daily playback totals keyed by local date and anime key, metadata keyed by anime key, and completions keyed by year, media type, series key and episode/slot. Store the first completion date for each yearly key. Keep a tracking start date. Prefer stable AniList or MAL IDs with an alias to the app ID so later metadata enrichment cannot split totals.
3. Attach one tracker per actual player session. Use a monotonic clock while playing, checkpoint every 30 seconds and flush on pause, buffering, item change, player replacement and release. Close the old interval before switching episode identity. Keep tracking independent of Compose recomposition and screen orientation. Serialize interval writes with a session ID and sequence checkpoint so retries cannot add time twice.
4. Split intervals at local midnight using the observed time zone. Preserve past local dates during travel. Use a clock abstraction compatible with the app's minimum Android version. A process kill may lose the last unflushed interval.
5. Feed automatic completion from the playback progress path before filtering already-watched keys, and from `RecordReading` when finished. Require fresh playback or reading activity after restore. Insert completions transactionally with duplicate keys ignored. Never infer hours or dates from resume positions.
6. Add a tracking toggle and **Delete statistics** in Settings. Stop collection and drain pending writes before deletion. Explain whether clearing history includes stats and offer a separate checkbox. Exclude the stats database from Android backups if promising device-only storage. Keep playback and reading functional if stats writes fail.

### Shareable recap

Render a 1080 × 1920 PNG from the selected year's summary using an original AnimeKiri layout. Lead with total hours, then episode and chapter counts, top genre, top studio and longest streak. Omit missing rankings. Include the tracking date for partial years. Hide titles and exact viewing dates by default.

Show a preview before sharing. Write only the generated image to a dedicated cache subdirectory, review the existing FileProvider paths, grant temporary read access to the selected recipient via the Android Sharesheet and expire old images. Sharing must work offline without uploading viewing history.

## 2. Continue in Manga

### User journey

1. On the finished season's detail screen, place **Continue the story** above the episode list. Show it after returning from playback, without interrupting credits, autoplay or a Watch Together session. Recompute from existing watched keys so previously finished seasons qualify immediately.
2. Require a completed season, a known regular episode count and all regular episodes watched. Treat specials separately. Suppress automatic prompts for ongoing shows, incomplete lists and ambiguous numbering. Keep the Manga tab available for manual browsing.
3. With a verified mapping, show **Continue from Chapter 84** with **Read Manga** and **Save Later**. Chapter 84 is illustrative. For overlapping adaptations use **Start at Chapter 82 for skipped material** only when reviewed. Avoid plot descriptions and chapter titles in the prompt.
4. **Read Manga** selects the Manga tab and passes a one-time target request. Reuse the tab's reader action after the series and catalog resolve. Consume the request once to prevent reopening on Back or rotation. Never overwrite a pinned series or advance reading history until a page actually renders.
5. **Save Later** adds a local entry to a **Saved continuations** section in `ReadingShelf.kt`. Allow removal and reopening after restart. Store the season and manga identifiers plus mapping revision, then resolve again on open. Flag changed recommendations. Dismissal hides the prompt for that season and can be reversed from the Manga tab.

### Mapping strategy

Bundle a small reviewed file at `app/src/main/assets/manga_continuations.v1.json`. Start with 10–20 verified season endings. A mapping covers a specific anime release and ending episode, including the correct cour. AniList relations identify related works but do not establish the adaptation boundary.

| Record fields | Purpose |
| --- | --- |
| Anime AniList/MAL IDs, final regular episode, numbering scheme | Prevent mismatches across sequels, split seasons and absolute numbering. |
| Target manga AniList/MAL IDs, optional volume, chapter number as a string | Distinguish adaptations, decimal chapters and volume resets. Never assume the next chapter is the previous number plus one. |
| Recommendation type, optional earlier start, spoiler-safe note | Support direct continuation, partial overlap, restart recommended and no direct continuation. |
| Evidence references, reviewer, review date, revision | Make corrections traceable. Only reviewed entries may trigger a precise recommendation. |

For each entry compare the finale with the manga boundary, confirm edition numbering and record evidence. Reject duplicate keys, conflicting IDs, missing evidence and invalid targets during dataset validation. Ship corrections with app updates initially. Keep unverified examples out of production assets.

### Resolution and fallbacks

Add a pure `ContinuationResolver` in `data/manga/` and a local `ContinuationStore`. Resolve eligibility and mappings locally. Defer plugin lookups until the user opens the recommendation.

| Situation | Expected behavior |
| --- | --- |
| Exact series, chapter and preferred language available | Open the matching readable slot. Resume the saved page if already partway through it. |
| Reader is farther ahead | Offer **Resume reading** first and keep the adaptation start available separately. |
| Multiple editions or uncertain series match | Use the existing edition or manga picker. Require confirmation for title-only matches. |
| Missing chapter, plugin, language or network | Preserve the target. Offer source selection, plugin management or retry as appropriate. Never silently jump over a gap. |
| Related manga but no reviewed boundary | Offer **Browse related manga** without a chapter number. |
| Anime-original ending, divergent adaptation or no sequel material | Show a reviewed restart suggestion when useful. Otherwise omit the continuation prompt. |

## Delivery order and acceptance checks

| Milestone | Deliverable | Ready when |
| --- | --- | --- |
| 1. Capture | Local activity tables, tracker, completion hooks and privacy controls | A 10-minute session with a seek, pause and rotation still adds 10 playing minutes. Repeated final-page saves count once. Disabling and deleting stats survives restart. |
| 2. Dashboard | Library entry, yearly summaries, heatmap and streaks | A session spanning New Year's midnight splits into the correct years. Reading-only days show a marker. Empty years and missing metadata render cleanly. |
| 3. Recap | Preview and PNG sharing | A receiving app can open the shared image. Long localized labels fit. Cancellation leaves history untouched. |
| 4. Mapping pilot | Reviewed dataset, validator and resolver | Fixtures cover a sequel, split cour, fractional chapter, conflicting IDs, gap and divergent ending. No uncertain match auto-opens. |
| 5. Reader handoff | Detail card, saved shelf and one-time navigation | Finish a season, save it, restart, open the intended chapter and return without a navigation loop. Repeat offline, with a missing plugin and with progress ahead. |

Milestone 4 can begin alongside milestone 1. Milestone 5 depends only on the mapping pilot and existing library state. Keep separate release switches for each feature. Before release, check both together by opening a mapped chapter, completing it and verifying that Wrapped gains exactly one chapter.
