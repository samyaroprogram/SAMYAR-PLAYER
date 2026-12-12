package com.samyar.player

import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicLong
import java.util.prefs.Preferences
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioInputStream
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.DataLine
import javax.sound.sampled.SourceDataLine
import javax.swing.JFileChooser
import javax.swing.SwingUtilities

private val supportedExtensions = setOf("mp3", "wav", "aiff", "aif", "au")

/** java.util.prefs values are limited to roughly 8 KiB; split durable collections safely. */
private fun Preferences.getLargeValue(key: String): String {
    val count = getInt("$key.chunks", -1)
    if (count < 0) return get(key, "") // one-time compatibility with older single-value data
    return (0 until count).joinToString("") { get("$key.$it", "") }
}

private fun Preferences.putLargeValue(key: String, value: String) {
    val chunks = value.chunked(1_800)
    val previousCount = getInt("$key.chunks", 0)
    chunks.forEachIndexed { index, chunk -> put("$key.$index", chunk) }
    for (index in chunks.size until previousCount) remove("$key.$index")
    putInt("$key.chunks", chunks.size)
    remove(key)
}

actual fun createMusicPlatform(context: Any?): MusicPlatform = DesktopMusicPlatform()

private class DesktopMusicPlatform : MusicPlatform {
    @Volatile private var library: List<MusicTrack> = emptyList()
    @Volatile private var queue: List<MusicTrack> = emptyList()
    @Volatile private var index = -1
    @Volatile private var selected: MusicTrack? = null
    @Volatile private var line: SourceDataLine? = null
    @Volatile private var stream: AudioInputStream? = null
    @Volatile private var worker: Thread? = null
    @Volatile private var playing = false
    @Volatile private var paused = false
    @Volatile private var position = 0L
    @Volatile private var duration = 0L
    private val preferences = Preferences.userNodeForPackage(DesktopMusicPlatform::class.java)
    @Volatile private var shuffleEnabled = preferences.getBoolean("shuffleEnabled", false)
    @Volatile private var repeat = runCatching { RepeatMode.valueOf(preferences.get("repeatMode", "OFF")) }.getOrDefault(RepeatMode.OFF)
    private val playbackGeneration = AtomicLong(0L)
    private val lock = Object()
    private val equalizer = PcmEqualizer()
    private val connectTransport = LanConnectTransport()
    @Volatile private var connectHostRole = false
    @Volatile private var sharedLocalTrackId: String? = null
    @Volatile private var sharedRemoteTrackId: String? = null
    @Volatile private var handlingRemoteCommand = false
    @Volatile private var equalizerEnabled = preferences.getBoolean("equalizerEnabled", true)
    @Volatile private var visualizer = List(24) { 0f }

    init {
        preferences.get("equalizerGains", "0,0,0,0,0").split(',').mapNotNull { it.toFloatOrNull() }
            .take(5).forEachIndexed { index, gain -> equalizer.setGain(index, gain) }
    }

    override fun scanLibrary(onResult: (List<MusicTrack>) -> Unit, onError: (String) -> Unit) {
        Thread({
            try {
                val roots = selectedRoots
                val found = roots.flatMap(::scanFolder).distinctBy { it.id }.sortedBy { it.title.lowercase() }
                library = found
                val savedQueue = queueTrackIds()
                queue = if (savedQueue.isEmpty()) found else savedQueue.mapNotNull { id -> found.firstOrNull { it.id == id } }.ifEmpty { found }
                onResult(found)
            } catch (e: Exception) {
                onError(e.message ?: "Could not scan the selected music folders")
            }
        }, "samyar-library-scan").apply { isDaemon = true; start() }
    }

    override fun chooseMusicFolder(onResult: (List<MusicTrack>) -> Unit, onError: (String) -> Unit) {
        SwingUtilities.invokeLater {
            val chooser = JFileChooser().apply {
                dialogTitle = "Choose a music folder"
                fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
                isAcceptAllFileFilterUsed = false
            }
            if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
                val folder = chooser.selectedFile.toPath()
                selectedRoots.add(folder)
                persistSelectedRoots()
                Thread({
                    try {
                        val found = selectedRoots.flatMap(::scanFolder).distinctBy { it.id }
                            .sortedBy { it.title.lowercase() }
                        library = found
                        queue = found
                        onResult(found)
                    } catch (e: Exception) {
                        onError(e.message ?: "Could not scan this folder")
                    }
                }, "samyar-folder-scan").apply { isDaemon = true; start() }
            }
        }
    }

    private fun scanFolder(root: Path): List<MusicTrack> = Files.walk(root).use { paths ->
        paths.filter { Files.isRegularFile(it) && it.fileName.toString().substringAfterLast('.', "").lowercase() in supportedExtensions }
            .map { path ->
                val file = path.toFile()
                val format = file.extension.lowercase()
                val audioInfo = runCatching { AudioSystem.getAudioFileFormat(file) }.getOrNull()
                val durationMs = (audioInfo?.properties()?.get("duration") as? Number)?.toLong()?.div(1000) ?: 0L
                val title = file.nameWithoutExtension.replace('_', ' ').replace('-', ' ').trim()
                MusicTrack(
                    id = path.toAbsolutePath().normalize().toString().lowercase(),
                    title = title.ifBlank { file.name },
                    artist = "Unknown artist",
                    album = file.parentFile?.name ?: "Local files",
                    durationMs = durationMs,
                    location = path.toAbsolutePath().normalize().toString(),
                    format = format.uppercase()
                )
            }.toList()
    }

    override fun play(track: MusicTrack, onError: (String) -> Unit) {
        if (queue.none { it.id == track.id }) queue = listOf(track) + queue
        index = queue.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
        startTrack(track, 0L, onError)
        broadcastPlayback("PLAY", track, 0L)
    }

    private fun startTrack(track: MusicTrack, startAtMs: Long, onError: (String) -> Unit, startPaused: Boolean = false) {
        stopAudio()
        selected = track
        position = startAtMs
        duration = track.durationMs
        val generation = playbackGeneration.get()
        worker = Thread({
            var activeInput: AudioInputStream? = null
            var activeOutput: SourceDataLine? = null
            try {
                var input = openDecoded(track)
                val base = input.format
                val pcm = AudioFormat(AudioFormat.Encoding.PCM_SIGNED, base.sampleRate, 16,
                    base.channels, base.channels * 2, base.sampleRate, false)
                input = if (AudioSystem.isConversionSupported(pcm, base)) AudioSystem.getAudioInputStream(pcm, input)
                    else throw IllegalArgumentException("${track.format} decoding is not available on this Windows installation")
                stream = input
                activeInput = input
                val info = DataLine.Info(SourceDataLine::class.java, input.format)
                val output = AudioSystem.getLine(info) as SourceDataLine
                line = output
                activeOutput = output
                output.open(input.format)
                // Do not use AudioInputStream.skip() for seeking. Some codec/conversion
                // streams implement skip in compressed-byte units, which can land at
                // the wrong decoded timestamp. Discard decoded PCM frames instead.
                val frameSize = input.format.frameSize.coerceAtLeast(1)
                val sampleRate = input.format.sampleRate.toDouble().coerceAtLeast(1.0)
                var framesToDiscard = (startAtMs.coerceAtLeast(0) * sampleRate / 1000.0).toLong()
                val discardBuffer = ByteArray(16 * 1024)
                while (framesToDiscard > 0 && generation == playbackGeneration.get()) {
                    val wanted = (framesToDiscard.coerceAtMost((discardBuffer.size / frameSize).toLong()) * frameSize).toInt()
                    val read = input.read(discardBuffer, 0, wanted)
                    if (read < 0) break
                    framesToDiscard -= read / frameSize
                }
                if (generation != playbackGeneration.get()) return@Thread
                output.start()
                playing = true
                paused = startPaused
                if (startPaused) output.stop()
                val buffer = ByteArray(16 * 1024)
                while (generation == playbackGeneration.get()) {
                    synchronized(lock) {
                        while (paused && generation == playbackGeneration.get()) lock.wait()
                    }
                    if (generation != playbackGeneration.get()) break
                    val count = input.read(buffer)
                    if (count < 0) break
                    visualizer = equalizer.process(buffer, count, input.format, equalizerEnabled)
                    var written = 0
                    while (written < count && generation == playbackGeneration.get()) {
                        written += output.write(buffer, written, count - written)
                    }
                    if (generation == playbackGeneration.get()) {
                        position = startAtMs + output.microsecondPosition / 1000L
                    }
                }
                if (generation == playbackGeneration.get()) {
                    output.drain()
                    if (generation == playbackGeneration.get()) {
                        if (duration > 0) position = duration
                        advanceAfterEnd()
                    }
                }
            } catch (e: Exception) {
                if (generation == playbackGeneration.get()) onError(e.message ?: "Unable to play this audio file")
            } finally {
                if (generation == playbackGeneration.get()) playing = false
                runCatching { activeOutput?.close() }
                runCatching { activeInput?.close() }
                if (line === activeOutput) line = null
                if (stream === activeInput) stream = null
            }
        }, "samyar-audio-playback").apply { isDaemon = true; start() }
    }

    private fun openDecoded(track: MusicTrack): AudioInputStream = AudioSystem.getAudioInputStream(File(track.location))

    private fun stopAudio() {
        playbackGeneration.incrementAndGet()
        synchronized(lock) { paused = false; lock.notifyAll() }
        runCatching { line?.stop(); line?.flush(); line?.close() }
        runCatching { stream?.close() }
        playing = false
    }

    override fun togglePlayback() {
        val command = if (isPlaying()) "PAUSE" else "PLAY"
        synchronized(lock) {
            if (playing && !paused) {
                paused = true
                line?.stop()
            } else if (paused) {
                paused = false
                line?.start()
                lock.notifyAll()
            } else if (selected != null) {
                val resumeAt = if (duration > 0 && position >= duration) 0L else position
                selected?.let { startTrack(it, resumeAt, onError = {}) }
            }
        }
        broadcastPlayback(command)
    }

    override fun next() {
        if (queue.isEmpty()) return
        val nextIndex = if (shuffleEnabled && queue.size > 1) {
            val candidate = kotlin.random.Random.nextInt(queue.size - 1)
            if (candidate >= index) candidate + 1 else candidate
        } else (index + 1).mod(queue.size)
        index = nextIndex
        startTrack(queue[nextIndex], 0L, onError = {})
        broadcastPlayback("NEXT")
    }

    private fun advanceAfterEnd() {
        when (repeat) {
            RepeatMode.ONE -> startTrack(selected ?: return, 0L, onError = {})
            RepeatMode.ALL -> next()
            RepeatMode.OFF -> {
                if (index < queue.lastIndex) next()
                else { playing = false; paused = false }
            }
        }
    }

    override fun previous() {
        if (queue.isEmpty()) return
        if (position > 3000L) { seekTo(0L); return }
        index = if (index <= 0) queue.lastIndex else index - 1
        startTrack(queue[index], 0L, onError = {})
        broadcastPlayback("PREVIOUS")
    }

    override fun seekTo(positionMs: Long) {
        val track = selected ?: return
        val target = positionMs.coerceAtLeast(0).let { if (duration > 0) it.coerceAtMost(duration) else it }
        if (playing || paused) {
            startTrack(track, target, {}, startPaused = paused)
        } else position = target
        broadcastPlayback("SEEK", track, target)
    }

    private fun broadcastPlayback(command: String, track: MusicTrack? = currentTrack(), position: Long = positionMs()) {
        if (handlingRemoteCommand || !connectTransport.isPaired() || track == null || !isConnectTrackShared(track)) return
        val id = connectTrackId(track)
        Thread({ connectTransport.sendCommand(command, id, position.coerceAtLeast(0L)) }, "samyar-connect-command").apply { isDaemon = true; start() }
    }

    override fun currentTrack(): MusicTrack? = selected
    override fun isPlaying(): Boolean = playing && !paused
    override fun positionMs(): Long = position
    override fun durationMs(): Long = duration
    override fun isShuffleEnabled(): Boolean = shuffleEnabled
    override fun setShuffleEnabled(enabled: Boolean) {
        shuffleEnabled = enabled
        preferences.putBoolean("shuffleEnabled", enabled)
    }
    override fun repeatMode(): RepeatMode = repeat
    override fun setRepeatMode(mode: RepeatMode) {
        repeat = mode
        preferences.put("repeatMode", mode.name)
    }
    override fun favoriteTrackIds(): Set<String> = preferences.getLargeValue("favoriteTrackIds")
        .split('\n').filter { it.isNotBlank() }.toSet()
    override fun setFavorite(track: MusicTrack, favorite: Boolean) {
        val updated = favoriteTrackIds().toMutableSet()
        if (favorite) updated.add(track.id) else updated.remove(track.id)
        preferences.putLargeValue("favoriteTrackIds", updated.joinToString("\n"))
    }

    override fun playlists(): List<MusicPlaylist> = LocalDataCodec.decodePlaylists(preferences.getLargeValue("playlists"))

    override fun savePlaylist(playlist: MusicPlaylist) {
        val updated = playlists().filterNot { it.id == playlist.id } + playlist
        preferences.putLargeValue("playlists", LocalDataCodec.encodePlaylists(updated))
    }

    override fun deletePlaylist(id: String) {
        preferences.putLargeValue("playlists", LocalDataCodec.encodePlaylists(playlists().filterNot { it.id == id }))
    }

    override fun queueTrackIds(): List<String> = preferences.getLargeValue("queueTrackIds")
        .split('\n').mapNotNull(LocalDataCodec::decode)

    override fun setQueueTrackIds(trackIds: List<String>) {
        val ids = trackIds.distinct()
        preferences.putLargeValue("queueTrackIds", ids.joinToString("\n") { LocalDataCodec.encode(it) })
        queue = ids.mapNotNull { id -> library.firstOrNull { it.id == id } }
        if (queue.isNotEmpty()) index = queue.indexOfFirst { it.id == selected?.id }
    }

    override fun playHistory(): List<PlayRecord> = LocalDataCodec.decodeRecords(preferences.getLargeValue("playHistory"))

    override fun recordPlay(trackId: String, listenedMs: Long) {
        if (trackId.isBlank()) return
        val updated = playHistory() + PlayRecord(trackId, System.currentTimeMillis(), listenedMs.coerceAtLeast(0L))
        preferences.putLargeValue("playHistory", LocalDataCodec.encodeRecords(updated))
    }

    override fun nowEpochMs(): Long = System.currentTimeMillis()

    override fun startConnectHost(onStatus: (String) -> Unit, onCommand: (String, String?, Long) -> Unit, onSharedTrack: (MusicTrack) -> Unit) {
        connectHostRole = true
        sharedLocalTrackId = null
        sharedRemoteTrackId = null
        connectTransport.startHost({ message -> SwingUtilities.invokeLater { onStatus(message) } }, { command, id, position ->
            SwingUtilities.invokeLater {
                handlingRemoteCommand = true
                try { onCommand(command, id, position) } finally { handlingRemoteCommand = false }
            }
        }, { payload ->
            runCatching { importSharedAudio(payload) }.onSuccess { track ->
                SwingUtilities.invokeLater {
                    handlingRemoteCommand = true
                    try {
                        startTrack(track, payload.positionMs, {}, startPaused = !payload.playing)
                        onSharedTrack(track)
                    } finally { handlingRemoteCommand = false }
                }
            }.onFailure { failure -> SwingUtilities.invokeLater { onStatus("Audio share failed: ${failure.message ?: "unknown error"}") } }
        })
    }

    override fun connectToHost(host: String, onStatus: (String) -> Unit, onCommand: (String, String?, Long) -> Unit, onSharedTrack: (MusicTrack) -> Unit) {
        connectHostRole = false
        sharedLocalTrackId = null
        sharedRemoteTrackId = null
        connectTransport.connect(host, { message -> SwingUtilities.invokeLater { onStatus(message) } }, { command, id, position ->
            SwingUtilities.invokeLater {
                handlingRemoteCommand = true
                try { onCommand(command, id, position) } finally { handlingRemoteCommand = false }
            }
        }, { payload ->
            runCatching { importSharedAudio(payload) }.onSuccess { track ->
                SwingUtilities.invokeLater {
                    handlingRemoteCommand = true
                    try {
                        startTrack(track, payload.positionMs, {}, startPaused = !payload.playing)
                        onSharedTrack(track)
                    } finally { handlingRemoteCommand = false }
                }
            }.onFailure { failure -> SwingUtilities.invokeLater { onStatus("Audio share failed: ${failure.message ?: "unknown error"}") } }
        })
    }

    override fun shareConnectTrack(track: MusicTrack, onStatus: (String) -> Unit) {
        Thread({
            runCatching {
                val file = File(track.location)
                require(file.isFile && file.length() in 1..(50L * 1024L * 1024L)) { "Audio file is missing or exceeds the 50 MB sharing limit" }
                val bytes = file.readBytes()
                val hash = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it.toInt() and 0xff) }
                sharedLocalTrackId = track.id
                sharedRemoteTrackId = hash
                connectTransport.sendSharedTrack(SharedAudioPayload(
                    hash, track.title, track.artist, track.album, track.durationMs,
                    track.format.substringAfterLast('/').substringBefore(';').take(12).filter { it.isLetterOrDigit() }.ifBlank { file.extension.uppercase() },
                    positionMs(), isPlaying(), bytes
                ))
            }.onSuccess { SwingUtilities.invokeLater { onStatus("Audio sent to the paired device") } }
                .onFailure { failure -> SwingUtilities.invokeLater { onStatus("Audio share failed: ${failure.message ?: "unknown error"}") } }
        }, "samyar-connect-share").apply { isDaemon = true; start() }
    }

    private fun importSharedAudio(payload: SharedAudioPayload): MusicTrack {
        val extension = payload.format.lowercase().take(12)
        require(extension in supportedExtensions) { "Unsupported shared audio format: $extension" }
        val directory = File(System.getProperty("user.home"), ".samyar-player/shared-audio")
        check(directory.exists() || directory.mkdirs()) { "Cannot create shared audio folder" }
        val file = File(directory, "${payload.id}.$extension")
        file.writeBytes(payload.bytes)
        val track = MusicTrack(payload.id, payload.title, payload.artist, payload.album, payload.durationMs,
            file.absolutePath, extension.uppercase())
        library = (library.filterNot { it.id == track.id } + track)
        if (queue.none { it.id == track.id }) queue = queue + track
        index = queue.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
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
        Thread({ connectTransport.confirmPairing(confirmed) }, "samyar-connect-pairing").apply { isDaemon = true; start() }
    }
    override fun sendConnectCommand(command: String, trackId: String?, positionMs: Long) {
        Thread({ connectTransport.sendCommand(command, trackId, positionMs) }, "samyar-connect-command").apply { isDaemon = true; start() }
    }
    override fun stopConnect(): Unit { connectTransport.stop(); connectHostRole = false; sharedLocalTrackId = null; sharedRemoteTrackId = null }
    override fun isConnectPaired(): Boolean = connectTransport.isPaired()

    override fun lyricsFor(track: MusicTrack): String? {
        val audio = File(track.location)
        val sidecar = File(audio.parentFile, audio.nameWithoutExtension + ".lrc")
        return runCatching { if (sidecar.isFile) sidecar.readText(Charsets.UTF_8) else null }.getOrNull()
    }

    override fun supportsEqualizer(): Boolean = true
    override fun isEqualizerEnabled(): Boolean = equalizerEnabled
    override fun setEqualizerEnabled(enabled: Boolean) {
        equalizerEnabled = enabled
        preferences.putBoolean("equalizerEnabled", enabled)
    }
    override fun equalizerBandsDb(): List<Float> = equalizer.gainsDb()
    override fun setEqualizerBand(index: Int, gainDb: Float) {
        equalizer.setGain(index, gainDb)
        preferences.put("equalizerGains", equalizer.gainsDb().joinToString(","))
    }
    override fun supportsVisualizer(): Boolean = true
    override fun visualizerLevels(): List<Float> = visualizer

    override fun release() {
        stopConnect()
        stopAudio()
    }

    companion object {
        private val rootPreferences = Preferences.userNodeForPackage(DesktopMusicPlatform::class.java)
        private val selectedRoots = java.util.Collections.synchronizedSet(
            rootPreferences.getLargeValue("selectedMusicRoots")
                .split('\n')
                .filter { it.isNotBlank() }
                .mapNotNull { raw -> runCatching { Path.of(raw) }.getOrNull() }
                .toMutableSet()
        )

        private fun persistSelectedRoots() {
            rootPreferences.putLargeValue("selectedMusicRoots", selectedRoots.joinToString("\n") { it.toString() })
        }
    }
}
