import com.android.build.api.artifact.SingleArtifact
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// -Pfdroid: F-Droid's build. F-Droid delivers updates itself, so Deckard's own update
// (GitHub download + REQUEST_INSTALL_PACKAGES) is left out, and F-Droid signs the APK.
val fdroid = providers.gradleProperty("fdroid").isPresent

// Deckard's release key, kept outside the repository: a folder with signing.properties (storeFile,
// storePassword, keyAlias, keyPassword) and the key store. -PdeckardKeys=… for another folder.
val keysDir = file(providers.gradleProperty("deckardKeys").getOrElse(System.getProperty("user.home") + "/Keys/deckard"))
val keys = Properties().apply {
    providers.fileContents(layout.projectDirectory.file(keysDir.path + "/signing.properties")).asText.orNull?.let { load(it.reader()) }
}

android {
    namespace = "app.deckard"
    compileSdk = 36
    ndkVersion = "27.0.12077973"

    defaultConfig {
        applicationId = "app.deckard"
        minSdk = 30          // "All files access" (MANAGE_EXTERNAL_STORAGE) is Android 11+
        // retroshelf.org's client ID for Deckard: -PretroshelfClientId=… or ~/.gradle/gradle.properties.
        // Empty (RetroShelf hidden in Settings) until one is set.
        buildConfigField("String", "RETROSHELF_CLIENT_ID", "\"" + (project.findProperty("retroshelfClientId") as String? ?: "") + "\"")
        targetSdk = 36
        buildConfigField("boolean", "SELF_UPDATE", (!fdroid).toString())
        versionCode = 49
        versionName = "0.45"
        // The built-in player and its cores are 64-bit ARM only (handhelds).
        ndk { abiFilters += "arm64-v8a" }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.31.6"
        }
    }

    signingConfigs {
        create("deckard") {
            storeFile = File(keysDir, keys.getProperty("storeFile") ?: "deckard-release.p12")
            storePassword = keys.getProperty("storePassword")
            keyAlias = keys.getProperty("keyAlias")
            keyPassword = keys.getProperty("keyPassword")
        }
    }

    buildTypes {
        debug {
            // The same key when it's here, so debug and release install over each other.
            if (keys.isNotEmpty()) signingConfig = signingConfigs.getByName("deckard")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            // Without the key the build stops here: an APK signed with another one can't
            // update Deckard. F-Droid signs its own build.
            if (!fdroid) signingConfig = signingConfigs.getByName("deckard")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // The install permission only in builds that update themselves.
    if (!fdroid) listOf("debug", "release").forEach { sourceSets.getByName(it).manifest.srcFile("src/selfupdate/AndroidManifest.xml") }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

// After assembling, copy the APK to build/outputs/deckard/ with the version in
// its name: deckard-<version>.apk (release) or deckard-<version>-debug.apk (debug).
val appVersion = android.defaultConfig.versionName ?: "dev"
androidComponents {
    onVariants { variant ->
        val suffix = if (variant.buildType == "release") "" else "-${variant.name}"
        val cap = variant.name.replaceFirstChar { it.uppercase() }
        val copyApk = tasks.register<Copy>("copy${cap}VersionedApk") {
            from(variant.artifacts.get(SingleArtifact.APK)) { include("*.apk") }
            into(layout.buildDirectory.dir("outputs/deckard"))
            rename(".*\\.apk", "deckard-$appVersion$suffix.apk")
        }
        tasks.matching { it.name == "assemble$cap" }.configureEach { finalizedBy(copyApk) }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.08.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.2")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("io.coil-kt.coil3:coil-compose:3.3.0")
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.3.0")
    // QR code for linking retroshelf from a phone.
    implementation("com.google.zxing:core:3.5.3")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
