# KAnime extensions

Open **Settings → Plugins → Extensions & repositories**. KAnime keeps this list separate from the built-in plugin catalog. The KKeiyoushi companion is optional and its original two-source list still works independently.

## Add a source

1. Choose **Anime** or **Manga** and tap **Add repository**.
2. Paste an HTTPS URL ending in `repo.json`, `index.min.json`, `index.json` or `index.pb`. GitHub shorthand accepts `owner/repository` or `owner/repository/branch`. The default branch for this shorthand is `repo`.
3. Search by name, language or package. Tap an extension card for package and repository details. Tap **Install**. If Android opens the unknown-apps permission screen, return to KAnime and tap **Install** again. An existing Android installation can be enabled directly.
4. Check the publisher and signing certificate before selecting **Enable → Trust and enable**. Only trust code you would allow to access KAnime's private data and permissions. The separate process helps contain crashes but shares KAnime's Android identity.
5. For configurable anime and manga sources, open **Settings** on the extension card. Choose the language if several are available. Then select the source from an anime's episode source picker or from manga settings. If a factory changes its number of sources, disable and re-enable it to reload the list.

The refresh button beside each repository checks for new versions. Use **Updates** to compare installed and available versions. A failed refresh keeps the last successful index. Updating or reinstalling an extension requires fresh approval. Expand a card for secondary actions such as **Disable** and **Uninstall**. Removing a repository disables its sources and leaves the APKs on the device.

## Compatibility

KAnime reads legacy JSON arrays, linked JSON and protobuf stores, including gzip-compressed indexes. Standard APK filenames resolve under the repository's `apk/` directory. Absolute HTTPS APK links also work. The installer checks the package name, version, extension metadata and signer against the index where available. A signing key supplied by a repository cannot establish its publisher's identity on its own.

The anime player supports Aniyomi v16 hosters, direct video lists, HLS, DASH, HTTPS video and local HTTP relays. KAnime keeps the extension process connected during playback. Cookie and authorization headers are restricted to the original HTTPS media origin. **Retry** requests a fresh server list. A failed host can be skipped when another host supplies a stream.

Manga support targets Keiyoushi-style HTTP sources with the 1.6 manga update API and HTTPS page requests. The reader loads pages on demand using the installed extension's image requests, cookies and image processing. KAnime allows three simultaneous page downloads and up to 32 MiB per processed page. Retry reloads the chapter and requests fresh page links. Older manga APIs, torrent-only sources, browser challenges and extensions needing additional host libraries may fail. Only Android-installed APKs are loaded.

## Manual checks

- The [Aniyomi example index](https://raw.githubusercontent.com/aniyomiorg/aniyomi-extensions/repo/index.min.json) can be used to check the Anime list. A self-hosted source such as Jellyfin needs a configured server and a matching title in your library.
- For Manga, try the [Keiyoushi index](https://github.com/keiyoushi/extensions/raw/repo/index.pb). Enable MangaPill, Toonkotsu and MangaFire individually. Check that Toonkotsu opens settings directly and MangaFire offers a language picker. Open a title, choose its source, and confirm chapters and page images load.
- Restart KAnime, refresh each repository and try a bad URL. Verify earlier lists remain available. Disable a source, then remove its repository and confirm the built-in catalog is unchanged.
- With an existing v16 anime extension, open the same episode twice, change servers, then use **Retry**. Check that the player can resume playback after switching apps. Test built-in sources separately.
- Open extension settings and return to the list several times. Check search, the Installed filter, and the Android install or update flow.
- For failures, filter Android Studio Logcat for `KAnimeExtensions` to see the package, operation and exception type.
