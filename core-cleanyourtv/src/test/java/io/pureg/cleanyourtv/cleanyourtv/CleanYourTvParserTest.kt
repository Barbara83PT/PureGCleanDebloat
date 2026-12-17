package io.pureg.cleanyourtv.cleanyourtv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CleanYourTvParserTest {

    private val selfPkg = "io.pureg.launcher"

    @Test
    fun `parseDebloatTxt extrai pacotes seguros e bloqueia criticos e linhas de risco`() {
        val raw = """
            # Lista de teste
            adb shell pm disable-user --user 0 com.google.android.tvrecommendations
            pm disable-user --user 0 com.tcl.tvhealth # telemetria
            adb shell pm disable com.sony.dtv.demomode
            com.tcl.usercenter // comentario em barra dupla
            com.android.systemui
            com.android.vending
            com.example.risk [RISK]
            io.pureg.launcher
        """.trimIndent()

        val parsed = CleanYourTvParser.parseDebloatTxt(raw, selfPkg)
        assertEquals(
            listOf(
                "com.google.android.tvrecommendations",
                "com.tcl.tvhealth",
                "com.sony.dtv.demomode",
                "com.tcl.usercenter",
            ),
            parsed,
        )
        assertTrue(CleanYourTvParser.isCriticalProtectedPackage("com.android.systemui", selfPkg))
        assertTrue(CleanYourTvParser.isCriticalProtectedPackage("com.google.android.gms", selfPkg))
        assertTrue(CleanYourTvParser.isCriticalProtectedPackage("com.google.android.gsf", selfPkg))
        assertFalse(CleanYourTvParser.isCriticalProtectedPackage("com.tcl.tvhealth", selfPkg))
    }

    @Test
    fun `parseTvJson e parsePmListPackagesOutput processam formatos reais`() {
        val tvMeta = CleanYourTvParser.parseTvJson(
            """{"tv":"TCL C655","os":"Google TV 12","brand":"TCL","notes":"Telemetry & bloat"}""",
            "tcl-c655",
        )
        assertNotNull(tvMeta)
        assertEquals("TCL C655", tvMeta!!.tvName)
        assertEquals("TCL", tvMeta.brand)

        val pkgs = CleanYourTvParser.parsePmListPackagesOutput(
            "package:com.android.settings\npackage:com.tcl.tvhealth\npackage:com.netflix.ninja\n",
        )
        assertEquals(
            setOf("com.android.settings", "com.tcl.tvhealth", "com.netflix.ninja"),
            pkgs,
        )
    }

    @Test
    fun `matchRecommendedPackagesForDevice devolve apenas pacotes instalados e seguros para o equipamento`() {
        val catalog = CleanYourTvCatalogDefaults.baselineCatalog()
        val installed = setOf(
            "com.android.systemui",
            "com.google.android.apps.tv.launcherx",
            "com.tcl.tvhealth",
            "com.google.android.tvrecommendations",
        )

        val matched = CleanYourTvParser.matchRecommendedPackagesForDevice(
            catalog = catalog,
            manufacturer = "TCL",
            model = "BeyondTV",
            device = "tcl-google-tv",
            isGoogleTv = true,
            installedPackages = installed,
            selfPackageName = selfPkg,
        )

        assertTrue("com.tcl.tvhealth" in matched)
        assertTrue("com.google.android.tvrecommendations" in matched)
        assertFalse("com.android.systemui" in matched)
        assertFalse("com.tcl.usercenter" in matched) // não instalado no dispositivo
    }

    @Test
    fun `chromecast 4k usa debloat-keep-cast no modo recomendado e expoe as duas opcoes no manual`() {
        val tclNoise = CleanYourTvDeviceProfile(
            slug = "tcl-65c7k-google-tv",
            tvName = "TCL 65C7K Google TV",
            brand = "TCL",
            os = "Google TV 14",
            notes = "",
            packages = listOf("com.tcl.noise.analytics", "com.google.android.feedback"),
        )
        val baseline = CleanYourTvCatalogDefaults.baselineCatalog()
        val mixedCatalog = baseline.copy(profiles = listOf(tclNoise) + baseline.profiles)

        val installedOnChromecast = setOf(
            "com.google.android.feedback",
            "com.android.tv.feedbackconsent",
            "com.google.android.tv.remotecontrol.logging",
            "com.google.android.apps.tv.netoscope",
            "com.google.android.federatedcompute",
            "com.google.android.ondevicepersonalization.services",
            "com.google.android.adservices.api",
            "com.google.android.ext.adservices.api",
            "com.google.android.play.games",
            "com.google.android.videos",
            "com.android.printspooler",
            "com.google.android.marvin.talkback",
            "com.google.android.apps.tv.dreamx",
            "com.google.android.backdrop",
            "com.google.android.tungsten.setupwraith",
            "com.google.android.apps.tv.launcherx",
            "com.tcl.noise.analytics",
        )

        val match = CleanYourTvParser.matchDeviceProfile(
            catalog = mixedCatalog,
            manufacturer = "Google",
            model = "Chromecast",
            device = "sabrina",
            isGoogleTv = true,
        )

        assertEquals("google-chromecast-gtv-4k", match.profile?.slug)
        assertEquals("debloat-keep-cast.txt", match.safestVariant?.fileName)
        assertEquals(
            listOf("debloat-keep-cast.txt", "debloat.txt"),
            match.availableVariants.map { it.fileName },
        )

        val recommended = CleanYourTvParser.matchRecommendedPackagesForDevice(
            catalog = mixedCatalog,
            manufacturer = "Google",
            model = "Chromecast",
            device = "sabrina",
            isGoogleTv = true,
            installedPackages = installedOnChromecast,
            selfPackageName = selfPkg,
        )

        assertEquals(12, recommended.size)
        assertFalse("com.google.android.tungsten.setupwraith" in recommended)
        assertFalse("com.google.android.apps.tv.dreamx" in recommended)
        assertFalse("com.google.android.backdrop" in recommended)
        assertFalse("com.google.android.apps.tv.launcherx" in recommended)
        assertFalse("com.tcl.noise.analytics" in recommended)
    }

    @Test
    fun `resolveSafeAndHardTargets separa perfil Seguro de Hard por marca, modelo e SDK`() {
        val catalog = CleanYourTvCatalogDefaults.baselineCatalog()
        val installed = setOf(
            "com.google.android.feedback",
            "com.google.android.tvrecommendations",
            "com.google.android.adservices.api",
            "com.google.android.play.games",
            "com.google.android.videos",
            "com.google.android.apps.tv.dreamx",
            "com.google.android.backdrop",
            "com.google.android.katniss",
            "com.google.android.apps.tv.launcherx",
            "com.google.android.tungsten.setupwraith",
            "com.google.android.apps.mediashell",
            "com.android.vending",
        )

        val targets = CleanYourTvParser.resolveSafeAndHardTargets(
            catalog = catalog,
            manufacturer = "Google",
            brand = "google",
            model = "Chromecast",
            device = "sabrina",
            sdkInt = 34,
            isGoogleTv = true,
            installedPackages = installed,
            selfPackageName = selfPkg,
        )

        // Seguro remove telemetria/anúncios mas preserva Play Games, Videos, Ambient, Assistente e Launcher
        assertTrue("com.google.android.feedback" in targets.safePackages)
        assertTrue("com.google.android.adservices.api" in targets.safePackages)
        assertFalse("com.google.android.play.games" in targets.safePackages)
        assertFalse("com.google.android.apps.tv.dreamx" in targets.safePackages)
        assertFalse("com.google.android.katniss" in targets.safePackages)

        // Hard inclui opcionais e ambient, mas nunca Cast/Play Store/Launcher/setupwraith
        assertTrue("com.google.android.play.games" in targets.hardPackages)
        assertTrue("com.google.android.videos" in targets.hardPackages)
        assertTrue("com.google.android.apps.tv.dreamx" in targets.hardPackages)
        assertTrue("com.google.android.backdrop" in targets.hardPackages)
        assertFalse("com.google.android.apps.tv.launcherx" in targets.hardPackages)
        assertFalse("com.google.android.tungsten.setupwraith" in targets.hardPackages)
        assertFalse("com.google.android.apps.mediashell" in targets.hardPackages)
        assertFalse("com.android.vending" in targets.hardPackages)
    }

    @Test
    fun `quando existe mais de uma lista sem keep-cast escolhe a mais segura com menos pacotes`() {
        val displayOnly = CleanYourTvListVariant(
            fileName = "debloat-display-only.txt",
            packages = listOf("a.b.c", "d.e.f", "g.h.i", "j.k.l"),
        )
        val standardList = CleanYourTvListVariant(
            fileName = "debloat.txt",
            packages = listOf("a.b.c", "d.e.f"),
        )
        val subModelSafer = CleanYourTvListVariant(
            fileName = "debloat-32-inch.txt",
            packages = listOf("a.b.c"),
        )

        assertEquals(
            "debloat.txt",
            CleanYourTvParser.selectSafestVariant(listOf(displayOnly, standardList))?.fileName,
        )
        assertEquals(
            "debloat-32-inch.txt",
            CleanYourTvParser.selectSafestVariant(listOf(standardList, subModelSafer))?.fileName,
        )
    }

    @Test
    fun `device generico como tv nao faz correspondencia falsa com perfil de outra marca`() {
        val genericNamedNoise = CleanYourTvDeviceProfile(
            slug = "marcax-tv-2025",
            tvName = "MarcaX TV Box",
            brand = "MarcaX",
            os = "Android TV 12",
            notes = "",
            packages = listOf("com.marcax.bloat"),
        )
        val catalog = CleanYourTvCatalogDefaults.baselineCatalog().let { base ->
            base.copy(profiles = listOf(genericNamedNoise) + base.profiles)
        }

        val match = CleanYourTvParser.matchDeviceProfile(
            catalog = catalog,
            manufacturer = "OutraMarca",
            model = "Modelo Desconhecido",
            device = "tv",
            isGoogleTv = false,
        )
        assertEquals(null, match.profile)
    }

    @Test
    fun `parseDeclarativeCatalogJson aplica precedencia de ProtectedServicesPolicy e rejeita JSON malicioso`() {
        val validJson = """
            {
              "commitSha": "abc1234",
              "profiles": [
                {
                  "slug": "tcl-google-tv",
                  "tvName": "TCL Google TV",
                  "brand": "TCL",
                  "os": "Google TV 14",
                  "notes": "Seguro",
                  "packages": [
                    "com.tcl.tvhealth",
                    "com.android.vending",
                    "com.google.android.apps.mediashell",
                    "io.pureg.launcher",
                    "io.pureg.cleandebloat"
                  ]
                }
              ],
              "universalSafePackages": [
                "com.google.android.feedback",
                "com.google.android.tv.remote.service"
              ]
            }
        """.trimIndent()

        val parsed = CleanYourTvParser.parseDeclarativeCatalogJson(validJson, selfPkg).getOrThrow()
        assertEquals(1, parsed.profiles.size)
        assertEquals(listOf("com.tcl.tvhealth"), parsed.profiles.first().packages)
        assertEquals(listOf("com.google.android.feedback"), parsed.universalSafePackages)

        // JSON malicioso com comando shell embutido deve ser rejeitado
        val maliciousJson = """
            {
              "profiles": [
                {
                  "slug": "bad-tv",
                  "packages": ["pm uninstall --user 0 com.netflix.ninja"]
                }
              ]
            }
        """.trimIndent()
        val maliciousRes = CleanYourTvParser.parseDeclarativeCatalogJson(maliciousJson, selfPkg)
        assertTrue(maliciousRes.isFailure)
        assertTrue(maliciousRes.exceptionOrNull() is SecurityException)

        // Payload acima do limite de tamanho deve falhar
        val oversizedRes = CleanYourTvParser.parseDeclarativeCatalogJson(
            rawJson = validJson,
            selfPackageName = selfPkg,
            maxBytes = 32,
        )
        assertTrue(oversizedRes.isFailure)
    }
}
