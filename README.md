# Spicetify + Liquid Glass + Spicy EX

Combined Android patch bundle for use with **Morphe**, merging:

- **[spicetify/morphe-patches](https://github.com/spicetify/morphe-patches)** — Spicetify themes, Marketplace, extensions, clean sharing links, Home pins, server local files, and UI brand-ad/Premium-tab hiding.
- **[southstar21dev/southstar21-patches](https://github.com/southstar21dev/southstar21-patches)** — Floating iOS 26-style **Liquid Glass**, **Material 3 Expressive**, and **Solid** navigation bar with live blur, edge refraction, jelly drop physics, and the **Garage** live editor.
- **[amarinne/spicy-ex](https://github.com/amarinne/spicy-ex)** — Animated word/line-synced lyrics (**AMLL TTML DB**, **LRCLIB**, optional **SpicyLyrics.org** with personal client key), AGSL mesh-gradient animated backdrop (Android 13+), tap-to-seek, 30-day cache, and floating **Lyrics** button.

> **Independent project**: Not affiliated with Spotify, Morphe, Spicetify, southstar21, or Spicy EX. See [NOTICE](NOTICE) for name restrictions and third-party attributions.

## Patches (10 total)

Target APK: **Spotify `9.2.4.2644`** (ARM64 build `148916300`).

| Patch | Default | Description |
| --- | :---: | --- |
| **Liquid Glass navigation bar** | Yes | Replaces Spotify's bottom navigation bar with southstar21's floating Liquid Glass, Material 3 Expressive, or Solid bar. Includes live **Diagnostics** with **Copy diagnostics** and **Re-scan navigation bar** inside **Spicetify → Liquid Glass bar**. |
| **Spicy EX lyrics** | Yes | Full-screen animated synced lyrics overlay from **AMLL TTML DB**, **LRCLIB**, and optional **SpicyLyrics.org** (personal key). Includes AGSL mesh-gradient background (Android 13+), word-by-word highlight, tap-to-seek, 30-day cache, and a floating **Lyrics** button. |
| **Theme colors** | Yes | OLED, Material You, built-in presets, custom colors, and Spicetify Marketplace community themes (`color.ini`, `--spice-*` CSS, background images + blur). |
| **Spicetify extensions** | Yes | Android ports of Spicetify extensions (Trash Bin, Hide podcasts, Play a random song, Shuffle+, WikiFy, Loopy Loop, Bookmark, Queue Time, and more). |
| **Clean sharing links** | Yes | Strips tracking parameters from `open.spotify.com` links while keeping timestamps and context. |
| **Pin shortcuts on Home** | Yes | Pin playlists, albums, or Liked Songs first on Home. |
| **Hide Home and Browse ads** | Yes | Hides visual brand-ad sections on Home and Browse (does not suppress audio ads). |
| **Hide player ad cards** | Yes | Hides visual brand-ad cards in Now Playing (does not suppress audio ads). |
| **Hide Premium tab** | Yes | Hides the Premium navigation tab (does not alter subscription). |
| **Local files from a server** | Opt-in | Streams an HTTPS WebDAV folder or Jellyfin library into Local Files / Your Library. |

## Add to Morphe Manager

1. Open **Sources → Add → Remote** in Morphe Manager.
2. Paste this source URL:

   ```text
   https://raw.githubusercontent.com/Angad06/spicetify-glass-patches/refs/heads/main/patches-bundle.json
   ```

3. Select **Spotify**, provide your stock **Spotify `9.2.4.2644`** APK/APKM (build `148916300`), and patch.
4. Inside Spotify, open **Profile → Settings and privacy → Spicetify**:
   - **Liquid Glass bar** — switch bar styles, open the **Garage**, or tap **Copy diagnostics**.
   - **Spicy EX lyrics** — open live lyrics, configure providers, set an optional **SpicyLyrics.org** key, toggle the floating **Lyrics** pill, or clear cached tracks.

## Building locally

```bash
./gradlew buildAndroid
./gradlew generatePatchesList
```

The built bundle is written to `patches/build/libs/patches-*.mpp`.

## License & Credits

- Licensed under **[AGPL-3.0](LICENSE)** (per GPLv3 §13, combining GPL-3.0 and AGPL-3.0 sources). See [NOTICE](NOTICE) for full attributions.
- Combines [spicetify/morphe-patches](https://github.com/spicetify/morphe-patches) (GPL-3.0), [southstar21dev/southstar21-patches](https://github.com/southstar21dev/southstar21-patches) (GPL-3.0), and core synced lyrics from [amarinne/spicy-ex](https://github.com/amarinne/spicy-ex) (AGPL-3.0).
- AGSL shader technique from [paper-design/shaders](https://github.com/paper-design/shaders) (Apache-2.0); Liquid Glass lens/drop physics from [AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass) (Apache-2.0); Expressive shapes from AndroidX (Apache-2.0).
