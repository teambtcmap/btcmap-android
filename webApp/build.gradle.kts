@file:OptIn(org.jetbrains.compose.ExperimentalComposeLibrary::class)

import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.jetbrains.compose)
    alias(libs.plugins.compose.compiler)
}

kotlin {
    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        browser {
            commonWebpackConfig {
                outputFileName = "btcmap.js"
            }
        }
        binaries.executable()
    }

    sourceSets {
        getByName("wasmJsMain") {
            dependencies {
                implementation(project(":shared"))
                implementation(project(":ui"))
                implementation(compose.runtime)
                implementation(compose.ui)
                implementation(compose.foundation)
                implementation(compose.material3)
                implementation(libs.androidx.sqlite)
                // The browser has no bundled SQLite: the connection is a Web
                // Worker implementing androidx.sqlite's worker protocol.
                implementation(libs.androidx.sqlite.web)
                implementation(libs.ktor.client.core)
                implementation(libs.ktor.client.js)
                implementation(libs.kotlinx.coroutines.core)
                implementation(libs.kotlinx.datetime)
                implementation(libs.kotlinx.browser)
                implementation(libs.coil.compose)
                implementation(libs.coil.network.ktor3)
                implementation(libs.coil.svg)
                // The SQLite build the database worker loads. Its JS and wasm
                // files are copied next to the worker script below.
                implementation(npm("@sqlite.org/sqlite-wasm", "3.54.1-build1"))
            }
        }
    }
}

/**
 * The Material Symbols typeface the icon ligatures need, shared with the Android
 * app instead of being copied into this module. The host loads it from
 * `material-symbols.ttf`, so it is served beside `index.html`.
 */
val iconFontDir = layout.buildDirectory.dir("generated/iconFont")

val copyIconFont = tasks.register<Copy>("copyIconFont") {
    from(rootProject.file("app/src/main/assets")) {
        include("material-symbols-outlined-*.ttf")
        rename { "material-symbols.ttf" }
    }
    into(iconFontDir)
}

/**
 * The same snapshots Android and desktop seed from, served to the web app so a
 * fresh install does not have to download every place, area, comment and event
 * from the API before the map is usable. They are fetched only when the local
 * database has not been seeded yet.
 */
val bundlesDir = layout.buildDirectory.dir("generated/bundles")

val copyBundles = tasks.register<Copy>("copyBundles") {
    from(rootProject.file("app/src/main/assets")) {
        include(
            "bundled-places.json",
            "bundled-events.json",
            "bundled-comments.json",
            "bundled-areas.json",
        )
    }
    into(bundlesDir.map { it.dir("bundles") })
}

/**
 * `sqlite3.mjs` and `sqlite3.wasm`, the browser build the database worker
 * imports. They are served beside the worker script rather than webpack-bundled,
 * so the worker can be a plain static file.
 */
val sqliteWasmDir = layout.buildDirectory.dir("generated/sqliteWasm")

val copySqliteWasm = tasks.register<Copy>("copySqliteWasm") {
    dependsOn(":kotlinWasmNpmInstall")
    from(rootProject.layout.projectDirectory.dir("build/wasm/node_modules/@sqlite.org/sqlite-wasm/dist")) {
        include("index.mjs", "sqlite3.wasm", "sqlite3-opfs-async-proxy.js")
        rename { if (it == "index.mjs") "sqlite3.mjs" else it }
    }
    into(sqliteWasmDir)
}

kotlin.sourceSets.getByName("wasmJsMain").resources.srcDir(iconFontDir)
kotlin.sourceSets.getByName("wasmJsMain").resources.srcDir(sqliteWasmDir)
kotlin.sourceSets.getByName("wasmJsMain").resources.srcDir(bundlesDir)

tasks.named("wasmJsProcessResources") {
    dependsOn(copyIconFont, copySqliteWasm, copyBundles)
}
