import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

fun config(name: String): String =
    (localProps.getProperty(name) ?: (findProperty(name) as String?) ?: "").trim().trim('"', '\'')

// Version and "What's new" come from web/releases/*.md. Do not hardcode them here (see VERSIONING.md).
val releaseDir = rootProject.layout.projectDirectory.dir("web/releases")
val heading = releaseDir.file("app.md").asFile.readLines().first { it.startsWith("## ") }
val (major, minor, patch, stage, n) = requireNotNull(
    Regex("""^## v(\d+)\.(\d+)\.(\d+)(?:-(alpha|beta|rc)\.(\d+))?(?: — \S+)?$""").find(heading),
) { "Bad version heading in web/releases/app.md: $heading" }.destructured
// Always increases: alpha < beta < rc < stable.
val stageCode = when (stage) { "alpha" -> n.toInt(); "beta" -> 30 + n.toInt(); "rc" -> 60 + n.toInt(); else -> 99 }

/** Packs only the newest release of the app and of the website into the APK. */
abstract class ReleaseAssets : DefaultTask() {
    @get:InputDirectory abstract val source: DirectoryProperty
    @get:OutputDirectory abstract val output: DirectoryProperty

    @TaskAction
    fun generate() = listOf("app", "web").forEach { name ->
        val lines = source.file("$name.md").get().asFile.readLines().dropWhile { !it.startsWith("## ") }
        val latest = listOf(lines.first()) + lines.drop(1).takeWhile { !it.startsWith("## ") }
        output.file("release-$name.md").get().asFile.writeText(latest.joinToString("\n"))
    }
}

androidComponents {
    onVariants { variant ->
        val task = tasks.register<ReleaseAssets>("releaseAssets${variant.name}") { source.set(releaseDir) }
        variant.sources.assets?.addGeneratedSourceDirectory(task, ReleaseAssets::output)
    }
}

android {
    namespace = "com.gitplay.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.gitplay.app"
        minSdk = 26
        targetSdk = 36
        versionCode = major.toInt() * 1_000_000 + minor.toInt() * 10_000 + patch.toInt() * 100 + stageCode
        versionName = heading.removePrefix("## v").substringBefore(" ")

        buildConfigField("String", "GITHUB_CLIENT_ID", "\"${config("GITHUB_CLIENT_ID")}\"")
        buildConfigField("String", "GITHUB_APP_SLUG", "\"${config("GITHUB_APP_SLUG")}\"")
        // Only used for the device-flow fallback. GitHub Apps ignore scopes (their permissions come from the app's settings);
        // an OAuth App needs them. Space separated, e.g. "repo workflow gist read:org user delete_repo".
        buildConfigField("String", "GITHUB_SCOPES", "\"${config("GITHUB_SCOPES").ifBlank { "repo workflow gist write:org admin:org user delete_repo project" }}\"")
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        resources {
            // The archive libraries each ship licence files and multi-release module descriptors that would clash when merged.
            excludes += setOf("META-INF/LICENSE*", "META-INF/NOTICE*", "META-INF/DEPENDENCIES", "META-INF/versions/**")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.icons.core)
    debugImplementation(libs.compose.ui.tooling)
    testImplementation(libs.junit)

    // Hinge and fold position, for foldables and dual-screen phones.
    implementation("androidx.window:window:1.3.0")
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    // Installs the precompiled "baseline profiles" that Compose ships, so first launch and first scroll are smooth even for sideloaded APKs.
    implementation(libs.androidx.profileinstaller)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.work.runtime)
    // App lock: BiometricPrompt (fingerprint, face, or the phone's PIN / pattern / password as the fallback).
    implementation(libs.androidx.biometric)

    implementation(libs.kotlinx.serialization.json)
    implementation(libs.retrofit)
    implementation(libs.retrofit.kotlinx.serialization)
    implementation(libs.okhttp)

    // Upload screen: tar / tar.gz / tar.bz2 / tar.xz / 7z (commons-compress + xz), password-protected zip (zip4j), rar (junrar)
    implementation(libs.commons.compress)
    implementation(libs.xz)
    implementation(libs.zip4j)
    implementation(libs.junrar)

    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
}
