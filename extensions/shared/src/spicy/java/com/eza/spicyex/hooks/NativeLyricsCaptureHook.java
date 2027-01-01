package com.eza.spicyex.hooks;

import android.content.Context;

import com.eza.spicyex.SpotifyTrack;
import com.eza.spicyex.lyrics.providers.NativeLyricsSource;
import com.eza.spicyex.xposed.platform.SpotifySymbolResolver;
import com.eza.spicyex.xposed.platform.XpLog;

import java.util.Locale;

/**
 * Native lyrics capture coordinator adapted for Northstar's Morphe extension.
 *
 * <p>DexKit runtime probing is replaced by Northstar's direct {@code PlayerBridge}
 * integration plus all online/local lyric providers (LRCLIB, AMLL, QQ Music, NetEase,
 * SpicyLyrics.org, Spotify color-lyrics token fetch, and local TTML import).
 */
final class NativeLyricsCaptureHook {
    interface TrackProvider {
        SpotifyTrack getCurrentTrack();
    }

    private final ClassLoader classLoader;
    private final SpotifySymbolResolver symbols;
    private final NativeLyricsSource nativeLyricsSource;
    private final TrackProvider trackProvider;
    private final Context applicationContext;

    NativeLyricsCaptureHook(
            ClassLoader classLoader,
            SpotifySymbolResolver symbols,
            NativeLyricsSource nativeLyricsSource,
            TrackProvider trackProvider,
            Context applicationContext
    ) {
        this.classLoader = classLoader;
        this.symbols = symbols;
        this.nativeLyricsSource = nativeLyricsSource;
        this.trackProvider = trackProvider;
        this.applicationContext = applicationContext;
    }

    static String resolveClientLanguage(Locale appLocale, Locale systemLocale) {
        if (appLocale != null) {
            String appLanguage = appLocale.getLanguage();
            if (appLanguage != null && !appLanguage.isEmpty()) return appLanguage;
        }
        if (systemLocale != null) {
            String systemLanguage = systemLocale.getLanguage();
            if (systemLanguage != null && !systemLanguage.isEmpty()) return systemLanguage;
        }
        return "en";
    }

    void hook() {
        XpLog.log("[SpotifyPlusSpicy] Native capture running in Northstar Morphe mode (DexKit disabled)");
    }

    void fetchForCurrentTrack(String trackId) {
        // Handled through SpicyLyrics/color-lyrics fetch coordinator using Northstar's token bridge.
    }

    static String resolveSystemLanguage(Context context) {
        Locale appLocale = null;
        if (context != null) {
            try {
                appLocale = context.getResources().getConfiguration().getLocales().get(0);
            } catch (Throwable ignored) {
            }
        }
        return resolveClientLanguage(appLocale, Locale.getDefault());
    }
}
