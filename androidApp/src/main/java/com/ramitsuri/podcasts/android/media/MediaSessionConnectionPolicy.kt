package com.ramitsuri.podcasts.android.media

import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSession.ConnectionResult
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionCommands

internal data class ConnectionPolicy(
    val isTrusted: Boolean,
    val libraryCommandCodes: Set<Int>,
    val customActions: Set<String>,
    val removedPlayerCommands: Set<Int>,
)

internal object MediaSessionConnectionPolicy {
    private val TRUSTED_LIBRARY_COMMANDS =
        setOf(
            SessionCommand.COMMAND_CODE_LIBRARY_GET_LIBRARY_ROOT,
            SessionCommand.COMMAND_CODE_LIBRARY_SUBSCRIBE,
            SessionCommand.COMMAND_CODE_LIBRARY_UNSUBSCRIBE,
            SessionCommand.COMMAND_CODE_LIBRARY_GET_CHILDREN,
            SessionCommand.COMMAND_CODE_LIBRARY_GET_ITEM,
        )

    private val TRUSTED_CUSTOM_ACTIONS =
        setOf(
            PodcastMediaSessionService.ACTION_REPLAY_10,
            PodcastMediaSessionService.ACTION_SKIP_30,
            PodcastMediaSessionService.ACTION_STOP_PLAYBACK,
        )

    private val ALWAYS_REMOVED_PLAYER_COMMANDS =
        setOf(
            Player.COMMAND_SEEK_TO_PREVIOUS,
            Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
            Player.COMMAND_SEEK_TO_NEXT,
            Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
        )

    private val UNKNOWN_CALLER_REMOVED_PLAYER_COMMANDS =
        ALWAYS_REMOVED_PLAYER_COMMANDS +
            setOf(
                Player.COMMAND_SET_MEDIA_ITEM,
                Player.COMMAND_CHANGE_MEDIA_ITEMS,
            )

    fun isTrustedCaller(
        isMediaNotificationController: Boolean,
        packageName: String,
        uid: Int,
        packageValidator: PackageValidator,
    ): Boolean = isMediaNotificationController || packageValidator.isKnownCaller(packageName, uid)

    fun resolve(isTrusted: Boolean): ConnectionPolicy =
        if (isTrusted) {
            ConnectionPolicy(
                isTrusted = true,
                libraryCommandCodes = TRUSTED_LIBRARY_COMMANDS,
                customActions = TRUSTED_CUSTOM_ACTIONS,
                removedPlayerCommands = ALWAYS_REMOVED_PLAYER_COMMANDS,
            )
        } else {
            ConnectionPolicy(
                isTrusted = false,
                libraryCommandCodes = emptySet(),
                customActions = emptySet(),
                removedPlayerCommands = UNKNOWN_CALLER_REMOVED_PLAYER_COMMANDS,
            )
        }

    @OptIn(UnstableApi::class)
    fun ConnectionPolicy.toConnectionResult(session: MediaSession): ConnectionResult {
        val sessionCommands =
            if (libraryCommandCodes.isEmpty() && customActions.isEmpty()) {
                SessionCommands.EMPTY
            } else {
                SessionCommands.Builder().apply {
                    libraryCommandCodes.forEach { code -> add(SessionCommand(code)) }
                    customActions.forEach { action -> add(SessionCommand(action, Bundle.EMPTY)) }
                }.build()
            }
        val playerCommands =
            ConnectionResult.DEFAULT_PLAYER_COMMANDS.buildUpon().apply {
                removedPlayerCommands.forEach { command -> remove(command) }
            }.build()
        return ConnectionResult.AcceptedResultBuilder(session)
            .setAvailableSessionCommands(sessionCommands)
            .setAvailablePlayerCommands(playerCommands)
            .build()
    }
}
