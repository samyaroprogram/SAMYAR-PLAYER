package com.samyar.player

import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import android.media.audiofx.Equalizer
import android.os.Handler
import android.os.Looper

/** Owns playback outside the Activity lifecycle and exposes system media controls. */
class PlaybackService : MediaSessionService() {
    private var player: ExoPlayer? = null
    private var mediaSession: MediaSession? = null
    private var equalizer: Equalizer? = null
    private var analyticsListener: AnalyticsListener? = null
    private val historyHandler = Handler(Looper.getMainLooper())
    private var historyTrackId: String? = null
    private var listenedMs = 0L
    private val historyTick = object : Runnable {
        override fun run() {
            val active = player
            val id = active?.currentMediaItem?.mediaId
            if (id != historyTrackId) {
                flushHistory()
                historyTrackId = id
                listenedMs = 0L
            }
            if (active?.isPlaying == true && id != null) {
                listenedMs += 1_000L
                historyHandler.postDelayed(this, 1_000L)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        val exoPlayer = ExoPlayer.Builder(this).build()
        // Make the intended normal playback rate explicit instead of relying on a
        // potentially retained controller/session parameter.
        exoPlayer.setPlaybackParameters(PlaybackParameters(1f, 1f))
        player = exoPlayer
        activeService = this
        val listener = object : AnalyticsListener {
            override fun onAudioSessionIdChanged(eventTime: AnalyticsListener.EventTime, audioSessionId: Int) =
                attachEqualizer(audioSessionId)
        }
        analyticsListener = listener
        exoPlayer.addAnalyticsListener(listener)
        attachEqualizer(exoPlayer.audioSessionId)
        exoPlayer.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                flushHistory()
                historyTrackId = mediaItem?.mediaId
                listenedMs = 0L
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                historyHandler.removeCallbacks(historyTick)
                if (isPlaying) historyHandler.postDelayed(historyTick, 1_000L) else flushHistory()
            }
        })
        mediaSession = MediaSession.Builder(this, exoPlayer).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onTaskRemoved(rootIntent: android.content.Intent?) {
        if (player?.isPlaying != true) stopSelf()
    }

    override fun onDestroy() {
        historyHandler.removeCallbacks(historyTick)
        flushHistory()
        analyticsListener?.let { listener -> player?.removeAnalyticsListener(listener) }
        analyticsListener = null
        runCatching { equalizer?.release() }
        equalizer = null
        if (activeService === this) activeService = null
        mediaSession?.release()
        mediaSession = null
        player?.release()
        player = null
        super.onDestroy()
    }

    private fun flushHistory() {
        val id = historyTrackId
        // Avoid counting accidental taps or very short previews as listening sessions.
        if (id.isNullOrBlank() || listenedMs < 10_000L) { listenedMs = 0L; return }
        val preferences = getSharedPreferences("samyar_player", MODE_PRIVATE)
        val records = LocalDataCodec.decodeRecords(preferences.getString("play_history", "") ?: "") +
            PlayRecord(id, System.currentTimeMillis(), listenedMs)
        preferences.edit().putString("play_history", LocalDataCodec.encodeRecords(records)).apply()
        listenedMs = 0L
    }

    private fun attachEqualizer(audioSessionId: Int) {
        runCatching { equalizer?.release() }
        equalizer = if (audioSessionId > 0) runCatching { Equalizer(0, audioSessionId) }.getOrNull() else null
        applyEqualizerSettings()
    }

    private fun applyEqualizerSettings() {
        val effect = equalizer ?: return
        bandFrequencies.forEachIndexed { index, frequency -> setBand(frequency, requestedGains[index]) }
        runCatching { effect.enabled = requestedEnabled }
    }

    private fun bandFor(frequencyHz: Int): Short? {
        val effect = equalizer ?: return null
        val count = effect.numberOfBands.toInt()
        if (count <= 0) return null
        return (0 until count).minByOrNull { band ->
            kotlin.math.abs(kotlin.math.ln((effect.getCenterFreq(band.toShort()).toDouble() / 1000.0).coerceAtLeast(1.0) / frequencyHz))
        }?.toShort()
    }

    private fun setBand(frequencyHz: Int, gainDb: Float) {
        val effect = equalizer ?: return
        val band = bandFor(frequencyHz) ?: return
        val range = effect.bandLevelRange
        val level = (gainDb.coerceIn(-12f, 12f) * 100f).toInt().coerceIn(range[0].toInt(), range[1].toInt())
        runCatching { effect.setBandLevel(band, level.toShort()) }
    }

    private fun getBand(frequencyHz: Int): Float {
        val effect = equalizer ?: return 0f
        val band = bandFor(frequencyHz) ?: return 0f
        return runCatching { effect.getBandLevel(band).toFloat() / 100f }.getOrDefault(0f)
    }

    companion object {
        @Volatile private var activeService: PlaybackService? = null
        internal val bandFrequencies = intArrayOf(60, 250, 1000, 4000, 10000)
        @Volatile private var requestedEnabled = false
        private val requestedGains = FloatArray(5)

        fun supportsEqualizer(): Boolean = activeService?.equalizer != null
        fun isEqualizerEnabled(): Boolean = requestedEnabled
        fun setEqualizerEnabled(enabled: Boolean) {
            requestedEnabled = enabled
            runCatching { activeService?.equalizer?.enabled = enabled }
        }
        fun setEqualizerBand(index: Int, gainDb: Float) {
            if (index in bandFrequencies.indices) {
                requestedGains[index] = gainDb.coerceIn(-12f, 12f)
                activeService?.setBand(bandFrequencies[index], requestedGains[index])
            }
        }
        fun equalizerBandsDb(): List<Float> = bandFrequencies.mapIndexed { index, frequency ->
            activeService?.getBand(frequency) ?: requestedGains[index]
        }
    }
}
