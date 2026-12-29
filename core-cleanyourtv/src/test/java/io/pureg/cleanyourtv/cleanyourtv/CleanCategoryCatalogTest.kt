package io.pureg.cleanyourtv.cleanyourtv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CleanCategoryCatalogTest {

    private fun sampleItem(
        pkg: String,
        name: String = CleanCategoryCatalog.resolveFriendlyName(null, pkg),
        role: PackageRoleCategory = CleanYourTvParser.classifyPackageRole(pkg),
        isDisabled: Boolean = false,
        isSafe: Boolean = false,
        isHard: Boolean = false,
    ) = ManagedPackageItem(
        packageName = pkg,
        displayName = name,
        roleCategory = role,
        impactDescriptionRes = 0,
        isDisabled = isDisabled,
        isRecommendedSafe = isSafe,
        isRecommendedHard = isHard,
    )

    @Test
    fun `classifica pacotes nas categorias humanas corretas com fallback para Outros`() {
        assertEquals(
            CleanCategory.TELEMETRY_ADS,
            CleanCategoryCatalog.classifyCategory(sampleItem("com.google.android.feedback")),
        )
        assertEquals(
            CleanCategory.PREINSTALLED_APPS,
            CleanCategoryCatalog.classifyCategory(sampleItem("com.netflix.partner.activation")),
        )
        assertEquals(
            CleanCategory.RECOMMENDATIONS_GOOGLE_TV,
            CleanCategoryCatalog.classifyCategory(sampleItem("com.google.android.tvrecommendations")),
        )
        assertEquals(
            CleanCategory.OEM_SYSTEM_SERVICES,
            CleanCategoryCatalog.classifyCategory(sampleItem("com.android.printspooler")),
        )
        assertEquals(
            CleanCategory.OTHER,
            CleanCategoryCatalog.classifyCategory(sampleItem("org.unknown.customtool")),
        )
    }

    @Test
    fun `isolamento estrito e disjunto entre Seguro, Avancado, Streaming, Outras e Desativadas`() {
        val items = listOf(
            sampleItem("com.google.android.feedback", isSafe = true, isHard = true),
            sampleItem("com.google.android.play.games", isSafe = false, isHard = true),
            // Streaming (mesmo que aparecam no catalogo safe/hard, pertencem exclusivamente a Streaming)
            sampleItem("com.netflix.ninja", isSafe = true, isHard = true),
            sampleItem("com.google.android.youtube.tv", isSafe = false, isHard = true),
            sampleItem("com.disney.disneyplus", isSafe = false, isHard = false),
            sampleItem("com.android.printspooler", isDisabled = true, isSafe = true, isHard = true),
            sampleItem("org.unknown.customtool", isSafe = false, isHard = false),
            sampleItem("org.unknown.disabledtool", isDisabled = true, isSafe = false, isHard = false),
            sampleItem("com.spotify.tv.android", isDisabled = true, isSafe = false, isHard = false),
            // Pacotes criticos protegidos nunca devem aparecer em nenhuma aba de desativacao
            sampleItem("android", isSafe = false, isHard = false),
            sampleItem("com.android.systemui", isSafe = false, isHard = false),
            sampleItem("com.android.settings", isSafe = false, isHard = false),
            sampleItem("io.pureg.launcher", isSafe = false, isHard = false),
            sampleItem("io.pureg.cleandebloat", isSafe = false, isHard = false),
        )

        // 1. Seguro: exclusivamente pacotes ativos do perfil seguro (sem Streaming)
        val safeGroups = CleanCategoryCatalog.groupPackages(items, CleanPresetMode.RECOMMENDED_SAFE)
        val safeVisible = safeGroups.flatMap { it.items }.map { it.packageName }.toSet()
        assertEquals(setOf("com.google.android.feedback"), safeVisible)
        assertEquals(
            setOf("com.google.android.feedback"),
            CleanCategoryCatalog.defaultSelection(items, CleanPresetMode.RECOMMENDED_SAFE),
        )

        // 2. Avancado: exclusivamente extras CleanYourTV (Maximo - Seguro, sem Streaming) e selecao inicial 0
        val maxGroups = CleanCategoryCatalog.groupPackages(items, CleanPresetMode.MAXIMUM_ADVANCED)
        val maxVisibleItems = maxGroups.flatMap { it.items }
        val maxVisible = maxVisibleItems.map { it.packageName }.toSet()
        assertEquals(setOf("com.google.android.play.games"), maxVisible)
        assertTrue(maxVisibleItems.all { CleanCategoryCatalog.isMaximumOnly(it) })
        assertTrue(maxVisibleItems.all { CleanCategoryCatalog.isInCleanYourTvCatalog(it) })
        assertTrue(CleanCategoryCatalog.defaultSelection(items, CleanPresetMode.MAXIMUM_ADVANCED).isEmpty())

        // 3. Streaming: exclusivamente apps curadas ativas, selecao inicial 0, sem risco/perigo
        val streamingGroups = CleanCategoryCatalog.groupPackages(items, CleanPresetMode.STREAMING)
        val streamingItems = streamingGroups.flatMap { it.items }
        val streamingVisible = streamingItems.map { it.packageName }.toSet()
        assertEquals(
            setOf("com.netflix.ninja", "com.google.android.youtube.tv", "com.disney.disneyplus"),
            streamingVisible,
        )
        assertTrue(streamingItems.all { CleanCategoryCatalog.isStreamingItem(it) })
        assertTrue(streamingItems.none { CleanCategoryCatalog.isUnlistedOutsideCleanYourTv(it) })
        assertTrue(CleanCategoryCatalog.defaultSelection(items, CleanPresetMode.STREAMING).isEmpty())
        assertFalse(
            CleanCategoryCatalog.requiresDangerConfirmation(
                preset = CleanPresetMode.STREAMING,
                items = items,
                selectedPackages = setOf("com.netflix.ninja", "com.google.android.youtube.tv"),
            ),
        )

        // 4. Outras: apenas nao listados fora de Seguro/Avancado/Streaming, exclui protegidos, selecao 0 e aciona confirmacao
        val unlistedGroups = CleanCategoryCatalog.groupPackages(items, CleanPresetMode.UNLISTED_DANGER)
        val unlistedVisible = unlistedGroups.flatMap { it.items }.map { it.packageName }.toSet()
        assertEquals(setOf("org.unknown.customtool"), unlistedVisible)
        assertEquals(1, CleanCategoryCatalog.countUnlistedActive(items))
        assertTrue(CleanCategoryCatalog.defaultSelection(items, CleanPresetMode.UNLISTED_DANGER).isEmpty())

        // Invariante de intersecao vazia dois a dois entre as 4 abas ativas
        val activeSets = listOf(safeVisible, maxVisible, streamingVisible, unlistedVisible)
        for (i in activeSets.indices) {
            for (j in i + 1 until activeSets.size) {
                assertTrue(
                    "Abas $i e $j nao podem partilhar pacotes: ${activeSets[i] intersect activeSets[j]}",
                    (activeSets[i] intersect activeSets[j]).isEmpty(),
                )
            }
        }

        assertFalse(
            CleanCategoryCatalog.requiresDangerConfirmation(
                preset = CleanPresetMode.UNLISTED_DANGER,
                items = items,
                selectedPackages = emptySet(),
            ),
        )
        assertTrue(
            CleanCategoryCatalog.requiresDangerConfirmation(
                preset = CleanPresetMode.UNLISTED_DANGER,
                items = items,
                selectedPackages = setOf("org.unknown.customtool"),
            ),
        )
        assertFalse(
            CleanCategoryCatalog.requiresDangerConfirmation(
                preset = CleanPresetMode.RECOMMENDED_SAFE,
                items = items,
                selectedPackages = setOf("com.google.android.feedback"),
            ),
        )

        // 5. Desativadas (N): apenas desativados (CleanYourTV, Streaming e Outras), sem marcar Streaming como perigo
        val disabledGroups = CleanCategoryCatalog.groupPackages(items, CleanPresetMode.DISABLED)
        val disabledItems = disabledGroups.flatMap { it.items }
        assertEquals(
            setOf("com.android.printspooler", "org.unknown.disabledtool", "com.spotify.tv.android"),
            disabledItems.map { it.packageName }.toSet(),
        )
        assertTrue(CleanCategoryCatalog.isInCleanYourTvCatalog(disabledItems.first { it.packageName == "com.android.printspooler" }))
        assertTrue(CleanCategoryCatalog.isUnlistedOutsideCleanYourTv(disabledItems.first { it.packageName == "org.unknown.disabledtool" }))
        assertTrue(CleanCategoryCatalog.isStreamingItem(disabledItems.first { it.packageName == "com.spotify.tv.android" }))
        assertFalse(CleanCategoryCatalog.isUnlistedOutsideCleanYourTv(disabledItems.first { it.packageName == "com.spotify.tv.android" }))
        assertEquals(
            setOf("com.android.printspooler", "org.unknown.disabledtool", "com.spotify.tv.android"),
            CleanCategoryCatalog.defaultSelection(items, CleanPresetMode.DISABLED),
        )
        assertEquals(3, CleanCategoryCatalog.countActualDisabled(items))
        assertFalse(
            CleanCategoryCatalog.requiresDangerConfirmation(
                preset = CleanPresetMode.DISABLED,
                items = items,
                selectedPackages = setOf("org.unknown.disabledtool"),
            ),
        )
    }

    @Test
    fun `toggleCategory e togglePackage selecionam e desselecionam em arvore`() {
        val group = CleanCategoryGroup(
            category = CleanCategory.TELEMETRY_ADS,
            items = listOf(
                sampleItem("com.google.android.feedback"),
                sampleItem("com.google.android.adservices.api"),
            ),
        )

        // Começa com apenas 1 item selecionado -> toggleCategory seleciona todos os itens do grupo
        val partial = setOf("com.google.android.feedback")
        val allSelected = CleanCategoryCatalog.toggleCategory(partial, group)
        assertEquals(setOf("com.google.android.feedback", "com.google.android.adservices.api"), allSelected)

        // Todos selecionados -> toggleCategory desseleciona o grupo inteiro
        val noneSelected = CleanCategoryCatalog.toggleCategory(allSelected, group)
        assertTrue(noneSelected.isEmpty())

        // togglePackage alterna item individual sem afetar os outros
        val oneSelected = CleanCategoryCatalog.togglePackage(noneSelected, "com.google.android.adservices.api")
        assertEquals(setOf("com.google.android.adservices.api"), oneSelected)
        val backToEmpty = CleanCategoryCatalog.togglePackage(oneSelected, "com.google.android.adservices.api")
        assertFalse("com.google.android.adservices.api" in backToEmpty)
    }

    @Test
    fun `protegidos desativados aparecem apenas na aba Desativadas e sao selecionaveis para reativar`() {
        val items = listOf(
            sampleItem("com.android.vending", isDisabled = true, isSafe = true, isHard = true),
            sampleItem("com.google.android.inputmethod.latin", isDisabled = true),
            sampleItem("com.google.android.gms", isDisabled = false, isSafe = true, isHard = true),
            sampleItem("com.google.android.feedback", isDisabled = false, isSafe = true),
        )

        for (preset in listOf(
            CleanPresetMode.RECOMMENDED_SAFE,
            CleanPresetMode.MAXIMUM_ADVANCED,
            CleanPresetMode.STREAMING,
            CleanPresetMode.UNLISTED_DANGER,
        )) {
            val visible = CleanCategoryCatalog.groupPackages(items, preset)
                .flatMap { it.items }
                .map { it.packageName }
                .toSet()
            assertFalse("com.android.vending" in visible)
            assertFalse("com.google.android.inputmethod.latin" in visible)
            assertFalse("com.google.android.gms" in visible)
        }

        val disabledVisible = CleanCategoryCatalog.groupPackages(items, CleanPresetMode.DISABLED)
            .flatMap { it.items }
            .map { it.packageName }
            .toSet()
        assertEquals(
            setOf("com.android.vending", "com.google.android.inputmethod.latin"),
            disabledVisible,
        )
        assertEquals(
            disabledVisible,
            CleanCategoryCatalog.defaultSelection(items, CleanPresetMode.DISABLED),
        )
        assertFalse(
            CleanCategoryCatalog.requiresDangerConfirmation(
                preset = CleanPresetMode.DISABLED,
                items = items,
                selectedPackages = disabledVisible,
            ),
        )
        assertEquals(2, CleanCategoryCatalog.countActualDisabled(items))
    }

    @Test
    fun `resolveFriendlyName nunca repete o packageName no titulo`() {
        val pkg = "com.google.android.feedback"
        assertEquals("Google Feedback", CleanCategoryCatalog.resolveFriendlyName(null, pkg))
        assertEquals("Google Feedback", CleanCategoryCatalog.resolveFriendlyName(pkg, pkg))
        assertEquals("Meu Nome Personalizado", CleanCategoryCatalog.resolveFriendlyName("Meu Nome Personalizado", pkg))

        val unknownPkg = "com.vendor.sample.telemetry_service"
        val resolved = CleanCategoryCatalog.resolveFriendlyName(unknownPkg, unknownPkg)
        assertNotEquals(unknownPkg, resolved)
        assertEquals("Telemetry Service", resolved)

        // Fallback contra nomes crus de classe Java qualificados (ex.: OnDevicePersonalizationApplication)
        val odpPkg = "com.android.ondevicepersonalization.services"
        val odpRawClass = "com.android.ondevicepersonalization.services.OnDevicePersonalizationApplication"
        assertEquals(
            "Personalização no dispositivo",
            CleanCategoryCatalog.resolveFriendlyName(odpRawClass, odpPkg),
        )
        assertEquals(
            "Telemetry Service",
            CleanCategoryCatalog.resolveFriendlyName(
                "com.vendor.sample.telemetry_service.TelemetryApplication",
                unknownPkg,
            ),
        )
    }

    @Test
    fun `TargetDeviceSpec deduplica fabricante e modelo no titulo do equipamento`() {
        assertEquals(
            "Google TV Streamer",
            TargetDeviceSpec.formatDisplayName(
                brand = "google",
                manufacturer = "Google",
                model = "Google TV Streamer",
                device = "kirkwood",
            ),
        )
        assertEquals(
            "Xiaomi Mi Box S",
            TargetDeviceSpec.formatDisplayName(
                brand = "xiaomi",
                manufacturer = "Xiaomi",
                model = "Mi Box S",
                device = "mdz22ab",
            ),
        )
        assertEquals(
            "NVIDIA SHIELD Android TV",
            TargetDeviceSpec(
                manufacturer = "NVIDIA",
                brand = "NVIDIA",
                model = "SHIELD Android TV",
                device = "darcy",
                androidRelease = "11",
                sdkInt = 30,
                isGoogleTv = false,
            ).displayName(),
        )
        assertEquals(
            "Android TV",
            TargetDeviceSpec.formatDisplayName(brand = "", manufacturer = "", model = "", device = ""),
        )
    }
}
