package com.samyar.player

/** A real local audio item. The location is a platform URI or canonical file path. */
data class MusicTrack(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val location: String,
    val format: String
)

enum class RepeatMode { OFF, ALL, ONE }

data class SharedAudioPayload(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val format: String,
    val positionMs: Long,
    val playing: Boolean,
    val bytes: ByteArray
)

interface MusicPlatform {
    fun scanLibrary(onResult: (List<MusicTrack>) -> Unit, onError: (String) -> Unit)
    /** Re-run the last library scan, for example after an Android permission prompt. */
    fun refreshLibrary() {}
    fun chooseMusicFolder(onResult: (List<MusicTrack>) -> Unit, onError: (String) -> Unit)
    fun play(track: MusicTrack, onError: (String) -> Unit)
    fun togglePlayback()
    fun next()
    fun previous()
    fun seekTo(positionMs: Long)
    fun isShuffleEnabled(): Boolean = false
    fun setShuffleEnabled(enabled: Boolean) {}
    fun repeatMode(): RepeatMode = RepeatMode.OFF
    fun setRepeatMode(mode: RepeatMode) {}
    fun favoriteTrackIds(): Set<String> = emptySet()
    fun setFavorite(track: MusicTrack, favorite: Boolean) {}
    fun playlists(): List<MusicPlaylist> = emptyList()
    fun savePlaylist(playlist: MusicPlaylist) {}
    fun deletePlaylist(id: String) {}
    fun queueTrackIds(): List<String> = emptyList()
    fun setQueueTrackIds(trackIds: List<String>) {}
    fun playHistory(): List<PlayRecord> = emptyList()
    fun recordPlay(trackId: String, listenedMs: Long) {}
    fun recordsHistoryInBackground(): Boolean = false
    fun lyricsFor(track: MusicTrack): String? = null
    fun nowEpochMs(): Long = 0L
    fun startConnectHost(onStatus: (String) -> Unit, onCommand: (String, String?, Long) -> Unit, onSharedTrack: (MusicTrack) -> Unit = {}) {}
    fun connectToHost(host: String, onStatus: (String) -> Unit, onCommand: (String, String?, Long) -> Unit, onSharedTrack: (MusicTrack) -> Unit = {}) {}
    fun confirmConnectPairing(confirmed: Boolean) {}
    fun sendConnectCommand(command: String, trackId: String? = null, positionMs: Long = 0L) {}
    fun shareConnectTrack(track: MusicTrack, onStatus: (String) -> Unit = {}) {}
    fun connectTrackId(track: MusicTrack): String = track.id
    fun isConnectHost(): Boolean = false
    fun isConnectTrackShared(track: MusicTrack): Boolean = false
    fun stopConnect() {}
    fun isConnectPaired(): Boolean = false
    fun currentTrack(): MusicTrack?
    fun isPlaying(): Boolean
    fun positionMs(): Long
    fun durationMs(): Long
    fun supportsEqualizer(): Boolean = false
    fun isEqualizerEnabled(): Boolean = false
    fun setEqualizerEnabled(enabled: Boolean) {}
    fun equalizerBandsDb(): List<Float> = emptyList()
    fun setEqualizerBand(index: Int, gainDb: Float) {}
    fun supportsVisualizer(): Boolean = false
    fun visualizerLevels(): List<Float> = emptyList()
    fun release()
}

expect fun createMusicPlatform(context: Any? = null): MusicPlatform
