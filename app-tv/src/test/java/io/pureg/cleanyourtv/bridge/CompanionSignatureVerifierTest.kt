package io.pureg.cleanyourtv.bridge

import io.pureg.cleanyourtv.adb.AdbCommandWhitelist
import io.pureg.cleanyourtv.cleanyourtv.ProtectedServicesPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CompanionSignatureVerifierTest {

    @Test
    fun verifyMutualTrust_acceptsSameCertificateAndPermission() {
        val cert = CompanionSignatureVerifier.computeSha256Fingerprint("pureg-official-cert".toByteArray())
        val result = CompanionSignatureVerifier.verifyMutualTrust(
            selfFingerprints = setOf(cert),
            peerFingerprints = setOf(cert),
            pinnedOfficialFingerprint = cert,
            requiresSignaturePermission = true,
            permissionMatchesContract = true,
        )
        assertTrue(result is CompanionSignatureVerifier.TrustResult.Trusted)
    }

    @Test
    fun verifyMutualTrust_rejectsMismatchedCertificate() {
        val certA = CompanionSignatureVerifier.computeSha256Fingerprint("cert-a".toByteArray())
        val certB = CompanionSignatureVerifier.computeSha256Fingerprint("cert-b".toByteArray())
        val result = CompanionSignatureVerifier.verifyMutualTrust(
            selfFingerprints = setOf(certA),
            peerFingerprints = setOf(certB),
            pinnedOfficialFingerprint = null,
            requiresSignaturePermission = true,
            permissionMatchesContract = true,
        )
        assertEquals(CompanionSignatureVerifier.TrustResult.RejectedSignatureMismatch, result)
    }

    @Test
    fun whitelist_allowsGrantToAuthorizedCompanionAndProtectsBothApps() {
        val cmd = AdbCommandWhitelist.validateAndBuildShellCommand(
            command = AdbCommandWhitelist.AllowedAdbCommand.GrantReadTvListings("io.pureg.launcher"),
            allowedSelfPackage = "io.pureg.cleandebloat",
            allowedCompanionPackages = setOf("io.pureg.launcher"),
        )
        assertEquals("pm grant io.pureg.launcher android.permission.READ_TV_LISTINGS", cmd)

        assertTrue(ProtectedServicesPolicy.isProtected("io.pureg.cleandebloat"))
        assertTrue(ProtectedServicesPolicy.isProtected("io.pureg.launcher"))
        assertFalse(ProtectedServicesPolicy.isProtected("com.google.android.tv.ads"))
    }
}
