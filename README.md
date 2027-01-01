<div align="center">

<img src="patches-bundle.png" alt="Northstar Logo" width="136" height="136">

# Northstar

**The all-in-one [Morphe](https://morphe.software/) patch bundle for Spotify Android.**

Spicetify themes, Marketplace & 36 desktop extensions — fused with southstar21's floating **Liquid Glass**, **Material 3 Expressive**, and **Solid** navigation bar.

<p>
  <a href="https://github.com/Angad06/Northstar/releases/latest">
    <img src="https://img.shields.io/github/v/release/Angad06/Northstar?style=flat-square&color=1DB954&label=release" alt="Latest release">
  </a>
  <img src="https://img.shields.io/badge/Spotify-9.2.4.2644-1DB954?style=flat-square&logo=spotify&logoColor=white" alt="Spotify 9.2.4.2644">
  <img src="https://img.shields.io/badge/ARM64-148916300-222222?style=flat-square" alt="ARM64 build 148916300">
  <img src="https://img.shields.io/badge/patches-10-blue?style=flat-square" alt="10 patches">
  <a href="LICENSE">
    <img src="https://img.shields.io/badge/license-GPL--3.0-orange?style=flat-square" alt="GPL-3.0 License">
  </a>
</p>

<br>

<a href="https://morphe.software/add-source?github=Angad06/Northstar">
  <img src=".github/assets/add-to-morphe.svg" alt="Add to Morphe" height="50">
</a>

<sub>Tap above on Android to add Northstar directly to Morphe Manager · [Manual setup](#install) · [Full patch list](PATCHES.md)</sub>

</div>

---

> [!WARNING]
> **Disable the standalone `Spicetify Android patches` source** if you already have it enabled in Morphe Manager. Both bundles patch `Lp/cve1;` and check its exact digest, so enabling them together on Spotify will fail with `Spotify settings ABI changed`.

> [!NOTE]
> Northstar targets **Spotify `9.2.4.2644`** (ARM64 build `148916300`). This repository publishes patch source and `.mpp` bundles only — never Spotify APKs. It is an independent project and is not affiliated with Spotify, Morphe, Spicetify, or southstar21.

---

## ✨ What's inside

Northstar combines **[spicetify/morphe-patches](https://github.com/spicetify/morphe-patches)**, **[southstar21dev/southstar21-patches](https://github.com/southstar21dev/southstar21-patches)**, and **[amarinne/spicy-ex](https://github.com/amarinne/spicy-ex)** into a single **11-patch** bundle — plus Android-style **Adaptive playback**. Everything lives inside Spotify under **Profile → Settings and privacy → Spicetify**.

| Patch | Default | Category | Summary |
|---|:---:|---|---|
| **Spicy EX lyrics** | On | Lyrics | Animated synced lyrics, Now Playing player cards (Live Lyric Card, Theater View, Artwork Lyrics Overlay), animated Share Cards, 30+ AGSL Paper Shaders, LRCLIB/AMLL/QQ/NetEase/SpicyLyrics.org/TTML sources, offline & AI readings/translation *(Android Auto excluded; requires separate root/LSPosed app)* |
| **Liquid Glass navigation bar** | On | Navigation | Floating iOS 26-style Liquid Glass, Material 3 Expressive, or Solid bar with live blur, refraction, jelly physics, Garage editor, and theme syncing |
| **Adaptive playback** | On | Playback | Automatically pauses Spotify when media volume drops to 0 (or is muted) and resumes when you raise it back up — no restart needed to toggle |
| **Theme colors** | On | Appearance | Built-in presets, OLED, Material You, custom colors, Spicetify Marketplace themes, `color.ini` / `--spice-*` CSS import, and background images |
| **Spicetify extensions** | On | Extensions | 36 Android ports of desktop Spicetify extensions, each off until enabled in the Marketplace's Extensions tab |
| **Clean sharing links** | On | Privacy | Strips `si`, `pi`, and `utm_*` tracking parameters from `open.spotify.com` links while preserving timestamps and context |
| **Pin shortcuts on Home** | On | Home | Pin playlists, albums, or Liked Songs first on Home — with an optional **Show only my pins** mode |
| **Hide Home and Browse ads** | On | UI Cleanup | Hides image and video brand-ad sections on Home and Browse *(visual only; experimental)* |
| **Hide player ad cards** | On | UI Cleanup | Hides image brand-ad cards and embedded ad pages in Now Playing *(visual only; experimental)* |
| **Hide Premium tab** | On | Navigation | Hides the Premium navigation tab *(UI only; restart Spotify after toggling)* |
| **Local files from a server** | Opt-in | Library | Streams HTTPS WebDAV folders or Jellyfin music libraries into Local Files and Your Library *(Expert mode; non-root)* |

---

## 🫧 Liquid Glass navigation bar

Brings southstar21's signature floating navigation bar straight to Spotify, deeply integrated with Spicetify settings and themes.

- **Three bar styles** — switch anytime between **Liquid Glass** (iOS 26-style frosted glass), **Material 3 Expressive**, and **Solid** with a live interactive preview stage.
- **Live blur & edge refraction** — real-time backdrop blur and AGSL lens refraction shaders (Android 13+) that bend content behind the glass edge.
- **southstar21 jelly physics** — thicker glass profile with a wobbling refraction drop when pressing or dragging between tabs.
- **Full Garage live editor** — tune the look in real time right inside Spotify, preview changes on the stage, and export/import shareable look codes (`SS21-S...`).
- **Match Spicetify theme** — automatically tints the floating bar's surface, text, and badges from your active Spicetify theme colors.
- **Spotify `9.2.4.2644` virtual slot bar** — Spotify's `navigation_bar` uses `MainLayoutContentContainerView -> yg4` with no child Android Views. Northstar automatically activates a slot-mapped virtual bar (**4 tabs** when Premium is hidden, **5 tabs** when shown) and forwards RTL-aware touch taps directly into `yg4`.
- **HexaGun Liquid Glass everywhere** — powered by a Java port of **[lullakhau/HexaGun](https://github.com/lullakhau/HexaGun)**'s unified Liquid Glass engine (`HexaGunOptics`, `HexaGunGlassConfig`, `HexaGunGlassDrawable`):
  - **Mini-player bar**: floating rounded Liquid Glass card with live `RenderNode` backdrop blur (Android 12+), HexaGun vibrancy curve, AGSL `RoundedRectRefraction` shader (Android 13+, optional 7-tap chromatic dispersion), physical tinted-glass medium film, dual symmetric specular lobes, cleared opaque/gradient album wrappers, and cleanly rounded inner album art (`10dp`).
  - **Buttons, pills & chips**: frosted `HexaGunGlassDrawable` capsules for Back (`←`), Menu (`⋮`), playlist pills (`+ Add`, `Video`, `Edit`), Home filter chips (`All`, `Music`, `Podcasts`, `Audiobooks`), plus optical bevel rim overlays on accent & white Play/Pause circles.
  - **Sliders & switches**: HexaGun `LiquidSlider` / `GlassProgressBar` (`22dp` → `36dp` clear lens thumb, `9dp` rounded track) and `LiquidToggle` (`64×28dp` pill track, `40×24dp` → `48×30dp` refractive meniscus lens thumb) on Spotify `SeekBar` scrubbers, `Switch` toggles, and Spicetify settings buttons.
  - **HexaGun Glass settings (`Spicetify → Liquid Glass bar`)**: segmented **Fastest / Balanced / Quality** selector, **iOS 27 glass**, **Frost**, and **Chromatic dispersion** toggles, plus live **Colour** (`0–100%`, default `70%`), **Frost** (`0–24 dp`, default `4 dp`), **Film** (`0–80%`, default `29%`), and **Mini-player corners** (`14–32 dp`, default `24 dp`) sliders.
- **Built-in Diagnostics** — live view-tree readout for the nav bar, mini-player (`Mini tree:`), and active HexaGun recipe/chrome (`Chrome:`) with one-tap **Copy diagnostics** and **Re-scan glass elements**.

### Patch options (configurable in Morphe Manager)

| Option | Key | Default | Values / Range | Description |
|---|---|---|---|---|
| **Default bar style** | `barStyle` | `Liquid Glass` | `Liquid Glass`, `Material 3 Expressive`, `Solid` | Initial style on first launch (changeable anytime in-app) |
| **Blur radius** | `blurRadius` | `4` | `Clear` (`2`), `Default` (`4`), `Frosted` (`12`) — range `0–40` dp | Blur applied to content behind the Liquid Glass bar |
| **Refraction strength** | `refractionStrength` | `60` | `Off` (`0`), `Subtle` (`30`), `Default` (`60`), `Strong` (`100`) — range `0–100` | Edge lens bending strength *(Android 13+)* |
| **southstar21 style** | `southstar21Style` | `true` | `true` / `false` | Thicker glass with wobbling jelly refraction drop |
| **Match Spicetify theme** | `syncWithSpicetifyTheme` | `true` | `true` / `false` | Tint the bar and glass elements using your active Spicetify theme |
| **Liquid Glass everywhere** | `glassEverywhere` | `true` | `true` / `false` | Also style the mini-player bar, circular buttons, pills, chips, and accent Play buttons |

---

## 🔉 Adaptive playback

Android-style auto-pause and resume tied directly to media volume — toggle anytime under **Profile → Settings and privacy → Spicetify → Playback** with **no restart required**.

- **Auto-pause at volume 0 or mute**: stops local Spotify playback as soon as media volume (`STREAM_MUSIC`) hits `0` or is muted.
- **Auto-resume when raised back up**: picks right back up when you raise volume above `0` (using `only_for_local_device` so it never starts a remote Spotify Connect speaker).
- **Smart safeguards**: ignores non-music volume streams, skips remote Spotify Connect playback, respects manual Play or track changes at volume 0, and won't resume during phone calls or when another app (like YouTube) is playing audio.
- **Works across Android 7–17**: watches both `VOLUME_CHANGED_ACTION` and `Settings.System` with Esperanto `ContextPlayer` commands and strict `KEYCODE_MEDIA_PAUSE` / `KEYCODE_MEDIA_PLAY` fallback.
- **Patch option**: `enabledByDefault` (`true` by default) in Morphe Manager.

---

## 🎨 Theme colors & Spicetify Marketplace

Customize Spotify's colors across Android Views and Compose screens *(requires Android 11+; hardcoded colors and some screens keep Spotify's palette)*:

- **10 built-in themes**: `Spotify`, `OLED`, `Midnight`, `Catppuccin Mocha`, `Dracula`, `Nord`, `Rosé Pine`, `Sunset`, `Material You` *(Android 12+)*, and `Material You, black background` *(Android 12+)*.
- **Custom color picker**: pick your own background, surface, and accent colors — derived role colors update automatically.
- **Spicetify Marketplace (Themes tab)**: browse community desktop themes sorted by GitHub stars, search with previews, download `color.ini` and switch color schemes. Cached for 6 hours with a **Refresh** button and **Galaxy V2** pinned at the top.
- **Paste a Spicetify theme**: paste any desktop theme's `color.ini` or CSS with `--spice-*` variables, pick a scheme, and choose an accent key (e.g. Catppuccin's `mauve`).
- **Background images**: applies theme background images (such as Hazy, CyberNight, and Galaxy V2) behind translucent main screens, with an optional **Blur background image** toggle.

---

## 🧩 36 Spicetify extensions

Manage all ported desktop extensions from **Spicetify → Extensions** (with live status) or the **Spicetify Marketplace → Extensions** tab. Every extension starts **off** until you turn it on; non-ported entries link directly to their GitHub page.

<details open>
<summary><b>Discovery & Playback</b> (8)</summary>

- **Play a random song** — adds a **Random** pill next to **All** on Home to play a track from all of Spotify (Web API search) or your library.
- **Shuffle+** — true random playback for playlists, albums, or Liked Songs via long-press on Now Playing's shuffle button (tap keeps normal shuffle), **Shuffle+ this playlist** in the `...` menu, or its settings sheet.
- **LuckyLP** — quick random album/LP playback.
- **Autoplay** — automatic playback continuation controls.
- **Play without Context** — play a single track without dragging in its playlist/album context.
- **Context Switcher** — switch playback context quickly.
- **Loopy Loop** — loop a chosen section of the current track.
- **Play Next** — insert a track to play immediately next.

</details>

<details open>
<summary><b>Filtering & Auto-Skip</b> (7)</summary>

- **Trash Bin** — throw songs or artists away from their `...` menu to auto-skip them whenever they play. Supports desktop-format **Export**, **Import**, and **Clear**.
- **Hide podcasts** — hides podcasts, episodes, and their filter chips on Home, Search, and Your Library. Includes **Also hide audiobooks** (on by default).
- **Auto Skip** — rule-based automatic skipping.
- **Skip by duration** — automatically skip tracks outside your preferred duration range.
- **Skip after timestamp** — skip to the next track once playback passes a set timestamp.
- **Skip song part** — skip intros/outros or unwanted segments of tracks.
- **AI Band Blocker** — block and skip flagged AI-generated artists/tracks.

</details>

<details open>
<summary><b>Info, Lyrics Context & Copy Tools</b> (7)</summary>

- **WikiFy** — quick artist/track Wikipedia lookup.
- **What It Means** — track meaning/context lookup.
- **YT Video** — jump to the track's video on YouTube.
- **Extended copy** — copy rich track, album, artist, or URI metadata.
- **Image opener** — open full-resolution cover art.
- **Display full Album date** — view full album release dates instead of just the year.
- **What's That Genre?** — inspect genre tags for tracks and artists.

</details>

<details open>
<summary><b>Stats, Ratings & Notes</b> (5)</summary>

- **SkipStats** — track your skip statistics locally.
- **Session Stats** — view listening stats for the current session.
- **Star Ratings** — rate tracks with stars saved on-device.
- **Writeify** — personal notes attached to songs.
- **Basify** — quick listening utility/baseline stats.

</details>

<details open>
<summary><b>Playlists & Library Tools</b> (7)</summary>

- **WhoAdded** — see who added a track in collaborative playlists.
- **Find Duplicates** — detect duplicate entries inside a playlist.
- **Find duplicate tracks** — find duplicate tracks across your library/selection.
- **Playlists with this song** — list playlists containing the current track.
- **Playlist intersection** — find overlapping tracks shared between playlists.
- **All of Artist** — collect and play an artist's full catalog.
- **Weighted Playlists** — weight playlist playback.

</details>

<details open>
<summary><b>Queue & Precision</b> (2)</summary>

- **Bookmark** — save timestamp/context bookmarks to jump back to later.
- **Queue Time** — calculate and view total queue duration.

</details>

---

## 🛡️ Privacy, Home & UI Cleanup

- **Clean sharing links** — removes `si`, `pi`, and known `utm_*` tracking parameters from `open.spotify.com` links immediately on share, while keeping playback timestamps, context, other parameters, and fragments intact.
- **Pin shortcuts on Home** — pin your chosen playlists, albums, or Liked Songs first on Home in your exact order, even when Spotify hides them. Toggle **Show only my pins** to hide Spotify's other shortcuts. Saved on-device; restart Spotify after changing.
- **Hide Home and Browse ads** — hides image and video brand-ad sections on Home and Browse *(experimental)*.
- **Hide player ad cards** — hides image brand-ad cards and embedded ad pages in Now Playing *(experimental)*.
- **Hide Premium tab** — hides the Premium tab from the bottom navigation bar (and automatically updates the Liquid Glass bar between 4 and 5 tabs). Restart Spotify after changing.

> **Scope note:** Northstar focuses purely on UI, theming, privacy, and workflow customization. Ad-hiding and Premium-tab patches only hide visual UI elements — they do **not** bypass audio ads, DRM, or Spotify subscriptions.

---

## ☁️ Local files from a server *(Opt-in)*

Stream your own music straight into Spotify's **Local Files** and **Your Library**:

- Supports **HTTPS WebDAV** folders and **Jellyfin** music libraries (requires byte-range request support).
- Adds server albums and artists after Spotify's items in Your Library with a dedicated provider filter chip (e.g. **Jellyfin**).
- Caches the last completed scan on-device so your library appears instantly on startup while refreshing in the background.
- Setup: enable in Morphe Manager's **Expert mode** → configure server details in **Spicetify → Server files** → tap **Save and scan** → enable Spotify's **Local audio files** under **Settings and privacy → Apps and devices**.
- Requires Android 8+ and is **not available for root mount installs** (needs manifest components for the track provider and browser).

---

## 📲 Install

1. **Add the source**: tap [**Add to Morphe**](https://morphe.software/add-source?github=Angad06/Northstar) above, or add it manually in Morphe Manager (**Sources → Add → Remote**):
   ```text
   https://raw.githubusercontent.com/Angad06/Northstar/refs/heads/main/patches-bundle.json
   ```
2. **Disable conflicts**: turn off standalone `Spicetify Android patches` if installed.
3. **Select Spotify `9.2.4.2644`** (ARM64 build `148916300`) and provide your own original APK or split-APK archive.
4. *(Optional)* Enable **Settings → Advanced → Expert mode** to tweak patch options or enable **Local files from a server**.
5. **Patch & install**. If switching from stock Spotify (different signing certificate), uninstall stock Spotify first — note that this clears local app data and downloads. Keep your Manager signing key so future updates preserve app data.
6. Open Spotify and configure everything in **Profile → Settings and privacy → Spicetify**.

<details>
<summary><b>Verified target APK details (APKMirror)</b></summary>

- **File:** `com.spotify.music_9.2.4.2644-148916300_minAPI24(arm64-v8a,armeabi-v7a,x86,x86_64)(nodpi)_apkmirror.com.apk`
- **SHA-256:** `997b1abe9c5f47df677d3d2d8ec05d5333e968fa89f51cc1cddfc03aad7ec82c`
- **Spotify cert SHA-256:** `6505b181933344f93893d586e399b94616183f04349cb572a9e81a3335e28ffd`

</details>

<details>
<summary><b>Returning to stock Spotify</b></summary>

Uninstall the patched app and reinstall Spotify from Google Play. Because stock Spotify uses a different signing certificate, it cannot install over a Manager-signed build directly.

</details>

---

## Patches list

<!-- PATCHES_START -->
> **[v1.11.1](https://github.com/Angad06/Northstar/releases/tag/v1.11.1)**&nbsp;&nbsp;&middot;&nbsp;&nbsp;`main`&nbsp;&nbsp;&middot;&nbsp;&nbsp;**11 patches** across **1 app**&nbsp;&nbsp;&middot;&nbsp;&nbsp;[Full details](PATCHES.md)

| # | App | Patches | Version | Package |
|---|---|---|---|---|
| 1 | [**Spotify**](PATCHES.md#spotify-comspotifymusic) | 11 | `9.2.4.2644` | [`com.spotify.music`](https://play.google.com/store/apps/details?id=com.spotify.music) |
<!-- PATCHES_END -->

---

## 🛠️ Building locally

```bash
./gradlew buildAndroid
./gradlew generatePatchesList
```

The compiled bundle is output to `patches/build/libs/patches-*.mpp` and can be loaded directly into Morphe Manager or [Morphe Desktop](https://github.com/MorpheApp/morphe-desktop).

---

## 📄 License & Credits

- Combined work distributed under **[AGPL-3.0](LICENSES/SpicyEX-AGPL-3.0.txt)** (due to Spicy EX integration) with upstream **[GPL-3.0](LICENSE)** and **[NOTICE](NOTICE)** retained (including Morphe's Section 7c name notice).
- Built from **[MorpheApp/morphe-patches-template](https://github.com/MorpheApp/morphe-patches-template)**.
- Combines **[spicetify/morphe-patches](https://github.com/spicetify/morphe-patches)** (GPL-3.0), **[southstar21dev/southstar21-patches](https://github.com/southstar21dev/southstar21-patches)** (GPL-3.0), and **[amarinne/spicy-ex](https://github.com/amarinne/spicy-ex)** (AGPL-3.0 — see [LICENSES/SpicyEX-NOTICE.txt](LICENSES/SpicyEX-NOTICE.txt) for Paper Shaders, OpenCC, Lucide, AMLL, Spicy Lyrics, and model attributions).
- Unified Liquid Glass engine, optics, sliders, toggles, and material controls ported from **[lullakhau/HexaGun](https://github.com/lullakhau/HexaGun)** (GPL-3.0), with optical bevel/specular equations from **[QWEA0/Liquid-Glass-Android](https://github.com/QWEA0/Liquid-Glass-Android)** (MIT).
- Liquid Glass lens shader and drop physics adapted from **[AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass)** / **[backdrop](https://github.com/Kyant0/backdrop)** by Kyant (Apache-2.0 — see [LICENSES/AndroidLiquidGlass-Apache-2.0.txt](LICENSES/AndroidLiquidGlass-Apache-2.0.txt)).
- Material 3 Expressive shapes adapted from **AndroidX** (Apache-2.0 — see [LICENSES/AndroidX-Apache-2.0.txt](LICENSES/AndroidX-Apache-2.0.txt)).
- See [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) for additional upstream acknowledgments.
