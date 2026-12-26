<div align="center">
  <img src="assets/Screenshots/Themes.png" alt="Jukebox player themes: Retro Style, Liquid Glass, and Nothing Style" width="640"/>

  <h1>Jukebox</h1>

  <p><b>Ad-free YouTube Music streaming with synced lyrics, offline downloads, local playlists, and a hand-built VoxMusic-inspired design.</b></p>
</div>

# Jukebox


## Overview

Jukebox is an open-source YouTube Music streaming app for Android. It pairs
YouTube Music's vast catalog with a hand-built VoxMusic-inspired design —
chunky borders, offset shadows, and theme palettes — plus offline downloads,
synced lyrics, and local playlists.

The repository has two separate parts:

- `app/` — the Android client, **100% Kotlin + Jetpack Compose**.
- `website/` — the static promo and update site, written in plain **HTML, CSS,
  and JavaScript**. It is not bundled into the APK and does not use Kotlin.

Keeping the site static is deliberate: it gives GitHub Pages hosting, real HTML
for search engines and social previews, a no-JavaScript fallback, and fast
mobile loads without a build step.

> [!IMPORTANT]
> Jukebox is in **early development**. Expect rough edges and missing features.
> The source tree is version **2.5.0**. The newest published APK is
> **v2.5.0**. Because v2.0.0 was signed with the lost debug key and uses
> the old package name, Android installs 2.5.0 alongside it rather than
> updating; see [Installation & Setup](#installation--setup) before
> upgrading. Updates are checked in the app against GitHub Releases, and
> every download goes through the official website.
>
> We're sorry about one thing: v2.0.0 was signed with an Android debug key
> that we failed to back up, and that key is lost. The debug key is backed
> up now — a public, debug-only copy is committed in this repository
> (`keystore/debug.keystore`; yes, the debug key is in the repo, with its
> checksum and fingerprints documented in `keystore/README.md`) and the
> debug build signs with it. Release builds still use a separate private
> release key kept outside the repo.

## Table of Contents

- [Overview](#overview)
- [Screenshots](#screenshots)
- [Technical Architecture & Stack](#technical-architecture--stack)
- [Features](#features)
- [Installation & Setup](#installation--setup)
- [Updates & Releases](#updates--releases)
- [Support the Project](#support-the-project)
- [Contributors](#contributors)
- [Special Thanks](#special-thanks)
- [Legal Disclaimer](#legal-disclaimer)
- [License](#license)

## Screenshots

| | | |
|---|---|---|
| <img src="assets/Screenshots/Home%20Screen.png" alt="Jukebox home screen" width="220"> | <img src="assets/Screenshots/Player%20Screen.png" alt="Jukebox now playing screen" width="220"> | <img src="assets/Screenshots/Lyrics.png" alt="Jukebox synced lyrics screen" width="220"> |
| **Home** | **Now playing** | **Lyrics** |
| <img src="assets/Screenshots/Search%20Screen.png" alt="Jukebox search screen" width="220"> | <img src="assets/Screenshots/Playlist%20Screen.png" alt="Jukebox playlist screen" width="220"> |
| **Search** | **Playlist** |

More screenshots are on the project site:
[god444v.github.io/Jukebox/#screens](https://god444v.github.io/Jukebox/#screens).


## Technical Architecture & Stack

Jukebox is built on modern Android development practices, emphasizing clean
architecture, modularity, and high performance.

**Core Stack**

- **Kotlin (Android app):** 100% Kotlin, utilizing Coroutines and Flow for
  asynchronous data streams and state management. The `website/` folder is
  plain HTML/CSS/JS and is shipped separately.
- **UI Framework:** Jetpack Compose (Material 3) with a custom VoxMusic-inspired
  design system — 9 preset palettes (6 Vox originals + 3 Jukebox-tuned) + custom
  palette builder, two-colour picker dots, 3px borders, offset-shadow
  "chunky" components.
- **Architecture:** MVVM (Model-View-ViewModel). State is managed via `StateFlow`
  and hoisted where appropriate. No Hilt, no NavHost — tab state lives in
  `MainActivity`.

**Media & Playback**

- **Media3 (ExoPlayer):** The playback engine is powered by AndroidX Media3,
  providing a robust `MediaSessionService` that deeply integrates with Android's
  system media controls and background playback capabilities.
- **InnerTubeX Engine:** Handles media stream resolution and search/browse via
  the `innertubex` library (Gradle dependency, not vendored).
- **Local Media Management:** Built-in capability to scan and play local
  on-device audio files.

**Persistence & Data**

- **Room Database:** SQLite abstraction for caching local songs, custom
  playlists, and downloaded playlist metadata locally.
- **DataStore:** Type-safe preference storage using Jetpack DataStore
  (Preferences) to handle theme, tab order, download settings, and updater
  state.

**Updates**

- **GitHub Releases:** `UpdateChecker` reads the public release API, compares
  versions (including beta tags), and pulls `changelog.json` for What's New.
- **Official funnel:** Update prompts open the project website with the release
  tag pinned. The site holds a 30-second ad gate, then links to the APK on
  GitHub Releases. The app never downloads or installs an APK silently.

**Lyrics Under the Hood**

- **Multi-provider fan-out:** one automatic race per song across
  Kpoe/LyricsPlus, Kugou (KRC decode ported from `kugou-lyric`, now
  hash-first), Unison (TTML parse), LRCLIB (ISRC fast path), Bini
  (identify → ISRC), lrc.red (ISRC), Genius (plain UA), Portato/BetterLyrics
  (QQ QRC endpoint + QRC parser), and YouTube captions — with automatic
  best-pick, style customization, and the Laya-style picker states.
  See [NOTICE](NOTICE).

## Features

Release notes and the current roadmap live in
[CHANGE.md](CHANGE.md) and [release/changelog.json](release/changelog.json).

<details>
<summary><b>Streaming & Playback</b></summary>

- **Ad-Free** — Stream without any interruptions.
- **Background Playback** — Listen while using other apps or with the screen off.
- **Offline Mode** — Download tracks via a dedicated download manager with
  progress notification and cancel action.
- **WiFi-Only Downloads** — Reduce data consumption when on cellular networks.
- **Seamless Playback** — Mini player + full-sheet now-playing screen.
- **Search** — Infinite pagination on every tab, a Top result card, and
  track-first result ranking (Echo-style track promotion).
- **Apple Music Inspo Player** — A softened artwork wash behind Jukebox's
  chunky controls, with a wavy seek bar and a wavy play/pause stamp.
- **Animated Canvas** — A real looping artist clip over the player artwork
  (Apple Music / Tidal motion artwork, artist-validated and cached on
  device; toggle in Settings → Player style).
- **Player Appearance** — Background style, button colors, slider style, and
  a hide-volume-slider switch in Settings.
- **Ringtone Maker** — Set any YouTube song as ringtone: trimmer with live
  looping preview and presets, up to 5 minutes, really cut with ffmpeg and
  saved to system Ringtones, then chosen in the system picker.
- **Sleep Timer** — Stop after the current track or after a chosen time,
  with a live countdown and an End shortcut.
- **Song DNA** — Track overview, artist bio, and credits (performers,
  writers, producers, label, release date) parsed from official descriptions,
  with a Wikipedia fallback. Song info shows the full description, upload
  date, subscribers, and likes/dislikes.
- **Queue Persistence** — Queue and position survive restarts (resumes paused,
  never auto-plays).
- **Repeat / Shuffle** — Full playback mode support.

</details>

<details>
<summary><b>Playlists & Library</b></summary>

- **Local-First Playlists** — Create, rename, delete, and organize playlists
  stored in Room.
- **Add-to-Playlist Sheet** — Add any song to any playlist from the song menu.
- **Manual Reorder & Sorting** — Drag or arrow-reorder; sort by custom, name,
  or date.
- **Downloaded Playlist** — All offline tracks in one place with play/shuffle.
- **YouTube Import** — Paste a public playlist link, no sign-in.
- **Song-List Import** — Paste `Artist - Title` lines (Spotify copy-paste shape),
  first search hit wins each line.
- **CSV Export + Share** — Echo-compatible CSV or plain-text share from the
  playlist overflow.
- **Merged Playlists Grid** — Local and YouTube playlists in one Echo-style
  two-column grid (horizontal-scroll layout); Liked Albums and
  Subscriptions follow the same grid.
- **My Top 50** — A virtual most-played screen computed live from your play
  history (Echo-style period filters); never a saved playlist.
- **Playlist Actions** — Overflow menu: Add to queue, Save all as MP3/m4a,
  Export CSV, Sync to YouTube Music, and Modify with AI in place (via your
  configured AI provider).

- **Albums Browser** — Explore albums with detail pages.
- **Local Media** — Scan and play on-device audio files. Press and hold any
  local song for Play next / Add to queue / Share / Edit Tags / Information /
  Set as Ringtone / Hide from Local / Delete — no per-row dots.

</details>

<details>
<summary><b>Personalized Home</b></summary>

- **Genre Sections** — Picked at onboarding (or changed later in Settings),
  pinned Funk / Tamil / J-Pop first.
- **Because You Have X** — Related tracks grown from your own playlists.
- **Because You Like Y** — Related tracks grown from picked artists.
- **Home Visibility** — Master switch plus per-playlist toggles in Settings;
  the Downloaded mirror stays off Home by default.
- **Hero Carousel** — Big-thumbnail carousel built Echo-style from recently
  played + your library + your YouTube account playlists + recommendations
  (artwork-deduped, reshuffled on pull-to-refresh).

</details>

<details>
<summary><b>Backup & Restore</b></summary>

- **One JSON File** — Playlists, songs, genres, artists, theme, tabs, and
  visibility through the system file picker. No accounts, no servers.
- **Full Restore** — Wipe data, import the file, everything comes back.

</details>

<details>


<summary><b>Lyrics</b></summary>

- **Synced Lyrics** — Real-time synchronized lyrics from multiple providers.
- **Edit Lyrics** — From the player ⋮ menu: your own per-song lyrics saved
  on this device (optional `[mm:ss.xx]` timestamps); Reset returns to the
  provider lyrics.
- **Word-by-Word Timings** — Precise per-word synchronization where available.
- **Ten Animation Styles** — None, Fade, Glow, Slide, Karaoke, Apple Music,
  Apple Music V2 (letter by letter), Vivi Music (fluid), Lyrics V2 (fluid),
  and MetroLyrics.
- **Style Customization** — Font size, highlight, alignment, and word-timings
  toggle.
- **Multi-Provider** — a priority registry of sources (Kpoe/LyricsPlus,
  Kugou, Unison, LRCLIB, Bini, lrc.red, Genius, Portato/BetterLyrics,
  YouTube captions, and more) with automatic best-pick. The picker shows
  each source's race result — found, fetching, not found, or not fetched
  yet — and tapping an unfetched row fetches it while the picker stays
  open; not-found sources are not requested twice. SimpMusic and
  Megalobiz are hidden, as in Laya.

</details>

<details>
<summary><b>Customization</b></summary>

- **Theme Palettes** — 9 presets (6 Vox originals + 3 Jukebox-tuned) + custom
  palette builder; saved choices under removed ids alias to the Vox originals.
- **Dynamic Color & Glass** — Material You dynamic color from the wallpaper,
  and glass surfaces on lyrics/player cards (with a reduce-dynamic-blur
  option that fills them solid).
- **Light / Dark / System** — Full theme mode support.
- **Reorderable Tabs** — Customize bottom navigation order (persisted).
- **Switchable App Icons** — 6 launcher icons to choose from.

</details>

## Installation & Setup

**Android Installation**

Download from the official site:
[god444v.github.io/Jukebox](https://god444v.github.io/Jukebox/?download=1).
The site links to the APK on
[GitHub Releases](https://github.com/GoD444v/Jukebox/releases), which is the
source of truth for every build.

> [!WARNING]
> **Upgrading from v2.0.0.** The published `Nebula-v2.0.0.apk` predates the
> rename, was debug-signed, and uses the old `nebula.music` package. We're
> sorry: the debug key that signed v2.0.0 was not backed up and is lost, so
> no future build can update over it. The 2.5.0 build uses `jukebox.music`
> and a new release key, so Android installs it alongside the old app
> instead of updating it. Back up your playlists and settings, uninstall
> the old app, then install the new build. The debug key is backed up now —
> `keystore/debug.keystore` is committed in this repo for debug builds
> (debug only; release signing stays outside the repo). The
> [trust center](https://god444v.github.io/Jukebox/security.html) lists the
> v2.0.0 hashes and explains the signing change.

<details>
<summary><b>Building from Source</b></summary>

Clone the repository:

```bash
git clone https://github.com/GoD444v/Jukebox.git
cd Jukebox
```

Open in Android Studio and press Run — `local.properties` (SDK path) is
generated by the IDE on first open. The project needs JDK 21 and Android SDK
platform 37. Or via CLI:

```bash
./gradlew assembleDebug
```

Debug builds are signed with the public debug key committed in
[`keystore/`](keystore/README.md), so no local keystore setup is needed. Release
builds use credentials from `keystore.properties` at the repo root; that file
and the release key are never committed.

Run tests:

```bash
./gradlew testDebugUnitTest          # JVM unit tests
./gradlew connectedDebugAndroidTest   # on-device instrumented tests
```

</details>

## Updates & Releases

GitHub Releases is the source of truth. The app checks the public release API
on startup (and on demand in Settings) and compares the installed version with
the newest stable release, or with pre-releases when the beta channel is on.
When an update exists, the prompt opens the official website with that exact
release tag pinned, so a beta build never falls through to `releases/latest`.

The website holds a 30-second ad gate before linking to the APK on GitHub, and
there is no skip link. The gate keeps hosting and build costs covered without
putting ads inside the app. Release notes come from
[release/changelog.json](release/changelog.json), which the app also uses for
the What's New screen.

Release steps, signing requirements, and the v2.0.0 history are in
[release/README.md](release/README.md).

## Support the Project

If Jukebox has been useful to you, consider supporting its development. The
best support is a star, a bug report with logs, or a pull request.

## Contributors

Without the support of this incredible open-source community, none of this
would be possible. Thank you to everyone who has contributed to Jukebox!

<!-- Add contributor avatars here as they join -->

## Special Thanks

Jukebox stands on the shoulders of several excellent open-source projects.
Sincere thanks to:

| Project | Description |
|---|---|
| [Echo-Music](https://github.com/iad1tya/Echo-Music) | Feature/architecture reference (downloads, queue concepts) |
| [VoxMusic](https://github.com/SachinXpert/VoxMusic) | Palette data + design language (MIT, see `licenses/`) |
| [Metrolist / InnerTuneX](https://github.com/MetrolistGroup/innertubex) | Stream engine this app depends on (GPL-3.0) |
| [kugou-lyric](https://github.com/kangkang520/kugou-lyric) | KRC decode algorithm port (ISC, see `licenses/`) |
| [Unison](https://github.com/unison-music) | Lyrics API |
| [LyricsPlus](https://github.com/lyricsplus) | Lyrics API |
| [LRCLIB](https://github.com/tranxuanthang/lrcget) | Lyrics API |
| [Wikipedia](https://en.wikipedia.org) | Artist bios + song stories for Song DNA (best-effort fallback) |
| [ReturnYouTubeDislike](https://returnyoutubedislikeapi.com) | Like/dislike counts in Song info (best-effort; hidden when it refuses) |

Full attributions: [NOTICE](NOTICE).

## Legal Disclaimer

1. **100% Free, Open-Source & Strictly Non-Commercial**
   Jukebox is a fully open-source project (FOSS) created purely for educational
   purposes and personal use. We do not sell this application, nor do we
   monetize it in any way. There are no advertisements, no premium features, no
   subscriptions, and no hidden fees within the app.

2. **A Custom Client with Content Filtering**
   Jukebox acts strictly as a specialized, third-party web browser and client.
   It simply parses the publicly available website content and APIs of YouTube
   and YouTube Music, rendering them in a custom user interface. The ad-free
   experience it provides is fundamentally no different from using a standard web
   browser (like Chrome, Firefox, or Brave) equipped with a common ad-blocking
   extension (such as uBlock Origin).

3. **Support Content Creators**
   We deeply respect the hard work of artists, musicians, and content creators.
   We strongly encourage all users to subscribe to YouTube Premium. Purchasing
   a Premium subscription is the best way to financially support the creators
   you listen to and ensure the continued growth of the platform.

4. **No Hosting of Copyrighted Material**
   We do not host, upload, distribute, or store any audio, video, or copyrighted
   media files on our own servers. All content accessed through this application
   is stored entirely on Google's/YouTube's servers and remains the property of
   their respective copyright owners. The app merely acts as a conduit to stream
   publicly accessible links.

5. **User Responsibility & Legal Contact**
   The software is provided "AS IS", without warranty of any kind. The developers
   of Jukebox do not encourage or condone piracy. Users are solely responsible
   for ensuring their usage of this app complies with their local copyright laws
   and the Terms of Service of the platforms they access.

## License

Jukebox is licensed under the **GNU General Public License v3 or later
(GPL-3.0-or-later)**. See [LICENSE](LICENSE) and [NOTICE](NOTICE).
