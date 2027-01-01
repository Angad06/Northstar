package com.eza.spicyex.hooks;

import android.content.Context;

import com.eza.spicyex.lyrics.LyricsDocument;

/**
 * No-op stub inside Northstar's Spotify-only Morphe bundle.
 * Android Auto lyrics require hooking {@code com.google.android.projection.gearhead},
 * which is outside the scope of a Spotify Morphe patch.
 */
public final class AutoPrototypePublisher {
    AutoPrototypePublisher(Context context, LyricsSessionManager manager) {
    }

    public static boolean isAutoDisplaySettingKey(String key) {
        return false;
    }

    static LyricsDocument projectDocument(LyricsDocument source,
                                          com.eza.spicyex.lyrics.ChineseCharacterForm form) {
        return source;
    }

    void start() {
    }

    void stop() {
    }
}
