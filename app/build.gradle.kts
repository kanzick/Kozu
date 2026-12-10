plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.aboutlibraries.android)
}

val releaseKeystorePath = providers.environmentVariable("ANDROID_KEYSTORE_PATH").orNull
val releaseKeystorePassword = providers.environmentVariable("ANDROID_KEYSTORE_PASSWORD").orNull
val releaseKeyAlias = providers.environmentVariable("ANDROID_KEY_ALIAS").orNull
val releaseKeyPassword = providers.environmentVariable("ANDROID_KEY_PASSWORD").orNull
val hasReleaseSigning =
    listOf(
        releaseKeystorePath,
        releaseKeystorePassword,
        releaseKeyAlias,
        releaseKeyPassword,
    ).all { !it.isNullOrBlank() }

val defaultAppVersionName = "0.0.0"
val appVersionName =
    (project.findProperty("APP_VERSION_NAME") as? String)
        ?.trim()
        ?.takeIf { it.isNotBlank() }
        ?: defaultAppVersionName

val appVersionMatch =
    Regex(
        """^[vV]?(0|[1-9][0-9]?)\.(0|[1-9][0-9]?)(?:\.(0|[1-9][0-9]?))?$""",
    ).matchEntire(appVersionName) ?: throw GradleException(
        "APP_VERSION_NAME must be [v]Major.Minor / [v]Major.Minor.Patch, " +
            "with each component between 0-99 and no leading zeros; got '$appVersionName'.",
    )

val versionMajor = appVersionMatch.groupValues[1].toInt()
val versionMinor = appVersionMatch.groupValues[2].toInt()
val hasVersionPatch = appVersionMatch.groupValues[3].isNotEmpty()
val versionPatch = appVersionMatch.groupValues[3].takeIf { it.isNotEmpty() }?.toInt() ?: 0
val appVersionCode = (
    (versionMajor * 100 + versionMinor) * 101 +
        (if (hasVersionPatch) versionPatch + 2 else 1)
)

android {
    namespace = "vn.kozu"
    compileSdk {
        version =
            release(37) {
                minorApiLevel = 2
            }
    }
    buildToolsVersion = "37.0.0"
    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(requireNotNull(releaseKeystorePath))
                storePassword = requireNotNull(releaseKeystorePassword)
                keyAlias = requireNotNull(releaseKeyAlias)
                keyPassword = requireNotNull(releaseKeyPassword)
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    defaultConfig {
        applicationId = "vn.kozu"
        minSdk = 28
        targetSdk = 37
        versionCode = appVersionCode
        versionName = appVersionName
    }

    buildTypes {
        release {
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
            isMinifyEnabled = true
            isShrinkResources = true

            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    splits {
        abi {
            val isDebugTask =
                gradle.startParameter.taskNames.any {
                    it.contains("Debug", ignoreCase = true)
                }
            isEnable = !isDebugTask
            reset()
            include(
                "arm64-v8a",
                "armeabi-v7a",
                "x86",
                "x86_64",
            )
            isUniversalApk = !isDebugTask
        }
    }

    packaging {
        jniLibs {
            keepDebugSymbols +=
                setOf(
                    "**/libandroidx.graphics.path.so",
                    "**/libdatastore_shared_counter.so",
                    "**/librealmc.so",
                )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        aidl = true
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }

    sourceSets.getByName("test").kotlin.directories.add("src/gameplayTest/kotlin")
    sourceSets.getByName("test").kotlin.directories.add("src/skinTest/kotlin")

    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }
}

tasks.configureEach {
    if (
        name.contains("Release", ignoreCase = true) &&
        (
            name.startsWith("assemble", ignoreCase = true) ||
                name.startsWith("package", ignoreCase = true)
        )
    ) {
        doFirst {
            if (!hasReleaseSigning) {
                throw GradleException(
                    "Cannot build Release APK without a valid release signing configuration.",
                )
            }
        }
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.animation)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.ui)
    implementation(libs.androidx.media3.session)
    implementation(libs.androidx.media3.datasource.okhttp)
    implementation(libs.androidx.media3.database)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.retrofit)
    implementation(libs.retrofit.gson)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging)
    implementation(libs.coroutines.android)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    implementation(libs.androidx.palette)
    implementation(libs.androidx.graphics.shapes)
    implementation(libs.kyant.backdrop)
    implementation(libs.coil.compose)
    implementation(libs.coil.network)
    implementation(libs.androidx.profileinstaller)
    implementation(libs.reorderables)
    implementation(libs.aboutlibraries.core)
    implementation(libs.jsoup)
    implementation(libs.realm.library.base)
    implementation(libs.shizuku.api)
    implementation(libs.shizuku.provider)
    implementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.junit)
    testImplementation("org.robolectric:robolectric:4.14.1")
    // Robolectric's bundled ASM cannot read Java 27 classes.
    testImplementation("org.ow2.asm:asm:9.10.1")
    debugImplementation(libs.androidx.compose.ui.tooling)
}
