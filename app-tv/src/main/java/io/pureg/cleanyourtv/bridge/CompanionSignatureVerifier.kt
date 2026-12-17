package io.pureg.cleanyourtv.bridge

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.PermissionInfo
import android.os.Build
import androidx.core.content.pm.PermissionInfoCompat
import io.pureg.cleanyourtv.BuildConfig
import java.security.MessageDigest
import java.util.Locale

/**
 * Verificação criptográfica SHA-256 mútua para garantir que apenas a PureG Launcher oficial
 * (assinada com o mesmo certificado) consegue vincular e invocar o serviço ADB da CleanYourTV.
 */
object CompanionSignatureVerifier {

    sealed interface TrustResult {
        data class Trusted(val matchedFingerprint: String) : TrustResult
        data object RejectedUntrustedCompanion : TrustResult
        data object RejectedMissingSignaturePermission : TrustResult
        data object RejectedSignatureMismatch : TrustResult
    }

    fun computeSha256Fingerprint(certBytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(certBytes)
        return digest.joinToString(":") { byte ->
            String.format(Locale.US, "%02X", byte.toInt() and 0xFF)
        }
    }

    fun normalizeFingerprint(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val hex = raw.trim()
            .replace(":", "")
            .replace(" ", "")
            .uppercase(Locale.US)
        if (hex.length != 64 || !hex.all { it in '0'..'9' || it in 'A'..'F' }) {
            return null
        }
        return hex.chunked(2).joinToString(":")
    }

    fun verifyMutualTrust(
        selfFingerprints: Set<String>,
        peerFingerprints: Set<String>,
        pinnedOfficialFingerprint: String?,
        requiresSignaturePermission: Boolean,
        permissionMatchesContract: Boolean,
    ): TrustResult {
        if (!requiresSignaturePermission || !permissionMatchesContract) {
            return TrustResult.RejectedMissingSignaturePermission
        }
        val normalizedSelf = selfFingerprints.mapNotNull(::normalizeFingerprint).toSet()
        val normalizedPeer = peerFingerprints.mapNotNull(::normalizeFingerprint).toSet()
        if (normalizedSelf.isEmpty() || normalizedPeer.isEmpty()) {
            return TrustResult.RejectedSignatureMismatch
        }
        val normalizedPin = normalizeFingerprint(pinnedOfficialFingerprint)
        if (normalizedPin != null) {
            if (normalizedPin !in normalizedSelf) {
                return TrustResult.RejectedUntrustedCompanion
            }
            if (normalizedPin !in normalizedPeer) {
                return TrustResult.RejectedSignatureMismatch
            }
            return TrustResult.Trusted(normalizedPin)
        }
        val matched = normalizedSelf.intersect(normalizedPeer).firstOrNull()
            ?: return TrustResult.RejectedSignatureMismatch
        return TrustResult.Trusted(matched)
    }

    fun verifyCallerPackage(context: Context, callerPackage: String): TrustResult {
        val pm = context.packageManager
        val selfPkg = context.packageName
        val selfPrints = readPackageSha256Fingerprints(pm, selfPkg)
        val callerPrints = readPackageSha256Fingerprints(pm, callerPackage)
        val systemMatch = pm.checkSignatures(selfPkg, callerPackage) == PackageManager.SIGNATURE_MATCH
        val permMatch = isContractPermissionSignatureProtected(pm)
        return verifyMutualTrust(
            selfFingerprints = selfPrints,
            peerFingerprints = callerPrints,
            pinnedOfficialFingerprint = BuildConfig.OFFICIAL_COMPANION_CERT_SHA256,
            requiresSignaturePermission = systemMatch,
            permissionMatchesContract = permMatch,
        )
    }

    fun readPackageSha256Fingerprints(pm: PackageManager, packageName: String): Set<String> {
        val info: PackageInfo = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pm.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(packageName, PackageManager.GET_SIGNATURES)
            }
        }.getOrNull() ?: return emptySet()

        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = info.signingInfo ?: return emptySet()
            if (signingInfo.hasMultipleSigners()) {
                signingInfo.apkContentsSigners
            } else {
                signingInfo.signingCertificateHistory
            }
        } else {
            @Suppress("DEPRECATION")
            info.signatures
        } ?: return emptySet()

        return signatures.map { computeSha256Fingerprint(it.toByteArray()) }.toSet()
    }

    private fun isContractPermissionSignatureProtected(pm: PackageManager): Boolean {
        val permInfo = runCatching {
            pm.getPermissionInfo(CleanYourTvBridgeContract.PERMISSION_BRIDGE_SERVICE, 0)
        }.getOrNull() ?: return false
        return PermissionInfoCompat.getProtection(permInfo) == PermissionInfo.PROTECTION_SIGNATURE
    }
}
