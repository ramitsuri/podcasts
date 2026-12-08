package com.ramitsuri.podcasts.android.media

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.content.res.XmlResourceParser
import android.os.Build
import android.os.Process
import com.ramitsuri.podcasts.android.R
import org.xmlpull.v1.XmlPullParser
import java.security.MessageDigest

internal data class AllowedCallerCertificate(
    val packageName: String,
    val signatureSha256: String,
    val release: Boolean,
)

internal data class InstalledPackageInfo(
    val packageName: String,
    val signaturesSha256: Set<String>,
    val isDebuggable: Boolean,
)

internal interface PackageLookup {
    fun getPackagesForUid(uid: Int): Set<String>

    fun getPackageInfo(packageName: String): InstalledPackageInfo?

    fun getPlatformSignaturesSha256(): Set<String>
}

internal class PackageValidator(
    private val packageLookup: PackageLookup,
    allowedCallers: List<AllowedCallerCertificate>,
    private val selfPackageName: String,
    private val selfUid: Int,
    private val isDebug: Boolean,
) {
    private val allowedByPackage: Map<String, List<AllowedCallerCertificate>> =
        allowedCallers.groupBy { it.packageName }

    constructor(context: Context, isDebug: Boolean) : this(
        packageLookup = AndroidPackageLookup(context.packageManager),
        allowedCallers = parseAllowedCallers(context.resources.getXml(R.xml.allowed_media_browser_callers)),
        selfPackageName = context.packageName,
        selfUid = Process.myUid(),
        isDebug = isDebug,
    )

    fun isKnownCaller(
        packageName: String,
        uid: Int,
    ): Boolean =
        when {
            packageName.isBlank() -> false
            packageName == selfPackageName -> isValidSelfCaller(uid)
            // Legacy MediaControllerCompat on API 26-27 passes UNKNOWN_UID (-1), so skip UID check there
            uid >= 0 && packageName !in packageLookup.getPackagesForUid(uid) -> false
            else -> {
                val packageInfo = packageLookup.getPackageInfo(packageName)
                packageInfo != null &&
                    (
                        matchesPlatformSignature(packageInfo) ||
                            matchesAllowlist(packageInfo) ||
                            isAllowedDebugCaller(packageInfo)
                    )
            }
        }

    private fun isValidSelfCaller(uid: Int): Boolean =
        if (uid >= 0) {
            uid == selfUid
        } else {
            packageLookup.getPackageInfo(selfPackageName)?.signaturesSha256?.isNotEmpty() == true
        }

    private fun matchesPlatformSignature(packageInfo: InstalledPackageInfo): Boolean {
        val platformSignatures = packageLookup.getPlatformSignaturesSha256()
        return packageInfo.signaturesSha256.any { it in platformSignatures }
    }

    private fun matchesAllowlist(packageInfo: InstalledPackageInfo): Boolean {
        val entries = allowedByPackage[packageInfo.packageName] ?: return false
        return entries.any { entry ->
            (entry.release || isDebug) && entry.signatureSha256 in packageInfo.signaturesSha256
        }
    }

    private fun isAllowedDebugCaller(packageInfo: InstalledPackageInfo): Boolean {
        if (!isDebug) {
            return false
        }
        return packageInfo.packageName in DEBUG_TOOL_PACKAGES || packageInfo.isDebuggable
    }

    companion object {
        private val DEBUG_TOOL_PACKAGES =
            setOf(
                "com.example.android.mediacontrollertest",
                "com.google.android.autosimulator",
                "com.google.android.mediasimulator",
            )

        private fun parseAllowedCallers(parser: XmlResourceParser): List<AllowedCallerCertificate> {
            val callers = mutableListOf<AllowedCallerCertificate>()
            parser.use { xml ->
                var currentPackage: String? = null
                var eventType = xml.eventType
                while (eventType != XmlPullParser.END_DOCUMENT) {
                    currentPackage = handleXmlEvent(xml, eventType, currentPackage, callers)
                    eventType = xml.next()
                }
            }
            return callers
        }

        private fun handleXmlEvent(
            xml: XmlResourceParser,
            eventType: Int,
            currentPackage: String?,
            callers: MutableList<AllowedCallerCertificate>,
        ): String? =
            when {
                eventType == XmlPullParser.START_TAG && xml.name == TAG_CALLER ->
                    xml.getAttributeValue(null, ATTR_PACKAGE)

                eventType == XmlPullParser.START_TAG && xml.name == TAG_SIGNATURE -> {
                    readSignatureCertificate(xml, currentPackage)?.let(callers::add)
                    currentPackage
                }

                eventType == XmlPullParser.END_TAG && xml.name == TAG_CALLER -> null

                else -> currentPackage
            }

        private fun readSignatureCertificate(
            xml: XmlResourceParser,
            currentPackage: String?,
        ): AllowedCallerCertificate? {
            val pkg = currentPackage?.takeIf { it.isNotBlank() } ?: return null
            val release = xml.getAttributeBooleanValue(null, ATTR_RELEASE, true)
            val digest = xml.nextText().trim().lowercase()
            return digest.takeIf { it.isNotBlank() }?.let {
                AllowedCallerCertificate(
                    packageName = pkg,
                    signatureSha256 = it,
                    release = release,
                )
            }
        }

        private const val TAG_CALLER = "caller"
        private const val TAG_SIGNATURE = "signature"
        private const val ATTR_PACKAGE = "package"
        private const val ATTR_RELEASE = "release"
    }
}

private class AndroidPackageLookup(
    private val packageManager: PackageManager,
) : PackageLookup {
    private val platformSignatures: Set<String> by lazy {
        getPackageInfo(PLATFORM_PACKAGE_NAME)?.signaturesSha256.orEmpty()
    }

    override fun getPackagesForUid(uid: Int): Set<String> =
        packageManager.getPackagesForUid(uid)?.toSet().orEmpty()

    override fun getPackageInfo(packageName: String): InstalledPackageInfo? {
        val packageInfo =
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    packageManager.getPackageInfo(
                        packageName,
                        PackageManager.GET_SIGNING_CERTIFICATES,
                    )
                } else {
                    @Suppress("DEPRECATION")
                    packageManager.getPackageInfo(
                        packageName,
                        PackageManager.GET_SIGNATURES,
                    )
                }
            } catch (_: PackageManager.NameNotFoundException) {
                return null
            }
        val signatures = extractSignaturesSha256(packageInfo)
        val isDebuggable = ((packageInfo.applicationInfo?.flags ?: 0) and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        return InstalledPackageInfo(
            packageName = packageName,
            signaturesSha256 = signatures,
            isDebuggable = isDebuggable,
        )
    }

    override fun getPlatformSignaturesSha256(): Set<String> = platformSignatures

    private fun extractSignaturesSha256(packageInfo: PackageInfo): Set<String> {
        val rawSignatures: Array<out Signature> =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val signingInfo = packageInfo.signingInfo ?: return emptySet()
                if (signingInfo.hasMultipleSigners()) {
                    signingInfo.apkContentsSigners.orEmpty()
                } else {
                    signingInfo.signingCertificateHistory ?: signingInfo.apkContentsSigners.orEmpty()
                }
            } else {
                @Suppress("DEPRECATION")
                packageInfo.signatures.orEmpty()
            }
        return rawSignatures.mapTo(mutableSetOf()) { signature ->
            sha256Hex(signature.toByteArray())
        }
    }

    private fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString(separator = "") { byte -> "%02x".format(byte) }
    }

    companion object {
        private const val PLATFORM_PACKAGE_NAME = "android"
    }
}
