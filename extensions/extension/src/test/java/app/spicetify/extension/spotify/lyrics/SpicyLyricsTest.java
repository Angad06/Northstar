package app.spicetify.extension.spotify.lyrics;

import android.content.Context;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class SpicyLyricsTest {
    private Context context;

    @Before
    public void setUp() {
        context = RuntimeEnvironment.getApplication();
        SpicyLyricsCache.clear(context);
    }

    @Test
    public void queryPlannerNormalizesRemasterButKeepsLive() {
        assertEquals("Yellow", SpicyQueryPlanner.normalizedTitle("Yellow (Remastered 2011)"));
        assertEquals("Yellow", SpicyQueryPlanner.normalizedTitle("Yellow (Remix) (Remaster)"));
        assertEquals("Creep - Live", SpicyQueryPlanner.normalizedTitle("Creep - Live"));
        List<String> queries = SpicyQueryPlanner.queryTitles("Time - Remastered 2011");
        assertEquals(2, queries.size());
        assertEquals("Time - Remastered 2011", queries.get(0));
        assertEquals("Time", queries.get(1));
    }

    @Test
    public void queryPlannerPrefersSyncedCandidateNearDuration() throws Exception {
        JSONArray candidates = new JSONArray();
        candidates.put(new JSONObject().put("duration", 180.0).put("plainLyrics", "plain"));
        candidates.put(new JSONObject().put("duration", 240.0).put("syncedLyrics", "[00:01.00] far"));
        candidates.put(new JSONObject().put("duration", 181.0).put("syncedLyrics", "[00:01.00] match"));

        JSONObject picked = SpicyQueryPlanner.pickBest(candidates, 180_000L);
        assertNotNull(picked);
        assertTrue(picked.getString("syncedLyrics").contains("match"));
    }

    @Test
    public void parsesStandardAndEnhancedLrc() {
        String lrc = "[00:01.50] First line\n[00:05.00] Second line\n";
        LyricModels.Document doc = SpicyLyricsParser.parseLrc("k1", "LRCLIB", lrc, 20_000L, 100L);
        assertNotNull(doc);
        assertEquals(LyricModels.SyncType.LINE, doc.syncType);
        assertEquals(2, doc.lines.size());
        assertEquals(0, doc.activeLineIndex(2000L));
        assertEquals(1, doc.activeLineIndex(6000L));

        String enhanced = "[00:01.00] <00:01.00>Hello <00:01.60>world\n";
        LyricModels.Document wordDoc = SpicyLyricsParser.parseLrc("k2", "LRCLIB", enhanced, 10_000L, 100L);
        assertNotNull(wordDoc);
        assertTrue(wordDoc.isWordSynced());
        assertEquals(2, wordDoc.lines.get(0).words.size());
        assertEquals("Hello", wordDoc.lines.get(0).words.get(0).text);
    }

    @Test
    public void parsesAmllTtmlWithWordTiming() {
        String ttml = "<tt><body><div>"
                + "<p begin=\"00:01.000\" end=\"00:04.000\">"
                + "<span begin=\"00:01.000\" end=\"00:02.000\">Slow</span> "
                + "<span begin=\"00:02.000\" end=\"00:04.000\">dancing</span>"
                + "</p></div></body></tt>";
        LyricModels.Document doc = SpicyLyricsParser.parseTtml("sp:abc", ttml, 10_000L, 50L);
        assertNotNull(doc);
        assertEquals("AMLL TTML", doc.provider);
        assertTrue(doc.isWordSynced());
        assertEquals(1, doc.lines.size());
        assertEquals(2, doc.lines.get(0).words.size());
        assertEquals("Slow", doc.lines.get(0).words.get(0).text);
    }

    @Test
    public void parsesSpicyOrgSyllableBodyAndCredit() throws Exception {
        JSONObject body = new JSONObject()
                .put("Type", "Syllable")
                .put("Uploader", new JSONObject().put("Name", "Tester"))
                .put("Content", new JSONArray().put(new JSONObject()
                        .put("Lead", new JSONObject().put("Syllables", new JSONArray()
                                .put(new JSONObject().put("Text", "Hel").put("StartTime", 1.0).put("EndTime", 1.3).put("IsPartOfWord", true))
                                .put(new JSONObject().put("Text", "lo").put("StartTime", 1.3).put("EndTime", 1.8).put("IsPartOfWord", false))))));

        LyricModels.Document doc = SpicyLyricsParser.parseSpicyOrgBody("sp:123", body, 5_000L, 100L);
        assertNotNull(doc);
        assertEquals("SpicyLyrics.org", doc.provider);
        assertTrue(doc.isWordSynced());
        assertEquals("Hello", doc.lines.get(0).text);
        assertEquals("Uploaded by Tester", doc.credit);
    }

    @Test
    public void cachePersistsAndEnforces30DayTtl() {
        long now = 10_000_000_000L;
        LyricModels.Document doc = SpicyLyricsParser.parseLrc("sp:cachetest", "LRCLIB", "[00:01.00] Hi", 5_000L, now);
        assertNotNull(doc);
        SpicyLyricsCache.save(context, doc);
        assertEquals(1, SpicyLyricsCache.count(context));

        LyricModels.Document hit = SpicyLyricsCache.load(context, "sp:cachetest", now + 1000L);
        assertNotNull(hit);
        assertEquals("Hi", hit.lines.get(0).text);

        // Expired after 30 days.
        assertNull(SpicyLyricsCache.load(context, "sp:cachetest", now + SpicyLyricsCache.MAX_AGE_MS + 1L));
        assertEquals(0, SpicyLyricsCache.count(context));
    }

    @Test
    public void extractsSpotifyTrackIdFromUri() {
        assertEquals("4uLU6hMCjMI75M1A2tKUQC",
                SpicyLyricsClock.extractSpotifyTrackId("spotify:track:4uLU6hMCjMI75M1A2tKUQC"));
        assertEquals("", SpicyLyricsClock.extractSpotifyTrackId("spotify:episode:1234"));
        assertFalse(new LyricModels.TrackInfo("", "Title", "Artist", "", 1000L).hasValidSpotifyId());
    }
}
