import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

base.archivesName = "Simpanin"

// Without this local file the release build still works, but stays unsigned.
val keystore = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.exists()) file.inputStream().use(::load)
}

// Without this key the build still works, but refuses FreeReels links.
val freeReelsSignKey: String = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use(::load)
}.getProperty("freereels.signKey").orEmpty()

val packagedAbis = listOf("arm64-v8a", "armeabi-v7a")

android {
    namespace = "com.downloader.app"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    buildToolsVersion = "36.1.0"

    defaultConfig {
        applicationId = "com.downloader.app"
        minSdk = 29
        targetSdk = 36
        versionCode = 21
        versionName = "1.8.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "FREEREELS_SIGN_KEY", "\"$freeReelsSignKey\"")
    }

    signingConfigs {
        if (!keystore.isEmpty) {
            create("release") {
                storeFile = rootProject.file(keystore.getProperty("storeFile"))
                storePassword = keystore.getProperty("storePassword")
                keyAlias = keystore.getProperty("keyAlias")
                keyPassword = keystore.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            // Lets the test build live next to the real app on one phone.
            applicationIdSuffix = ".debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
    }

    splits {
        abi {
            isEnable = true
            reset()
            include(*packagedAbis.toTypedArray())
            isUniversalApk = false
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    // yt-dlp, Python and FFmpeg are executed from nativeLibraryDir, so they must be extracted on install.
    packaging {
        jniLibs {
            useLegacyPackaging = true
            // The one from trimPython comes before the one in youtubedl-android.
            pickFirsts += "lib/*/libpython.zip.so"
        }
        // Halves the code in the download. Android unpacks it once, while installing.
        dex { useLegacyPackaging = true }
        // Tables for matching names by sound, and a debugging aid. Nothing here uses them.
        resources.excludes += listOf("org/apache/commons/codec/language/**", "DebugProbesKt.bin")
    }

    // The app speaks Indonesian only. English stays as the fallback of the libraries.
    androidResources { localeFilters += listOf("en", "in") }

    testOptions { unitTests { isIncludeAndroidResources = true } }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

val pythonLibrary = configurations.create("pythonLibrary") { isTransitive = false }

val trimPython = tasks.register<TrimPython>("trimPython") {
    library.from(pythonLibrary)
    abis = packagedAbis
}

androidComponents {
    onVariants { it.sources.jniLibs?.addGeneratedSourceDirectory(trimPython, TrimPython::output) }
}

tasks.withType<Test>().configureEach {
    val python = trimPython.flatMap { it.output }
    inputs.dir(python).withPathSensitivity(PathSensitivity.RELATIVE)
    jvmArgumentProviders += CommandLineArgumentProvider { listOf("-DtrimmedPython=${python.get().asFile}") }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)
    implementation(libs.okhttp)
    implementation(libs.coroutines.android)
    implementation(libs.youtubedl.library)
    // Unpacks the Python from trimPython.
    implementation(libs.xz)
    pythonLibrary(variantOf(libs.youtubedl.library) { artifactType("aar") })
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.datastore.preferences)
    implementation(libs.work.runtime)
    implementation(libs.lifecycle.process)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.coil.compose)
    implementation(libs.coil.okhttp)
    implementation(libs.coil.video)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.session)
    implementation(libs.serialization.json)
    implementation(libs.material.icons.core)

    constraints {
        // youtubedl-android and Media3 still ask for versions of these with known security flaws.
        implementation(libs.jackson.databind)
        implementation(libs.commons.compress)
        implementation(libs.commons.io)
        implementation(libs.guava)
    }

    testImplementation(libs.junit)
    testImplementation(libs.commons.compress)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.work.testing)
    androidTestImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.coroutines.test)
}
