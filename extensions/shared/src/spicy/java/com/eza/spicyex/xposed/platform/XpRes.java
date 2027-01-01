package com.eza.spicyex.xposed.platform;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.res.Resources;
import android.graphics.Typeface;

import java.io.IOException;
import java.io.InputStream;

/**
 * Resource and asset provider for the integrated Spicy EX engine inside Northstar.
 *
 * <p>Northstar's resourcePatch copies shaders, OpenCC tables, and fonts into Spotify's
 * {@code assets/spicyex/} directory without touching the manifest or resource IDs.
 * Every loader checks host assets first and falls back to the classloader for JVM tests.
 */
public final class XpRes {
    public static final String ASSET_PREFIX = "spicyex/";

    private static volatile Context hostAppContext;
    private static volatile Resources cached;

    private XpRes() {
    }

    public static void attachHostContext(Context context) {
        if (context == null) return;
        Context app = context.getApplicationContext();
        hostAppContext = app != null ? app : context;
        cached = hostAppContext.getResources();
    }

    public static void init(ApplicationInfo moduleInfo) {
    }

    public static void init(String sourceDir) {
    }

    public static synchronized Resources moduleResources(Context hostContext) {
        if (hostContext != null) {
            return hostContext.getResources();
        }
        if (cached != null) return cached;
        Context app = hostAppContext;
        if (app != null) {
            cached = app.getResources();
            return cached;
        }
        return null;
    }

    public static synchronized Resources resourcesForLanguage(String language) {
        return moduleResources(hostAppContext);
    }

    /** Opens a bundled Spicy EX resource (e.g. "paper-shaders/catalog.tsv" or "/opencc/STCharacters.txt"). */
    public static InputStream openResource(String path) {
        if (path == null || path.isEmpty()) return null;
        String clean = path.startsWith("/") ? path.substring(1) : path;
        Context ctx = hostAppContext;
        if (ctx != null) {
            try {
                return ctx.getAssets().open(ASSET_PREFIX + clean);
            } catch (IOException ignored) {
                // Fall back to classloader resource below.
            }
        }
        ClassLoader loader = XpRes.class.getClassLoader();
        InputStream stream = loader == null ? null : loader.getResourceAsStream(clean);
        if (stream != null) return stream;
        return XpRes.class.getResourceAsStream("/" + clean);
    }

    /** Loads a bundled TTF font from assets/spicyex/fonts/<fileName>. */
    public static Typeface loadFont(Context context, String fileName) {
        Context target = context != null ? context : hostAppContext;
        if (target == null || fileName == null || fileName.isEmpty()) return null;
        try {
            return Typeface.createFromAsset(target.getAssets(), ASSET_PREFIX + "fonts/" + fileName);
        } catch (Throwable ignored) {
            return null;
        }
    }
}
