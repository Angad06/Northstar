package app.spicetify.extension.spotify.lyrics;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Immutable synced-lyrics document models adapted from amarinne/spicy-ex (AGPL-3.0).
 */
public final class LyricModels {
    public enum SyncType {
        SYLLABLE,
        LINE,
        STATIC
    }

    public static final class Word {
        public final long startMs;
        public final long endMs;
        public final String text;
        public final boolean trailingSpace;

        public Word(long startMs, long endMs, String text, boolean trailingSpace) {
            this.startMs = Math.max(0L, startMs);
            this.endMs = Math.max(this.startMs, endMs);
            this.text = text == null ? "" : text;
            this.trailingSpace = trailingSpace;
        }
    }

    public static final class Line {
        public final long startMs;
        public final long endMs;
        public final String text;
        public final List<Word> words;

        public Line(long startMs, long endMs, String text, List<Word> words) {
            this.startMs = Math.max(0L, startMs);
            this.endMs = Math.max(this.startMs, endMs);
            this.text = text == null ? "" : text;
            this.words = words == null || words.isEmpty()
                    ? Collections.emptyList()
                    : Collections.unmodifiableList(new ArrayList<>(words));
        }

        public boolean hasWordTiming() {
            return !words.isEmpty();
        }
    }

    public static final class Document {
        public final String trackKey;
        public final String provider;
        public final SyncType syncType;
        public final List<Line> lines;
        public final long fetchedAtMs;
        public final String credit;

        public Document(String trackKey, String provider, SyncType syncType,
                List<Line> lines, long fetchedAtMs, String credit) {
            this.trackKey = trackKey == null ? "" : trackKey;
            this.provider = provider == null ? "Unknown" : provider;
            this.syncType = syncType == null ? SyncType.STATIC : syncType;
            this.lines = lines == null
                    ? Collections.emptyList()
                    : Collections.unmodifiableList(new ArrayList<>(lines));
            this.fetchedAtMs = fetchedAtMs;
            this.credit = credit == null ? "" : credit;
        }

        public boolean isSynced() {
            return syncType != SyncType.STATIC && !lines.isEmpty();
        }

        public boolean isWordSynced() {
            return syncType == SyncType.SYLLABLE && !lines.isEmpty();
        }

        /** Finds the active lyric line index for {@code positionMs}, or -1 before the first line. */
        public int activeLineIndex(long positionMs) {
            if (lines.isEmpty()) return -1;
            int low = 0;
            int high = lines.size() - 1;
            int best = -1;
            while (low <= high) {
                int mid = (low + high) >>> 1;
                if (lines.get(mid).startMs <= positionMs) {
                    best = mid;
                    low = mid + 1;
                } else {
                    high = mid - 1;
                }
            }
            return best;
        }
    }

    public static final class TrackInfo {
        public final String trackId;
        public final String title;
        public final String artist;
        public final String album;
        public final long durationMs;

        public TrackInfo(String trackId, String title, String artist, String album, long durationMs) {
            this.trackId = trackId == null ? "" : trackId.trim();
            this.title = title == null ? "" : title.trim();
            this.artist = artist == null ? "" : artist.trim();
            this.album = album == null ? "" : album.trim();
            this.durationMs = Math.max(0L, durationMs);
        }

        public boolean hasValidSpotifyId() {
            return trackId.matches("[A-Za-z0-9]{22}");
        }

        public String cacheKey() {
            if (hasValidSpotifyId()) return "sp:" + trackId;
            return "meta:" + title.toLowerCase(java.util.Locale.ROOT)
                    + "|" + artist.toLowerCase(java.util.Locale.ROOT)
                    + "|" + (durationMs / 1000L);
        }
    }

    private LyricModels() {}
}
