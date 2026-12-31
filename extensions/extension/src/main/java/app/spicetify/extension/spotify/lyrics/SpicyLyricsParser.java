package app.spicetify.extension.spotify.lyrics;

import java.io.StringReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONObject;
import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserFactory;

/**
 * Parses SpicyLyrics.org v1 JSON, AMLL/Apple Music TTML, enhanced word-synced LRC, standard LRC,
 * and plain lyrics into {@link LyricModels.Document}. Adapted from amarinne/spicy-ex (AGPL-3.0).
 */
public final class SpicyLyricsParser {
    private static final Pattern LRC_LINE_TIME = Pattern.compile("\\[(\\d{1,3}):(\\d{2})(?:[.:](\\d{1,3}))?]");
    private static final Pattern ENHANCED_WORD = Pattern.compile("<(\\d{1,3}):(\\d{2})(?:[.:](\\d{1,3}))?>([^<]+)");
    private static final Pattern TTML_HMS = Pattern.compile("(?:(\\d+):)?(\\d{1,2}):(\\d{1,2})(?:\\.(\\d+))?");
    private static final Pattern TTML_SECONDS = Pattern.compile("(\\d+(?:\\.\\d+)?)s");

    private SpicyLyricsParser() {}

    /** Parses a SpicyLyrics.org v1 JSON {@code Body} object. */
    public static LyricModels.Document parseSpicyOrgBody(
            String trackKey, JSONObject body, long trackDurationMs, long nowMs) {
        if (body == null) return null;
        String type = body.optString("Type", body.optString("type", "Line"));
        JSONArray content = optArray(body, "Content", "content", "Lines", "lines");
        if (content == null || content.length() == 0) return null;

        String credit = buildCredit(body);
        List<LyricModels.Line> lines = new ArrayList<>(content.length());
        boolean hasWords = false;

        if ("Static".equalsIgnoreCase(type)) {
            List<String> raw = new ArrayList<>(content.length());
            for (int i = 0; i < content.length(); i++) {
                JSONObject item = content.optJSONObject(i);
                String text = item == null ? "" : item.optString("Text", item.optString("text", "")).trim();
                if (!text.isEmpty()) raw.add(text);
            }
            return fromPlainLines(trackKey, "SpicyLyrics.org", raw, trackDurationMs, nowMs, credit);
        }

        for (int i = 0; i < content.length(); i++) {
            JSONObject item = content.optJSONObject(i);
            if (item == null) continue;
            if ("Syllable".equalsIgnoreCase(type)) {
                JSONObject lead = item.optJSONObject("Lead");
                if (lead == null) lead = item.optJSONObject("lead");
                JSONArray syllables = lead == null ? null : optArray(lead, "Syllables", "syllables");
                if (syllables != null && syllables.length() > 0) {
                    List<LyricModels.Word> words = new ArrayList<>(syllables.length());
                    StringBuilder lineText = new StringBuilder();
                    long start = Long.MAX_VALUE;
                    long end = 0L;
                    for (int j = 0; j < syllables.length(); j++) {
                        JSONObject syl = syllables.optJSONObject(j);
                        if (syl == null) continue;
                        String t = syl.optString("Text", syl.optString("text", ""));
                        long s = secondsToMs(optDouble(syl, 0d, "StartTime", "startTime"));
                        long e = secondsToMs(optDouble(syl, s / 1000.0, "EndTime", "endTime"));
                        boolean isPartOfWord = syl.optBoolean("IsPartOfWord", syl.optBoolean("isPartOfWord", false));
                        boolean trailingSpace = !isPartOfWord && j < syllables.length() - 1;
                        start = Math.min(start, s);
                        end = Math.max(end, e);
                        lineText.append(t);
                        if (trailingSpace) lineText.append(' ');
                        words.add(new LyricModels.Word(s, e, t, trailingSpace));
                    }
                    String text = lineText.toString().trim();
                    if (!text.isEmpty() && start != Long.MAX_VALUE) {
                        lines.add(new LyricModels.Line(start, end, text, words));
                        hasWords = true;
                    }
                    continue;
                }
            }
            // Line-synced item (or fallback when Syllable line lacks lead array)
            long start = secondsToMs(optDouble(item, 0d, "StartTime", "startTime"));
            long end = secondsToMs(optDouble(item, start / 1000.0, "EndTime", "endTime"));
            String text = item.optString("Text", item.optString("text", "")).trim();
            if (!text.isEmpty()) {
                lines.add(new LyricModels.Line(start, end, text, null));
            }
        }
        if (lines.isEmpty()) return null;
        sortAndFillEnds(lines, trackDurationMs);
        LyricModels.SyncType syncType = hasWords ? LyricModels.SyncType.SYLLABLE : LyricModels.SyncType.LINE;
        return new LyricModels.Document(trackKey, "SpicyLyrics.org", syncType, lines, nowMs, credit);
    }

    /** Parses AMLL / Apple Music TTML XML, keeping span-level word/syllable timing when present. */
    public static LyricModels.Document parseTtml(
            String trackKey, String xml, long trackDurationMs, long nowMs) {
        if (xml == null || xml.trim().isEmpty()) return null;
        List<LyricModels.Line> lines = new ArrayList<>();
        boolean anyWordTiming = false;
        try {
            XmlPullParserFactory factory = XmlPullParserFactory.newInstance();
            factory.setNamespaceAware(false);
            XmlPullParser parser = factory.newPullParser();
            parser.setInput(new StringReader(xml));

            boolean inP = false;
            boolean inSpan = false;
            long pStart = 0L;
            long pEnd = 0L;
            long spanStart = 0L;
            long spanEnd = 0L;
            StringBuilder lineBuf = new StringBuilder();
            StringBuilder spanBuf = new StringBuilder();
            List<LyricModels.Word> words = new ArrayList<>();

            int event = parser.getEventType();
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG) {
                    String tag = localName(parser.getName());
                    if ("p".equals(tag)) {
                        inP = true;
                        pStart = parseTtmlTime(parser.getAttributeValue(null, "begin"));
                        pEnd = parseTtmlTime(parser.getAttributeValue(null, "end"));
                        lineBuf.setLength(0);
                        words.clear();
                    } else if (inP && "span".equals(tag)) {
                        String begin = parser.getAttributeValue(null, "begin");
                        String end = parser.getAttributeValue(null, "end");
                        if (begin != null) {
                            inSpan = true;
                            spanStart = parseTtmlTime(begin);
                            spanEnd = end != null ? parseTtmlTime(end) : spanStart;
                            spanBuf.setLength(0);
                        }
                    }
                } else if (event == XmlPullParser.TEXT && inP) {
                    String text = parser.getText();
                    if (text != null) {
                        if (inSpan) {
                            spanBuf.append(text);
                        } else if (!words.isEmpty() && text.contains(" ")) {
                            LyricModels.Word prev = words.remove(words.size() - 1);
                            words.add(new LyricModels.Word(prev.startMs, prev.endMs, prev.text, true));
                        }
                        lineBuf.append(text);
                    }
                } else if (event == XmlPullParser.END_TAG) {
                    String tag = localName(parser.getName());
                    if ("span".equals(tag) && inSpan) {
                        String w = spanBuf.toString();
                        if (!w.trim().isEmpty()) {
                            boolean space = w.endsWith(" ");
                            words.add(new LyricModels.Word(spanStart, spanEnd, w.trim(), space));
                        }
                        inSpan = false;
                    } else if ("p".equals(tag) && inP) {
                        String full = lineBuf.toString().replaceAll("\\s+", " ").trim();
                        if (!full.isEmpty()) {
                            if (!words.isEmpty()) anyWordTiming = true;
                            lines.add(new LyricModels.Line(pStart, pEnd, full, new ArrayList<>(words)));
                        }
                        inP = false;
                    }
                }
                event = parser.next();
            }
        } catch (Exception ignored) {
            return null;
        }
        if (lines.isEmpty()) return null;
        sortAndFillEnds(lines, trackDurationMs);
        LyricModels.SyncType syncType = anyWordTiming ? LyricModels.SyncType.SYLLABLE : LyricModels.SyncType.LINE;
        return new LyricModels.Document(trackKey, "AMLL TTML", syncType, lines, nowMs, "");
    }

    /** Parses standard or enhanced word-synced LRC text. */
    public static LyricModels.Document parseLrc(
            String trackKey, String provider, String lrc, long trackDurationMs, long nowMs) {
        if (lrc == null || lrc.trim().isEmpty()) return null;
        List<LyricModels.Line> lines = new ArrayList<>();
        boolean anyWordTiming = false;

        for (String rawLine : lrc.split("\\r?\\n")) {
            Matcher matcher = LRC_LINE_TIME.matcher(rawLine);
            List<Long> timestamps = new ArrayList<>();
            int lastEnd = 0;
            while (matcher.find()) {
                if (matcher.start() > lastEnd && !rawLine.substring(lastEnd, matcher.start()).trim().isEmpty()) {
                    break;
                }
                timestamps.add(toMs(matcher.group(1), matcher.group(2), matcher.group(3)));
                lastEnd = matcher.end();
            }
            if (timestamps.isEmpty()) continue;
            String body = rawLine.substring(lastEnd).trim();
            if (body.isEmpty()) continue;

            List<LyricModels.Word> words = parseEnhancedWords(body);
            String plainText = words.isEmpty() ? body : joinWords(words);
            if (!words.isEmpty()) anyWordTiming = true;
            for (long ts : timestamps) {
                lines.add(new LyricModels.Line(ts, ts, plainText, words));
            }
        }
        if (lines.isEmpty()) return null;
        sortAndFillEnds(lines, trackDurationMs);
        LyricModels.SyncType syncType = anyWordTiming ? LyricModels.SyncType.SYLLABLE : LyricModels.SyncType.LINE;
        return new LyricModels.Document(trackKey, provider, syncType, lines, nowMs, "");
    }

    /** Wraps unsynced plain lyrics evenly across {@code trackDurationMs}. */
    public static LyricModels.Document fromPlainText(
            String trackKey, String provider, String plain, long trackDurationMs, long nowMs) {
        if (plain == null || plain.trim().isEmpty()) return null;
        List<String> raw = new ArrayList<>();
        for (String line : plain.split("\\r?\\n")) {
            String trimmed = line.trim();
            if (!trimmed.isEmpty()) raw.add(trimmed);
        }
        return fromPlainLines(trackKey, provider, raw, trackDurationMs, nowMs, "");
    }

    private static LyricModels.Document fromPlainLines(
            String trackKey, String provider, List<String> raw, long durationMs, long nowMs, String credit) {
        if (raw.isEmpty()) return null;
        long total = durationMs > 0 ? durationMs : raw.size() * 4000L;
        long step = Math.max(1000L, total / raw.size());
        List<LyricModels.Line> lines = new ArrayList<>(raw.size());
        for (int i = 0; i < raw.size(); i++) {
            long start = i * step;
            lines.add(new LyricModels.Line(start, start + step, raw.get(i), null));
        }
        return new LyricModels.Document(trackKey, provider, LyricModels.SyncType.STATIC, lines, nowMs, credit);
    }

    private static List<LyricModels.Word> parseEnhancedWords(String body) {
        Matcher matcher = ENHANCED_WORD.matcher(body);
        List<LyricModels.Word> out = new ArrayList<>();
        while (matcher.find()) {
            long ts = toMs(matcher.group(1), matcher.group(2), matcher.group(3));
            String raw = matcher.group(4);
            String trimmed = raw.trim();
            if (!trimmed.isEmpty()) {
                out.add(new LyricModels.Word(ts, ts, trimmed, raw.endsWith(" ")));
            }
        }
        if (out.isEmpty()) return Collections.emptyList();
        for (int i = 0; i < out.size() - 1; i++) {
            LyricModels.Word cur = out.get(i);
            LyricModels.Word next = out.get(i + 1);
            if (cur.endMs <= cur.startMs) {
                out.set(i, new LyricModels.Word(cur.startMs, next.startMs, cur.text, cur.trailingSpace));
            }
        }
        return out;
    }

    private static String joinWords(List<LyricModels.Word> words) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < words.size(); i++) {
            LyricModels.Word w = words.get(i);
            sb.append(w.text);
            if (w.trailingSpace && i < words.size() - 1) sb.append(' ');
        }
        return sb.toString().trim();
    }

    private static void sortAndFillEnds(List<LyricModels.Line> lines, long trackDurationMs) {
        lines.sort(Comparator.comparingLong(line -> line.startMs));
        for (int i = 0; i < lines.size(); i++) {
            LyricModels.Line cur = lines.get(i);
            if (cur.endMs > cur.startMs) continue;
            long end = i + 1 < lines.size()
                    ? Math.max(cur.startMs, lines.get(i + 1).startMs)
                    : Math.max(cur.startMs + 4000L, trackDurationMs);
            List<LyricModels.Word> words = cur.words;
            if (!words.isEmpty()) {
                List<LyricModels.Word> fixed = new ArrayList<>(words);
                LyricModels.Word last = fixed.get(fixed.size() - 1);
                if (last.endMs <= last.startMs) {
                    fixed.set(fixed.size() - 1, new LyricModels.Word(last.startMs, end, last.text, last.trailingSpace));
                }
                words = fixed;
            }
            lines.set(i, new LyricModels.Line(cur.startMs, end, cur.text, words));
        }
    }

    static long parseTtmlTime(String raw) {
        if (raw == null || raw.trim().isEmpty()) return 0L;
        String value = raw.trim();
        Matcher sec = TTML_SECONDS.matcher(value);
        if (sec.matches()) {
            return Math.round(Double.parseDouble(sec.group(1)) * 1000.0);
        }
        Matcher hms = TTML_HMS.matcher(value);
        if (hms.matches()) {
            long hours = hms.group(1) == null ? 0L : Long.parseLong(hms.group(1));
            long mins = Long.parseLong(hms.group(2));
            long secs = Long.parseLong(hms.group(3));
            long ms = parseFractionMs(hms.group(4));
            return (hours * 3600L + mins * 60L + secs) * 1000L + ms;
        }
        return 0L;
    }

    private static long toMs(String min, String sec, String frac) {
        return Long.parseLong(min) * 60_000L + Long.parseLong(sec) * 1000L + parseFractionMs(frac);
    }

    private static long parseFractionMs(String frac) {
        if (frac == null || frac.isEmpty()) return 0L;
        String normalized = frac.length() > 3 ? frac.substring(0, 3) : frac;
        while (normalized.length() < 3) normalized += "0";
        return Long.parseLong(normalized);
    }

    private static long secondsToMs(double seconds) {
        return Math.max(0L, Math.round(seconds * 1000.0));
    }

    private static String localName(String tag) {
        if (tag == null) return "";
        int colon = tag.indexOf(':');
        return colon >= 0 ? tag.substring(colon + 1) : tag;
    }

    private static JSONArray optArray(JSONObject object, String... keys) {
        for (String key : keys) {
            JSONArray array = object.optJSONArray(key);
            if (array != null) return array;
        }
        return null;
    }

    private static double optDouble(JSONObject object, double fallback, String... keys) {
        for (String key : keys) {
            if (object.has(key) && !object.isNull(key)) {
                return object.optDouble(key, fallback);
            }
        }
        return fallback;
    }

    private static String buildCredit(JSONObject body) {
        JSONObject uploader = body.optJSONObject("Uploader");
        if (uploader == null) return "";
        String name = uploader.optString("Name", uploader.optString("name", "")).trim();
        return name.isEmpty() ? "" : "Uploaded by " + name;
    }
}
