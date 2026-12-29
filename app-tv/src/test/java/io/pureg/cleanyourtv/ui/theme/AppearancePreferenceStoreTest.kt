package io.pureg.cleanyourtv.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppearancePreferenceStoreTest {

    @Test
    fun `parseProfile aceita nomes internos e aliases do PureG Launcher`() {
        assertEquals(TvPureGProfile.MATERIAL, AppearancePreferenceStore.parseProfile("MATERIAL"))
        assertEquals(TvPureGProfile.MATERIAL, AppearancePreferenceStore.parseProfile("GOOGLE_TV"))
        assertEquals(TvPureGProfile.MATERIAL, AppearancePreferenceStore.parseProfile("MATERIAL_TONAL"))
        assertEquals(TvPureGProfile.GLASS, AppearancePreferenceStore.parseProfile("GLASS"))
        assertEquals(TvPureGProfile.GLASS, AppearancePreferenceStore.parseProfile("LIQUID_GLASS"))
        assertEquals(TvPureGProfile.GLASS, AppearancePreferenceStore.parseProfile("GLASS_CRISTAL"))
        assertEquals(TvPureGProfile.NOTHING, AppearancePreferenceStore.parseProfile("NOTHING"))
        assertEquals(TvPureGProfile.NOTHING, AppearancePreferenceStore.parseProfile("NOTHING_OS"))
        assertEquals(TvPureGProfile.NOTHING, AppearancePreferenceStore.parseProfile("NOTHING_DOT"))
        assertNull(AppearancePreferenceStore.parseProfile(null))
        assertNull(AppearancePreferenceStore.parseProfile("UNKNOWN"))
    }

    @Test
    fun `parseDayNight rejeita tema de menu e normalizacao aceita apenas day ou night`() {
        assertEquals(TvDayNightMode.AUTO, AppearancePreferenceStore.parseDayNight("AUTO"))
        assertEquals(TvDayNightMode.DAY, AppearancePreferenceStore.parseDayNight("DAY"))
        assertEquals(TvDayNightMode.NIGHT, AppearancePreferenceStore.parseDayNight("NIGHT"))
        assertNull(AppearancePreferenceStore.parseDayNight("GOOGLE_TV"))
        assertNull(AppearancePreferenceStore.parseDayNight("LIQUID_GLASS"))
        assertNull(AppearancePreferenceStore.parseDayNight("NOTHING_OS"))

        assertEquals("day", AppearancePreferenceStore.normalizeLauncherDayNightRaw("DAY"))
        assertEquals("night", AppearancePreferenceStore.normalizeLauncherDayNightRaw(" night "))
        assertNull(AppearancePreferenceStore.normalizeLauncherDayNightRaw("GOOGLE_TV"))
        assertNull(AppearancePreferenceStore.normalizeLauncherDayNightRaw(""))
        assertNull(AppearancePreferenceStore.normalizeLauncherDayNightRaw(null))
    }
}
