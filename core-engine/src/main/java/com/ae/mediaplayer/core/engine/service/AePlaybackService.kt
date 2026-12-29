package com.ae.mediaplayer.core.engine.service

import android.app.PendingIntent
import android.content.Intent
import android.os.Bundle
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.ae.mediaplayer.core.engine.DeckEngine
import com.ae.mediaplayer.core.engine.model.DeckId
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Foreground MediaSessionService keeping audio/video playback alive across:
 * - Screen lock
 * - Home screen / app switch
 * - Notification & lock-screen controls
 * - AELauncherClean Dynamic Island (reads active MediaSession automatically)
 * - Bluetooth / headset / Android TV remote media keys
 *
 * Tapping the notification or Dynamic Island launches MainActivity with SINGLE_TOP + REORDER_TO_FRONT
 * so playback continues seamlessly without pausing or recreating.
 */
@UnstableApi
@AndroidEntryPoint
class AePlaybackService : MediaSessionService() {

    @Inject
    lateinit var deckEngine: DeckEngine

    private var mediaSession: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val player = deckEngine.getOrCreatePlayer(DeckId.DECK_1)

        val returnIntent = Intent().apply {
            setClassName(packageName, "com.ae.mediaplayer.MainActivity")
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_NEW_TASK
            putExtra(EXTRA_OPEN_PLAYER, true)
        }
        val sessionActivity = PendingIntent.getActivity(
            this,
            1001,
            returnIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val toggleAudioOnlyButton = CommandButton.Builder()
            .setDisplayName("Audio/Video")
            .setIconResId(android.R.drawable.ic_lock_silent_mode_off)
            .setSessionCommand(SessionCommand(ACTION_TOGGLE_AUDIO_ONLY, Bundle.EMPTY))
            .build()

        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(sessionActivity)
            .setCustomLayout(listOf(toggleAudioOnlyButton))
            .setCallback(AeSessionCallback())
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        mediaSession?.run {
            release()
            mediaSession = null
        }
        super.onDestroy()
    }

    private inner class AeSessionCallback : MediaSession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo
        ): MediaSession.ConnectionResult {
            val sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                .add(SessionCommand(ACTION_TOGGLE_AUDIO_ONLY, Bundle.EMPTY))
                .build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(sessionCommands)
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle
        ): ListenableFuture<SessionResult> {
            if (customCommand.customAction == ACTION_TOGGLE_AUDIO_ONLY) {
                deckEngine.toggleAudioOnlyMode(DeckId.DECK_1)
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
            return super.onCustomCommand(session, controller, customCommand, args)
        }
    }

    companion object {
        const val ACTION_TOGGLE_AUDIO_ONLY = "com.ae.mediaplayer.ACTION_TOGGLE_AUDIO_ONLY"
        const val EXTRA_OPEN_PLAYER = "extra_open_player"
    }
}
