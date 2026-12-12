package com.samyar.player

import android.Manifest
import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

actual fun createMusicPlatform(context: Any?): MusicPlatform =
    AndroidMusicPlatform(requireNotNull(context as? Context) { "Android Context is required" })

private class AndroidMusicPlatform(private val context: Context) : MusicPlatform {
    @Volatile private var library: List<MusicTrack> = emptyList()
    @Volatile private var queue: List<MusicTrack> = emptyList()
    @Volatile private var selected: MusicTrack? = null
    @Volatile private var controller: MediaController? = null
    @Volatile private var latestResult: ((List<MusicTrack>) -> Unit)? = null
    @Volatile private var latestError: ((String) -> Unit)? = null
    private val scanRunning = AtomicBoolean(false)
    private val refreshPending = AtomicBoolean(false)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val preferences = context.getSharedPreferences("samyar_player", Context.MODE_PRIVATE)
    private val connectTransport = LanConnectTransport()
    @Volatile private var connectHostRole = false
    @Volatile private var sharedLocalTrackId: String? = null
    @Volatile private var sharedRemoteTrackId: String? = null
    @Volatile private var handlingRemoteCommand = false
    // Keep socket writes off Android main and preserve the order of remote commands.
    private val connectIoExecutor = Executors.newSingleThreadExecutor { task ->
        Thread(task, "SamyarConnectIO").apply { isDaemon = true }
    }
    private val refreshFromMediaStore = Runnable { scanLibraryInternal() }
    private val sessionToken = SessionToken(context, ComponentName(context, PlaybackService::class.java))
    private val controllerFuture: ListenableFuture<MediaController> = MediaController.Builder(context, sessionToken).buildAsync()
    private val mediaObserver = object : ContentObserver(mainHandler) {
        override fun onChange(selfChange: Boolean, uri: Uri?) {
            super.onChange(selfChange, uri)
            // MediaProvider publishes additions/removals/metadata changes for downloaded audio.
            // Debounce bursts so one multi-file download does not launch many scans.
            mainHandler.removeCallbacks(refreshFromMediaStore)
            mainHandler.postDelayed(refreshFromMediaStore, MEDIA_REFRESH_DEBOUNCE_MS)
        }
    }

    init {
        context.contentResolver.registerContentObserver(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, true, mediaObserver
        )
        controllerFuture.addListener({
            runCatching {
                controller = controllerFuture.get()
                val gains = preferences.getString("eq_gains", "0,0,0,0,0")!!.split(',').mapNotNull { it.toFloatOrNull() }
                gains.take(5).forEachIndexed { index, gain -> PlaybackService.setEqualizerBand(index, gain) }
                PlaybackService.setEqualizerEnabled(preferences.getBoolean("eq_enabled", false))
                controller?.shuffleModeEnabled = preferences.getBoolean("shuffle_enabled", false)
                controller?.repeatMode = when (runCatching { RepeatMode.valueOf(preferences.getString("repeat_mode", "OFF") ?: "OFF") }.getOrDefault(RepeatMode.OFF)) {
                    RepeatMode.OFF -> Player.REPEAT_MODE_OFF
                    RepeatMode.ALL -> Player.REPEAT_MODE_ALL
                    RepeatMode.ONE -> Player.REPEAT_MODE_ONE
                }
                selected?.let { pending -> play(pending) {} }
            }
        }, Executor { it.run() })
    }

    override fun scanLibrary(onResult: (List<MusicTrack>) -> Unit, onError: (String) -> Unit) {
        latestResult = onResult
        latestError = onError
        scanLibraryInternal()
    }

    override fun refreshLibrary() = scanLibraryInternal()

    private fun scanLibraryInternal() {
        val permission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
            else Manifest.permission.READ_EXTERNAL_STORAGE
        if (context.checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) {
            (context as? Activity)?.requestPermissions(arrayOf(permission), REQUEST_AUDIO_PERMISSION)
            latestError?.invoke("برای نمایش خودکار آهنگ‌ها، مجوز دسترسی به موسیقی را تأیید کن.")
            return
        }
        if (!scanRunning.compareAndSet(false, true)) {
            refreshPending.set(true)
            return
        }
        Thread({
            try {
                val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                val projection = arrayOf(
                    MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE,
                    MediaStore.Audio.Media.ARTIST, MediaStore.Audio.Media.ALBUM,
                    MediaStore.Audio.Media.DURATION, MediaStore.Audio.Media.MIME_TYPE
                )
                val found = mutableListOf<MusicTrack>()
                // Query the audio collection without IS_MUSIC filtering. This also includes
                // legitimate audio files saved under Downloads that Android classifies as non-music.
                context.contentResolver.query(
                    collection, projection, null, null,
                    "${MediaStore.Audio.Media.DATE_ADDED} DESC, ${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"
                )?.use { cursor ->
                    val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                    val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                    val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                    val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                    val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                    val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)
                    while (cursor.moveToNext()) {
                        val uri = Uri.withAppendedPath(collection, cursor.getLong(idCol).toString())
                        found += MusicTrack(
                            id = uri.toString(),
                            title = cursor.getString(titleCol) ?: "Unknown title",
                            artist = cursor.getString(artistCol)?.takeUnless { it == "<unknown>" } ?: "Unknown artist",
                            album = cursor.getString(albumCol)?.takeUnless { it == "<unknown>" } ?: "Unknown album",
                            durationMs = cursor.getLong(durationCol),
                            location = uri.toString(),
                            format = cursor.getString(mimeCol)?.substringAfter('/')?.uppercase() ?: "AUDIO"
                        )
                    }
                }
                library = found
                val savedQueue = queueTrackIds()
                queue = if (savedQueue.isEmpty()) found else savedQueue.mapNotNull { id -> found.firstOrNull { it.id == id } }
                    .ifEmpty { found }
                latestResult?.invoke(found)
            } catch (e: Exception) {
                latestError?.invoke(e.message ?: "اسکن کتابخانه موسیقی ناموفق بود")
            } finally {
                scanRunning.set(false)
                if (refreshPending.getAndSet(false)) mainHandler.postDelayed(refreshFromMediaStore, MEDIA_REFRESH_DEBOUNCE_MS)
            }
        }, "samyar-media-store-scan").apply { isDaemon = true; start() }
    }

    override fun chooseMusicFolder(onResult: (List<MusicTrack>) -> Unit, onError: (String) -> Unit) =
        scanLibrary(onResult, onError)

    override fun play(track: MusicTrack, onError: (String) -> Unit) {
        selected = track
        if (queue.none { it.id == track.id }) queue = listOf(track) + queue
        val active = controller ?: return
        // Keep playback at normal pitch and speed even if a controller or previous session
        // supplied different playback parameters.
        active.setPlaybackSpeed(1f)
        val items = queue.map { item ->
            MediaItem.Builder().setMediaId(item.id).setUri(item.location)
                .setMediaMetadata(MediaMetadata.Builder().setTitle(item.title)
                    .setArtist(item.artist).setAlbumTitle(item.album).build()).build()
        }
        val index = queue.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
        if (items.isNotEmpty()) {
            active.setMediaItems(items, index, 0L)
            active.prepare()
            active.play()
        } else {
            active.setMediaItem(MediaItem.fromUri(track.location))
            active.prepare()
            active.play()
        }
        broadcastPlayback("PLAY", track, 0L)
    }

    override fun togglePlayback() {
        val command = if (isPlaying()) "PAUSE" else "PLAY"
        controller?.let { if (it.isPlaying) it.pause() else it.play() }
        broadcastPlayback(command)
    }

    override fun next() { controller?.seekToNextMediaItem(); broadcastPlayback("NEXT") }
    override fun previous() { controller?.seekToPreviousMediaItem(); broadcastPlayback("PREVIOUS") }
    override fun seekTo(positionMs: Long) { controller?.seekTo(positionMs); broadcastPlayback("SEEK", position = positionMs) }

    private fun broadcastPlayback(command: String, track: MusicTrack? = currentTrack(), position: Long = positionMs()) {
        if (handlingRemoteCommand || !connectTransport.isPaired() || track == null || !isConnectTrackShared(track)) return
        val id = connectTrackId(track)
        connectIoExecutor.execute { connectTransport.sendCommand(command, id, position.coerceAtLeast(0L)) }
    }

    override fun isShuffleEnabled(): Boolean = controller?.shuffleModeEnabled ?: preferences.getBoolean("shuffle_enabled", false)
    override fun setShuffleEnabled(enabled: Boolean) {
        preferences.edit().putBoolean("shuffle_enabled", enabled).apply()
        controller?.shuffleModeEnabled = enabled
    }
    override fun repeatMode(): RepeatMode = when (controller?.repeatMode) {
        Player.REPEAT_MODE_ALL -> RepeatMode.ALL
        Player.REPEAT_MODE_ONE -> RepeatMode.ONE
        Player.REPEAT_MODE_OFF -> RepeatMode.OFF
        else -> runCatching { RepeatMode.valueOf(preferences.getString("repeat_mode", "OFF") ?: "OFF") }.getOrDefault(RepeatMode.OFF)
    }
    override fun setRepeatMode(mode: RepeatMode) {
        preferences.edit().putString("repeat_mode", mode.name).apply()
        controller?.repeatMode = when (mode) {
            RepeatMode.OFF -> Player.REPEAT_MODE_OFF
            RepeatMode.ALL -> Player.REPEAT_MODE_ALL
            RepeatMode.ONE -> Player.REPEAT_MODE_ONE
        }
    }

    override fun favoriteTrackIds(): Set<String> =
        preferences.getStringSet("favorite_track_ids", emptySet())?.toSet() ?: emptySet()

    override fun setFavorite(track: MusicTrack, favorite: Boolean) {
        val updated = favoriteTrackIds().toMutableSet()
        if (favorite) updated.add(track.id) else updated.remove(track.id)
        preferences.edit().putStringSet("favorite_track_ids", updated).apply()
    }

    override fun playlists(): List<MusicPlaylist> =
        LocalDataCodec.decodePlaylists(preferences.getString("playlists", "") ?: "")

    override fun savePlaylist(playlist: MusicPlaylist) {
        val updated = playlists().filterNot { it.id == playlist.id } + playlist
        preferences.edit().putString("playlists", LocalDataCodec.encodePlaylists(updated)).apply()
    }

    override fun deletePlaylist(id: String) {
        preferences.edit().putString("playlists", LocalDataCodec.encodePlaylists(playlists().filterNot { it.id == id })).apply()
    }

    override fun queueTrackIds(): List<String> =
        (preferences.getString("queue_track_ids", "") ?: "").split('\n').mapNotNull(LocalDataCodec::decode)

    override fun setQueueTrackIds(trackIds: List<String>) {
        val ids = trackIds.distinct()
        preferences.edit().putString("queue_track_ids", ids.joinToString("\n") { LocalDataCodec.encode(it) }).apply()
        queue = ids.mapNotNull { id -> library.firstOrNull { it.id == id } }
        val active = controller ?: return
        val wasPlaying = active.isPlaying
        val selectedNow = currentTrack()
        val oldPosition = active.currentPosition.coerceAtLeast(0L)
        val items = queue.map { item ->
            MediaItem.Builder().setMediaId(item.id).setUri(item.location)
                .setMediaMetadata(MediaMetadata.Builder().setTitle(item.title).setArtist(item.artist).setAlbumTitle(item.album).build()).build()
        }
        if (items.isEmpty()) {
            active.clearMediaItems()
            return
        }
        val currentIndex = queue.indexOfFirst { it.id == selectedNow?.id }.let { if (it >= 0) it else 0 }
        active.setMediaItems(items, currentIndex, if (queue.getOrNull(currentIndex)?.id == selectedNow?.id) oldPosition else 0L)
        active.prepare()
        if (wasPlaying) active.play() else active.pause()
    }

    override fun playHistory(): List<PlayRecord> =
        LocalDataCodec.decodeRecords(preferences.getString("play_history", "") ?: "")

    override fun recordPlay(trackId: String, listenedMs: Long) {
        if (trackId.isBlank()) return
        val updated = playHistory() + PlayRecord(trackId, System.currentTimeMillis(), listenedMs.coerceAtLeast(0L))
        preferences.edit().putString("play_history", LocalDataCodec.encodeRecords(updated)).apply()
    }

    override fun nowEpochMs(): Long = System.currentTimeMillis()
    override fun recordsHistoryInBackground(): Boolean = true

    override fun lyricsFor(track: MusicTrack): String? = runCatching {
        val audioUri = Uri.parse(track.location)
        val audioColumns = arrayOf(MediaStore.MediaColumns.RELATIVE_PATH, MediaStore.MediaColumns.DISPLAY_NAME)
        val audioRow = context.contentResolver.query(audioUri, audioColumns, null, null, null)?.use { cursor ->
            if (!cursor.moveToFirst()) null else Pair(
                cursor.getString(0) ?: "",
                cursor.getString(1) ?: return@use null
            )
        } ?: return@runCatching null
        val lrcName = audioRow.second.substringBeforeLast('.', audioRow.second) + ".lrc"
        val files = MediaStore.Files.getContentUri("external")
        val projection = arrayOf(MediaStore.MediaColumns._ID)
        val selection = "${MediaStore.MediaColumns.RELATIVE_PATH} = ? AND ${MediaStore.MediaColumns.DISPLAY_NAME} = ?"
        val sidecarUri = context.contentResolver.query(files, projection, selection, arrayOf(audioRow.first, lrcName), null)?.use { cursor ->
            if (cursor.moveToFirst()) Uri.withAppendedPath(files, cursor.getLong(0).toString()) else null
        } ?: return@runCatching null
        context.contentResolver.openInputStream(sidecarUri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
    }.getOrNull()

    override fun supportsEqualizer(): Boolean = PlaybackService.supportsEqualizer()
    override fun isEqualizerEnabled(): Boolean = preferences.getBoolean("eq_enabled", false)
    override fun setEqualizerEnabled(enabled: Boolean) {
        preferences.edit().putBoolean("eq_enabled", enabled).apply()
        PlaybackService.setEqualizerEnabled(enabled)
    }
    override fun equalizerBandsDb(): List<Float> {
        val saved = preferences.getString("eq_gains", "0,0,0,0,0")!!.split(',').mapNotNull { it.toFloatOrNull() }
        return List(5) { index -> saved.getOrElse(index) { 0f } }
    }
    override fun setEqualizerBand(index: Int, gainDb: Float) {
        if (index !in 0..4) return
        val gains = equalizerBandsDb().toMutableList()
        gains[index] = gainDb.coerceIn(-12f, 12f)
        preferences.edit().putString("eq_gains", gains.joinToString(",")).apply()
        PlaybackService.setEqualizerBand(index, gains[index])
    }

    override fun startConnectHost(onStatus: (String) -> Unit, onCommand: (String, String?, Long) -> Unit, onSharedTrack: (MusicTrack) -> Unit) {
        connectHostRole = true
        sharedLocalTrackId = null
        sharedRemoteTrackId = null
        connectTransport.startHost({ message -> mainHandler.post { onStatus(message) } }, { command, id, position ->
            mainHandler.post {
                handlingRemoteCommand = true
                try { onCommand(command, id, position) } finally { handlingRemoteCommand = false }
            }
        }, { payload ->
            runCatching { importSharedAudio(payload) }.onSuccess { track ->
                mainHandler.post {
                    handlingRemoteCommand = true
                    try {
                        play(track) {}
                        seekTo(payload.positionMs)
                        if (!payload.playing) controller?.pause()
                        onSharedTrack(track)
                    } finally { handlingRemoteCommand = false }
                }
            }.onFailure { failure -> mainHandler.post { onStatus("Audio share failed: ${failure.message ?: "unknown error"}") } }
        })
    }

    override fun connectToHost(host: String, onStatus: (String) -> Unit, onCommand: (String, String?, Long) -> Unit, onSharedTrack: (MusicTrack) -> Unit) {
        connectHostRole = false
        sharedLocalTrackId = null
        sharedRemoteTrackId = null
        connectTransport.connect(host, { message -> mainHandler.post { onStatus(message) } }, { command, id, position ->
            mainHandler.post {
                handlingRemoteCommand = true
                try { onCommand(command, id, position) } finally { handlingRemoteCommand = false }
            }
        }, { payload ->
            runCatching { importSharedAudio(payload) }.onSuccess { track ->
                mainHandler.post {
                    handlingRemoteCommand = true
                    try {
                        play(track) {}
                        seekTo(payload.positionMs)
                        if (!payload.playing) controller?.pause()
                        onSharedTrack(track)
                    } finally { handlingRemoteCommand = false }
                }
            }.onFailure { failure -> mainHandler.post { onStatus("Audio share failed: ${failure.message ?: "unknown error"}") } }
        })
    }

    override fun shareConnectTrack(track: MusicTrack, onStatus: (String) -> Unit) {
        connectIoExecutor.execute {
            runCatching {
                val uri = Uri.parse(track.location)
                val input = context.contentResolver.openInputStream(uri) ?: error("Cannot read the selected audio file")
                val bytes = input.use { stream ->
                    val out = ByteArrayOutputStream()
                    val buffer = ByteArray(32 * 1024)
                    var total = 0
                    while (true) {
                        val count = stream.read(buffer)
                        if (count < 0) break
                        total += count
                        require(total <= 50 * 1024 * 1024) { "Audio file exceeds the 50 MB sharing limit" }
                        out.write(buffer, 0, count)
                    }
                    out.toByteArray()
                }
                require(bytes.isNotEmpty()) { "Selected audio file is empty" }
                val hash = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it.toInt() and 0xff) }
                val extension = when (track.format.uppercase()) {
                    "MPEG", "MPGA", "MP3" -> "mp3"
                    "WAVE", "X-WAV", "WAV", "VND.WAVE" -> "wav"
                    "AIFF", "X-AIFF" -> "aiff"
                    "AU", "BASIC" -> "au"
                    else -> track.format.substringAfterLast('/').substringBefore(';').take(12).filter { it.isLetterOrDigit() }.lowercase()
                }
                require(extension in setOf("mp3", "wav", "aiff", "aif", "au")) {
                    "This format is not supported for Android-to-Windows sharing: ${track.format}"
                }
                sharedLocalTrackId = track.id
                sharedRemoteTrackId = hash
                connectTransport.sendSharedTrack(SharedAudioPayload(
                    hash, track.title, track.artist, track.album, track.durationMs,
                    extension, positionMs(), isPlaying(), bytes
                ))
            }.onSuccess { mainHandler.post { onStatus("Audio sent to the paired device") } }
                .onFailure { failure -> mainHandler.post { onStatus("Audio share failed: ${failure.message ?: "unknown error"}") } }
        }
    }

    private fun importSharedAudio(payload: SharedAudioPayload): MusicTrack {
        val extension = payload.format.lowercase().take(12)
        require(extension in setOf("mp3", "wav", "aiff", "aif", "au", "m4a", "flac", "ogg", "opus", "aac")) { "Unsupported shared audio format: $extension" }
        val directory = File(context.filesDir, "shared_audio")
        check(directory.exists() || directory.mkdirs()) { "Cannot create shared audio folder" }
        val file = File(directory, "${payload.id}.$extension")
        file.writeBytes(payload.bytes)
        val track = MusicTrack(payload.id, payload.title, payload.artist, payload.album, payload.durationMs,
            Uri.fromFile(file).toString(), extension.uppercase())
        library = (library.filterNot { it.id == track.id } + track)
        if (queue.none { it.id == track.id }) queue = queue + track
        sharedLocalTrackId = null
        sharedRemoteTrackId = track.id
        return track
    }

    override fun connectTrackId(track: MusicTrack): String =
        if (track.id == sharedLocalTrackId) sharedRemoteTrackId ?: track.id else track.id

    override fun isConnectHost(): Boolean = connectHostRole
    override fun isConnectTrackShared(track: MusicTrack): Boolean =
        (track.id == sharedLocalTrackId && sharedRemoteTrackId != null) || track.id == sharedRemoteTrackId

    override fun confirmConnectPairing(confirmed: Boolean) {
        connectIoExecutor.execute { connectTransport.confirmPairing(confirmed) }
    }

    override fun sendConnectCommand(command: String, trackId: String?, positionMs: Long) {
        connectIoExecutor.execute { connectTransport.sendCommand(command, trackId, positionMs) }
    }
    override fun stopConnect(): Unit { connectTransport.stop(); connectHostRole = false; sharedLocalTrackId = null; sharedRemoteTrackId = null }
    override fun isConnectPaired(): Boolean = connectTransport.isPaired()

    override fun currentTrack(): MusicTrack? {
        val active = controller ?: return selected
        val id = active.currentMediaItem?.mediaId
        return queue.firstOrNull { it.id == id } ?: selected
    }

    override fun isPlaying(): Boolean = controller?.isPlaying == true
    override fun positionMs(): Long = controller?.currentPosition?.coerceAtLeast(0L) ?: 0L
    override fun durationMs(): Long = controller?.duration?.takeIf { it > 0L } ?: currentTrack()?.durationMs ?: 0L

    override fun release() {
        connectTransport.stop()
        mainHandler.removeCallbacks(refreshFromMediaStore)
        runCatching { context.contentResolver.unregisterContentObserver(mediaObserver) }
        controller?.release()
        controller = null
        controllerFuture.cancel(false)
    }

    companion object {
        private const val REQUEST_AUDIO_PERMISSION = 8123
        private const val MEDIA_REFRESH_DEBOUNCE_MS = 900L
    }
}
