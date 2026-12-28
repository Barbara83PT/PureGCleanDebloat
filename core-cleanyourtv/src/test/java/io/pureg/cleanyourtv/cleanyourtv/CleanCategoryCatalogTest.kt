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
    fun `agrupa e pre-seleciona corretamente para Seguro, Maximo e Desativadas`() {
        val items = listOf(
            sampleItem("com.google.android.feedback", isSafe = true, isHard = true),
            sampleItem("com.google.android.play.games", isSafe = false, isHard = true),
            sampleItem("com.android.printspooler", isDisabled = true, isSafe = true, isHard = true),
            sampleItem("org.unknown.customtool", isSafe = false, isHard = false),
        )

        val activeGroups = CleanCategoryCatalog.groupPackages(items, CleanPresetMode.RECOMMENDED_SAFE)
        assertEquals(3, activeGroups.sumOf { it.items.size })
        assertTrue(activeGroups.flatMap { it.items }.none { it.isDisabled })

        val safeSelection = CleanCategoryCatalog.defaultSelection(items, CleanPresetMode.RECOMMENDED_SAFE)
        assertEquals(setOf("com.google.android.feedback"), safeSelection)

        val maxSelection = CleanCategoryCatalog.defaultSelection(items, CleanPresetMode.MAXIMUM_ADVANCED)
        assertEquals(setOf("com.google.android.feedback", "com.google.android.play.games"), maxSelection)

        val disabledGroups = CleanCategoryCatalog.groupPackages(items, CleanPresetMode.DISABLED)
        assertEquals(1, disabledGroups.size)
        assertEquals(listOf("com.android.printspooler"), disabledGroups.first().items.map { it.packageName })

        val disabledSelection = CleanCategoryCatalog.defaultSelection(items, CleanPresetMode.DISABLED)
        assertEquals(setOf("com.android.printspooler"), disabledSelection)
        assertEquals(1, CleanCategoryCatalog.countActualDisabled(items))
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
    fun `resolveFriendlyName nunca repete o packageName no titulo`() {
        val pkg = "com.google.android.feedback"
        assertEquals("Google Feedback", CleanCategoryCatalog.resolveFriendlyName(null, pkg))
        assertEquals("Google Feedback", CleanCategoryCatalog.resolveFriendlyName(pkg, pkg))
        assertEquals("Meu Nome Personalizado", CleanCategoryCatalog.resolveFriendlyName("Meu Nome Personalizado", pkg))

        val unknownPkg = "com.vendor.sample.telemetry_service"
        val resolved = CleanCategoryCatalog.resolveFriendlyName(unknownPkg, unknownPkg)
        assertNotEquals(unknownPkg, resolved)
        assertEquals("Telemetry Service", resolved)
    }
}
