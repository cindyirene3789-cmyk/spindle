import org.jetbrains.kotlin.gradle.dsl.JvmTarget

/*
 * Spindle for Mac and Windows: Compose for Desktop on the JVM. Reuses the YouTube Music
 * client and lyrics in :shared and the player screens in :sharedUi; everything
 * Android-only (ExoPlayer, Room, widgets) has a desktop stand-in here.
 */
plugins {
    id("org.jetbrains.kotlin.jvm")
    id("org.jetbrains.compose")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

/* FFmpeg decodes the streams (Opus/WebM and AAC/M4A); Java Sound plays the PCM. */
val javacpp = "1.5.11"
val ffmpegNative = "7.1-$javacpp"
// The native FFmpeg build for the machine doing the packaging: a .dmg is built on a Mac,
// an .msi on Windows, and each carries only its own system's libraries.
val buildOs = System.getProperty("os.name").lowercase()
val nativePlatform = when {
    buildOs.startsWith("mac") -> if (System.getProperty("os.arch") == "aarch64") "macosx-arm64" else "macosx-x86_64"
    buildOs.startsWith("windows") -> "windows-x86_64"
    else -> "linux-x86_64"
}

// Windows stays on Compose 1.10.3 / Skia 0.9 and other systems move to 1.12 / Skia 0.15
// (CMP_DESKTOP in sharedUi/build.gradle.kts, same test). The share video's few Skia calls
// that changed between them live in one small file per version.
kotlin.sourceSets.getByName("main").kotlin.srcDir(
    if (buildOs.startsWith("windows")) "src/skia09/kotlin" else "src/skia015/kotlin",
)

dependencies {
    implementation(project(":sharedUi"))
    implementation(compose.desktop.currentOs)
    // :shared compiles against NewPipe and leaves the runtime jar to each app. The phone
    // strips one class to patch it for old Android; a desktop JVM has the method that
    // patch works around, so the plain artifact is right here.
    implementation("com.github.TeamNewPipe:NewPipeExtractor:v0.26.3")
    implementation("org.bytedeco:javacv:$javacpp") { isTransitive = false }
    implementation("org.bytedeco:javacpp:$javacpp")
    implementation("org.bytedeco:javacpp:$javacpp:$nativePlatform")
    implementation("org.bytedeco:ffmpeg:$ffmpegNative")
    implementation("org.bytedeco:ffmpeg:$ffmpegNative:$nativePlatform")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.10.2")
    // Coil only fetches from the network with a network module; the phone adds its own.
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.0.4")
    testImplementation(kotlin("test"))
    testImplementation("junit:junit:4.13.2")
    testImplementation(compose.desktop.uiTestJUnit4)
}

compose.desktop {
    application {
        mainClass = "com.cindy.spindle.desktop.MainKt"
        jvmArgs += listOf("-Xmx1g", "-Dapple.awt.application.appearance=NSAppearanceNameDarkAqua")
        nativeDistributions {
            targetFormats(
                org.jetbrains.compose.desktop.application.dsl.TargetFormat.Dmg,
                org.jetbrains.compose.desktop.application.dsl.TargetFormat.Msi,
            )
            // suggestRuntimeModules, plus what libraries load by name at run time:
            // elliptic-curve TLS for HTTPS, DNS, dates and locale data.
            modules(
                "java.instrument", "java.management", "java.net.http", "jdk.dynalink", "jdk.unsupported",
                "jdk.crypto.ec", "java.naming", "java.sql", "java.prefs", "java.scripting", "jdk.localedata",
            )
            packageName = "Spindle"
            packageVersion = rootProject.extra["bitchordVersionName"] as String
            description = "Free music player"
            copyright = "GNU GPL v3"
            macOS {
                bundleID = "com.cindy.spindle.desktop"
                iconFile.set(project.file("icons/Spindle.icns"))
                dockName = "Spindle"
                appCategory = "public.app-category.music"
            }
            windows {
                iconFile.set(project.file("icons/Spindle.ico"))
                menuGroup = "Spindle"
                shortcut = true
                dirChooser = true
                // Installs for the signed-in user only, so no administrator password is needed.
                perUserInstall = true
                // Fixed for good: Windows uses it to recognise a newer Spindle as an update to this one.
                upgradeUuid = "6d622aa4-d12c-42ec-b291-52750ba2aa63"
            }
        }
    }
}

// The screen tour plays real songs over the network, so it runs only when asked: -PuiTour=<folder for the pictures>
tasks.test {
    systemProperty("spindle.uiTour", (project.findProperty("uiTour") as String?) ?: "")
    // Share clip frames as pictures, to look at by eye: -PshareLooks=<folder>
    (project.findProperty("shareLooks") as String?)?.let { systemProperty("shareLooks", it) }
    // Tests never save into the listener's real downloads folder.
    systemProperty("spindle.downloadsDir", layout.buildDirectory.dir("test-downloads").get().asFile.absolutePath)
}

// The GPL travels inside the app (no click-through screen on the .dmg: the GPL asks no one to accept it to use the app).
tasks.processResources {
    from(rootProject.file("LICENSE")) { rename { "LICENSE.txt" } }
}
