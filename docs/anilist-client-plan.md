# KAnime · AniList client roadmap

See [account build setup and verification](anilist-setup.md) for the OAuth client configuration, extension policy and device checks.

**Goal** — Let someone sign in, find a series they already track, continue in KAnime, and see the next completed episode or chapter on AniList. Keep the app fully usable as a guest.

## What the experience should feel like

A viewer has finished episode 6 on AniList and watched eight minutes of episode 7 in KAnime. Home shows **Resume episode 7 · 08:00**. The detail page shows **Watching · 6/12** beside a separate local bookmark. When episode 7 finishes, KAnime offers **Update AniList to 7/12**. Once confirmed, Home offers episode 8. If the phone is offline, the detail page shows **7/12 · Pending** until the server confirms it.

A reader opens a manga from their AniList list, chooses a matching source once, and continues at the saved page. Switching translations preserves the AniList entry. A bonus chapter numbered 12.5 remains in local history without advancing AniList to 13.

### Screen changes

| Screen | Proposed experience |
| --- | --- |
| Settings → AniList | Connect, show avatar and username, open profile, choose tracking preferences, review pending changes, disconnect. |
| Library | Keep Saved, History and Downloads. Add an AniList destination with Anime / Manga, status chips, search, custom lists, and sorting by recent update, title, score or progress. |
| Anime and manga details | Keep Save local. Add a tracking chip that opens one shared editor. Show a source picker or “Change match” when needed. List editing works even without a playable source. |
| Home | Keep local Continue Watching and Continue Reading first. Add optional Next Up, New Episodes and Planning rows. Deduplicate matching titles across resume and Next Up. |
| Explore and Schedule | Add On my list, Hide completed and My airing week filters. Reuse the schedule and episode alert system. An airing time alone does not guarantee source availability. |
| Profile | Start with favorites, statistics and recent activity. Later add following activity and notifications with spoiler controls. Keep KAnime Wrapped separate so imported progress cannot inflate local viewing time. |

Keep the five primary navigation items. Use [Dantotsu’s tracking preferences and list controls](https://github.com/itsmechinmoy/Dantotsu/blob/main/app/src/main/res/values/strings.xml) as product references. Build original Compose components using KAnime’s theme and existing library grid.

## Delivery order

### 0 · Protect the account and preserve guest mode

- Register KAnime’s own OAuth client. Review [AniList’s terms](https://docs.anilist.co/guide/terms-of-use) for the proposed distribution and business model. Keep this a complementary client, avoid mass collection or backup use, and clarify any overlap with competing tracker services before release.
- Review `data/extension/ExtensionRuntime.kt` and `data/plugin/PluginManager.kt`. Dynamically loaded code in the app process shares its privileges. Before enabling login, isolate untrusted code under a separate UID with a narrow interface, or limit signed-in builds to trusted, signature-verified code. A separate HTTP client and encrypted storage alone cannot isolate same-process code.
- Add a feature switch. With it off, existing catalog browsing, playback, reading, alerts, downloads and history must behave as before.

**Exit check** — Document the extension trust model, verify the callback design and establish which app configurations can safely enable accounts.

### 1 · Sign in and browse real lists

- Open [AniList OAuth](https://docs.anilist.co/guide/auth/) in a dedicated WebView profile when the publisher configures an app ID. Keep token sign-in available in every build. Keep secrets out of the APK. Validate the redirect and one-time state within the WebView and keep the existing notification route intact.
- Resolve `Viewer` before showing private data. Store tokens with Android Keystore-backed encryption. Exclude credentials and account data from backups and logs. Explain the broad permissions. AniList has no OAuth scopes or refresh tokens, so pause on expired credentials and offer reconnect.
- Add an account repository and dedicated ViewModel. Read [paginated media lists](https://docs.anilist.co/guide/graphql/queries/media-list) by viewer and media type. Deduplicate custom-list memberships. Show stale, empty, loading, offline and retry states distinctly.
- Support opening an AniList-only anime without assuming a MAL ID. Add a standalone manga detail route so a manga entry can open without a related anime or installed source.

**Exit check** — Sign in with an existing account, browse both lists and open a title. Signing in performs zero list writes. Signing out removes private cached data while retaining all local saves and resume points.

### 2 · Ship a useful first release with manual editing

- Add a shared editor for Watching / Reading, Planning, Completed, Paused, Dropped and Rewatching / Rereading. Include progress and the viewer’s preferred score scale. Follow with start and finish dates, repeat count, volume progress, notes, privacy and custom-list membership.
- Use [SaveMediaListEntry](https://docs.anilist.co/reference/mutation) with only the intended changes. Preserve fields the editor does not expose. Confirm remote deletion separately. Removing a local bookmark or clearing history never removes a remote entry.
- Let users review local titles missing from AniList and select individual entries to add. Default to no backfill. Present local and remote values together when they differ.

**First release check** — Change a score and progress in KAnime, verify both on AniList, then edit on the website and refresh KAnime. Verify untouched notes, privacy and list memberships survive.

### 3 · Add reliable automatic tracking

- Offer **Off**, **Ask** and **Automatic** separately for anime and manga, with title overrides. Start with Ask for linked entries. Require explicit consent before creating an entry for an untracked title.
- Use the transition to `EpisodeProgress.isWatched` in `WatchHistoryStore.kt`, including manual completion and downloaded playback. Keep `isNearlyFinished` for resume behavior. Guard against seek-only completion, duplicate callbacks and Watch Together jumps. Tracking must work when Wrapped is disabled.
- In `MangaReader.kt`, use the first confirmed read transition for a valid chapter. Ignore repeated saves, page restoration, duplicate translations, extras and ambiguous chapter numbers. Keep page offsets local.
- Send absolute integer progress for the next consecutive unit. Ask before skipping gaps, resetting for a repeat, lowering progress or changing a paused/dropped title. Offer completion only when the final count is known and the title has finished releasing.

**Exit check** — Finish an episode offline, restart, reconnect and observe one effective advance. Replay it without changing progress. Repeat with a manga chapter in two translations.

### 4 · Personalize discovery and community

Release Home and Schedule personalization first, followed by profile, favorites, recommendations, relations, characters and staff. Add activity and notification views last. Defer posting and replies until privacy and spoiler controls are ready.

**Exit check** — A change made on AniList updates the library, detail chip and personalized rows after refresh. Guest mode remains available when the service is down.

## Implementation decisions

| Area | Design |
| --- | --- |
| Networking | Keep public queries in `data/api/AniListApi.kt`. Its helper currently returns null for many failures. Add typed HTTP and GraphQL errors for account operations. Restrict bearer headers to the AniList GraphQL host. Coordinate [rate limits](https://docs.anilist.co/guide/rate-limiting) across public and authenticated traffic, honor Retry-After and avoid one request per card. |
| Identity | Preserve existing `mal_*` and `al_*` local keys. Resolve `Anime.anilistId` or `Manga.aniList` first, then a verified same-type MAL mapping. Otherwise show candidates with cover, year, format and season. Remember confirmed mappings per source and title. Never write from a fuzzy title match alone. |
| Storage | Add a separate SQLite database using the project’s SQLiteOpenHelper pattern. Key entries by viewer, media type and AniList media ID. Store remote entry ID separately. Keep a bounded cache, confirmed mappings and a durable pending-changes table. |
| Sync | Use one writer per account and title. Save pending edits locally before sending. Use WorkManager for deferred retries. Compare the last confirmed fields with fresh server values before replay. Merge independent edits, accept an already-applied change and ask about conflicting edits or remote deletions. Recheck uncertain results after timeouts. |
| Account changes | Pause writes on auth failure. Verify viewer identity again before resuming. On disconnect, offer to finish or discard pending changes, cancel work, clear credentials and erase account data. Never replay one viewer’s edits under another account. |

## Release checks that matter most

1. Switching accounts midway through offline sync cannot expose the previous viewer’s list or apply their changes.
2. A second season, remake, special or manga adaptation never inherits progress from a similarly named title.
3. If AniList reports episode 9 while the device has a partial episode 7, offer **Continue with 10** and **Resume 7 locally**. Preserve both records.
4. Rate limits, expired sessions and server failures leave local playback, reading and downloads usable. Show the reason and recovery action beside pending edits.
5. A title without a source can still be scored and tracked. A source without a confirmed AniList match remains usable locally.
