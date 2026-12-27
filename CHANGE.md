# Jukebox — Change Log

![Jukebox player themes: Retro Style, Liquid Glass, and Nothing Style](assets/Screenshots/Themes.png)

## [v2.5.0] — 2026-12-26

Our biggest update yet — the first release under the new name, with the Nothing player style, a full lyrics overhaul, the six original themes, glass and dynamic color, a proper Local songs hold menu, YouTube ringtone making, Song DNA, a sleep timer, QR room invites, Stats achievement badges, a much richer Song info, and Echo-parity Home/Search/Playlists.

> Signing: v2.0.0 was signed with an Android debug key that we failed to back up, and that key is lost. No future build can sign over the v2.0.0 install, so Android treats 2.5.0 as a new app — back up, uninstall the old build, then install. The debug key is backed up now: a public, debug-only copy is committed in this repository (`keystore/debug.keystore`, checksum + fingerprints documented in `keystore/README.md`), and the debug build type signs with it. Release builds still sign with a separate private release key kept outside the repository and never committed.

### What's new

- **Player & lyrics**
  - Nothing theme and its player style, plus the Apple Music-inspired player: artwork wash, wavy seek bar, wavy play/pause stamp, player background/button/slider styles, hide-volume-slider switch
  - Fullscreen lyrics: Modern naming, syllable joining, gradient and romanization (Korean Revised Romanization), position/blur/auto-scroll, highlight window, Re-sync fixes
  - Ten word-by-word lyric styles (None, Fade, Glow, Slide, Karaoke, Apple Music, Apple Music V2, Vivi Music, Lyrics V2, MetroLyrics) with style/font/highlight customization and an on-device English translation option
  - New lyrics providers and a provider registry with priorities and on/off toggles; lyric lag and provider fixes throughout
  - Animated canvas in the player: a real looping artist clip over the artwork (Apple Music motion artwork / Tidal video covers, artist-validated and cached on device; toggle in Settings → Player style)
  - Edit lyrics from the player ⋮ menu: your own per-song lyrics saved on this device (optional `[mm:ss.xx]` timestamps), Reset returns to provider lyrics
- **Home hero & search**
  - Echo-style hero carousel on Home: big-thumbnail carousel built from recently played + your library + your YouTube account playlists + recommendations, artwork-deduped, and reshuffled on pull-to-refresh (resets to the new first card)
  - Search now paginates infinitely on every tab, shows a Top result card in All, and ranks tracks ahead of videos (Echo-style track promotion)
- **Lyrics picker & providers**
  - Provider picker rebuilt to Laya's behaviour: one automatic race per song, priority-ordered rows with FOUND / FETCHING / NOT_FOUND / NOT_FETCHED states, tap-to-fetch that keeps the sheet open until that provider actually becomes current, no re-probe when the sheet opens, and NOT_FOUND rows that cannot be requested twice. SimpMusic and Megalobiz are hidden, as in Laya.
  - Provider fixes: Bini identify → ISRC shared with lrc.red, Genius plain user agent, Portato on the QQ QRC endpoint with a QRC parser, KuGou hash-first lookup (song hash → lyrics hash → download), a YouTube captions provider, LyricsPlus/YouLyPlus sharing one in-flight race, cleaned search names, and a canonical-artist fallback for junk queue artists.
- **Look, sleep & rooms**
  - Glass surfaces on lyrics/player cards with a reduce-dynamic-blur option, and Material You dynamic color from the wallpaper in place of the picked palette. Liquid Glass now covers the play/pause button too.
  - Sleep timer in the player: stop after the current track or after a chosen time, with a live countdown and an End shortcut.
  - QR code invite for listen-together rooms (generate-only; encodes the room join link).
  - Stats page achievement badges earned from the play history (play milestones, listening hours, day streaks, night/early-bird and explorer/loyal-fan badges).
- **Themes**
  - Six original themes added (Classic, Cyberpunk, Sunset, Mono, AMOLED, Midnight); the look-alike Jukebox copies of Cyberpunk and Midnight were removed — saved choices under the old ids open the originals instead
  - Every theme picker dot now shows two colours, and the selected theme is marked with a black check
  - Black text now stays readable on yellow/lime accents across Home, Search, Local, dialogs and the player
- **Local music**
  - Press and hold any Local song for its menu: Play next, Add to queue, Share, Edit Tags, Information, Set as Ringtone, Hide from Local, Delete — no per-row dots needed
  - The playing song is highlighted in lime on Home, in Search results, and in Local (was sky blue in Local)
  - From a playlist or album page, the bottom-bar tabs switch tabs again instead of leaving the page stuck on screen
- **Ringtone & Song DNA**
  - Set any YouTube song as ringtone: trimmer with live preview, presets, and selections up to 5 minutes; the clip is cut for real and saved to system Ringtones, then chosen in the system picker
  - Song DNA: track overview, artist card with bio, credits (performers, writers, producers, label, release date) parsed from official descriptions, and the song's story when one exists
  - Song info shows the full description, upload date, subscribers, and likes/dislikes alongside the stream stats
- **Downloads, export & library**
  - Faster downloads and export from every song menu; real MP3 export with title/artist tags and cover art, plus .m4a export
  - Playlist management polish: rename, delete, sort, remove/add songs, save a local copy, bulk download
  - Faster first load of the offline library at app start and sharper local artwork
  - Playlists tab is now one merged Echo-style grid: local and YouTube playlists together in two columns (horizontal-scroll layout), with Liked Albums and Subscriptions in the same grid
  - My Top 50 is a virtual screen computed live from your play history (Echo-style, with All time / 24h / Week / Month / Year filters) — never a saved playlist; the playlist older builds auto-created on first tap is removed once on upgrade
  - Playlist overflow now matches Echo: Add to queue, Save all as MP3 or m4a, Export CSV, Sync to YouTube Music, and Modify with AI (in place, via your configured AI provider)
- **Updates**
  - The app checks GitHub Releases at startup and from Settings (stable and beta channels); What's New is shown once after an update
  - Update prompts open the official website with the exact release tag pinned; the app never downloads or installs an APK silently

### Everything in this build

- **Playback & sound**
  - Background playback (Media3 session + notification controls), queue with shuffle/repeat per playlist, autoplay radio, Up Next sheet, previous-track history
  - Crossfade (Settings → Playback), sleep timer, audio-focus/headset auto-pause
  - System Equalizer studio: 6 house presets, vertical faders, spatial FX (surround + reverb), persisted
  - Loudness normalization, skip-silence, playback speed/pitch, volume card synced with hardware buttons
  - **Audio visualizer**: real-time bars behind/over the player artwork — style, placement, bar count, sensitivity, smoothing, color (accent/theme/custom), 30/60 fps (Settings → Player style)
- **Audio sources**
  - YouTube Music streaming (Opus/AAC up to ~256 kbps by quality tier; Wi-Fi/cellular quality + data-saver downshift)
  - **JioSaavn** AAC up to 320 kbps — own switch in Settings → Audio source
  - **Monochrome** lossless FLAC — own switch, falls back automatically
  - **Audio extensions**: your own Echo-style addon servers (`/manifest.json`, `/search`, `/stream`), optional prefer-extensions priority
- **Look & themes**
  - Six palettes (Classic, Cyberpunk, Sunset, Mono, AMOLED, Midnight) + custom palette editor, light/dark/system modes
  - Player styles: Nothing (OLED), Liquid Glass, Apple Music wash/wavy seek; Material You dynamic color from wallpaper
  - **Animated canvas** artwork (looping artist clip over the cover) — off by default, toggle in Settings → Player style
  - Ambient mode, glass surfaces with reduce-blur option, 3 switchable app icons, reorderable bottom tabs
- **Lyrics**
  - Synced + word-by-word lyrics, 10 lyric styles, fullscreen lyrics, romanization (Japanese/Korean) and on-device English translation
  - Multi-provider picker with FOUND/FETCHING/NOT_FOUND states and priorities; edit your own per-song lyrics from the player
- **Library, local & downloads**
  - Local songs (Songs/Albums/Artists/Folders, hold-menu: Play next, Share, Edit tags, Ringtone, Hide, Delete)
  - Playlists: local Room playlists, YouTube account playlists (cookie login), import/export CSV + full backup/restore, bulk download, speed-dial pins
  - Downloads with MP3 (tagged + cover) and .m4a export, Wi-Fi-only mode, auto-download liked/frequent
  - Listen Together rooms with QR invite; Song DNA + rich Song info; ringtone maker (trim + preview, up to 5 min); Stats badges and virtual Top 50

### Fixed in this build (re-release of v2.5.0)

- **Songs stuck on Loading… — fixed.** The stream extractor was upgraded (innertubex v0.7.0 → v0.11.9): YouTube rotated its player cipher and the old bundled solver could no longer mint stream URLs, so every song waited forever. Streams now resolve in under a second.
- **Crash playing Japanese songs — fixed.** The Japanese romanizer dictionary was being renamed away by release minification, crashing the app when lyrics loaded. It is kept now, with a safe fallback.
- **Animated canvas is now off by default** (Settings → Player style to enable).
- **Audio providers:** JioSaavn (320 kbps) and Monochrome (FLAC) now each have their own switch in Settings → Audio source, next to the Audio source picker and Audio extensions (your own addon servers). Monochrome now uses its current apiv2 host.
- **Download-finished notification:** completed downloads now post a notification (failures already did).
- **Cached songs:** clear any single song's cached audio from its row (Library → Cached songs) without wiping the whole cache.
- **Settings search:** the query survives going into a setting and back (Echo-style), and Equalizer button / Modern equalizer results now land in the right place.
- **Navigation:** Back from a playlist opened on Home returns to Home (likewise Search), and the Settings hub restores its scroll position after a sub-screen.
- **Reset player style** now resets Hide volume slider to on (the Apple Inspired default) instead of off; selecting Apple Inspired also sets the Modern equalizer.
- **Liquid Glass** now covers the volume sliders and the Modern equalizer surfaces, not just the player chrome.
- **Download-queue icon** on playlist headers now shows only on the Downloaded playlist, not on imported/user playlists.
- **Crash reports:** if the app ever crashes, a report screen offers Share/Copy, and the last crash can be exported anytime from Settings → About → Export crash report.

## [v2.0.0] — 2026-10-19

### What's new

- **Playback & Player**
  - Crossfade switch (Settings → Playback): last 3s fade out, next song fades in over 3s (opt-in, off by default).
  - System Equalizer studio (full-screen, Vox-style): 6 house presets, vertical faders with 3D knobs, spatial FX (surround + reverb); persists across restarts.
  - Volume as tap-to-reveal card below Download; drives device MEDIA volume, syncs with hardware buttons via ContentObserver.
  - Swipe-down-to-dismiss full player (100dp threshold / 1200px/s flick, spring-back otherwise).
  - Player art at full resolution: `maxresdefault.jpg` (1280×720) leads, queue thumbnail fallback; `ArtImage` falls forward on Coil `error`. New `artUrls()` + `ArtUrlsTest` (5 cases).
  - Local song art now loads (MediaStore uri first, YouTube URL fallback).
  - Lyrics in the thumbnail slot: tapping Lyrics fades 280dp art out and lyrics in (360dp), Echo-style; duplicate below-controls card removed.
  - Lyrics styles now animate on line-level lyrics via `WordTiming` (proportional word split; kana/Han per-char).
  - Korean romanization (Revised Romanization, no dictionary) + on-device English translation (ML Kit, auto-detects script).
  - Lyrics provider registry: on/off toggles + priority reordering in Settings; new YouTube Music lyrics provider.
  - Blacklist: Block/Unblock song row in every 3-dot menu; hidden from Search & Home; Settings → Blocked songs manager.
  - Pause history switch; save whole queue as playlist (💾 in Up Next).
  - Shuffle/repeat are per-scope (the playlist you're playing), not global; Shuffle now actually starts playback at a random song. Play all / Shuffle / Repeat on Liked songs, albums, artists, Local.
  - Autoplay wraps the queue (off = stop); lone song + Autoplay starts radio; radio top-ups itself 5 songs from the end.
  - Up Next queue sheet with highlighted playing row; optional remove-from-queue.
  - MiniPlayer: previous button added; queue-list icon removed.
- **Local music**
  - Tile landing (Songs / Albums / Artists / Folders) with live counts; layered back (button == gesture).
  - Folders view (browse by folder) + Album artists (ALBUM_ARTIST tag, majority-artist grouping for tag-less albums).
  - Sort in a 3-dot menu (Name/Artist/Album/Date updated + direction, persisted).
  - Per-view search wording ("Search songs/albums/artists/folders"); tighter controls gap.
  - Pull-to-refresh rescan; artwork via Coil + letter fallback.
- **Playlists & Library**
  - Delete created playlist from its own screen (confirm dialog).
  - YouTube playlists: overflow top-right, sort actually re-sorts, remove/add songs, "Save a local copy".
  - Bulk Download all (confirm dialog, dedup, skip already-downloaded) on playlist/album/liked/Home.
  - Speed dial: pin playlists to Home top row (DB-backed, JOINs live name/count).
  - Play next / Add to queue for whole playlists.
  - Playlists tab scrollable, dedup "liked" entries, reordered (Liked → Local → Downloaded → YouTube → user).
  - Liked songs artwork fix (`unwrapHeader`, 3 levels).
  - Account playlists via cookie login; "YouTube liked songs" card.
  - Genres cleared on connect/sign-out.
- **Home & Search**
  - Echo-style horizontal layout toggle: QuickPicks hero carousel (5s auto-scroll), 4-row song grid, mixed cards.
  - Load-more (continuation) infinite scroll.
  - Listen-together button in header.
  - Blocked-song filtering in Home/Search.
  - Search history (recent searches) + Play history screen (date-grouped).
  - View artist / View album / Song info / Refetch wired up.
  - Shuffle/Share icons visible on dark palettes; playlist header shadow slab fixed.
- **Settings & Auth**
  - Settings hub + sub-screens with slide animation + swipe-back gesture.
  - Cookie-based login (replaces Google Sign-In): WebView + paste fallback; cookie persistence fixed.
  - Blocked songs manager; Equalizer moved out of Settings into player.
  - In-app update checker (GitHub releases, auto-check).
  - App icon switcher (3 icons, Reset launcher icon).
- **Listen Together**
  - Wire format matched to server (Protobuf/JSON dialect); host approval UI.
  - Guest plays host's song on join; room survives screen re-entry; host track changes broadcast.
  - Listen Together button wired in all 3-dot menus.
  - Guest crash fix (wrong thread).
- **Downloads**
  - Download notification "Cancel" rename; bulk download all.

### Fixes
- App crash on every song play (StackOverflowError in `ChunkedDataSource.chunked()` self-recursion) — one-line fix + test.
- Songs failing at 0:00–0:00 (SABR/HLS guard, header injection, expiresAt cache, `DefaultDataSource` upstream for `content://`).
- Audio stalls on first play (150ms load control, buffering state, `StallWatchdog`, 1MB chunked source).
- Local songs never played (MediaStore content URI instead of deprecated DATA path; `DefaultDataSource`).
- Playlist sort never re-sorted (shadowed `sortType`/`descending` locals).
- Thumbnail flat (border drawn over photo; offset extrusion added).
- Hide Lyrics ran 1000ms vs Show's 500ms (keyed off `artAlpha`) — now keyed off `showLyrics`.
- Shuffle/Share icons invisible on dark palettes (icon ink follows accent luminance).
- Playlist header black slab (shadow sized to slot, pill content-sized) — shadow now `drawBehind` on the same Box.
- Account playlists blank artwork + raw browseId title (`unwrapHeader`, 3 levels).
- Cookie persistence lost on restart (`save`/`clear` now `suspend` and awaited).
- Duplicate "Liked songs" entry (renamed to "YouTube liked songs").
- Lyrics styles did nothing on some songs (line-level lyrics now get approximate word timings).
- Korean romanizer liquid-coda + coda-cluster defects fixed.
- LRCLIB crash on error object response.
- YouTube Music lyrics provider dead (missing `ContentNegotiation`) — fixed.
- Full-screen lyrics button solid black (extrusion box removed).
- MiniPlayer thumb left at `mqdefault` (320px, fine at that size).
- Settings refactor hub/sub-screens; About unchanged.

## [v1.0.0] — 2026-10-03

**Streaming & Playback**
- YouTube Music search + streaming (songs, videos, albums, artists)
- Grouped results: Songs → Videos → Playlists → Albums → Artists headings
- Home feed with chips, cards, sections + per-section play/shuffle/repeat/download
- Personalized sections: genre picks, "Because you have X" (own playlists), "Because you like Y" (picked artists) — no account needed
- Background playback via Media3 MediaSessionService
- Mini player + full-sheet now-playing screen
- Repeat / shuffle, queue persistence across restarts (resumes paused)
- Shuffle-proof Previous (history stack) + notification Prev/Next buttons
- Start Radio (queue merge + dedup)
- Explicit badge + video-song filtering

**Downloads & Offline**
- Media3 DownloadService with foreground progress notification + cancel
- Download queue screen with active-count badge
- WiFi-only download mode (network-aware)
- Downloaded-songs playlist with play/shuffle
- Cache clearing

**Playlists & Library**
- Local-first playlists in Room (composite key, real migrations)
- Create / rename / delete playlists + unified Add window (New, Nebula, YouTube, Spotify, Others — no accounts)
- YouTube link import (anonymous), Nebula/Spotify/Others CSV import, pasted song lists
- CSV export + share from the detail overflow
- Full-app backup & restore (one JSON: playlists + all settings)
- Add-to-playlist sheet from song menu (Nebula-styled)
- Manual reorder + sort (custom / name / date added)
- Playlist covers via Coil with accent-tile fallback
- Albums browser + album detail pages
- Local on-device music scanning + playback
- Home visibility: section master switch + per-playlist toggles (Downloaded mirror off by default)

**Onboarding**
- 4 pages: genre picks, playlist import, live theme preview, favorite artists
- Each page persists immediately; Skip jumps to the end, never loops

**Lyrics**
- Multi-provider fan-out: Kpoe/LyricsPlus, Kugou (KRC), Unison (TTML), LRCLIB
- Tier-ranked best-pick with session cache
- Word-by-word timings where available
- Apple V2 default style; picker (highlight, alignment, font size, word-timings toggle)

**Customization**
- 6 theme palettes + custom palette editor with live preview
- Light / dark / system theme modes
- Reorderable bottom tabs (persisted)
- 3 switchable app icons (full density sets from real artwork)
- VoxMusic-inspired design system (3px borders, offset shadows, chunky components)

---
