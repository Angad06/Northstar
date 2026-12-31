<p align="center">
  <img src="patches-bundle.png" alt="Spicetify + Liquid Glass Logo" width="128" height="128">
</p>

# Spicetify + Liquid Glass Spotify Patches

Combined Android patch bundle for use with **Morphe**, merging:

- **[spicetify/morphe-patches](https://github.com/spicetify/morphe-patches)** — Spicetify themes, Marketplace, extensions, clean sharing links, Home pins, server local files, and UI brand-ad/Premium-tab hiding.
- **[southstar21dev/southstar21-patches](https://github.com/southstar21dev/southstar21-patches)** — Floating iOS 26-style **Liquid Glass**, **Material 3 Expressive**, and **Solid** navigation bar with live blur, edge refraction, jelly drop physics, and the **Garage** live editor.

> **Independent project**: Not affiliated with Spotify, Morphe, Spicetify, or southstar21. See [NOTICE](NOTICE) for name restrictions and third-party attributions.

## How to use these patches

Tap the button below to add this source directly to **Morphe Manager**, or manually add `https://github.com/Angad06/spicetify-glass-patches`:

<a href="https://morphe.software/add-source?github=Angad06/spicetify-glass-patches">
  <img src=".github/assets/add-to-morphe.svg" alt="Add to Morphe" height="48">
</a>

> **Important**: Disable the standalone `Spicetify Android patches` source if you already have it added — both bundles patch `Lp/cve1;` and will conflict if enabled together on Spotify.

Inside Spotify, open **Profile → Settings and privacy → Spicetify → Liquid Glass bar** to switch bar styles, open the **Garage**, or view/copy **Diagnostics**.

## Patches list

<!-- PATCHES_START -->
> **[v1.6.1](https://github.com/Angad06/spicetify-glass-patches/releases/tag/v1.6.1)**&nbsp;&nbsp;&middot;&nbsp;&nbsp;`main`&nbsp;&nbsp;&middot;&nbsp;&nbsp;**9 patches** across **1 app**&nbsp;&nbsp;&middot;&nbsp;&nbsp;[Full details](PATCHES.md)

| # | App | Patches | Version | Package |
|---|---|---|---|---|
| 1 | [**Spotify**](PATCHES.md#spotify-comspotifymusic) | 9 | `9.2.4.2644` | [`com.spotify.music`](https://play.google.com/store/apps/details?id=com.spotify.music) |
<!-- PATCHES_END -->

## Building locally

```bash
./gradlew buildAndroid
./gradlew generatePatchesList
```

The built bundle is written to `patches/build/libs/patches-*.mpp`.

## Compatibility & Notes

- Target APK: **Spotify `9.2.4.2644`** (ARM64 build `148916300`).
- On Spotify `9.2.4.2644`, `navigation_bar` is `MainLayoutContentContainerView -> yg4` (0 Android child Views). The `Liquid Glass navigation bar` patch automatically activates a virtual slot-mapped bar (4 tabs when Premium is hidden, 5 when shown) and forwards RTL-aware touch taps into `yg4`.

## License & Credits

- Licensed under [GPL-3.0](LICENSE) with the upstream [NOTICE](NOTICE) retained.
- Built from the [Morphe patches template](https://github.com/MorpheApp/morphe-patches-template).
- Combines [spicetify/morphe-patches](https://github.com/spicetify/morphe-patches) (GPL-3.0) and [southstar21dev/southstar21-patches](https://github.com/southstar21dev/southstar21-patches) (GPL-3.0).
- Liquid Glass lens shader and drop physics adapted from [AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass) by Kyant (Apache-2.0, see [LICENSES/AndroidLiquidGlass-Apache-2.0.txt](LICENSES/AndroidLiquidGlass-Apache-2.0.txt)).
- Material 3 Expressive shapes adapted from AndroidX (Apache-2.0, see [LICENSES/AndroidX-Apache-2.0.txt](LICENSES/AndroidX-Apache-2.0.txt)).
