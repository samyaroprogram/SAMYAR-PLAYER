package com.samyar.player

import android.Manifest
import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import java.util.concurrent.Executor

actual fun createMusicPlatform(context: Any?): MusicPlatform =
    AndroidMusicPlatform(requireNotNull(context as? Context) { "Android Context is required" })

private class AndroidMusicPlatform(private val context: Context) : MusicPlatform {
    @Volatile private var library: List<MusicTrack> = emptyList()
    @Volatile private var queue: List<MusicTrack> = emptyList()
    @Volatile private var selected: MusicTrack? = null
    @Volatile private var controller: MediaController? = null
    private val sessionToken = SessionToken(context, ComponentName(context, PlaybackService::class.java))
    private val controllerFuture: ListenableFuture<MediaController> = MediaController.Builder(context, sessionToken).buildAsync()

    init {
        controllerFuture.addListener({
            runCatching {
                controller = controllerFuture.get()
                selected?.let { pending -> play(pending) {} }
            }
        }, Executor { it.run() })
    }

    override fun scanLibrary(onResult: (List<MusicTrack>) -> Unit, onError: (String) -> Unit) {
        val permission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
            else Manifest.permission.READ_EXTERNAL_STORAGE
        if (context.checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) {
            (context as? Activity)?.requestPermissions(arrayOf(permission), REQUEST_AUDIO_PERMISSION)
            onError("برای دسترسی به آهنگ‌های دستگاه، مجوز موسیقی را تأیید کن و دوباره اسکن را بزن.")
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
                context.contentResolver.query(
                    collection, projection, "${MediaStore.Audio.Media.IS_MUSIC} != 0", null,
                    "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"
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
                queue = found
                onResult(found)
            } catch (e: Exception) {
                onError(e.message ?: "اسکن کتابخانه موسیقی ناموفق بود")
            }
        }, "samyar-media-store-scan").apply { isDaemon = true; start() }
    }

    override fun chooseMusicFolder(onResult: (List<MusicTrack>) -> Unit, onError: (String) -> Unit) =
        scanLibrary(onResult, onError)

    override fun play(track: MusicTrack, onError: (String) -> Unit) {
        selected = track
        if (library.any { it.id == track.id }) queue = library
        val active = controller ?: return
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
    }

    override fun togglePlayback() {
        controller?.let { if (it.isPlaying) it.pause() else it.play() }
    }

    override fun next() { controller?.seekToNextMediaItem() }
    override fun previous() { controller?.seekToPreviousMediaItem() }
    override fun seekTo(positionMs: Long) { controller?.seekTo(positionMs) }

    override fun currentTrack(): MusicTrack? {
        val active = controller ?: return selected
        val id = active.currentMediaItem?.mediaId
        return queue.firstOrNull { it.id == id } ?: selected
    }

    override fun isPlaying(): Boolean = controller?.isPlaying == true
    override fun positionMs(): Long = controller?.currentPosition?.coerceAtLeast(0L) ?: 0L
    override fun durationMs(): Long = controller?.duration?.takeIf { it > 0L } ?: currentTrack()?.durationMs ?: 0L

    override fun release() {
        controller?.release()
        controller = null
        controllerFuture.cancel(false)
    }

    companion object { private const val REQUEST_AUDIO_PERMISSION = 8123 }
}
