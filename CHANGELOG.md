# Changelog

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
