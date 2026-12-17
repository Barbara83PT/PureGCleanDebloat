package io.pureg.cleanyourtv.cleanyourtv

/**
 * Snapshot offline embutido no APK com as listas de referência do `Gathin23/cleanyourtv`
 * para funcionamento imediato mesmo sem acesso à internet.
 */
object CleanYourTvCatalogDefaults {

    fun baselineCatalog(): CleanYourTvCatalog {
        val chromecast4kSafe = listOf(
            "com.google.android.feedback",
            "com.android.tv.feedbackconsent",
            "com.google.android.tv.remotecontrol.logging",
            "com.google.android.apps.tv.netoscope",
            "com.google.android.federatedcompute",
            "com.google.android.ondevicepersonalization.services",
            "com.google.android.adservices.api",
            "com.google.android.ext.adservices.api",
        )
        val chromecast4kKeepCast = chromecast4kSafe + listOf(
            "com.google.android.play.games",
            "com.google.android.videos",
            "com.android.printspooler",
            "com.google.android.marvin.talkback",
        )
        val chromecast4kFull = chromecast4kKeepCast + listOf(
            "com.google.android.apps.tv.dreamx",
            "com.google.android.backdrop",
        )

        val streamerKeepCast = listOf(
            "com.google.android.feedback",
            "com.android.tv.feedbackconsent",
            "com.google.android.tv.remotecontrol.logging",
            "com.google.android.adservices.api",
            "com.google.android.ext.adservices.api",
        )
        val streamerFull = streamerKeepCast + listOf(
            "com.google.android.federatedcompute",
            "com.google.android.ondevicepersonalization.services",
            "com.google.android.play.games",
            "com.google.android.videos",
            "com.google.android.marvin.talkback",
        )

        val chromecastHdFull = chromecast4kFull + listOf(
            "android.autoinstalls.config.google.gtvpai",
        )

        val tclPackages = listOf(
            "com.google.android.tvrecommendations",
            "com.tcl.tvhealth",
            "com.tcl.partner.custom",
            "com.tcl.usercenter",
            "com.tcl.appmarket2",
        )
        val sonyPackages = listOf(
            "com.google.android.tvrecommendations",
            "com.sony.dtv.braviapromos",
            "com.sony.dtv.demomode",
            "tv.samba.ssm",
        )
        val xiaomiPackages = listOf(
            "com.google.android.tvrecommendations",
            "com.xiaomi.mitv.shop",
            "com.xiaomi.mitv.mediaexplorer",
            "com.miui.systemAdSolution",
        )
        val philipsPackages = listOf(
            "com.google.android.tvrecommendations",
            "org.droidtv.nettvbrowser",
            "org.droidtv.demome",
        )
        val hisensePackages = listOf(
            "com.google.android.tvrecommendations",
            "com.hisense.store",
            "com.hisense.vidaa.recommendation",
            "tv.samba.ssm",
        )
        val nvidiaPackages = listOf(
            "com.google.android.tvrecommendations",
            "com.nvidia.tegrazone3",
            "com.nvidia.shield.welcome",
            "com.google.android.feedback",
        )
        val onnPackages = chromecast4kSafe + listOf(
            "com.google.android.tvrecommendations",
            "com.google.android.play.games",
            "com.google.android.videos",
        )

        val universalSafe = listOf(
            "com.google.android.feedback",
            "com.android.tv.feedbackconsent",
            "com.google.android.tv.remotecontrol.logging",
            "com.google.android.apps.tv.netoscope",
            "com.google.android.federatedcompute",
            "com.google.android.ondevicepersonalization.services",
            "com.google.android.adservices.api",
            "com.google.android.ext.adservices.api",
            "com.google.android.tvrecommendations",
            "com.google.android.leanbacklauncher.recommendations",
            "tv.samba.ssm",
        )

        val universalHard = universalSafe + listOf(
            "com.google.android.play.games",
            "com.google.android.videos",
            "com.android.printspooler",
            "com.google.android.marvin.talkback",
            "com.google.android.apps.tv.dreamx",
            "com.google.android.backdrop",
            "com.google.android.katniss",
            "com.netflix.partner.activation",
        )

        return CleanYourTvCatalog(
            commitSha = "offline-baseline",
            etag = null,
            syncedAtMillis = 0L,
            profiles = listOf(
                CleanYourTvDeviceProfile(
                    slug = "google-chromecast-gtv-4k",
                    tvName = "Google Chromecast with Google TV 4K (sabrina)",
                    brand = "Google",
                    os = "Google TV 14",
                    notes = "debloat-keep-cast.txt mantém Cast e setupwraith; debloat.txt adiciona dreamx e backdrop",
                    packages = chromecast4kKeepCast,
                    variants = listOf(
                        CleanYourTvListVariant(CleanYourTvDeviceProfile.KEEP_CAST_FILE_NAME, chromecast4kKeepCast),
                        CleanYourTvListVariant(CleanYourTvDeviceProfile.DEFAULT_LIST_FILE_NAME, chromecast4kFull),
                    ),
                ),
                CleanYourTvDeviceProfile(
                    slug = "google-chromecast-gtv-hd",
                    tvName = "Google Chromecast with Google TV HD (boreal)",
                    brand = "Google",
                    os = "Google TV 14",
                    notes = "Telemetria Google e apps pré-instaladas",
                    packages = chromecastHdFull,
                    variants = listOf(
                        CleanYourTvListVariant(CleanYourTvDeviceProfile.DEFAULT_LIST_FILE_NAME, chromecastHdFull),
                    ),
                ),
                CleanYourTvDeviceProfile(
                    slug = "google-tv-streamer-4k-kirkwood",
                    tvName = "Google TV Streamer 4K (kirkwood, GZRNL)",
                    brand = "Google",
                    os = "Google TV 14",
                    notes = "debloat-keep-cast.txt preserva Cast e launcher stock",
                    packages = streamerKeepCast,
                    variants = listOf(
                        CleanYourTvListVariant(CleanYourTvDeviceProfile.KEEP_CAST_FILE_NAME, streamerKeepCast),
                        CleanYourTvListVariant(CleanYourTvDeviceProfile.DEFAULT_LIST_FILE_NAME, streamerFull),
                    ),
                ),
                CleanYourTvDeviceProfile(
                    slug = "tcl-google-tv",
                    tvName = "TCL Google TV",
                    brand = "TCL",
                    os = "Google TV",
                    notes = "Telemetria TCL e recomendações",
                    packages = tclPackages,
                    variants = listOf(
                        CleanYourTvListVariant(CleanYourTvDeviceProfile.DEFAULT_LIST_FILE_NAME, tclPackages),
                    ),
                ),
                CleanYourTvDeviceProfile(
                    slug = "sony-bravia-tv",
                    tvName = "Sony BRAVIA Android / Google TV",
                    brand = "Sony",
                    os = "Google TV",
                    notes = "Serviços promocionais e recomendações Sony / Samba",
                    packages = sonyPackages,
                    variants = listOf(
                        CleanYourTvListVariant(CleanYourTvDeviceProfile.DEFAULT_LIST_FILE_NAME, sonyPackages),
                    ),
                ),
                CleanYourTvDeviceProfile(
                    slug = "xiaomi-android-tv",
                    tvName = "Xiaomi Mi TV / Mi Box",
                    brand = "Xiaomi",
                    os = "Android TV",
                    notes = "Analytics e serviços opcionais Xiaomi",
                    packages = xiaomiPackages,
                    variants = listOf(
                        CleanYourTvListVariant(CleanYourTvDeviceProfile.DEFAULT_LIST_FILE_NAME, xiaomiPackages),
                    ),
                ),
                CleanYourTvDeviceProfile(
                    slug = "philips-android-tv",
                    tvName = "Philips Android / Google TV",
                    brand = "Philips",
                    os = "Android TV",
                    notes = "Promoções Philips e recomendações",
                    packages = philipsPackages,
                    variants = listOf(
                        CleanYourTvListVariant(CleanYourTvDeviceProfile.DEFAULT_LIST_FILE_NAME, philipsPackages),
                    ),
                ),
                CleanYourTvDeviceProfile(
                    slug = "hisense-google-tv",
                    tvName = "Hisense Android / Google TV",
                    brand = "Hisense",
                    os = "Google TV",
                    notes = "Telemetria Hisense, loja e recomendações",
                    packages = hisensePackages,
                    variants = listOf(
                        CleanYourTvListVariant(CleanYourTvDeviceProfile.DEFAULT_LIST_FILE_NAME, hisensePackages),
                    ),
                ),
                CleanYourTvDeviceProfile(
                    slug = "nvidia-shield-tv-pro-2019",
                    tvName = "NVIDIA SHIELD Android TV",
                    brand = "NVIDIA",
                    os = "Android TV 11",
                    notes = "Recomendações e apps opcionais NVIDIA",
                    packages = nvidiaPackages,
                    variants = listOf(
                        CleanYourTvListVariant(CleanYourTvDeviceProfile.DEFAULT_LIST_FILE_NAME, nvidiaPackages),
                    ),
                ),
                CleanYourTvDeviceProfile(
                    slug = "onn-4k-pro-gen2",
                    tvName = "Onn Google TV 4K / Pro",
                    brand = "Onn",
                    os = "Google TV 12",
                    notes = "Telemetria Google e recomendações",
                    packages = onnPackages,
                    variants = listOf(
                        CleanYourTvListVariant(CleanYourTvDeviceProfile.DEFAULT_LIST_FILE_NAME, onnPackages),
                    ),
                ),
            ),
            universalSafePackages = universalSafe,
            universalHardPackages = universalHard,
        )
    }
}
