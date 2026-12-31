import java.io.File
import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "io.pureg.cleanyourtv"
    compileSdk = 36

    defaultConfig {
        applicationId = "io.pureg.cleandebloat"
        minSdk = 26
        targetSdk = 36
        versionCode = 1016
        versionName = "0.1.9"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        val officialCertSha256 = (
            System.getenv("PUREG_COMPANION_CERT_SHA256")
                ?: System.getenv("PUREG_WIDGET_CERT_SHA256")
                ?: ""
            ).replace("\"", "")
        buildConfigField(
            "String",
            "OFFICIAL_COMPANION_CERT_SHA256",
            "\"$officialCertSha256\"",
        )

        val updateRepo = (
            System.getenv("PUREG_CLEAN_DEBLOAT_UPDATE_REPO")
                ?: System.getenv("CLEANYOURTV_UPDATE_REPO")
                ?: "Barbara83PT/PureGCleanDebloat"
            ).replace("\"", "")
        buildConfigField(
            "String",
            "GITHUB_UPDATE_REPO",
            "\"$updateRepo\"",
        )
    }

    val resolvedReleaseSigning: Properties? = run {
        val envStore = System.getenv("PURE_G_KEYSTORE")?.takeIf { it.isNotBlank() }
        val envStorePass = System.getenv("PURE_G_KEYSTORE_PASS")?.takeIf { it.isNotBlank() }
        val envAlias = System.getenv("PURE_G_KEY_ALIAS")?.takeIf { it.isNotBlank() }
        val envKeyPass = System.getenv("PURE_G_KEY_PASS")?.takeIf { it.isNotBlank() } ?: envStorePass

        if (envStore != null && envStorePass != null && envAlias != null && envKeyPass != null) {
            val envStoreFile = File(envStore).let {
                if (it.isAbsolute) it else rootProject.file(envStore)
            }
            if (envStoreFile.exists()) {
                return@run Properties().apply {
                    setProperty("storeFile", envStoreFile.canonicalPath)
                    setProperty("storePassword", envStorePass)
                    setProperty("keyAlias", envAlias)
                    setProperty("keyPassword", envKeyPass)
                }
            }
        }

        val candidates = listOfNotNull(
            System.getenv("PURE_G_SIGNING_PROPS")?.takeIf { it.isNotBlank() }?.let { path ->
                File(path).let { if (it.isAbsolute) it else rootProject.file(path) }
            },
            File(
                System.getProperty("user.home"),
                ".pureg-assinaturas/pureg-launcher/signing.properties",
            ),
            rootProject.file("signing.properties"),
        )
        val propsFile = candidates.firstOrNull { it.exists() } ?: return@run null
        val loaded = Properties().apply {
            propsFile.inputStream().use { load(it) }
        }
        val rawStore = loaded.getProperty("storeFile")?.trim().orEmpty()
        val storePassword = loaded.getProperty("storePassword")?.trim().orEmpty()
        val keyAlias = loaded.getProperty("keyAlias")?.trim().orEmpty()
        val keyPassword = loaded.getProperty("keyPassword")?.trim()?.ifEmpty { null } ?: storePassword
        if (rawStore.isEmpty() || storePassword.isEmpty() || keyAlias.isEmpty()) {
            return@run null
        }
        val rawFile = File(rawStore)
        val resolvedStore = if (rawFile.isAbsolute) {
            rawFile
        } else {
            File(propsFile.parentFile, rawStore)
        }
        if (!resolvedStore.exists()) {
            return@run null
        }
        Properties().apply {
            setProperty("storeFile", resolvedStore.canonicalPath)
            setProperty("storePassword", storePassword)
            setProperty("keyAlias", keyAlias)
            setProperty("keyPassword", keyPassword)
        }
    }

    if (resolvedReleaseSigning != null) {
        signingConfigs {
            create("release") {
                storeFile = File(resolvedReleaseSigning.getProperty("storeFile"))
                storePassword = resolvedReleaseSigning.getProperty("storePassword")
                keyAlias = resolvedReleaseSigning.getProperty("keyAlias")
                keyPassword = resolvedReleaseSigning.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            if (resolvedReleaseSigning != null) {
                signingConfig = signingConfigs.getByName("release")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
        aidl = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(project(":core-adb"))
    implementation(project(":core-cleanyourtv"))

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    debugImplementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material.icons.core)

    implementation(libs.androidx.tv.material)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.conscrypt.android)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.org.json)
}
