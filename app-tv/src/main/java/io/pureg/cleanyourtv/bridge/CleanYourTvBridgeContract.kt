package io.pureg.cleanyourtv.bridge

/**
 * Contrato oficial partilhado entre a PureG Launcher (`io.pureg.launcher`)
 * e o complemento independente PureG Clean Debloat (`io.pureg.cleandebloat`).
 */
object CleanYourTvBridgeContract {
    const val COMPANION_PACKAGE = "io.pureg.cleandebloat"
    const val COMPANION_DEBUG_PACKAGE = "io.pureg.cleandebloat.debug"

    const val LAUNCHER_PACKAGE = "io.pureg.launcher"
    const val LAUNCHER_DEBUG_PACKAGE = "io.pureg.launcher.debug"

    const val ACTION_BRIDGE_SERVICE = "io.pureg.cleandebloat.action.BRIDGE_SERVICE"
    const val ACTION_OPEN_PANEL = "io.pureg.cleandebloat.action.OPEN_PANEL"
    const val PERMISSION_BRIDGE_SERVICE = "io.pureg.cleandebloat.permission.BRIDGE_SERVICE"

    const val EXTRA_HOST_PACKAGE = "extra_host_package"
    const val EXTRA_THEME_PROFILE = "extra_theme_profile"
    const val EXTRA_THEME_MODE = "extra_theme_mode"
    const val EXTRA_LANGUAGE_TAG = "extra_language_tag"
    const val EXTRA_ULTRA_LIGHT = "extra_ultra_light"
    const val EXTRA_INITIAL_TAB = "extra_initial_tab"

    const val TAB_OVERVIEW = "overview"
    const val TAB_MONITOR = "monitor"
    const val TAB_PACKAGES = "packages"
    const val TAB_HOME = "home"
    const val TAB_ADB = "adb"

    // Chaves de Bundle devolvido por getStatus()
    const val KEY_ADB_STATUS = "adb_status"
    const val KEY_ACTIVE_ENDPOINT = "active_endpoint"
    const val KEY_HAS_WRITE_SECURE_SETTINGS = "has_write_secure_settings"
    const val KEY_HAS_READ_TV_LISTINGS = "has_read_tv_listings"
    const val KEY_IS_PUREG_DEFAULT_HOME = "is_pureg_default_home"
    const val KEY_COMPANION_VERSION_NAME = "companion_version_name"
    const val KEY_COMPANION_VERSION_CODE = "companion_version_code"

    // Chaves de Bundle devolvido por queryWatchNext()
    const val KEY_WATCH_NEXT_JSON = "watch_next_json"
    const val KEY_ADB_DIAGNOSTIC_SUMMARY = "diagnostic_summary"
    const val KEY_ADB_ERROR_DETAILS = "error_details"
    const val KEY_WATCH_NEXT_RAW_COUNT = "watch_next_raw_count"
    const val KEY_PREVIEW_RAW_COUNT = "preview_raw_count"
    const val KEY_CHANNEL_RAW_COUNT = "channel_raw_count"
}
