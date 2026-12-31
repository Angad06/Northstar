package app.spicetify.extension.spotify.lyrics;

import android.content.Context;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Fetches synced lyrics from SpicyLyrics.org (optional personal key), AMLL TTML DB (word-synced),
 * and LRCLIB (line-synced/plain fallback) over {@link HttpURLConnection}.
 */
public final class SpicyLyricsProviders {
    private static final String USER_AGENT = "SpicetifyGlass-SpicyEX/1.5.0";
    private static final int TIMEOUT_MS = 10_000;

    public static final class FetchResult {
        public final LyricModels.Document document;
        public final String error;

        FetchResult(LyricModels.Document document, String error) {
            this.document = document;
            this.error = error;
        }
    }

    private SpicyLyricsProviders() {}

    public static FetchResult fetch(Context context, LyricModels.TrackInfo track, boolean bypassCache) {
        if (track == null || (track.title.isEmpty() && !track.hasValidSpotifyId())) {
            return new FetchResult(null, "No track is playing.");
        }
        long now = System.currentTimeMillis();
        String cacheKey = track.cacheKey();
        if (!bypassCache) {
            LyricModels.Document cached = SpicyLyricsCache.load(context, cacheKey, now);
            if (cached != null) return new FetchResult(cached, null);
        }

        StringBuilder errors = new StringBuilder();

        // 1. SpicyLyrics.org v1 (only when user enables it and provides a personal client key).
        if (SpicyLyricsConfig.enableSpicyOrg(context) && track.hasValidSpotifyId()) {
            String key = SpicyLyricsConfig.spicyOrgKey(context);
            if (key.matches("sl_pk_[A-Za-z0-9_-]+")) {
                try {
                    LyricModels.Document doc = fetchSpicyOrg(track, key, cacheKey, now);
                    if (doc != null) {
                        SpicyLyricsCache.save(context, doc);
                        return new FetchResult(doc, null);
                    }
                } catch (Exception e) {
                    appendErr(errors, "SpicyLyrics.org: " + e.getMessage());
                }
            }
        }

        // 2. AMLL TTML DB (word/syllable-synced by Spotify track ID).
        if (SpicyLyricsConfig.enableAmll(context) && track.hasValidSpotifyId()) {
            try {
                LyricModels.Document doc = fetchAmllTtml(track, cacheKey, now);
                if (doc != null) {
                    SpicyLyricsCache.save(context, doc);
                    return new FetchResult(doc, null);
                }
            } catch (Exception e) {
                appendErr(errors, "AMLL TTML: " + e.getMessage());
            }
        }

        // 3. LRCLIB (smart remaster/remix query planning + duration ranking).
        if (SpicyLyricsConfig.enableLrclib(context) && !track.title.isEmpty()) {
            try {
                LyricModels.Document doc = fetchLrclib(track, cacheKey, now);
                if (doc != null) {
                    SpicyLyricsCache.save(context, doc);
                    return new FetchResult(doc, null);
                }
            } catch (Exception e) {
                appendErr(errors, "LRCLIB: " + e.getMessage());
            }
        }

        String message = errors.length() == 0 ? "No lyrics found for this track." : errors.toString();
        return new FetchResult(null, message);
    }

    private static LyricModels.Document fetchSpicyOrg(
            LyricModels.TrackInfo track, String key, String cacheKey, long nowMs) throws Exception {
        String url = "https://api.spicylyrics.org/v1/lyrics/" + track.trackId;
        String raw = get(url, "Bearer " + key, "application/json", false);
        if (raw == null || raw.isEmpty()) return null;
        JSONObject envelope = new JSONObject(raw);
        if (envelope.optInt("Status", 0) != 200) return null;
        JSONObject body = envelope.optJSONObject("Body");
        if (body == null || !track.trackId.equals(body.optString("id", ""))) return null;
        return SpicyLyricsParser.parseSpicyOrgBody(cacheKey, body, track.durationMs, nowMs);
    }

    private static LyricModels.Document fetchAmllTtml(
            LyricModels.TrackInfo track, String cacheKey, long nowMs) throws Exception {
        String url = "https://amll-ttml-db.stevexmh.net/spotify/" + track.trackId + "?format=ttml";
        String xml = get(url, null, "application/xml,text/xml,*/*", true);
        if (xml == null || !xml.contains("<tt")) return null;
        return SpicyLyricsParser.parseTtml(cacheKey, xml, track.durationMs, nowMs);
    }

    private static LyricModels.Document fetchLrclib(
            LyricModels.TrackInfo track, String cacheKey, long nowMs) throws Exception {
        List<String> titles = SpicyQueryPlanner.queryTitles(track.title);
        JSONArray merged = new JSONArray();
        for (String title : titles) {
            StringBuilder url = new StringBuilder("https://lrclib.net/api/search?track_name=")
                    .append(encode(title));
            if (!track.artist.isEmpty()) {
                url.append("&artist_name=").append(encode(track.artist));
            }
            if (!track.album.isEmpty()) {
                url.append("&album_name=").append(encode(track.album));
            }
            String raw = get(url.toString(), null, "application/json", true);
            if (raw != null && raw.trim().startsWith("[")) {
                JSONArray array = new JSONArray(raw);
                for (int i = 0; i < array.length(); i++) {
                    merged.put(array.get(i));
                }
            }
            if (SpicyQueryPlanner.pickBest(merged, track.durationMs) != null) break;
        }
        if (merged.length() == 0 && !track.title.isEmpty()) {
            String q = track.artist.isEmpty() ? track.title : track.title + " " + track.artist;
            String raw = get("https://lrclib.net/api/search?q=" + encode(q), null, "application/json", true);
            if (raw != null && raw.trim().startsWith("[")) {
                merged = new JSONArray(raw);
            }
        }
        JSONObject best = SpicyQueryPlanner.pickBest(merged, track.durationMs);
        if (best == null) return null;
        String synced = best.optString("syncedLyrics", "").trim();
        if (!synced.isEmpty()) {
            LyricModels.Document doc = SpicyLyricsParser.parseLrc(cacheKey, "LRCLIB", synced, track.durationMs, nowMs);
            if (doc != null) return doc;
        }
        String plain = best.optString("plainLyrics", "").trim();
        return SpicyLyricsParser.fromPlainText(cacheKey, "LRCLIB (plain)", plain, track.durationMs, nowMs);
    }

    private static String get(String urlString, String auth, String accept, boolean followRedirects) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlString).openConnection();
        conn.setRequestMethod("GET");
        conn.setConnectTimeout(TIMEOUT_MS);
        conn.setReadTimeout(TIMEOUT_MS);
        conn.setInstanceFollowRedirects(followRedirects);
        conn.setRequestProperty("Accept", accept);
        conn.setRequestProperty("User-Agent", USER_AGENT);
        if (auth != null) conn.setRequestProperty("Authorization", auth);
        try {
            int code = conn.getResponseCode();
            if (code == 404) return null;
            if (code < 200 || code >= 300) {
                throw new IllegalStateException("HTTP " + code);
            }
            try (InputStream in = conn.getInputStream();
                 ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buf = new byte[4096];
                int n;
                while ((n = in.read(buf)) >= 0) out.write(buf, 0, n);
                return out.toString(StandardCharsets.UTF_8.name());
            }
        } finally {
            conn.disconnect();
        }
    }

    private static String encode(String value) {
        try {
            return URLEncoder.encode(value, "UTF-8");
        } catch (Exception e) {
            return value;
        }
    }

    private static void appendErr(StringBuilder sb, String text) {
        if (sb.length() > 0) sb.append('\n');
        sb.append(text);
    }
}
