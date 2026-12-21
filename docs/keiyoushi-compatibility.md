# KKeiyoushi compatibility pilot

KKeiyoushi is an optional Android companion for KAnime. It provides a small host for installed [Keiyoushi extensions](https://github.com/keiyoushi/extensions-source). Manga stays in KAnime's native reader. The companion does not include any extension APKs.

## Scope

| Component | Supported |
| --- | --- |
| Device | Android 8.0 (API 26) or newer for the companion, matching [upstream's minimum SDK](https://github.com/keiyoushi/extensions-source/blob/main/gradle/kei.versions.toml). The KAnime app keeps its existing minimum. |
| Extensions | English TCB Scans and MangaPill, official API 1.6 releases with the expected source IDs and signing certificate |
| Manager | Installed, Browse, Updates, search, optional mixed-content visibility, Android installation and removal, trust, disable, and Check source |
| Reading | Search, manual matches, chapter pagination, ordered HTTPS images, native controls, bookmarks, history and Continue Reading |
| Automatic fallback | One English backup for KMangaDex in Auto mode. The default is standalone KMangaPill. Choose Off or one enabled extension to change it. |

Compatibility is experimental. Device validation is still required. Site availability and chapter coverage vary. The pilot excludes arbitrary repositories, other extension APIs, logins, browser challenges, separate runtime modules and images that need custom decoding.

## Build and install

From the repository root in PowerShell, use the same signing key for both KAnime and the companion. Dependency resolution includes JitPack for the pinned Injekt group.

```powershell
.\gradlew.bat :app:testDebugUnitTest :kkeiyoushi-plugin:testDebugUnitTest
.\gradlew.bat :app:assembleDebug :kkeiyoushi-plugin:assembleDebug
adb install -r .\app\build\outputs\apk\debug\app-debug.apk
adb install -r .\kkeiyoushi-plugin\build\outputs\apk\debug\kkeiyoushi-plugin-debug.apk
```

1. Open **Settings → Plugins → Manga**. Enable **KKeiyoushi**, then choose **Manage extensions**.
2. Browse and install **TCB Scans**. MangaPill appears when **Show mixed-content sources** is enabled. If Android asks for permission to install apps from KKeiyoushi, return and tap Install again. Android prompts before installation. You can revoke that permission afterward.
3. In **Installed**, review the publisher and select **Trust and enable** only for releases you trust. Tap **Check source** to load the source's public titles. Each extension update requires renewed approval.
4. Use the back arrow to return to KAnime. Select a default in **Manga settings**, or use **Switch** on an anime's Manga tab to pin a source. Use **Change Manga** for ambiguous matches.
5. To try automatic fallback, set KMangaDex as the default, select an English backup in Manga settings and select **Auto** on the Manga tab. Pins use only the chosen source.

## Firefly Wedding

The manager filters extension names. For manga, select **MangaPill · Keiyoushi** in KAnime's Manga tab. If TCB Scans has no match, use **Try MangaPill** or **Set up MangaPill**. To install this mixed-content source, enable **Show mixed-content sources** in Browse and review the extension before trusting it.

The MangaPill adapter links the [Hotaru no Yomeiri listing](https://mangapill.com/manga/7143/hotaru-no-yomeiri) to [AniList manga 159142](https://anilist.co/manga/159142/Firefly-Wedding/). Search accepts Firefly Wedding, Hotaru no Yomeiri, Firefly Marriage and ホタルの嫁入り. If the search omits the listing, the adapter requires a chapter from that exact series before showing the direct result.

## Validation checklist

- Look for a title offered by the installed source. Confirm the match, open a chapter, save a bookmark and exit on a loaded page. Relaunch and resume the same release from Home.
- Confirm pinning and manual matches survive a restart. Check an unavailable English chapter in Auto mode, then repeat with backup Off. Confirm French and other languages remain separate.
- Disable the extension. Its source should disappear while KAnime retains its reading records. Re-enable it and confirm those records work. Uninstalling an extension affects other apps that use the same Android package.
- Check that plugin settings still offer the standalone providers and no extensions appear in video, download or subtitle selection.
- If the pilot cannot initialize a signed release, inspect Android logs with `adb logcat -s KKeiyoushi`. Record the device API, companion version, extension name and version. Avoid sharing private URLs or account data.

## Implementation notes

The companion reads the gzip-compressed [official catalog](https://keiyoushi.github.io/docs/guides/getting-started) according to the [index schema](https://github.com/keiyoushi/extensions-source/blob/main/.github/scripts/index.proto). It filters on the expected package, API, language, content warning, source ID and official release location. The signing certificate is pinned independently of the downloaded catalog. A changed signer or API requires review.

Android installs each approved package. The host checks package metadata and signature again before loading the installed APK with its own class loader. Both extensions share the companion's permissions and storage. User trust is required because they execute code in the companion process. Disabling prevents new calls and removes the cached session. Already running code may finish.

KAnime and the companion verify one another's signing identity. The provider exposes `ping`, `testConnection`, `listSources`, `searchManga`, `getMangaDetails`, `getChapters` and `getChapterPages`. Management runs in the companion activity. Home and AnimeDetails use stable IDs based on package, source and language. The reader resolves image URLs on demand. The main application does not load extension classes.

The host interfaces are adapted from [Keiyoushi's public stubs](https://github.com/keiyoushi/extensions-source/tree/main/stub). The license and attribution are packaged under `kkeiyoushi-plugin/src/main/assets`.
