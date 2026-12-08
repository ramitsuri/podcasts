package com.ramitsuri.podcasts.android.media

import androidx.media3.common.Player
import androidx.media3.session.MediaSession.ControllerInfo
import androidx.media3.session.SessionCommand
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MediaSessionConnectionPolicyTest {
    @Test
    fun `trusted caller receives library browse and custom commands without search`() {
        val policy =
            MediaSessionConnectionPolicy.resolve(
                isTrusted = true,
            )

        assertTrue(policy.isTrusted)
        assertEquals(
            setOf(
                SessionCommand.COMMAND_CODE_LIBRARY_GET_LIBRARY_ROOT,
                SessionCommand.COMMAND_CODE_LIBRARY_SUBSCRIBE,
                SessionCommand.COMMAND_CODE_LIBRARY_UNSUBSCRIBE,
                SessionCommand.COMMAND_CODE_LIBRARY_GET_CHILDREN,
                SessionCommand.COMMAND_CODE_LIBRARY_GET_ITEM,
            ),
            policy.libraryCommandCodes,
        )
        assertFalse(SessionCommand.COMMAND_CODE_LIBRARY_SEARCH in policy.libraryCommandCodes)
        assertFalse(SessionCommand.COMMAND_CODE_LIBRARY_GET_SEARCH_RESULT in policy.libraryCommandCodes)
        assertEquals(
            setOf(
                PodcastMediaSessionService.ACTION_REPLAY_10,
                PodcastMediaSessionService.ACTION_SKIP_30,
                PodcastMediaSessionService.ACTION_STOP_PLAYBACK,
            ),
            policy.customActions,
        )
        assertEquals(
            setOf(
                Player.COMMAND_SEEK_TO_PREVIOUS,
                Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
                Player.COMMAND_SEEK_TO_NEXT,
                Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
            ),
            policy.removedPlayerCommands,
        )
    }

    @Test
    fun `unknown caller receives empty session commands and transport-only player commands`() {
        val policy =
            MediaSessionConnectionPolicy.resolve(
                isTrusted = false,
            )

        assertFalse(policy.isTrusted)
        assertTrue(policy.libraryCommandCodes.isEmpty())
        assertTrue(policy.customActions.isEmpty())
        assertEquals(
            setOf(
                Player.COMMAND_SEEK_TO_PREVIOUS,
                Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
                Player.COMMAND_SEEK_TO_NEXT,
                Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                Player.COMMAND_SET_MEDIA_ITEM,
                Player.COMMAND_CHANGE_MEDIA_ITEMS,
            ),
            policy.removedPlayerCommands,
        )
    }

    @Test
    fun `isTrustedCaller trusts media notification controller even if package validator returns false`() {
        val validator =
            PackageValidator(
                packageLookup = EmptyPackageLookup,
                allowedCallers = emptyList(),
                selfPackageName = "com.ramitsuri.podcasts.android",
                selfUid = 1000,
                isDebug = false,
            )

        assertTrue(
            MediaSessionConnectionPolicy.isTrustedCaller(
                isMediaNotificationController = true,
                packageName = ControllerInfo.LEGACY_CONTROLLER_PACKAGE_NAME,
                uid = -1,
                packageValidator = validator,
            ),
        )
    }

    private object EmptyPackageLookup : PackageLookup {
        override fun getPackagesForUid(uid: Int): Set<String> = emptySet()

        override fun getPackageInfo(packageName: String): InstalledPackageInfo? = null

        override fun getPlatformSignaturesSha256(): Set<String> = emptySet()
    }
}
