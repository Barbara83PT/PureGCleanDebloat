package io.pureg.cleanyourtv.cleanyourtv

import io.pureg.cleanyourtv.adb.AdbCommandWhitelist
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProtectedServicesPolicyTest {

    private val selfPkg = "io.pureg.launcher"

    @Test
    fun `protege permanentemente Play Store, servicos Google base, Cast e Google Home Remote`() {
        val mustProtect = listOf(
            // 1. Play Store & Conta Google
            "com.android.vending",
            "com.google.android.gms",
            "com.google.android.gsf",
            "com.google.android.gsf.login",
            "com.google.android.ext.services",
            "com.google.android.ext.shared",
            // 2. Chromecast Integrado
            "com.google.android.apps.mediashell",
            "com.vendor.mediashell.cast",
            // 3. Google Home Comando Virtual & Bluetooth
            "com.google.android.tv.remote.service",
            "com.android.bluetooth",
            "com.google.android.bluetooth",
            "com.vendor.android.tv.remote",
        )

        for (pkg in mustProtect) {
            assertTrue("Deveria proteger $pkg", ProtectedServicesPolicy.isProtected(pkg, selfPkg))
        }
    }

    @Test
    fun `protege pacotes OTA e firmware de comandos de todos os fabricantes por nome e padrao`() {
        val vendorOtaAndRemotePackages = listOf(
            "com.google.android.tv.dfuservice",
            "com.google.android.factoryota",
            "com.tcl.ota",
            "com.tcl.fota",
            "com.tcl.sysupdate",
            "com.xiaomi.mitv.upgrade",
            "com.xiaomi.tv.rcuupdate",
            "com.sony.dtv.ota",
            "com.sony.dtv.remotecontrol",
            "org.droidtv.ota",
            "org.droidtv.firmware",
            "com.hisense.systemupdate",
            "com.nvidia.ota",
            "com.nvidia.accessory",
            "com.onn.updater",
            "com.amlogic.ota",
            "com.mediatek.otaservice",
            "com.realtek.rcu.firmware",
            "com.vendor.remotecontrol",
        )

        for (pkg in vendorOtaAndRemotePackages) {
            assertEquals(
                "Deveria classificar $pkg como OTA/Firmware",
                ProtectedServicesPolicy.ProtectionPillar.OTA_AND_REMOTE_FIRMWARE,
                ProtectedServicesPolicy.protectionPillarFor(pkg, selfPkg),
            )
            assertTrue("Deveria bloquear $pkg", ProtectedServicesPolicy.isProtected(pkg, selfPkg))
        }
        assertTrue(ProtectedServicesPolicy.isProtected("com.vendor.remote.service", selfPkg))
    }

    @Test
    fun `protege pilares anti-brick, teclado ativo e a propria PureG Launcher`() {
        val antiBrick = listOf(
            "android",
            "com.android.systemui",
            "com.android.settings",
            "com.android.tv.settings",
            "com.android.providers.settings",
            "com.android.providers.tv",
            "com.google.android.inputmethod.latin",
            "io.pureg.launcher",
            "io.pureg.launcher.debug",
        )

        for (pkg in antiBrick) {
            assertNotNull("Deveria proteger $pkg", ProtectedServicesPolicy.protectionPillarFor(pkg, selfPkg))
        }

        // Teclado dinâmico de terceiros ativo
        val dynamicIme = setOf("com.custom.tv.keyboard")
        assertTrue(
            ProtectedServicesPolicy.isProtected(
                packageName = "com.custom.tv.keyboard",
                selfPackageName = selfPkg,
                extraProtectedPackages = dynamicIme,
            ),
        )
    }

    @Test
    fun `nao bloqueia apps legitimas de bloatware e telemetria`() {
        val allowedDebloat = listOf(
            "com.google.android.tvrecommendations",
            "com.google.android.feedback",
            "com.google.android.tv.remotecontrol.logging",
            "com.google.android.adservices.api",
            "com.google.android.play.games",
            "com.google.android.videos",
            "com.tcl.tvhealth",
            "com.sony.dtv.braviapromos",
            "tv.samba.ssm",
        )
        for (pkg in allowedDebloat) {
            assertFalse("Não deveria bloquear $pkg", ProtectedServicesPolicy.isProtected(pkg, selfPkg))
        }
    }

    @Test
    fun `modo Hard e lista manual nunca permitem passagem de servicos protegidos`() {
        val poisonedList = listOf(
            "com.android.vending",
            "com.google.android.gms",
            "com.google.android.gsf",
            "com.google.android.gsf.login",
            "com.google.android.ext.services",
            "com.google.android.ext.shared",
            "com.google.android.apps.mediashell",
            "com.google.android.tv.remote.service",
            "com.android.bluetooth",
            "com.google.android.bluetooth",
            "com.tcl.ota",
            "com.xiaomi.mitv.upgrade",
            "com.sony.dtv.remotecontrol",
            "com.amlogic.fota",
            "com.mediatek.firmware",
            "com.realtek.rcu",
            "com.android.providers.tv",
            "com.android.systemui",
            "com.google.android.inputmethod.latin",
            "io.pureg.launcher",
            "com.google.android.feedback",
            "com.google.android.play.games",
        )

        val profile = CleanYourTvDeviceProfile(
            slug = "tcl-test-tv",
            tvName = "TCL Test TV",
            brand = "TCL",
            os = "Google TV 14",
            notes = "",
            packages = poisonedList,
            variants = listOf(
                CleanYourTvListVariant("debloat-keep-cast.txt", poisonedList),
                CleanYourTvListVariant("debloat.txt", poisonedList),
                CleanYourTvListVariant("debloat-extra.txt", poisonedList),
            ),
        )
        val catalog = CleanYourTvCatalog(
            commitSha = "test",
            etag = null,
            syncedAtMillis = 1L,
            profiles = listOf(profile),
            universalSafePackages = poisonedList,
            universalHardPackages = poisonedList,
        )

        val result = CleanYourTvParser.resolveSafeAndHardTargets(
            catalog = catalog,
            manufacturer = "TCL",
            brand = "TCL",
            model = "Test TV",
            device = "tcl-test",
            sdkInt = 34,
            isGoogleTv = true,
            installedPackages = poisonedList.toSet(),
            selfPackageName = selfPkg,
        )

        assertEquals(listOf("com.google.android.feedback"), result.safePackages)
        assertEquals(
            listOf("com.google.android.feedback", "com.google.android.play.games"),
            result.hardPackages,
        )
    }

    @Test
    fun `AdbCommandWhitelist recusa desativar qualquer pacote protegido mesmo em chamada manual`() {
        val protectedSamples = listOf(
            "com.android.vending",
            "com.google.android.gms",
            "com.google.android.apps.mediashell",
            "com.google.android.tv.remote.service",
            "com.tcl.ota",
            "com.xiaomi.mitv.upgrade",
            "com.android.providers.tv",
            "com.google.android.inputmethod.latin",
        )

        for (pkg in protectedSamples) {
            val res = runCatching {
                AdbCommandWhitelist.validateAndBuildShellCommand(
                    AdbCommandWhitelist.AllowedAdbCommand.DisablePackageForUser0(pkg),
                    selfPkg,
                )
            }
            assertTrue("Chamada manual ADB deveria lançar erro para $pkg", res.isFailure)
        }
    }

    @Test
    fun `extraProtectedPackages normaliza maiusculas e protege tvcompanion e teclados remotos`() {
        assertTrue(ProtectedServicesPolicy.isProtected("io.pureg.tvcompanion", selfPkg))
        assertTrue(ProtectedServicesPolicy.isProtected("io.pureg.tvcompanion.debug", selfPkg))

        val mixedCaseExtras = setOf("Com.Miui.SystemAdSolution", "Com.Custom.TV.Keyboard")
        assertTrue(
            ProtectedServicesPolicy.isProtected(
                packageName = "com.miui.systemAdSolution",
                selfPackageName = selfPkg,
                extraProtectedPackages = mixedCaseExtras,
            ),
        )
        assertTrue(
            ProtectedServicesPolicy.isProtected(
                packageName = "com.custom.tv.keyboard",
                selfPackageName = selfPkg,
                extraProtectedPackages = mixedCaseExtras,
            ),
        )

        val remoteImes = ProtectedServicesPolicy.parseRemoteInputMethods(
            defaultInputMethodOutput = "com.google.android.inputmethod.latin/.LatinIME\n",
            enabledInputMethodsOutput = "com.google.android.inputmethod.latin/.LatinIME:com.Vendor.Ime/.Service;42",
        )
        assertEquals(
            setOf("com.google.android.inputmethod.latin", "com.vendor.ime"),
            remoteImes,
        )
    }

    @Test
    fun `protege framework stubs partnersetup e overlays google`() {
        assertTrue(ProtectedServicesPolicy.isProtected("com.android.tv.frameworkpackagestubs", selfPkg))
        assertTrue(ProtectedServicesPolicy.isProtected("com.google.android.tv.frameworkpackagestubs", selfPkg))
        assertTrue(ProtectedServicesPolicy.isProtected("com.google.android.partnersetup", selfPkg))
        assertTrue(ProtectedServicesPolicy.isProtected("com.google.android.overlay.some.overlay", selfPkg))
    }

    @Test
    fun `inventario inclui protegidos apenas quando desativados e filtra pedidos de disable`() {
        assertTrue(
            ProtectedServicesPolicy.shouldIncludeInInventory(
                isProtected = true,
                isDisabled = true,
            ),
        )
        assertFalse(
            ProtectedServicesPolicy.shouldIncludeInInventory(
                isProtected = true,
                isDisabled = false,
            ),
        )
        assertTrue(
            ProtectedServicesPolicy.shouldIncludeInInventory(
                isProtected = false,
                isDisabled = false,
            ),
        )

        val desired = mapOf(
            "com.android.vending" to true,
            "com.google.android.inputmethod.latin" to false,
            "com.google.android.feedback" to true,
        )
        val filtered = ProtectedServicesPolicy.filterProtectedDisableRequests(desired) { pkg ->
            ProtectedServicesPolicy.isProtected(pkg, selfPkg)
        }
        assertEquals(
            mapOf(
                "com.google.android.inputmethod.latin" to false,
                "com.google.android.feedback" to true,
            ),
            filtered,
        )
    }
}
