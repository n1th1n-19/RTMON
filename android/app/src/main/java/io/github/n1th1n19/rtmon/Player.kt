package io.github.n1th1n19.rtmon

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.view.KeyEvent
import androidx.core.app.NotificationManagerCompat

/** What is playing now. [title] is null when nothing is, and [allowed] is false until the user lets RTMON look. */
data class Song(
    val title: String? = null, val artist: String? = null, val art: Bitmap? = null, val playing: Boolean = false,
    val positionMs: Long = 0L, val durationMs: Long = 0L, val allowed: Boolean = true,
) {
    /** 0 to 1. Zero for radio and other streams without an end. */
    val progress get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
}

/** The buttons on a now-playing widget. */
enum class PlayerKey(val view: Int, val code: Int) {
    PREVIOUS(R.id.media_previous, KeyEvent.KEYCODE_MEDIA_PREVIOUS),
    PLAY(R.id.media_play, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE),
    NEXT(R.id.media_next, KeyEvent.KEYCODE_MEDIA_NEXT);

    val action get() = "io.github.n1th1n19.rtmon.MEDIA_$name"
}

/** Reads and controls whichever app is playing. */
object Player {

    fun allowed(context: Context) = context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context)

    fun read(context: Context): Song {
        if (!allowed(context)) return Song(allowed = false)
        val controller = controller(context) ?: return Song()
        val about = controller.metadata?.description
        val state = controller.playbackState
        val length = controller.metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
        return Song(
            title = about?.title?.toString()?.takeIf { it.isNotBlank() },
            artist = (controller.metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: about?.subtitle?.toString())?.takeIf { it.isNotBlank() },
            art = controller.metadata?.let {
                it.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: it.getBitmap(MediaMetadata.METADATA_KEY_ART)
                    ?: it.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
            },
            playing = state.isPlaying,
            positionMs = position(state, SystemClock.elapsedRealtime()).let { if (length > 0L) it.coerceAtMost(length) else it },
            durationMs = maxOf(0L, length),
        )
    }

    /** Players report their position now and then, so the time since the last report is added. */
    fun position(state: PlaybackState?, now: Long): Long {
        if (state == null) return 0L
        val since = if (state.state == PlaybackState.STATE_PLAYING && state.lastPositionUpdateTime > 0L) now - state.lastPositionUpdateTime else 0L
        return maxOf(0L, state.position + (since * state.playbackSpeed).toLong())
    }

    /** The app that plays, or else the one used last. */
    fun controller(context: Context): MediaController? = try {
        val sessions = context.getSystemService(MediaSessionManager::class.java).getActiveSessions(listener(context))
        sessions.firstOrNull { it.playbackState.isPlaying } ?: sessions.firstOrNull { it.metadata != null }
    } catch (e: SecurityException) {
        null // Access was taken away a moment ago.
    }

    fun press(context: Context, key: PlayerKey) {
        val controls = controller(context)
        if (controls != null) controls.transportControls.run {
            when (key) {
                PlayerKey.PREVIOUS -> skipToPrevious()
                PlayerKey.NEXT -> skipToNext()
                PlayerKey.PLAY -> if (controls.playbackState.isPlaying) pause() else play()
            }
        } else context.getSystemService(AudioManager::class.java).run {
            // Like the button on a headset, which works without access and can wake the last player.
            dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, key.code))
            dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, key.code))
        }
    }

    /** Android drops the listener after an app update. This asks for it back. */
    fun reconnect(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && allowed(context)) NotificationListenerService.requestRebind(listener(context))
    }

    fun listener(context: Context) = ComponentName(context, PlayerListener::class.java)

    private val PlaybackState?.isPlaying
        get() = this?.state in listOf(PlaybackState.STATE_PLAYING, PlaybackState.STATE_BUFFERING)
}

/**
 * Redraws the now-playing widgets as soon as the song changes.
 *
 * Android only shows media sessions to apps with notification access. RTMON doesn't use the
 * notifications: this class handles none, and the manifest asks Android 12 and up not to send any.
 */
class PlayerListener : NotificationListenerService() {

    private val handler = Handler(Looper.getMainLooper())
    private val redraw = Runnable { SystemStatsWidget.refreshPlayers(this) }
    private var watched = emptyList<MediaController>()
    private val sessionsChanged = MediaSessionManager.OnActiveSessionsChangedListener { watch(it.orEmpty()) }

    private val songChanged = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = later()
        override fun onPlaybackStateChanged(state: PlaybackState?) = later()
    }

    override fun onListenerConnected() {
        val manager = getSystemService(MediaSessionManager::class.java)
        try {
            manager.removeOnActiveSessionsChangedListener(sessionsChanged)
            manager.addOnActiveSessionsChangedListener(sessionsChanged, Player.listener(this), handler)
            watch(manager.getActiveSessions(Player.listener(this)))
        } catch (e: SecurityException) {
            // Access was taken away while connecting.
        }
    }

    override fun onListenerDisconnected() = stop()

    override fun onDestroy() {
        stop()
        super.onDestroy()
    }

    private fun stop() {
        getSystemService(MediaSessionManager::class.java).removeOnActiveSessionsChangedListener(sessionsChanged)
        watch(emptyList())
    }

    private fun watch(sessions: List<MediaController>) {
        watched.forEach { it.unregisterCallback(songChanged) }
        watched = sessions
        watched.forEach { it.registerCallback(songChanged, handler) }
        later()
    }

    /** A new song causes several changes at once, so wait for the last. */
    private fun later() {
        handler.removeCallbacks(redraw)
        handler.postDelayed(redraw, 150)
    }
}
