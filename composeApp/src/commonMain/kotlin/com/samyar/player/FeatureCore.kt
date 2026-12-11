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

enum class SyncRejectionReason {
    WRONG_SESSION, INVALID_SEQUENCE, REPLAYED_SEQUENCE, INVALID_TRACK_ID,
    MISSING_TRACK_ID, INVALID_POSITION, INVALID_TIMESTAMP, STALE_MESSAGE
}

sealed interface SyncValidationResult {
    data object Accepted : SyncValidationResult
    data class Rejected(val reason: SyncRejectionReason) : SyncValidationResult
}

/**
 * Stateful protocol guard for one already-authenticated playback session.
 * This is input validation/replay ordering only: it does not authenticate peers,
 * encrypt traffic, or make an unauthenticated network transport safe.
 */
class PlaybackSyncGuard(
    private val expectedSessionId: String,
    private val maxClockSkewMs: Long = 30_000L,
    private val maxPositionMs: Long = 86_400_000L
) {
    private var lastAcceptedSequence = -1L

    fun validate(message: PlaybackSyncMessage, nowEpochMs: Long): SyncValidationResult {
        val rejection = when {
            expectedSessionId.isBlank() || expectedSessionId.length > MAX_SESSION_ID_LENGTH ||
                message.sessionId != expectedSessionId -> SyncRejectionReason.WRONG_SESSION
            message.sequence < 0L -> SyncRejectionReason.INVALID_SEQUENCE
            message.sequence <= lastAcceptedSequence -> SyncRejectionReason.REPLAYED_SEQUENCE
            (message.command == SyncCommand.PLAY || message.command == SyncCommand.TRACK_CHANGED) &&
                message.trackId.isNullOrBlank() -> SyncRejectionReason.MISSING_TRACK_ID
            message.trackId != null && (message.trackId.isBlank() || message.trackId.length > MAX_TRACK_ID_LENGTH) ->
                SyncRejectionReason.INVALID_TRACK_ID
            message.positionMs !in 0L..maxPositionMs -> SyncRejectionReason.INVALID_POSITION
            message.sentAtEpochMs <= 0L || nowEpochMs <= 0L || maxClockSkewMs < 0L ->
                SyncRejectionReason.INVALID_TIMESTAMP
            absoluteDifference(message.sentAtEpochMs, nowEpochMs) > maxClockSkewMs ->
                SyncRejectionReason.STALE_MESSAGE
            else -> null
        }

        if (rejection != null) return SyncValidationResult.Rejected(rejection)
        lastAcceptedSequence = message.sequence
        return SyncValidationResult.Accepted
    }

    private fun absoluteDifference(a: Long, b: Long): Long =
        if (a >= b) a - b else b - a

    private companion object {
        const val MAX_SESSION_ID_LENGTH = 128
        const val MAX_TRACK_ID_LENGTH = 512
    }
}

data class PlayerPreferences(
    val themeId: String = "midnight-violet",
    val crossfadeMs: Int = 0,
    val sleepTimerEndEpochMs: Long? = null,
    val gaplessPlayback: Boolean = true,
    val normalizeVolume: Boolean = false
)

/** Small delimiter-safe codec shared by Android SharedPreferences and desktop Preferences. */
object LocalDataCodec {
    fun encode(value: String): String = value.encodeToByteArray().joinToString("") {
        (it.toInt() and 0xff).toString(16).padStart(2, '0')
    }

    fun decode(value: String): String? {
        if (value.length % 2 != 0 || value.any { it !in '0'..'9' && it !in 'a'..'f' && it !in 'A'..'F' }) return null
        return runCatching {
            value.chunked(2).map { it.toInt(16).toByte() }.toByteArray().decodeToString(throwOnInvalidSequence = true)
        }.getOrNull()
    }

    fun encodePlaylists(items: List<MusicPlaylist>): String = items.joinToString("\n") { item ->
        listOf(encode(item.id), encode(item.name), item.createdAtEpochMs, item.updatedAtEpochMs,
            item.trackIds.joinToString(",") { encode(it) }).joinToString("|")
    }

    fun decodePlaylists(source: String): List<MusicPlaylist> = source.lineSequence().mapNotNull { line ->
        val parts = line.split('|')
        if (parts.size != 5) return@mapNotNull null
        val id = decode(parts[0]) ?: return@mapNotNull null
        val name = decode(parts[1]) ?: return@mapNotNull null
        val created = parts[2].toLongOrNull() ?: return@mapNotNull null
        val updated = parts[3].toLongOrNull() ?: return@mapNotNull null
        val tracks = parts[4].split(',').filter { it.isNotEmpty() }.mapNotNull(::decode)
        MusicPlaylist(id, name, tracks, created, updated)
    }.toList()

    fun encodeRecords(items: List<PlayRecord>): String = items.takeLast(1000).joinToString("\n") {
        "${encode(it.trackId)}|${it.playedAtEpochMs}|${it.listenedMs.coerceAtLeast(0L)}"
    }

    fun decodeRecords(source: String): List<PlayRecord> = source.lineSequence().mapNotNull { line ->
        val parts = line.split('|')
        if (parts.size != 3) return@mapNotNull null
        val id = decode(parts[0]) ?: return@mapNotNull null
        val at = parts[1].toLongOrNull() ?: return@mapNotNull null
        val listened = parts[2].toLongOrNull()?.coerceAtLeast(0L) ?: return@mapNotNull null
        PlayRecord(id, at, listened)
    }.toList().takeLast(1000)
}
