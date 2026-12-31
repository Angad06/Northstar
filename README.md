# Spicetify + Liquid Glass Spotify Patches

Combined Android patch bundle for use with **Morphe**, merging:

- **[spicetify/morphe-patches](https://github.com/spicetify/morphe-patches)** — Spicetify themes, Marketplace, extensions, clean sharing links, Home pins, server local files, and UI brand-ad/Premium-tab hiding.
- **[southstar21dev/southstar21-patches](https://github.com/southstar21dev/southstar21-patches)** — Floating iOS 26-style **Liquid Glass**, **Material 3 Expressive**, and **Solid** navigation bar with live blur, edge refraction, jelly drop physics, and the **Garage** live editor.

> **Independent project**: Not affiliated with Spotify, Morphe, Spicetify, or southstar21. See [NOTICE](NOTICE) for name restrictions and third-party attributions.

## Patches (9 total)

Target APK: **Spotify `9.2.4.2644`** (ARM64 build `148916300`).

| Patch | Default | Description |
| --- | :---: | --- |
| **Liquid Glass navigation bar** | Yes | Replaces Spotify's bottom navigation bar with southstar21's floating Liquid Glass, Material 3 Expressive, or Solid bar. Includes `barStyle`, `blurRadius`, `refractionStrength`, `southstar21Style`, and `syncWithSpicetifyTheme` options, plus the full **Garage** editor inside **Spicetify → Liquid Glass bar**. |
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
4. Inside Spotify, open **Profile → Settings and privacy → Spicetify → Liquid Glass bar** to switch between **Liquid Glass**, **Material 3 Expressive**, and **Solid**, toggle **Match Spicetify theme**, or open the **Garage** editor.

> **Compatibility note**: Existing `spicetify/morphe-patches` hooks enforce exact SHA-256 ABI digests (`NativeSettingsAbi`) for Spotify `9.2.4.2644` so they fail safely on incompatible APKs. The `Liquid Glass navigation bar` UI layer discovers tabs dynamically via stable resource IDs (`main_content`, `navigation_bar`, `now_playing_view_container`) and uses dialogs only (compatible with root-mount installs).

## Building locally

Uses `software.morphe.patches` `2.3.1` and `io.github.morpheapp:morphe-patcher` `2.9.2` from Gradle Plugin Portal & Maven Central (no GitHub Packages token required):

```bash
./gradlew buildAndroid
./gradlew generatePatchesList
```

The built bundle is written to `patches/build/libs/patches-*.mpp`.

## License & Credits

- Licensed under [GPL-3.0](LICENSE) with the upstream [NOTICE](NOTICE) retained.
- Combines [spicetify/morphe-patches](https://github.com/spicetify/morphe-patches) (GPL-3.0) and [southstar21dev/southstar21-patches](https://github.com/southstar21dev/southstar21-patches) (GPL-3.0).
- Liquid Glass lens shader and drop physics adapted from [AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass) by Kyant (Apache-2.0, see [LICENSES/AndroidLiquidGlass-Apache-2.0.txt](LICENSES/AndroidLiquidGlass-Apache-2.0.txt)).
- Material 3 Expressive shapes adapted from AndroidX (Apache-2.0, see [LICENSES/AndroidX-Apache-2.0.txt](LICENSES/AndroidX-Apache-2.0.txt)).
