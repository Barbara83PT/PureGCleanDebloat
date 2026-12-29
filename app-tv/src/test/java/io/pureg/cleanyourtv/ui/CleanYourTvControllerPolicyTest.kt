package io.pureg.cleanyourtv.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CleanYourTvControllerPolicyTest {

    @Test
    fun `appops get so confirma Granted com token allow explicito`() {
        assertTrue(
            CleanYourTvController.isExplicitAppOpAllowConfirmed(
                "ACCESS_RESTRICTED_SETTINGS: allow",
            ),
        )
        assertTrue(
            CleanYourTvController.isExplicitAppOpAllowConfirmed(
                "ACCESS_RESTRICTED_SETTINGS: allow;",
            ),
        )
        assertTrue(
            CleanYourTvController.isExplicitAppOpAllowConfirmed(
                "Uid mode: ACCESS_RESTRICTED_SETTINGS: allow",
            ),
        )
        assertTrue(CleanYourTvController.isExplicitAppOpAllowConfirmed("allow"))
        assertFalse(CleanYourTvController.isExplicitAppOpAllowConfirmed(null))
        assertFalse(CleanYourTvController.isExplicitAppOpAllowConfirmed(""))
        assertFalse(CleanYourTvController.isExplicitAppOpAllowConfirmed("   "))
        assertFalse(
            CleanYourTvController.isExplicitAppOpAllowConfirmed(
                "ACCESS_RESTRICTED_SETTINGS: default",
            ),
        )
        assertFalse(
            CleanYourTvController.isExplicitAppOpAllowConfirmed(
                "ACCESS_RESTRICTED_SETTINGS: deny",
            ),
        )
        assertFalse(CleanYourTvController.isExplicitAppOpAllowConfirmed("disallow"))
        assertFalse(CleanYourTvController.isExplicitAppOpAllowConfirmed("No operations."))
    }
}
