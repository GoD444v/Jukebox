# Changelog

Release notes for Jukebox. The in-app "What's New" screen reads
[`release/changelog.json`](release/changelog.json) — this file is the
human-readable mirror of the latest release.

## 2.5.0

Our biggest update yet — the first release under the new name, with the
Nothing player style, a full lyrics overhaul, the six original themes,
glass and dynamic color, a proper Local songs hold menu, YouTube ringtone
making, Song DNA, a sleep timer, QR room invites, Stats achievement
badges, a much richer Song info, and Echo-parity Home/Search/Playlists.

> We're sorry about one thing: v2.0.0 was signed with an Android debug key
> that we failed to back up, and that key is lost. No future build can sign
> over the v2.0.0 install, so Android treats 2.5.0 as a new app — back up,
> uninstall the old build, then install. The debug key is backed up now: a
> public, debug-only copy is committed in this repository
> (`keystore/debug.keystore`, checksum + fingerprints documented in
> `keystore/README.md`), and the debug build type signs with it. Release
> builds still sign with a separate private release key kept outside the
> repository and never committed.

### Player & lyrics

- Nothing theme and its player style, plus the Apple Music-inspired player:
  artwork wash, wavy seek bar, wavy play/pause stamp, player
  background/button/slider styles, hide-volume-slider switch
- Fullscreen lyrics: Modern naming, syllable joining, gradient and
  romanization (Korean Revised Romanization), position/blur/auto-scroll,
  highlight window, Re-sync fixes
- Ten word-by-word lyric styles (None, Fade, Glow, Slide, Karaoke, Apple
  Music, Apple Music V2, Vivi Music, Lyrics V2, MetroLyrics) with
  style/font/highlight customization and an on-device English translation
  option
- New lyrics providers and a provider registry with priorities and on/off
  toggles; lyric lag and provider fixes throughout
- Animated canvas in the player: a real looping artist clip over the
  artwork (Apple Music motion artwork / Tidal video covers,
  artist-validated and cached on device; toggle in Settings → Player style)
- Edit lyrics from the player ⋮ menu: your own per-song lyrics saved on
  this device (optional `[mm:ss.xx]` timestamps), Reset returns to provider
  lyrics

### Home hero & search

- Echo-style hero carousel on Home: big-thumbnail carousel built from
  recently played + your library + your YouTube account playlists +
  recommendations, artwork-deduped, and reshuffled on pull-to-refresh
  (resets to the new first card)
- Search now paginates infinitely on every tab, shows a Top result card in
  All, and ranks tracks ahead of videos (Echo-style track promotion)

### Lyrics picker & providers

- Provider picker rebuilt to Laya's behaviour: one automatic race per song,
  priority-ordered rows with FOUND / FETCHING / NOT_FOUND / NOT_FETCHED
  states, tap-to-fetch that keeps the sheet open until that provider
  actually becomes current, no re-probe when the sheet opens, and NOT_FOUND
  rows that cannot be requested twice. SimpMusic and Megalobiz are hidden,
  as in Laya.
- Provider fixes: Bini identify → ISRC shared with lrc.red, Genius plain
  user agent, Portato on the QQ QRC endpoint with a QRC parser, KuGou
  hash-first lookup (song hash → lyrics hash → download), a YouTube captions
  provider, LyricsPlus/YouLyPlus sharing one in-flight race, cleaned search
  names, and a canonical-artist fallback for junk queue artists.

### Look, sleep & rooms

- Glass surfaces on lyrics/player cards with a reduce-dynamic-blur option,
  and Material You dynamic color from the wallpaper in place of the picked
  palette. Liquid Glass now covers the play/pause button too.
- Sleep timer in the player: stop after the current track or after a chosen
  time, with a live countdown and an End shortcut.
- QR code invite for listen-together rooms (generate-only; encodes the room
  join link).
- Stats page achievement badges earned from the play history (play
  milestones, listening hours, day streaks, night/early-bird and
  explorer/loyal-fan badges).

### Themes

- Six original themes added (Classic, Cyberpunk, Sunset, Mono, AMOLED,
  Midnight); the look-alike Jukebox copies of Cyberpunk and Midnight were
  removed — saved choices under the old ids open the originals instead
- Every theme picker dot now shows two colours, and the selected theme is
  marked with a black check
- Black text now stays readable on yellow/lime accents across Home, Search,
  Local, dialogs and the player

### Local music

- Press and hold any Local song for its menu: Play next, Add to queue,
  Share, Edit Tags, Information, Set as Ringtone, Hide from Local, Delete —
  no per-row dots needed
- The playing song is highlighted in lime on Home, in Search results, and
  in Local (was sky blue in Local)
- From a playlist or album page, the bottom-bar tabs switch tabs again
  instead of leaving the page stuck on screen

### Ringtone & Song DNA

- Set any YouTube song as ringtone: trimmer with live preview, presets, and
  selections up to 5 minutes; the clip is cut for real and saved to system
  Ringtones, then chosen in the system picker
- Song DNA: track overview, artist card with bio, credits (performers,
  writers, producers, label, release date) parsed from official
  descriptions, and the song's story when one exists
- Song info shows the full description, upload date, subscribers, and
  likes/dislikes alongside the stream stats

### Downloads, export & library

- Faster downloads and export from every song menu; real MP3 export with
  title/artist tags and cover art, plus .m4a export
- Playlist management polish: rename, delete, sort, remove/add songs, save
  a local copy, bulk download
- Faster first load of the offline library at app start and sharper local
  artwork
- Playlists tab is now one merged Echo-style grid: local and YouTube
  playlists together in two columns (horizontal-scroll layout), with Liked
  Albums and Subscriptions in the same grid
- My Top 50 is a virtual screen computed live from your play history
  (Echo-style, with All time / 24h / Week / Month / Year filters) — never a
  saved playlist; the playlist older builds auto-created on first tap is
  removed once on upgrade
- Playlist overflow now matches Echo: Add to queue, Save all as MP3 or m4a,
  Export CSV, Sync to YouTube Music, and Modify with AI (in place, via your
  configured AI provider)

### Updates

- The app checks GitHub Releases at startup and from Settings (stable and
  beta channels); What's New is shown once after an update
- Update prompts open the official website with the exact release tag
  pinned; the app never downloads or installs an APK silently
