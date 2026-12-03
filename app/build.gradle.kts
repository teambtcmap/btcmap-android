import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}

/*
 * When this build was made, in epoch milliseconds, used by the beta update
 * check to tell one deploy from the next (a beta is rebuilt at one version
 * code). `devtools deploy --android` passes an explicit
 * `-PbtcmapBuildTime=…` so the APK and the manifest it publishes agree; other
 * builds leave it at 0, which never looks newer than a deployed beta.
 */
val buildTime: Long = (findProperty("btcmapBuildTime") as String?)?.toLongOrNull() ?: 0L

plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "org.btcmap"

    compileSdk {
        // MapLibre Compose 0.21.0 requires compileSdk 37.2 or later.
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "org.btcmap"
        minSdk {
            version = release(29)
        }
        targetSdk {
            version = release(37)
        }
        versionCode = 318
        versionName = "1.2.0"

        buildConfigField("long", "BUILD_TIME", "${buildTime}L")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Fail a test that hangs instead of letting the run block forever: a
        // stuck test (a deadlocked coroutine, a Compose wait that never
        // settles) would otherwise wedge the whole instrumentation run.
        testInstrumentationRunnerArguments["timeout_msec"] = "10000"
    }

    testOptions {
        // Espresso interacts with the real UI; leaving window and transition
        // animations enabled makes dialog interactions flaky.
        animationsDisabled = true
    }

    signingConfigs {
        // Release signing is optional: without a keystore in local.properties,
        // release and beta builds are produced unsigned, as per default and
        // expected behaviour in Android apps.
        val keystorePath = localProperties.getProperty("release.keystore.path")
        if (keystorePath != null) {
            create("release") {
                storeFile = rootProject.file(keystorePath)
                storePassword = localProperties.getProperty("release.keystore.password")
                keyAlias = localProperties.getProperty("release.key.alias")
                keyPassword = localProperties.getProperty("release.key.password")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            manifestPlaceholders["appIcon"] = "@drawable/launcher_debug"
            manifestPlaceholders["appName"] = "@string/app_name"
        }

        release {
            manifestPlaceholders["appIcon"] = "@drawable/launcher"
            manifestPlaceholders["appName"] = "@string/app_name"
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = signingConfigs.findByName("release")
        }

        create("beta") {
            initWith(getByName("release"))
            applicationIdSuffix = ".beta"
            versionNameSuffix = "-beta"
            manifestPlaceholders["appIcon"] = "@drawable/launcher_debug"
            manifestPlaceholders["appName"] = "@string/app_name_beta"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        buildConfig = true
        viewBinding = true
    }

    androidResources {
        generateLocaleConfig = true
    }

    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "x86_64")
            isUniversalApk = true
        }
    }

    lint {
        disable += "LogNotTimber"
    }
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
    }
}

dependencies {
    implementation(project(":shared"))
    implementation(project(":ui"))

    implementation(libs.kotlinx.coroutines)

    implementation(libs.androidx.sqlite)
    implementation(libs.androidx.sqlite.framework)
    implementation(libs.androidx.activity)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.core)
    implementation(libs.androidx.fragment)
    implementation(libs.androidx.lifecycle)
    implementation(libs.androidx.recyclerview)
    implementation(libs.androidx.viewpager2)
    implementation(libs.androidx.browser)

    implementation(libs.material)

    implementation(libs.coil)
    implementation(libs.coil.network)
    implementation(libs.coil.svg)

    // Coil's Android artifact pulls okhttp 4.12.0, and AGP's consistent
    // resolution pins the instrumented tests to whatever the app resolves. The
    // OkHttp 5 MockWebServer the androidTest source set uses needs 5.x, so the
    // app pins it up to match.
    implementation(libs.okhttp)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.androidx.sqlite.bundled.jvm)
    testImplementation(libs.mockwebserver)

    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.test.core.ktx)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.espresso.core)
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.mockwebserver)

    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
