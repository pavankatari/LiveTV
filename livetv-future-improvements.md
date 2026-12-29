# LiveTV future improvements (Kotlin)

- EPG Grid View: visual timeline grid (time × channels) instead of current NOW/NEXT text
- Catch-up / Restart from start: restart channel from program start using EPG data
- Subtitle / Audio track selection during playback: Media3 track selection exposed in player options
- Channel renaming (local alias): user renames locally, stored in Room, does not change playlist file
- Fast zap / pre-buffer next channel: preload next channel in background while playing current
- Channel reorder + save order: manual channel sorting saved in Room
- Picture-in-Picture multiview (PiP): tiny floating player while browsing
- Backup/restore via QR code or local JSON export (partly in AppSettingsActivity)
- Local backup/restore of playlists and settings to external storage or Google Drive
- Channel info panel improvements
- Auto-start last channel (already implemented)
- Audio track selection (already in player options? check)
- Subtitle track selection (already in player options? check)
- Channel guide / EPG preview panel improvements
- Settings categorization already implemented
- One-click playback already implemented
- Auto updater on startup already implemented
- Channel icon caching already implemented (Glide)
