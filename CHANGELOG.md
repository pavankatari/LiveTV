# Changelog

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
