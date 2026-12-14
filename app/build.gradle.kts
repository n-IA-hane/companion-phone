// Modified by n-IA-hane for Companion Phone, an independent Android build. See NOTICE.
plugins {
    alias(libs.plugins.homeassistant.android.application)
    alias(libs.plugins.homeassistant.android.flavor)
    alias(libs.plugins.homeassistant.android.dependencies)
    alias(libs.plugins.kotlin.parcelize)
}

android {
    useLibrary("android.car")

    defaultConfig {
        manifestPlaceholders["sentryRelease"] = "$applicationId@$versionName"
        manifestPlaceholders["sentryDsn"] = System.getenv("SENTRY_DSN") ?: ""

        testInstrumentationRunner = "io.homeassistant.companion.android.util.HAAndroidJUnitRunner"

        bundle {
            language {
                // We want to keep the translations in the final AAB for all the language
                enableSplit = false
            }
        }
    }

    productFlavors {
        named("minimal") {
            applicationId = "io.github.niahane.companionphone"
            applicationIdSuffix = ""
            versionName = "2026.12.0-test.2"
            versionNameSuffix = ""
            versionCode = System.getenv("VERSION_CODE")?.toIntOrNull() ?: 202612002
        }
    }

    buildTypes {
        debug {
            // Required for HWASan wrap.sh to be included uncompressed in the APK
            // See https://developer.android.com/ndk/guides/hwasan
            packaging {
                jniLibs {
                    useLegacyPackaging = true
                }
            }
        }
    }

    lint {
        // Until we fully migrate to Material3 this lint issue is too verbose https://github.com/home-assistant/android/issues/5420
        disable += listOf("UsingMaterialAndMaterial3Libraries")
    }
}

aboutLibraries {
    collect {
        // Third-party assets that are not Gradle dependencies (e.g. the Assist listening chime)
        configPath = rootProject.file("config/aboutlibraries")
    }
}

dependencies {
    // Most of the dependencies are coming from the convention plugin to avoid duplication with `:automotive` module.
    "fullImplementation"(libs.car.projected)
    ksp(project(":provides-sensor-processor"))
}

// The phone build receives local push over the authenticated Home Assistant WebSocket.
tasks.matching { it.name.startsWith("processMinimal") && it.name.endsWith("GoogleServices") }.configureEach {
    enabled = false
}
