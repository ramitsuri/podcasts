package com.ramitsuri.podcasts.android.media

import androidx.media3.session.MediaSession.ControllerInfo
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PackageValidatorTest {
    @Test
    fun `trusts self package derived from runtime package name and uid`() {
        val validator =
            createValidator(
                lookup =
                    fakeLookup(
                        packagesByUid = mapOf(SELF_UID to setOf(DEBUG_SELF_PACKAGE)),
                        installedPackages =
                            mapOf(
                                DEBUG_SELF_PACKAGE to
                                    InstalledPackageInfo(
                                        packageName = DEBUG_SELF_PACKAGE,
                                        signaturesSha256 = setOf(SELF_CERT),
                                        isDebuggable = true,
                                    ),
                            ),
                    ),
                selfPackageName = DEBUG_SELF_PACKAGE,
                selfUid = SELF_UID,
                isDebug = false,
            )

        assertTrue(validator.isKnownCaller(DEBUG_SELF_PACKAGE, SELF_UID))
        assertFalse(validator.isKnownCaller(RELEASE_SELF_PACKAGE, SELF_UID))
    }

    @Test
    fun `trusts self package with UNKNOWN_UID when signing certificate matches`() {
        val validator =
            createValidator(
                lookup =
                    fakeLookup(
                        installedPackages =
                            mapOf(
                                RELEASE_SELF_PACKAGE to
                                    InstalledPackageInfo(
                                        packageName = RELEASE_SELF_PACKAGE,
                                        signaturesSha256 = setOf(SELF_CERT),
                                        isDebuggable = false,
                                    ),
                            ),
                    ),
                selfPackageName = RELEASE_SELF_PACKAGE,
                selfUid = SELF_UID,
                isDebug = false,
            )

        assertTrue(validator.isKnownCaller(RELEASE_SELF_PACKAGE, UNKNOWN_UID))
    }

    @Test
    fun `trusts caller signed with platform signature`() {
        val validator =
            createValidator(
                lookup =
                    fakeLookup(
                        platformSignatures = setOf(PLATFORM_CERT),
                        packagesByUid = mapOf(SYSTEM_UI_UID to setOf(OEM_SYSTEM_UI_PACKAGE)),
                        installedPackages =
                            mapOf(
                                OEM_SYSTEM_UI_PACKAGE to
                                    InstalledPackageInfo(
                                        packageName = OEM_SYSTEM_UI_PACKAGE,
                                        signaturesSha256 = setOf(PLATFORM_CERT),
                                        isDebuggable = false,
                                    ),
                            ),
                    ),
                isDebug = false,
            )

        assertTrue(validator.isKnownCaller(OEM_SYSTEM_UI_PACKAGE, SYSTEM_UI_UID))
    }

    @Test
    fun `trusts allowlisted caller with release certificate in release and debug builds`() {
        val allowed =
            listOf(
                AllowedCallerCertificate(
                    packageName = GEARHEAD_PACKAGE,
                    signatureSha256 = GEARHEAD_RELEASE_CERT,
                    release = true,
                ),
            )
        val lookup =
            fakeLookup(
                packagesByUid = mapOf(GEARHEAD_UID to setOf(GEARHEAD_PACKAGE)),
                installedPackages =
                    mapOf(
                        GEARHEAD_PACKAGE to
                            InstalledPackageInfo(
                                packageName = GEARHEAD_PACKAGE,
                                signaturesSha256 = setOf(GEARHEAD_RELEASE_CERT),
                                isDebuggable = false,
                            ),
                    ),
            )

        val releaseValidator =
            createValidator(
                lookup = lookup,
                allowedCallers = allowed,
                isDebug = false,
            )
        assertTrue(releaseValidator.isKnownCaller(GEARHEAD_PACKAGE, GEARHEAD_UID))
    }

    @Test
    fun `rejects release-false allowlist certificate in release build but trusts in debug build`() {
        val allowed =
            listOf(
                AllowedCallerCertificate(
                    packageName = GEARHEAD_PACKAGE,
                    signatureSha256 = GEARHEAD_DEBUG_CERT,
                    release = false,
                ),
            )
        val lookup =
            fakeLookup(
                packagesByUid = mapOf(GEARHEAD_UID to setOf(GEARHEAD_PACKAGE)),
                installedPackages =
                    mapOf(
                        GEARHEAD_PACKAGE to
                            InstalledPackageInfo(
                                packageName = GEARHEAD_PACKAGE,
                                signaturesSha256 = setOf(GEARHEAD_DEBUG_CERT),
                                isDebuggable = false,
                            ),
                    ),
            )

        val releaseValidator =
            createValidator(
                lookup = lookup,
                allowedCallers = allowed,
                isDebug = false,
            )
        val debugValidator =
            createValidator(
                lookup = lookup,
                allowedCallers = allowed,
                isDebug = true,
            )

        assertFalse(releaseValidator.isKnownCaller(GEARHEAD_PACKAGE, GEARHEAD_UID))
        assertTrue(debugValidator.isKnownCaller(GEARHEAD_PACKAGE, GEARHEAD_UID))
    }

    @Test
    fun `validates API 26-27 UNKNOWN_UID caller by signing certificate`() {
        val validator =
            createValidator(
                lookup =
                    fakeLookup(
                        installedPackages =
                            mapOf(
                                GEARHEAD_PACKAGE to
                                    InstalledPackageInfo(
                                        packageName = GEARHEAD_PACKAGE,
                                        signaturesSha256 = setOf(GEARHEAD_RELEASE_CERT),
                                        isDebuggable = false,
                                    ),
                                SPOOFED_PACKAGE to
                                    InstalledPackageInfo(
                                        packageName = SPOOFED_PACKAGE,
                                        signaturesSha256 = setOf(OTHER_CERT),
                                        isDebuggable = false,
                                    ),
                            ),
                    ),
                allowedCallers =
                    listOf(
                        AllowedCallerCertificate(
                            packageName = GEARHEAD_PACKAGE,
                            signatureSha256 = GEARHEAD_RELEASE_CERT,
                            release = true,
                        ),
                    ),
                isDebug = false,
            )

        assertTrue(validator.isKnownCaller(GEARHEAD_PACKAGE, UNKNOWN_UID))
        assertFalse(validator.isKnownCaller(SPOOFED_PACKAGE, UNKNOWN_UID))
    }

    @Test
    fun `rejects caller when positive uid does not own claimed package name`() {
        val validator =
            createValidator(
                lookup =
                    fakeLookup(
                        packagesByUid = mapOf(OTHER_UID to setOf(SPOOFED_PACKAGE)),
                        installedPackages =
                            mapOf(
                                GEARHEAD_PACKAGE to
                                    InstalledPackageInfo(
                                        packageName = GEARHEAD_PACKAGE,
                                        signaturesSha256 = setOf(GEARHEAD_RELEASE_CERT),
                                        isDebuggable = false,
                                    ),
                            ),
                    ),
                allowedCallers =
                    listOf(
                        AllowedCallerCertificate(
                            packageName = GEARHEAD_PACKAGE,
                            signatureSha256 = GEARHEAD_RELEASE_CERT,
                            release = true,
                        ),
                    ),
                isDebug = true,
            )

        assertFalse(validator.isKnownCaller(GEARHEAD_PACKAGE, OTHER_UID))
    }

    @Test
    fun `trusts debug tools only in debug builds`() {
        val lookup =
            fakeLookup(
                packagesByUid = mapOf(OTHER_UID to setOf(MEDIA_CONTROLLER_TEST_PACKAGE, DEBUGGABLE_TOOL_PACKAGE)),
                installedPackages =
                    mapOf(
                        MEDIA_CONTROLLER_TEST_PACKAGE to
                            InstalledPackageInfo(
                                packageName = MEDIA_CONTROLLER_TEST_PACKAGE,
                                signaturesSha256 = setOf(OTHER_CERT),
                                isDebuggable = false,
                            ),
                        DEBUGGABLE_TOOL_PACKAGE to
                            InstalledPackageInfo(
                                packageName = DEBUGGABLE_TOOL_PACKAGE,
                                signaturesSha256 = setOf(OTHER_CERT),
                                isDebuggable = true,
                            ),
                    ),
            )

        val releaseValidator = createValidator(lookup = lookup, isDebug = false)
        val debugValidator = createValidator(lookup = lookup, isDebug = true)

        assertFalse(releaseValidator.isKnownCaller(MEDIA_CONTROLLER_TEST_PACKAGE, OTHER_UID))
        assertFalse(releaseValidator.isKnownCaller(DEBUGGABLE_TOOL_PACKAGE, OTHER_UID))
        assertTrue(debugValidator.isKnownCaller(MEDIA_CONTROLLER_TEST_PACKAGE, OTHER_UID))
        assertTrue(debugValidator.isKnownCaller(DEBUGGABLE_TOOL_PACKAGE, OTHER_UID))
    }

    @Test
    fun `rejects unknown non-debuggable caller even in debug build`() {
        val debugValidator =
            createValidator(
                lookup =
                    fakeLookup(
                        packagesByUid = mapOf(OTHER_UID to setOf(SPOOFED_PACKAGE)),
                        installedPackages =
                            mapOf(
                                SPOOFED_PACKAGE to
                                    InstalledPackageInfo(
                                        packageName = SPOOFED_PACKAGE,
                                        signaturesSha256 = setOf(OTHER_CERT),
                                        isDebuggable = false,
                                    ),
                            ),
                    ),
                isDebug = true,
            )

        assertFalse(debugValidator.isKnownCaller(SPOOFED_PACKAGE, OTHER_UID))
        assertFalse(debugValidator.isKnownCaller(ControllerInfo.LEGACY_CONTROLLER_PACKAGE_NAME, UNKNOWN_UID))
    }

    private fun fakeLookup(
        platformSignatures: Set<String> = emptySet(),
        packagesByUid: Map<Int, Set<String>> = emptyMap(),
        installedPackages: Map<String, InstalledPackageInfo> = emptyMap(),
    ): PackageLookup =
        object : PackageLookup {
            override fun getPackagesForUid(uid: Int): Set<String> = packagesByUid[uid].orEmpty()

            override fun getPackageInfo(packageName: String): InstalledPackageInfo? = installedPackages[packageName]

            override fun getPlatformSignaturesSha256(): Set<String> = platformSignatures
        }

    private fun createValidator(
        lookup: PackageLookup,
        allowedCallers: List<AllowedCallerCertificate> = emptyList(),
        selfPackageName: String = RELEASE_SELF_PACKAGE,
        selfUid: Int = SELF_UID,
        isDebug: Boolean = false,
    ): PackageValidator =
        PackageValidator(
            packageLookup = lookup,
            allowedCallers = allowedCallers,
            selfPackageName = selfPackageName,
            selfUid = selfUid,
            isDebug = isDebug,
        )

    companion object {
        private const val RELEASE_SELF_PACKAGE = "com.ramitsuri.podcasts.android"
        private const val DEBUG_SELF_PACKAGE = "com.ramitsuri.podcasts.android.debug"
        private const val GEARHEAD_PACKAGE = "com.google.android.projection.gearhead"
        private const val OEM_SYSTEM_UI_PACKAGE = "com.oem.systemui"
        private const val MEDIA_CONTROLLER_TEST_PACKAGE = "com.example.android.mediacontrollertest"
        private const val DEBUGGABLE_TOOL_PACKAGE = "com.example.debugtool"
        private const val SPOOFED_PACKAGE = "com.evil.scraper"

        private const val SELF_UID = 10100
        private const val SYSTEM_UI_UID = 1000
        private const val GEARHEAD_UID = 10200
        private const val OTHER_UID = 10300
        private const val UNKNOWN_UID = -1

        private const val SELF_CERT = "self_cert_sha256"
        private const val PLATFORM_CERT = "platform_cert_sha256"
        private const val GEARHEAD_RELEASE_CERT = "gearhead_release_sha256"
        private const val GEARHEAD_DEBUG_CERT = "gearhead_debug_sha256"
        private const val OTHER_CERT = "other_cert_sha256"
    }
}
