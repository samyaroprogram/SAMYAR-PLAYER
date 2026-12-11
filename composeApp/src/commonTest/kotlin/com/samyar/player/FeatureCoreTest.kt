package com.samyar.player

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FeatureCoreTest {
    @Test
    fun lrcParserOrdersLinesAndFindsActiveLine() {
        val lines = LrcParser.parse("[00:02.00]second\n[00:01.25]first\n[00:03.5]third")
        assertEquals(listOf("first", "second", "third"), lines.map { it.text })
        assertEquals(1, LrcParser.activeLineIndex(lines, 2_500L))
        assertEquals(-1, LrcParser.activeLineIndex(lines, 1_000L))
    }

    @Test
    fun playlistCodecRoundTripsDelimiterAndUnicodeData() {
        val original = listOf(MusicPlaylist("id|1", "شب بارانی | Mix", listOf("content://audio/1", "D:/music/a,b.mp3"), 10L, 20L))
        assertEquals(original, LocalDataCodec.decodePlaylists(LocalDataCodec.encodePlaylists(original)))
    }

    @Test
    fun historyCodecBoundsAndRoundTripsListeningRecords() {
        val original = listOf(PlayRecord("track|الف", 1_800_000_000_000L, 92_000L))
        assertEquals(original, LocalDataCodec.decodeRecords(LocalDataCodec.encodeRecords(original)))
        assertNull(LocalDataCodec.decode("abc"))
    }

    @Test
    fun listeningStatsAggregateDurationAndTopTracks() {
        val stats = LocalMusicInsights.stats(listOf(
            PlayRecord("a", 1L, 10_000L), PlayRecord("b", 2L, 4_000L), PlayRecord("a", 3L, 8_000L)
        ))
        assertEquals(3L, stats.totalPlays)
        assertEquals(22_000L, stats.totalListeningMs)
        assertEquals(listOf("a", "b"), stats.mostPlayedTrackIds)
    }
}
