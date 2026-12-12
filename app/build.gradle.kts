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

android {
    namespace = "com.gitplay.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.gitplay.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 3
        versionName = "1.1.0-beta"

        buildConfigField("String", "GITHUB_CLIENT_ID", "\"${config("GITHUB_CLIENT_ID")}\"")
        buildConfigField("String", "GITHUB_APP_SLUG", "\"${config("GITHUB_APP_SLUG")}\"")
        // Only used for the device-flow fallback. GitHub Apps ignore scopes (their permissions come from the app's settings);
        // an OAuth App needs them. Space separated, e.g. "repo workflow gist read:org user delete_repo".
        buildConfigField("String", "GITHUB_SCOPES", "\"${config("GITHUB_SCOPES").ifBlank { "repo workflow gist read:org user delete_repo project" }}\"")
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

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    // Installs the precompiled "baseline profiles" that Compose ships, so first launch and first scroll are smooth even for sideloaded APKs.
    implementation(libs.androidx.profileinstaller)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.work.runtime)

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
