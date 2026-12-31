package io.pureg.cleanyourtv.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.pureg.cleanyourtv.CleanYourTvApplication
import io.pureg.cleanyourtv.bridge.CleanYourTvBridgeContract
import io.pureg.cleanyourtv.ui.theme.AppearancePreferenceStore
import io.pureg.cleanyourtv.ui.theme.CleanYourTvTheme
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
    private val backKeyInterceptor = CompanionBackKeyInterceptor()
    private var backHandlerCallback: (() -> Boolean)? = null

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
            LaunchedEffect(Unit) {
                AppearancePreferenceStore.updatesFlow.collect { synced ->
                    if (synced != null) {
                        profileState.value = synced.first
                        dayNightState.value = synced.second
                    }
                }
            }
            val profile by profileState
            val dayNightMode by dayNightState
            val launcherThemeMode by launcherThemeModeState
            val ultraLight by ultraLightState
            val initialTab by initialTabState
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
                    onRegisterBackHandler = { handler -> backHandlerCallback = handler },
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
        val persisted = AppearancePreferenceStore.load(this)
        profileState.value = persisted.first
        dayNightState.value = persisted.second
        controller.refreshSystemFlags()
    }

    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val handler = backHandlerCallback
        if (handler != null) {
            when (
                backKeyInterceptor.onKeyEvent(
                    keyCode = event.keyCode,
                    action = event.action,
                    repeatCount = event.repeatCount,
                    onBackAction = handler,
                )
            ) {
                CompanionBackKeyDecision.CONSUMED -> return true
                CompanionBackKeyDecision.PASS_THROUGH -> Unit
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onDestroy() {
        backHandlerCallback = null
        if (!isChangingConfigurations) {
            controller.releaseAdbConnectionIfIdle()
        }
        super.onDestroy()
    }

    private fun applyLaunchExtras(launchIntent: Intent?) {
        if (launchIntent == null) return
        launchIntent.getStringExtra(CleanYourTvBridgeContract.EXTRA_HOST_PACKAGE)?.let { hostPkg ->
            controller.setPreferredHostLauncherPackage(hostPkg)
        }
        val extraProfile = AppearancePreferenceStore.parseProfile(
            launchIntent.getStringExtra(CleanYourTvBridgeContract.EXTRA_THEME_PROFILE),
        )
        val extraThemeRaw = launchIntent.getStringExtra(CleanYourTvBridgeContract.EXTRA_THEME_MODE)
            ?.takeIf { it.isNotBlank() }
        AppearancePreferenceStore.normalizeLauncherDayNightRaw(extraThemeRaw)?.let { normalized ->
            launcherThemeModeState.value = normalized
        }
        val extraDayNight = AppearancePreferenceStore.parseDayNight(extraThemeRaw)
        if (extraProfile != null || extraDayNight != null) {
            val nextProfile = extraProfile ?: profileState.value
            val nextDayNight = extraDayNight ?: dayNightState.value
            profileState.value = nextProfile
            dayNightState.value = nextDayNight
            AppearancePreferenceStore.save(this, nextProfile, nextDayNight)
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

internal enum class CompanionBackKeyDecision {
    PASS_THROUGH,
    CONSUMED,
}

/**
 * Interceta `KEYCODE_BACK` e `KEYCODE_ESCAPE` em `dispatchKeyEvent` (espelho de
 * `ScreensaverBackKeyInterceptor` do PureG Launcher v1.0.0.46), impedindo que o
 * Android 14 (API 34+) consuma o 1.º toque apenas para limpar o foco (`FOCUSED: NONE`)
 * e evitando duplo disparo entre `ACTION_DOWN` e `ACTION_UP`.
 */
internal class CompanionBackKeyInterceptor {
    private var consumedKeyCode: Int? = null

    fun onKeyEvent(
        keyCode: Int,
        action: Int,
        repeatCount: Int,
        onBackAction: () -> Boolean,
    ): CompanionBackKeyDecision {
        if (keyCode != KeyEvent.KEYCODE_BACK && keyCode != KeyEvent.KEYCODE_ESCAPE) {
            return CompanionBackKeyDecision.PASS_THROUGH
        }
        if (consumedKeyCode == keyCode) {
            return when (action) {
                KeyEvent.ACTION_DOWN -> CompanionBackKeyDecision.CONSUMED
                KeyEvent.ACTION_UP -> {
                    consumedKeyCode = null
                    CompanionBackKeyDecision.CONSUMED
                }
                else -> CompanionBackKeyDecision.PASS_THROUGH
            }
        }
        return when (action) {
            KeyEvent.ACTION_DOWN -> {
                if (repeatCount == 0 && onBackAction()) {
                    consumedKeyCode = keyCode
                    CompanionBackKeyDecision.CONSUMED
                } else {
                    CompanionBackKeyDecision.PASS_THROUGH
                }
            }
            KeyEvent.ACTION_UP -> CompanionBackKeyDecision.PASS_THROUGH
            else -> CompanionBackKeyDecision.PASS_THROUGH
        }
    }
}
