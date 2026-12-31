package app.spicetify.extension.spotify.lyrics;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Query planning and candidate selection for LRCLIB, ported from amarinne/spicy-ex (AGPL-3.0).
 * Strips remaster/remix markers outside-in while preserving live/acoustic/demo markers.
 */
public final class SpicyQueryPlanner {
    static final double MAX_DURATION_DELTA_SEC = 30.0;

    private static final Pattern TRAILING_MARKER = Pattern.compile(
            "[\\s\\-\u2013\u2014]*[\\(\\[]([^()\\[\\]]*)[\\)\\]]\\s*$|\\s+[\\-\u2013\u2014]\\s*([^\\-\u2013\u2014]*?)\\s*$");

    private static final Pattern VERSION_MARKER_CONTENT = Pattern.compile(
            "^(the\\s+)?(re-?master(?:ed)?|remix)(\\s+\\d{4})?$",
            Pattern.CASE_INSENSITIVE);

    private SpicyQueryPlanner() {}

    /** Bare title with trailing remaster/remix markers stripped; original when nothing applies. */
    public static String normalizedTitle(String title) {
        if (title == null || title.trim().isEmpty()) return title == null ? "" : title;
        String current = title.trim();
        for (int pass = 0; pass < 2; pass++) {
            Matcher trailing = TRAILING_MARKER.matcher(current);
            if (!trailing.find()) return current;
            String inner = trailing.group(1) != null ? trailing.group(1) : trailing.group(2);
            if (inner == null || !VERSION_MARKER_CONTENT.matcher(inner.trim()).matches()) return current;
            String stripped = current.substring(0, trailing.start()).trim();
            if (stripped.isEmpty()) return current;
            current = stripped;
        }
        return current;
    }

    /** Ordered query titles: raw first, then normalized if different. */
    public static List<String> queryTitles(String rawTitle) {
        String raw = rawTitle == null ? "" : rawTitle.trim();
        String normalized = normalizedTitle(raw);
        if (raw.isEmpty()) return Collections.singletonList("");
        if (normalized.isEmpty() || normalized.equalsIgnoreCase(raw)) {
            return Collections.singletonList(raw);
        }
        List<String> out = new ArrayList<>(2);
        out.add(raw);
        out.add(normalized);
        return Collections.unmodifiableList(out);
    }

    /** Picks the best LRCLIB candidate JSON object, preferring synced lyrics closest in duration. */
    public static JSONObject pickBest(JSONArray candidates, long trackDurationMs) {
        if (candidates == null || candidates.length() == 0) return null;
        double trackSec = trackDurationMs / 1000.0;
        JSONObject best = null;
        double bestScore = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < candidates.length(); i++) {
            JSONObject item = candidates.optJSONObject(i);
            if (item == null) continue;
            String synced = item.optString("syncedLyrics", "").trim();
            String plain = item.optString("plainLyrics", "").trim();
            if (synced.isEmpty() && plain.isEmpty()) continue;

            double delta = 0.0;
            if (trackSec > 1.0 && item.has("duration") && !item.isNull("duration")) {
                double candidateSec = item.optDouble("duration", -1.0);
                if (candidateSec > 0.0) {
                    delta = Math.abs(candidateSec - trackSec);
                    if (delta > MAX_DURATION_DELTA_SEC) continue;
                }
            }
            double score = (!synced.isEmpty() ? 1000.0 : 100.0) - delta * 10.0;
            if (score > bestScore) {
                bestScore = score;
                best = item;
            }
        }
        return best;
    }
}
