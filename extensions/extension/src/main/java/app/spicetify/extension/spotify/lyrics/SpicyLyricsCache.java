package app.spicetify.extension.spotify.lyrics;

import android.content.Context;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Simple on-device JSON lyrics cache with a strict 30-day TTL (honoring SpicyLyrics.org terms).
 */
public final class SpicyLyricsCache {
    private static final String DIR = "spicy_ex_lyrics";
    public static final long MAX_AGE_MS = 30L * 24L * 60L * 60L * 1000L;

    private SpicyLyricsCache() {}

    public static LyricModels.Document load(Context context, String trackKey, long nowMs) {
        File file = fileFor(context, trackKey);
        if (!file.exists()) return null;
        try {
            String raw = readAll(file);
            JSONObject obj = new JSONObject(raw);
            long fetchedAt = obj.optLong("fetchedAtMs", 0L);
            if (fetchedAt <= 0L || nowMs - fetchedAt > MAX_AGE_MS) {
                file.delete();
                return null;
            }
            LyricModels.SyncType syncType = LyricModels.SyncType.valueOf(obj.optString("syncType", "LINE"));
            JSONArray linesJson = obj.optJSONArray("lines");
            List<LyricModels.Line> lines = new ArrayList<>();
            if (linesJson != null) {
                for (int i = 0; i < linesJson.length(); i++) {
                    JSONObject l = linesJson.optJSONObject(i);
                    if (l == null) continue;
                    JSONArray wordsJson = l.optJSONArray("words");
                    List<LyricModels.Word> words = null;
                    if (wordsJson != null && wordsJson.length() > 0) {
                        words = new ArrayList<>(wordsJson.length());
                        for (int j = 0; j < wordsJson.length(); j++) {
                            JSONObject w = wordsJson.optJSONObject(j);
                            if (w == null) continue;
                            words.add(new LyricModels.Word(
                                    w.optLong("s"), w.optLong("e"),
                                    w.optString("t", ""), w.optBoolean("sp", false)));
                        }
                    }
                    lines.add(new LyricModels.Line(
                            l.optLong("s"), l.optLong("e"), l.optString("t", ""), words));
                }
            }
            if (lines.isEmpty()) return null;
            return new LyricModels.Document(
                    trackKey, obj.optString("provider", "Cache"), syncType, lines,
                    fetchedAt, obj.optString("credit", ""));
        } catch (Exception ignored) {
            file.delete();
            return null;
        }
    }

    public static void save(Context context, LyricModels.Document doc) {
        if (doc == null || doc.lines.isEmpty()) return;
        File dir = dir(context);
        if (!dir.exists() && !dir.mkdirs()) return;
        try {
            JSONObject obj = new JSONObject();
            obj.put("provider", doc.provider);
            obj.put("syncType", doc.syncType.name());
            obj.put("fetchedAtMs", doc.fetchedAtMs);
            obj.put("credit", doc.credit);
            JSONArray lines = new JSONArray();
            for (LyricModels.Line line : doc.lines) {
                JSONObject l = new JSONObject();
                l.put("s", line.startMs);
                l.put("e", line.endMs);
                l.put("t", line.text);
                if (!line.words.isEmpty()) {
                    JSONArray words = new JSONArray();
                    for (LyricModels.Word word : line.words) {
                        JSONObject w = new JSONObject();
                        w.put("s", word.startMs);
                        w.put("e", word.endMs);
                        w.put("t", word.text);
                        w.put("sp", word.trailingSpace);
                        words.put(w);
                    }
                    l.put("words", words);
                }
                lines.put(l);
            }
            obj.put("lines", lines);
            File file = fileFor(context, doc.trackKey);
            try (FileOutputStream out = new FileOutputStream(file)) {
                out.write(obj.toString().getBytes(StandardCharsets.UTF_8));
            }
        } catch (Exception ignored) {
            // Non-fatal cache write failure.
        }
    }

    public static int count(Context context) {
        File[] files = dir(context).listFiles((d, name) -> name.endsWith(".json"));
        return files == null ? 0 : files.length;
    }

    public static int clear(Context context) {
        File[] files = dir(context).listFiles();
        if (files == null) return 0;
        int removed = 0;
        for (File file : files) {
            if (file.delete()) removed++;
        }
        return removed;
    }

    private static File dir(Context context) {
        return new File(context.getFilesDir(), DIR);
    }

    private static File fileFor(Context context, String key) {
        return new File(dir(context), sha256Hex(key) + ".json");
    }

    private static String readAll(File file) throws Exception {
        try (FileInputStream in = new FileInputStream(file);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) >= 0) out.write(buf, 0, n);
            return out.toString(StandardCharsets.UTF_8.name());
        }
    }

    private static String sha256Hex(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            return Integer.toHexString(input.hashCode());
        }
    }
}
