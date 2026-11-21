package com.fieldnote.music.player

import android.app.PendingIntent
import android.content.Intent
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.*
import com.fieldnote.music.FieldnoteApp
import com.fieldnote.music.MainActivity
import com.fieldnote.music.R
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture

class PlaybackService : MediaSessionService() {
    private var mediaSession: MediaSession? = null

    companion object {
        const val CMD_LOOP_MODE = "com.fieldnote.music.CMD_LOOP_MODE"
        const val CMD_FF15 = "com.fieldnote.music.CMD_FF15"
        const val EXTRA_OPEN_PLAYER = "open_player"
    }

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val exoPlayer = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(DefaultDataSource.Factory(this, HeaderRegistry.factory())))
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()

        // 代理上一首/下一首指令给 PlayerController，让下拉栏/锁屏/蓝牙耳机都能切歌
        val forwardingPlayer = object : ForwardingPlayer(exoPlayer) {
            override fun getAvailableCommands(): Player.Commands {
                return super.getAvailableCommands().buildUpon()
                    .add(Player.COMMAND_SEEK_TO_NEXT)
                    .add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                    .add(Player.COMMAND_SEEK_TO_PREVIOUS)
                    .add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                    .build()
            }

            override fun isCommandAvailable(command: Int): Boolean {
                return when (command) {
                    Player.COMMAND_SEEK_TO_NEXT,
                    Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                    Player.COMMAND_SEEK_TO_PREVIOUS,
                    Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM -> true
                    else -> super.isCommandAvailable(command)
                }
            }

            override fun seekToNext() {
                (application as? FieldnoteApp)?.playerController?.playNext()
            }

            override fun seekToNextMediaItem() {
                (application as? FieldnoteApp)?.playerController?.playNext()
            }

            override fun seekToPrevious() {
                (application as? FieldnoteApp)?.playerController?.playPrevious()
            }

            override fun seekToPreviousMediaItem() {
                (application as? FieldnoteApp)?.playerController?.playPrevious()
            }
        }

        val loopCommand = SessionCommand(CMD_LOOP_MODE, Bundle.EMPTY)
        val ff15Command = SessionCommand(CMD_FF15, Bundle.EMPTY)

        val customButtons = listOf(
            CommandButton.Builder()
                .setDisplayName("循环模式")
                .setIconResId(R.drawable.ic_media_loop)
                .setSessionCommand(loopCommand)
                .build(),
            CommandButton.Builder()
                .setDisplayName("+15s")
                .setIconResId(R.drawable.ic_media_ff15)
                .setSessionCommand(ff15Command)
                .build()
        )

        val openPlayerIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_PLAYER, true)
        }
        val sessionActivityPi = PendingIntent.getActivity(
            this,
            301,
            openPlayerIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val callback = object : MediaSession.Callback {
            override fun onConnect(
                session: MediaSession,
                controller: MediaSession.ControllerInfo
            ): MediaSession.ConnectionResult {
                val sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                    .add(loopCommand)
                    .add(ff15Command)
                    .build()
                return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                    .setAvailableSessionCommands(sessionCommands)
                    .setCustomLayout(customButtons)
                    .build()
            }

            override fun onCustomCommand(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
                customCommand: SessionCommand,
                args: Bundle
            ): ListenableFuture<SessionResult> {
                val pc = (application as? FieldnoteApp)?.playerController
                when (customCommand.customAction) {
                    CMD_LOOP_MODE -> pc?.cycleLoopMode()
                    CMD_FF15 -> pc?.fastForward15s()
                }
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
        }

        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this).build().apply {
                setSmallIcon(R.drawable.ic_stat_fieldnote)
            }
        )

        mediaSession = MediaSession.Builder(this, forwardingPlayer)
            .setSessionActivity(sessionActivityPi)
            .setCallback(callback)
            .setCustomLayout(customButtons)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onDestroy() {
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        super.onDestroy()
    }
}
