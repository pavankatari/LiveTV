# Changelog

## 3.10.1 — 2026-12-29 (Kotlin coroutines + background refresh)

- Channel loading now uses Kotlin coroutines (lifecycleScope + Dispatchers.IO) in Main, Guide, Search, Startup picker — auto-cancels on close, no leaked threads
- Added WorkManager background playlist refresh (daily, network-only) via new PlaylistRefreshWorker + PlaylistStore.downloadToFileSuspend
- Playlist download + EPG loading internals converted to coroutines (same callback APIs, no behavior change)
- Health check, update check, and sample playlist loading also coroutine-based
- Main/Guide/Search/StartupPicker/Updates/Health/Playlists/App settings activities now extend ComponentActivity (LifecycleOwner)
- All v3.10.0 features retained: full Kotlin codebase, Family Mode, PIN lock, Auto Quality, Kids Mode

## 3.10.0 — 2026-12-29 (Full Kotlin migration)

- Migrated entire codebase from Java to Kotlin (49 .kt files, 0 .java files)
- Added Kotlin 1.9.24 + Kapt plugins; Room compiler via kapt
- Null-safe code throughout (fewer NPE crashes on TV boxes)
- All v3.9.10 features retained: Leanback, Room, WorkManager, Media3 Session, Family Mode, PIN lock, Auto Quality, Kids Mode, crash fixes

## 3.9.10 — 2026-12-28 (New libraries: Leanback TV UI, Room Database, WorkManager)

- Added: AndroidX Leanback library - better TV-native UI rows and headers for seniors
- Added: Room Database - local storage for channels, favorites, watch history (offline capable)
- Added: WorkManager - background playlist/EPG refresh without draining battery
- Added: Media3 Session - improved playback notification and remote control
- Added: Room entities (ChannelEntity, ChannelDao, AppDatabase) for data persistence
- All v3.9.9 features retained: crash fixes, Family Mode, PIN lock, Auto Quality, Kids Mode
- Build tools optimized: Gradle parallel workers (4), JVM memory (2048m), daemon enabled

## 3.9.9 — 2026-12-28 (Stability & Senior-Friendly UI overhaul)

- Fixed: channel list now appears on TV home screen after rows-based refactor.
- `buildRows()` now called as safety net in `onResume()` so rows render even if `applyFilter()` timing shifts.
- Card height changed to `WRAP_CONTENT` inside horizontal row shelves for correct layout.
- All v3.9.3 features retained: premium glass UI, spring focus, ambient glow, no-launch-crash fix.

## 3.9.3 — 2026-12-28 (Crash fix: app won't launch on some TV boxes)

- Fixed crash on app launch: `Unknown scene name: set` RuntimeException in `ModeSelectActivity.setContentView()`.
- Root cause: `styles.xml` referenced View animation files (`activity_in`/`activity_out`) as window transitions, but transitions require `res/transition/` format — this broke `setContentView()` on certain Android TV boxes.
- Removed `windowEnterTransition`/`windowExitTransition` from theme so app launches cleanly on all devices.
- All v3.9.2 features retained: premium glass UI, spring focus, ambient glow, accent colors, themes, accessibility, compact HUD, Netflix-style shelves.

## 3.9.2 — 2026-12-28 (Premium visual overhaul: glass UI, spring focus, ambient glow)

- Premium Deep Space interface: dark glassmorphism surfaces, rim highlights, rounded everything, ambient backdrop glows.
- Spring focus indicators: subtle scale-up (1.06×), elevation lift, and rim glow on every focused channel card, tab, and button — remote cursor is unmistakable.
- Whole interface color system reworked: user-selectable accent (Cyan/Violet/Gold/Green/Rose), theme (Dark/Light/Black), Large Text, High Contrast for accessibility.
- Smooth activity transitions (slide + fade) on every screen navigation.
- Compact player HUD: smaller icons, subtler channel title, micro-HUD with Now & Next strip, slim bottom controls.
- Horizontal Netflix-style TV home shelves with channel preview panel on focus.
- Channels now visible after the rows-based home refactor (buildRows called after channels load).
- All v3.9.1 features retained: Family Mode, PIN lock, zap history, playback notification, failover URLs, auto quality, channel health check.

## 3.9.1 — 2026-12-28 (Crash fix: null channel adapter)

- Fixed NullPointerException crash in `MainActivity.applyFilter()` when `channelAdapter` was null after the horizontal-rows home refactor.

## 3.9.0 — 2026-12-28 (Family/Easy Mode, PIN lock, zap history, appearance, compact HUD)

- Family / Easy Mode toggle: simple labels, big buttons, auto-play last channel on launch, and optional Favorites shelf first — perfect for parents and non-tech users.
- PIN Lock: optional 4-digit PIN protects Settings and Playlists from accidental or unauthorized changes.
- Appearance settings: Theme (Dark/Light/Black), Accent Color (Cyan/Violet/Gold/Green/Rose), Large Text, High Contrast for accessibility.
- Zap History: 20-channel zap stack — switch back to recently watched channels instantly.
- Number-pad zapping: press 1-9 during playback to jump directly to a channel number.
- Playback Notification: Now Playing notification with Play/Pause, Next, Prev controls from notification shade/lock screen.
- Premium TV home: horizontal channel rows with springy focus scale-up, rim highlight, ambient glow from cached logo, and inline channel preview panel.
- Compact player HUD: smaller icons, subtler titles, micro-HUD with Now & Next EPG strip.
- Channel Health Check, Failover URLs, Auto Quality, Custom Groups, Kids Mode, Parental Channel Lock — all retained.
- Signed release APKs with consistent keystore; ProGuard code shrinking for smaller APK size.

## 3.8.0 — 2026-12-28 (Custom groups, parental control, kids mode, auto quality, channel health, failover, playback notification)

- Custom Channel Groups: create your own groups (Sports, Movies, News, Kids, etc.) and add channels to them from Settings.
- Parental Control: set a PIN and lock individual channels so they require a code to play.
- Kids Mode: restrict playback to kid-safe channel groups only.
- Auto Quality: automatically adjusts video quality based on network buffer to reduce buffering.
- Channel Health Check: test stream connectivity for all channels and mark working/failed streams.
- Failover URLs: channels with backup stream URLs auto-switch to a working copy if the main stream fails.
- Playback Notification: show a notification with Play/Pause, Next, Prev controls so you can control playback from the notification shade/lock screen.
- Channel Number Sorting: channels sorted by number for easy remote navigation.
- Release APKs are now signed with a consistent keystore so future updates install directly without uninstalling the old build.

## 3.7.1 — 2026-12-28 (TV focus polish, auto updater, one-click playback, compact player, Glide caching, categorized settings)

- Android TV navigation & focus: all focusable items (channel cards, tabs, buttons, category chips) now show a clear focus indicator — thicker accent2 border highlight plus a subtle scale-up via stateListAnimator — so the remote cursor is unmistakable on every screen.
- Automatic GitHub updater on startup: update checks now run in the background on app launch (in addition to Settings). A newer release shows a dialog with version + changelog and a "Download & Install" button with a visible percentage progress bar; the APK install intent fires automatically when the download finishes.
- Simplified TV home & one-click playback: removed the two-step preview/confirm flow. Clicking a channel directly launches playback immediately — no extra Play button screen.
- Compact video player UI: smaller control icons/buttons, shorter top bar, and reduced channel title text so the overlay blocks less of the video.
- Local caching for channel icons: replaced the custom logo loader with Glide (disk + memory caching, DiskCacheStrategy.ALL) so channel logos are cached after the first load and UI opens faster on subsequent launches.
- Categorized settings menu: Settings now opens a category list (Playlists, Playback, Video, Audio, Updates, Crash Logs, App & Data); tapping a category opens a dedicated sub-screen. Playlists are only inside the Playlists sub-menu, not on the main Settings screen.

## 3.7.0 — 2026-12-28 (guide-first TV selection and alternate playlist copies)

- Android TV channel selection is now preview-first: the first OK arms the
  focused channel and the next OK opens fullscreen. The preview panel's Watch
  button remains a direct playback action.
- If a channel fails, More options or the error panel can find the same channel
  in another saved playlist and open that copy. Matches use the provider's
  channel ID when available and fall back to a normalized channel name.

## 3.6.0 — 2026-12-28 (EPG progress and remote-friendly player options)

- Channel cards show the current programme, remaining minutes and EPG progress
  when guide data is available.
- Player options use a scrollable two-column tile layout with the current
  setting shown on each tile, suited to both remote and touch input.

## 3.5.1 — 2026-12-28 (IPTV player polish; Movies/Series deferred)

- Player options gain an "Audio only" toggle (disables the video track via
  the track selector) for music/news channels and bandwidth saving.
- Buffering status now shows the buffered percentage next to the format
  and attempt number, so a slow channel shows progress instead of a
  bare spinner.
- The unfinished Movies/Series experiment from the previous session was
  removed again to keep the app clean; Movies & Series remain a recorded
  future idea (legal/user catalogs only).

## 3.5.0 — 2026-12-28 (categorized settings, reliable in-app update download, compact player)

- Settings reorganized into category sub-menus (Playlists, Playback,
  Video & Audio, App & Data, Updates, Crashes) — only the selected
  category is shown instead of one long list. Format/tunneling moved to
  Video & Audio; backup/device-mode under App & Data; update check under
  Updates; crash tools under Crashes.
- Update download rebuilt on the system DownloadManager with an in-app
  progress dialog polling real downloaded/total MB every 700ms, so progress
  is always visible; on completion it asks to install directly (no file
  explorer visit). This fixes the stuck/invisible download on TV.
- Player is more compact: smaller deck buttons and text, smaller top
  panel padding/title, subtler info line.
- Channel icons now persist in internal storage (files/logos) instead of
  cache dir, so startup stays fast across reboots.
- Direct playback unchanged: one click/OK on a channel plays it (TV focus
  starts on the channel list).

## 3.4.5 — 2026-12-28 (TV row layout everywhere; player D-pad focus fix)

- TV channel list now always uses proper list rows (number, logo, name,
  now-playing, star) in TV mode. Previously it relied on the sw600dp
  resource variant, which many TVs (smallest width < 600dp at their UI
  density) never matched, so TV got phone poster cards instead — one cause
  of the confusing 3-section home screen. Home focus also starts on the
  channel list so OK plays immediately.
- Player D-pad: Up/Down/Left/Right/Center always zapped channels or
  toggled pause, so the bottom deck buttons could never be focused or
  activated on TV. When focus is on a deck button, D-pad keys now move
  focus and activate buttons normally (channel zap still works when focus
  is on the video, and CH+/CH- always zap). Showing the overlay now
  focuses the Play button first.
- Player deck polish: button labels are single-line (no more clipped
  "More options"), and the bottom info line shows only the current
  programme so the deck stays compact.

## 3.4.4 — 2026-12-28 (background update check on open; in-app download; TV clean-up)

- Update check now runs in the background on every app open (throttled to
  once per 6 hours, manual check in Settings bypasses the throttle). If a
  newer release exists it shows the changelog and asks to download.
- Downloads now happen inside the app with a progress dialog (no system
  download notification) straight from the GitHub Release asset, then an
  "Install now" prompt opens the installer via FileProvider.
- TV home cleanup: the channel grid now has a clear "CHANNELS" section
  label, matching the "Categories" column and "SELECTED CHANNEL" preview
  panel titles. (Movies & Series sections are a recorded future idea,
  intentionally not added yet.)

## 3.4.3 — 2026-12-28 (in-app update checker + download; repo is now public)

- The GitHub repo is now PUBLIC so TVs can download updates without signing
  in. The app now checks the latest GitHub Release on launch (and manually
  via Settings → "Check for updates"): if a newer version exists it shows
  the version and the release changelog, then downloads the correct
  arm64/armv7 APK with the system downloader and opens the installer.
  No more sideloading APKs through other devices to update the TV.

## 3.4.2 — 2026-12-28 (Android TV clarity polish; glass unchanged)

- TV home was confusing (icon-only Refresh/Settings, unlabeled playlist
  spinner, "Browse" header, no guidance). Now: Refresh/Settings are labeled
  buttons, the spinner has a "Playlist:" label, the left column is titled
  "Categories", the preview panel is titled "SELECTED CHANNEL" with an
  "OK = Watch • ★ = Favorite" hint, and a bottom D-pad hint bar explains
  ↑↓/←→/OK/★. Category rows and channel rows are slightly larger for
  readability from a distance. Liquid glass look itself is unchanged.

## 3.4.1 — 2026-12-28 (faster channel loading, polish)

- ClearKey responses are now persisted on the device (per license URL), so
  revisiting a DRM channel no longer re-fetches the manifest + license
  before playback — channels open noticeably faster after the first visit.
- Normal buffer preset starts playback sooner (min buffer 5s -> 2.5s,
  playback threshold 2.5s -> 1.5s); load watchdog 20s -> 15s so a hanging
  attempt moves on sooner; player overlay auto-hides after 3.5s instead
  of 5s for a cleaner picture.
- Process note: code commits are pushed as before, but APK builds are now
  published to GitHub Releases only when explicitly requested.

## 3.4.0 — 2026-12-28 (liquid glass UI, smooth transitions, startup channel)

- Real liquid glass: integrated the Liquid-Glass-Android library (MIT,
  iOS-style backdrop blur + refraction, View-system) and wrapped the player
  top/bottom panels, the TV preview panel and the phone bottom nav in
  LiquidGlassView, replacing flat glass drawables there. minSdk raised
  23 -> 24 for the library.
- Smooth activity transitions (fade + rise on enter, fade out on exit) for
  every screen via the app theme.
- Startup channel (for easy one-tap use, e.g. for elders): pick any channel
  in Settings → "Startup channel" (searchable picker); with "On open:
  Startup channel" the app launches straight into that channel. Works with
  the Activate Playlist source like any other channel. Behavior inspired by
  the referenced Liquid Glass / Underlay / LastWave UI studies; no code was
  copied from those projects.

## 3.3.1 — 2026-12-28 (open app straight into Favorites / last channel)

- New "On open" startup setting in Settings (default: Favorites): when the
  app launches it now lands directly on the Favorites section so your
  channels are one tap away — no searching through the full list. If there
  are no favorites yet it falls back to All channels.
- The setting can be cycled in Settings → "On open: Favorites / All
  channels / Last channel". "Last channel" auto-plays the last watched
  channel right after launch. Changing playlist source still resets the
  view to All channels as before.

## 3.3.0 — 2026-12-28 (search history, long-press channel menu, icon disk cache)

- DASH ClearKey fix from 3.2.3-3.2.7 confirmed working on device.
- Search history: recent queries (last 12) appear as chips on the search
  screen when the box is empty; tap a chip to search again, Clear wipes all.
  Queries are recorded on search action or when a result is opened.
- Long-press any channel (home grid and search results) for a menu: Watch,
  Add/Remove Favorites, Channel info (group/source/host + NOW/NEXT),
  Share, Copy stream URL, Hide/Unhide channel. Hidden channels disappear
  from home and search; Settings gains "Unhide all channels".
- Channel icons now use a two-level cache: memory LRU plus a disk cache in
  the app cache folder, so logos survive app restarts and are not
  re-downloaded on every visit.

## 3.2.7 — 2026-12-28 (strip Widevine pssh in rewritten manifests)

- The ClearKey manifest rewrite now also removes <cenc:pssh> elements, so
  Widevine init data from Broadpeak/Jio manifests cannot confuse the
  ClearKey DRM session. (3.2.6's segment base-URI fix is included; note
  some test devices were still running 3.2.5, which hangs on these
  channels — please confirm Settings shows this build's version.)

## 3.2.6 — 2026-12-28 (segment URL base fix; no more endless loading)

- Maa HD on 3.2.5 sat in "CONNECTING · DASH" forever: the manifest-rewrite
  DataSource reported the pre-redirect MPD URI, so ExoPlayer resolved
  relative segment URLs against the wrong host instead of the CDN that
  served the manifest (jt.drmlive.net 302s to the Jio CDN). The wrapper now
  reports the delegate's final (post-redirect) URI.
- DRM channels retry at most 3 attempts instead of 5, so a hanging channel
  fails visibly instead of loading forever; the connecting status now also
  shows the attempt number (e.g. "CONNECTING · DASH · 2/5").

## 3.2.5 — 2026-12-28 (DRM retry honesty + fetch diagnostics)

- DRM channels now retry only with their real container (different
  User-Agent/transport per attempt). Previously the ladder fell through to
  HLS/progressive, so the final screen showed a misleading "#EXTM3U"
  parser error that hid the actual DASH/DRM failure. The real first-attempt
  error is now what stays on screen (and in the playback log).
- Error hint for DRM channels no longer tells the user to tap a VLC button
  that cannot decrypt the channel; it points to closing OTT Navigator
  fully and reloading.
- Playback log now records whether the ClearKey key fetch succeeded
  ("Clearkey fetch: OK/FAILED") so a copied log (Settings → Copy logs)
  shows exactly which stage fails on a given channel/device.

## 3.2.4 — 2026-12-28 (own ClearKey fetching; VLC launch guard)

- The Media3-internal ClearKey license request format does not match what
  the DRMLIVE license servers accept, so Broadpeak/Jio DASH channels (e.g.
  Maa HD) still failed and fell through to the misleading HLS parser error.
  The player now fetches ClearKey keys itself before playback: it reads the
  manifest's default_KID values, POSTs {"kids":["<base64url kid>"]} to the
  playlist's license URL (verified live against jtck/sling_ck endpoints),
  caches the JWK response, and feeds it to Media3 via LocalMediaDrmCallback
  with the ClearKey UUID/provider set. Combined with the 3.2.3 manifest
  scheme rewrite, DASH DRM now decrypts like in FFmpeg-based players.
  (Behavioral/protocol-level compatibility implemented clean-room; no code
  copied from OTT Navigator or TiviMate.)
- VLC launch guard extended: the standalone VLC Player launch is also
  blocked for DRM channels with a clear message, so no green scrambled
  video from either VLC path. RTMP-to-VLC launch now only finishes the
  player when the VLC screen actually opened.

## 3.2.3 — 2026-12-28 (Broadpeak/Jio ClearKey DASH fix; VLC green-screen guard)

- Root cause from Maa HD (jt.drmlive.net): its Broadpeak MPD declares only a
  Widevine ContentProtection scheme, while the playlist license is ClearKey
  (license_key URL serves the same CENC keys; verified live that it answers
  POST {"kids":[...]} with JWK keys). Media3 would not match a ClearKey
  license with a Widevine-scheme manifest, so DASH failed, retries fell
  through to HLS ("does not start with #EXTM3U") and progressive attempts,
  and VLC showed encrypted segments as green scrambled video.
- Fix: for ClearKey DASH channels the manifest is now rewritten on the fly
  (Widevine/PlayReady scheme UUID -> ClearKey UUID) via a wrapping
  DataSource, so Media3 pairs the manifest with the playlist's ClearKey
  license URL — the same effective trick FFmpeg-based players use.
- VLC guard: DRM channels (ClearKey/Widevine license info present) no
  longer start in the VLC engine; a clear message is shown instead of the
  green scrambled picture. Use the ExoPlayer engine for such channels.
- Retry ladder skips progressive for DRM channels (encrypted segments can
  never play as plain media).

## 3.2.2 — 2026-12-28 (format probing like OTT Navigator; garble/NPE fixes)

- Root cause found by analyzing the DRMLIVE playlist (1645 channels: 1071
  DASH .mpd, 424 HLS .m3u8, 136 extension-less URLs; 1193 channels carry
  ClearKey license info). OTT Navigator plays everything because its FFmpeg
  engine sniffs the actual stream format; our app forced a container from
  the URL and wasted attempts on wrong ones.
- New content probe: for extension-less/ambiguous HTTP URLs the player now
  fetches the first bytes once and classifies them (#EXTM3U -> HLS,
  <MPD -> DASH, SmoothStreaming -> SS, TS 0x47 / MP4 ftyp -> progressive),
  caches the result, then plays with the right container on the first
  attempt. Verified against the live DRMLIVE license server: ClearKey
  license URLs answer POST {"kids":[...]} with JWK keys, which Media3's
  ClearKey flow already uses.
- Removed SmoothStreaming from the retry ladder (unless the channel itself
  is SS): forcing SS on non-SS content crashed with an SsManifest
  NullPointerException shown on the error screen.
- Disabled ExoPlayer tunneling in code: tunneling is only valid with a
  SurfaceView, and with our TextureView it corrupts frames (grey/green
  garbled picture in the user's screenshot). The Settings tunneling toggle
  is now effectively ignored for the built-in player.
- Error screen detail is truncated so failures show a short summary
  instead of a full stack message.

## 3.2.1 — 2026-12-28 (player darkness/confusion fixes from device screenshots)

- Fixed dark video: the top/bottom scrims added in 3.1 stayed visible after
  the overlay auto-hid, darkening the whole picture in landscape. Scrims now
  show/hide together with the player overlay (and PiP), are shorter
  (84dp/110dp) and lighter; glass panels are more translucent.
- Compact player deck: removed the third button row and hint line (Reload,
  Capture, Share and the VLC/Exo engine toggle now live in More options),
  smaller main buttons. Cleaner meta line (codec details moved out).
- Status text no longer sticks at "READY · WAITING FOR VIDEO" while playing.
- Playback retries now walk distinct containers (inferred, alternate,
  progressive, HLS, DASH, SmoothStreaming) instead of toggling only two
  kinds, so a DASH parser failure ("valid media presentation description")
  falls through to the right container instead of looping DASH.

## 3.2.0 — 2026-12-28 (Backup & Restore, from TiviMate/OTT feature analysis)

- Analyzed the TiviMate 6.0.0 and OTT Navigator 1.7.6.1 APKs (manifest,
  permissions, native libraries, feature strings). Both use an FFmpeg JNI
  video engine (libffmpegJNI.so; OTT also librtmp-jni.so); TiviMate is
  additionally packed with DexProtector. Their proprietary code was not
  copied — features below are our own clean-room implementation inspired by
  their feature sets. Our Media3/ExoPlayer + LibVLC engine stays.
- New Backup & Restore in Settings (feature present in both reference apps):
  Backup exports settings, favorites and playlist sources to
  `LiveTV-backup.json` (Documents in the app folder) and copies the JSON to
  the clipboard; Restore pastes a backup JSON and reapplies everything.

## 3.1.0 — 2026-12-28 (player glass look, quick options, phone auto-rotate)

- Player look rebuilt glass everywhere: floating glass top/bottom panels with
  elevation, top/bottom scrims over the video, gradient LIVE badge and status
  pill, gradient Play/Pause and primary action buttons, glass error panel.
- New quick action buttons in the player: PiP, screen rotation, Reload,
  Capture frame, Share, alongside Favorite, VLC Engine and More options.
- More options menu entries: Screen rotation, Reload stream, Capture frame
  (saves a PNG of the current video frame under Pictures/LiveTV in the app
  folder), Share channel.
- Phone auto-rotate during playback: when a landscape video starts on phone
  mode the screen switches to (sensor) landscape automatically, portrait
  videos stay sensor-portrait; rotation can be cycled Auto / Landscape /
  Portrait / Free from the player quick button or options menu and is
  remembered. TV mode stays landscape-locked as before.

## 3.0.0 — 2026-12-28 (glass interface rewrite)

- Whole-interface glass rewrite: translucent glass cards, buttons, inputs and
  panels on every screen (Home TV/Phone, Settings, Search, Guide, Playlists,
  Player, VLC Player, Mode Select).
- Home screens get a layered backdrop: deep-navy gradient plus soft violet and
  cyan glow orbs behind the content; top/bottom nav bars are floating glass
  pills with elevation.
- Phone channel cards are now poster cards: logo fills the card, channel name
  and meta sit on a bottom scrim, favorite is a glass circle button.
- Smooth motion: channel/category lists animate in with a staggered
  fade-and-rise; focused cards gently scale up (existing focus animator kept).
- Player/VLC control bars and error panels use the stronger glass surface;
  guide logos use the shared logo tile.
- No functional changes: all view IDs and playback behavior are unchanged.
  VLC engine is unchanged (Auto = ExoPlayer/Media3 by default; VLC via
  Settings, the error-screen VLC button, decoder-error fallback, or RTMP).

## 2.9.0 — 2026-12-28

- Premium interface pass: navy gradient backgrounds, violet-cyan accents,
  gradient buttons/badges, glass TV preview panel, poster phone cards.

## 2.8.0 — 2026-12-27

- Recently watched row and Picture-in-Picture.
