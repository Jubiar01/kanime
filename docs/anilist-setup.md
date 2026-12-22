# Using AniList in KAnime

On first launch, KAnime offers **Sign in with token** and **Continue as guest** before starting the setup wizard. Builds with a configured app ID also offer **Sign in with AniList**. A restored, connected account goes straight to setup. Existing installations keep their setup state. Use **Settings → AniList** to sign in later, or **Settings → Advanced → Setup** to run the first-run flow again.

## Direct sign-in

The publisher configures one public OAuth client ID for the distribution. Everyone using that build signs in with their own AniList account. Users never enter a client ID.

1. Tap **Sign in with AniList** on the welcome screen or in **Settings → AniList**.
2. Enter your email and password on the AniList page inside KAnime and approve the connection. Close or press Back to cancel. Tap **Use token** to switch directly to manual sign-in.
3. After approval, the page closes automatically and KAnime verifies the account with AniList. It stores the token only after verification and refreshes the lists. The welcome screen continues into setup. Canceling before approval leaves guest access available.

KAnime opens [AniList’s mobile OAuth flow](https://docs.anilist.co/guide/auth/implicit) in a dedicated [WebView profile](https://developer.android.com/reference/androidx/webkit/Profile). The app clears that profile before loading and on exit. Sign-in requires Android System WebView with multiple-profile support. If unavailable, update WebView or use token sign-in.

The WebView handles the configured redirect and AniList’s official [Auth Pin page](https://docs.anilist.co/guide/auth/). Both require a matching one-time state and a token in the URL fragment for automatic sign-in. KAnime never reads the clipboard automatically or inspects page text for tokens. Each attempt expires after ten minutes. Closing the screen cancels the attempt. Never share a callback URL or include one in logs. Reconnect an expired session with the same viewer to resume queued edits.

For release review, [RFC 8252 section 8.12](https://www.rfc-editor.org/rfc/rfc8252#section-8.12) advises against embedded OAuth because the host app can access the page. This implementation does not inspect form fields, inject scripts or expose a native JavaScript bridge. AniList or its verification service may restrict embedded login.

## Sign in with a copied token

If AniList shows an access token after approval, copy just the token. Tap **Use token** inside the WebView or **Sign in with token** on the welcome screen or in **Settings → AniList**. Tap **Paste**, then **Confirm token**. KAnime verifies the account with AniList before saving the encrypted token. Cancel closes the dialog and discards the input. Keep tokens private and clear the copied token from your clipboard after signing in.

If the Auth Pin page displays a token without a matching OAuth response, use manual sign-in. The recommended registered redirect for KAnime is `kanime://anilist`.

## Configure a public build

1. Register KAnime once in [AniList developer settings](https://anilist.co/settings/developer). Set the redirect URL to exactly `kanime://anilist` and leave `ANILIST_REDIRECT_HOST` unset, or use the HTTPS option below.
2. Add `ANILIST_CLIENT_ID=<numeric app ID>` to the root `local.properties`, replacing the placeholder with the public number. Alternatively set `ANILIST_CLIENT_ID` in the build environment. Local properties take precedence. Keep secrets and personal tokens out of the build.
3. Rebuild and check sign-in on a device before publishing. Omitting the ID or leaving it empty hides the OAuth button. Token sign-in, existing sessions and guest access still work.

For a distribution using HTTPS, register `https://your.domain/oauth/anilist` on the corresponding client and set `ANILIST_REDIRECT_HOST=your.domain`. The WebView intercepts the configured destination directly. KAnime does not register an external Android callback activity for this flow.

## Extension trust

KAnime’s extension provider shares the app’s UID. All builds require trusted signers for dynamically loaded extension APKs, including while signed out. Trust is checked against the approved package and signer or the build’s `ANILIST_EXTENSION_SIGNERS` list. Ordinary external provider plugins use their existing process boundary.

## What syncs

- Login fetches the profile and paginated anime and manga lists. No automatic import runs. The cache is bounded to 250 pages of 50 entries per medium. Profile activity and notifications show recent results and are read-only.
- **Settings → AniList** controls tracking, connects the account, opens Profile and lets you review unmatched local titles. The Library header opens My AniList. Anime opens KAnime’s regular detail page with episodes and sources. Manga opens its chapters. Local bookmarks are independent.
- On **Episodes**, the AniList card shows your status and watched count. Use the pencil to edit tracking and the menu for **AniList extras** or **Change match**. With 6 episodes watched, **Continue with episode 7** opens that episode at its saved playback position. The main Play button keeps a later local resume point unless you’re rewatching. If the next episode is missing, the card offers source selection or a way out of downloads-only mode.
- **Ask** is the default. Review a proposed update in Pending changes. Automatic mode sends consecutive progress on linked titles. Gaps, final completion and unusual status transitions require review. Fractional chapters, extras and special episodes are excluded from automatic tracking.
- Local timestamps, page offsets, Wrapped history, downloads, bookmarks and source settings stay on this device. The Android Keystore protects the token encryption key. The app-private SQLite database under the no-backup directory holds the encrypted token, cached list entries, mappings and pending changes. Cached entries and notes are stored as ordinary SQLite data.
- During a conflict, review the current AniList values and the proposed changes. Saving after review applies the selected fields. Discard keeps the server values. AniList does not provide an atomic compare-and-swap for these edits, so another client can still change a field between the final read and write.
- Disconnect clears the local account session and queued edits. Already submitted changes remain on AniList. Disconnect does not revoke the authorization on AniList itself.

## Device verification

Run these from the repository root in PowerShell.

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests "com.kanime.app.data.anilist.*" --tests "com.kanime.app.ui.AniListWelcomeTest"
.\gradlew.bat :app:assembleDebug
```

1. Use Android Studio **Run → Run 'app'**. Open **Appearance** on the welcome screen. Change the theme and rotate the device. Verify **Continue as guest** opens the wizard and the theme persists through setup and relaunch.
2. With a configured ID, open **Settings → AniList → Sign in with AniList**. Confirm the KAnime header shows **anilist.co** and **Use token** without launching a browser. Approve and check the expected account and both lists. Repeat from a fresh install and confirm setup starts after verification. Check cancellation, offline retry and switching to token entry. If Android ends KAnime mid-login, start a fresh attempt. Sign-in alone must leave website lists unchanged.
   - Without a configured ID, verify only the token and guest options appear at first launch and that Settings still offers token sign-in.
   - While signed out, open **Sign in with token**. Check that a page URL disables confirmation, Cancel discards the input, and reopening starts empty. With a valid access token, verify that Paste masks it, confirmation connects the correct account and restarting preserves the session.
3. Tap an **Anime** or **Manga** count on the profile card. Try search, filters and sorting. Scroll down, open a title and go back to check that the grid keeps its position. Edit a score and progress. Verify on AniList that custom lists, notes and privacy are preserved. Change a different field on the website and tap Refresh. Check the progress card and Home.
4. With tracking set to Ask, finish a linked episode. Confirm that the proposed update waits for approval. Set Automatic, disconnect networking, finish a downloaded consecutive episode and restart. Restore connectivity and check for a single progress advance. Seeking directly to credits and replaying an earlier episode should not advance the list.
5. Open a manga from My AniList, select a matching source, finish a chapter and revisit it in another translation. Try a bonus chapter numbered 12.5. Check that page resume works and only the integer chapter advances the list.
6. Queue an offline edit, change that field on the website, then reconnect. Check that Pending changes requests review. Disconnect and sign in as another viewer. Confirm no previous private entries or edits appear, and local bookmarks remain.
