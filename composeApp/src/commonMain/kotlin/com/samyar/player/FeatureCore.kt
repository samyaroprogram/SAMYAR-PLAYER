package com.samyar.player

/** Shared, platform-independent models used by the expanded feature set. */
data class LyricLine(val timeMs: Long, val text: String)

object LrcParser {
    private val timestamp = Regex("\\[(\\d{1,2}):(\\d{2})(?:[.:](\\d{1,3}))?]")

    fun parse(source: String): List<LyricLine> = source.lineSequence()
        .flatMap { line ->
            val matches = timestamp.findAll(line).toList()
            if (matches.isEmpty()) emptySequence()
            else {
                val lyric = line.substring(matches.last().range.last + 1).trim()
                matches.asSequence().map { match ->
                    val minutes = match.groupValues[1].toLongOrNull() ?: 0L
                    val seconds = match.groupValues[2].toLongOrNull() ?: 0L
                    val fractionText = match.groupValues[3]
                    val fraction = when (fractionText.length) {
                        1 -> (fractionText.toLongOrNull() ?: 0L) * 100L
                        2 -> (fractionText.toLongOrNull() ?: 0L) * 10L
                        3 -> fractionText.toLongOrNull() ?: 0L
                        else -> 0L
                    }
                    LyricLine((minutes * 60L + seconds) * 1000L + fraction, lyric)
                }
            }
        }
        .filter { it.text.isNotBlank() }
        .sortedBy { it.timeMs }
        .toList()

    fun activeLineIndex(lines: List<LyricLine>, positionMs: Long): Int =
        lines.indexOfLast { it.timeMs <= positionMs }
}

data class MusicPlaylist(
    val id: String,
    val name: String,
    val trackIds: List<String>,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long
)

data class PlayRecord(
    val trackId: String,
    val playedAtEpochMs: Long,
    val listenedMs: Long
)

data class ListeningStats(
    val totalPlays: Long,
    val totalListeningMs: Long,
    val mostPlayedTrackIds: List<String>
)

object LocalMusicInsights {
    fun stats(records: List<PlayRecord>): ListeningStats = ListeningStats(
        totalPlays = records.size.toLong(),
        totalListeningMs = records.sumOf { it.listenedMs.coerceAtLeast(0L) },
        mostPlayedTrackIds = records.groupingBy { it.trackId }.eachCount()
            .entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .map { it.key }
    )

    /** Transparent offline ranking: favorites first, then play count and recency. */
    fun recommend(
        tracks: List<MusicTrack>, favoriteIds: Set<String>, records: List<PlayRecord>, nowEpochMs: Long
    ): List<MusicTrack> {
        val counts = records.groupingBy { it.trackId }.eachCount()
        val lastPlayed = records.groupBy { it.trackId }.mapValues { (_, rows) -> rows.maxOf { it.playedAtEpochMs } }
        return tracks.sortedWith(
            compareByDescending<MusicTrack> { it.id in favoriteIds }
                .thenByDescending { counts[it.id] ?: 0 }
                .thenBy { if (lastPlayed.containsKey(it.id)) nowEpochMs - (lastPlayed[it.id] ?: 0L) else Long.MAX_VALUE }
                .thenBy { it.title.lowercase() }
        )
    }
}

enum class SyncCommand { PLAY, PAUSE, SEEK, NEXT, PREVIOUS, TRACK_CHANGED }

/** A protocol envelope only. Network transport must add pairing/authentication before use. */
data class PlaybackSyncMessage(
    val sessionId: String,
    val sequence: Long,
    val command: SyncCommand,
    val trackId: String?,
    val positionMs: Long,
    val sentAtEpochMs: Long
)

data class PlayerPreferences(
    val themeId: String = "midnight-violet",
    val crossfadeMs: Int = 0,
    val sleepTimerEndEpochMs: Long? = null,
    val gaplessPlayback: Boolean = true,
    val normalizeVolume: Boolean = false
)
