package io.pureg.cleanyourtv.ui

import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.pureg.cleanyourtv.CleanYourTvApplication
import io.pureg.cleanyourtv.bridge.CleanYourTvBridgeContract
import io.pureg.cleanyourtv.ui.theme.AppearancePreferenceStore
import io.pureg.cleanyourtv.ui.theme.CleanYourTvTheme
import io.pureg.cleanyourtv.ui.theme.TvAppearanceState
import io.pureg.cleanyourtv.ui.theme.TvDayNightMode
import io.pureg.cleanyourtv.ui.theme.TvPureGProfile
import io.pureg.cleanyourtv.updater.GitHubUpdaterController
import java.util.Locale

class CleanYourTvActivity : ComponentActivity() {

    private lateinit var controller: CleanYourTvController
    private lateinit var updaterController: GitHubUpdaterController

    private val profileState = mutableStateOf(TvPureGProfile.MATERIAL)
    private val dayNightState = mutableStateOf(TvDayNightMode.AUTO)
    private val launcherThemeModeState = mutableStateOf("auto")
    private val ultraLightState = mutableStateOf(false)
    private val initialTabState = mutableStateOf(CleanYourTvBridgeContract.TAB_OVERVIEW)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = (application as CleanYourTvApplication).container
        controller = container.controller
        updaterController = container.updaterController
        val savedAppearance = AppearancePreferenceStore.load(this)
        profileState.value = savedAppearance.first
        dayNightState.value = savedAppearance.second
        applyLaunchExtras(intent)

        setContent {
            val profile by profileState
            val dayNightMode by dayNightState
            val launcherThemeMode by launcherThemeModeState
            val ultraLight by ultraLightState
            val initialTab by initialTabState
            val appearance = TvAppearanceState(
                profile = profile,
                dayNightMode = dayNightMode,
                onProfileSelected = { selected ->
                    profileState.value = selected
                    AppearancePreferenceStore.save(this@CleanYourTvActivity, selected, dayNightState.value)
                },
                onDayNightModeSelected = { selected ->
                    dayNightState.value = selected
                    AppearancePreferenceStore.save(this@CleanYourTvActivity, profileState.value, selected)
                },
            )
            CleanYourTvTheme(
                profile = profile,
                dayNightMode = dayNightMode,
                launcherThemeModeRaw = launcherThemeMode,
                ultraLight = ultraLight,
            ) {
                CleanYourTvAppScreen(
                    controller = controller,
                    updaterController = updaterController,
                    initialTabKey = initialTab,
                    appearance = appearance,
                    onClose = { finish() },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        applyLaunchExtras(intent)
    }

    override fun onResume() {
        super.onResume()
        controller.refreshSystemFlags()
    }

    override fun onDestroy() {
        updaterController.stopPhoneTokenBridge()
        if (!isChangingConfigurations) {
            controller.releaseAdbConnection()
        }
        super.onDestroy()
    }

    private fun applyLaunchExtras(launchIntent: Intent?) {
        if (launchIntent == null) return
        launchIntent.getStringExtra(CleanYourTvBridgeContract.EXTRA_HOST_PACKAGE)?.let { hostPkg ->
            controller.setPreferredHostLauncherPackage(hostPkg)
        }
        launchIntent.getStringExtra(CleanYourTvBridgeContract.EXTRA_THEME_MODE)?.takeIf { it.isNotBlank() }?.let {
            launcherThemeModeState.value = it
        }
        if (launchIntent.hasExtra(CleanYourTvBridgeContract.EXTRA_ULTRA_LIGHT)) {
            ultraLightState.value = launchIntent.getBooleanExtra(CleanYourTvBridgeContract.EXTRA_ULTRA_LIGHT, false)
        }
        launchIntent.getStringExtra(CleanYourTvBridgeContract.EXTRA_INITIAL_TAB)?.takeIf { it.isNotBlank() }?.let {
            initialTabState.value = it
        }
        val langTag = launchIntent.getStringExtra(CleanYourTvBridgeContract.EXTRA_LANGUAGE_TAG)?.trim().orEmpty()
        if (langTag.isNotEmpty()) {
            val locale = Locale.forLanguageTag(langTag)
            Locale.setDefault(locale)
            val cfg = Configuration(resources.configuration)
            cfg.setLocale(locale)
            @Suppress("DEPRECATION")
            resources.updateConfiguration(cfg, resources.displayMetrics)
        }
    }
}
