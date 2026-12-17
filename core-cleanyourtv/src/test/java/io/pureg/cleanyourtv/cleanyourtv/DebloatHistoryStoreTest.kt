package io.pureg.cleanyourtv.cleanyourtv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DebloatHistoryStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `persiste entradas desativadas entre instancias e remove no rollback`() {
        val dir = tempFolder.newFolder("pureg_files")

        val store1 = DebloatHistoryStore(dir)
        store1.recordDisabled("com.tcl.tvhealth", mode = "AUTO", timestampMillis = 1000L)
        store1.recordDisabled("com.google.android.videos", mode = "CUSTOM", timestampMillis = 2000L)

        // Recarrega do disco noutra instância
        val store2 = DebloatHistoryStore(dir)
        assertEquals(2, store2.entries.value.size)
        assertEquals(
            setOf("com.tcl.tvhealth", "com.google.android.videos"),
            store2.recordedPackages(),
        )

        store2.removeRestored("com.tcl.tvhealth")
        assertEquals(setOf("com.google.android.videos"), store2.recordedPackages())

        store2.clearAll()
        assertTrue(store2.entries.value.isEmpty())
    }
}
