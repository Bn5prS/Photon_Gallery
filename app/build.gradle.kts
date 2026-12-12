import java.io.FileInputStream
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
    alias(libs.plugins.androidx.baselineprofile)
}

val ktlintCli = configurations.create("ktlintCli")

dependencies {
    ktlintCli("com.pinterest.ktlint:ktlint-cli:1.8.0:all")
}

val ktlintSourcePatterns = listOf(
    "src/main/java/**/*.kt",
    "src/test/java/**/*.kt",
    "../benchmark/src/main/java/**/*.kt"
)

tasks.register<JavaExec>("ktlintCheck") {
    group = "verification"
    description = "Check Kotlin sources with ktlint."
    classpath = ktlintCli
    mainClass.set("com.pinterest.ktlint.Main")
    workingDir = projectDir
    args(ktlintSourcePatterns)
}

tasks.register<JavaExec>("ktlintFormat") {
    group = "formatting"
    description = "Format Kotlin sources with ktlint."
    classpath = ktlintCli
    mainClass.set("com.pinterest.ktlint.Main")
    workingDir = projectDir
    args(listOf("-F") + ktlintSourcePatterns)
}

tasks.register<Copy>("syncBaselineProfile") {
    description = "Copies the generated baseline profile into src/main so every variant packages it."
    from(layout.projectDirectory.file("src/baselineProfile/generated/baselineProfiles/baseline-prof.txt"))
    into(layout.projectDirectory.dir("src/main"))
    rename { "baseline-prof.txt" }
}

tasks.matching { it.name == "generateBaselineProfileBaselineProfile" }.configureEach {
    finalizedBy("syncBaselineProfile")
}

android {
    namespace = "com.inferno.gallery"
    compileSdk = 37

    val abiOnly = providers.gradleProperty("abiOnly").orNull?.trim()?.takeIf { it.isNotEmpty() }
    val enabledAbis = if (abiOnly != null) listOf(abiOnly) else listOf("arm64-v8a", "armeabi-v7a", "x86_64")

    defaultConfig {
        applicationId = "com.inferno.gallery"
        minSdk = 31
        targetSdk = 37
        versionCode = 22
        versionName = "4.4.4"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        
        if (abiOnly == null) {
            ndk {
                abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
            }
        }
    }

    splits {
        abi {
            isEnable = true
            reset()
            include(*enabledAbis.toTypedArray())
            isUniversalApk = (abiOnly == null)
        }
    }

    val keyPropertiesFile = rootProject.file("key.properties")
    val hasReleaseKeystore = keyPropertiesFile.exists()

    signingConfigs {
        if (hasReleaseKeystore) {
            create("release") {
                val ks = Properties()
                ks.load(FileInputStream(keyPropertiesFile))
                val keystorePath = ks["storeFile"] as String
                val rootKsFile = rootProject.file(keystorePath)
                storeFile = if (rootKsFile.exists()) rootKsFile else file(keystorePath)
                storePassword = ks["storePassword"] as String
                keyAlias = ks["keyAlias"] as String
                keyPassword = ks["keyPassword"] as String
            }
        }
    }

    buildTypes {
        debug {
            // Install alongside the release app so device testing never touches real app data
            applicationIdSuffix = ".debug"
        }
        create("optimizedDebug") {
            initWith(buildTypes.getByName("release"))
            matchingFallbacks += listOf("release")
            signingConfig = signingConfigs.getByName("debug")
            applicationIdSuffix = ".debug"
            isDebuggable = false
        }
        create("baselineProfile") {
            initWith(buildTypes.getByName("release"))
            matchingFallbacks += listOf("release")
            signingConfig = signingConfigs.getByName("debug")
            isDebuggable = false
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = if (hasReleaseKeystore) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
        }
    }

    baselineProfile {
        saveInSrc = true
        dexLayoutOptimization = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    lint {
        warning += "MissingTranslation"
    }
}

androidComponents {
    onVariants { variant ->
        variant.outputs.forEach { output ->
            val abi = output.filters.find { it.filterType == com.android.build.api.variant.FilterConfiguration.FilterType.ABI }?.identifier ?: "universal"
            output.outputFileName.set("PhotonGallery-$abi.apk")
        }
    }
}

room {
    schemaDirectory("$projectDir/schemas")
}

ksp {
    // Force Kotlin codegen — avoids 'unexpected jvm signature V' KSP bug with suspend Unit DAOs
    arg("room.generateKotlin", "true")
}

dependencies {
    // ── Compose BOM (aligns UI / Foundation / Runtime versions) ──
    implementation(platform(libs.androidx.compose.bom))

    // ── AndroidX Core ──
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation("androidx.core:core-splashscreen:1.0.1")

    // ── Lifecycle ──
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    // Installs src/main/baseline-prof.txt on first run (AOT-compiles the grid hot path).
    // Without this the profile is packaged but never installed, i.e. a no-op.
    implementation(libs.androidx.profileinstaller)
    baselineProfile(project(":benchmark"))

    // ── DataStore ──
    implementation(libs.androidx.datastore.preferences)

    // ── Compose UI ──
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)

    // ── Material 3 Expressive (explicit version ≥ 1.4.0, overrides BOM) ──
    implementation(libs.androidx.compose.material3)
    implementation(libs.materialKolor)

    // ── Compose Animation (SharedTransitionScope, spring physics) ──
    implementation(libs.androidx.compose.animation)

    // ── Navigation ──
    implementation(libs.androidx.navigation.compose)

    // ── Graphics Shapes (RoundedPolygon, Morph — for shape morphing) ──
    implementation(libs.androidx.graphics.shapes)

    // ── Coil 3 — Image Loading ──
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.coil.video)
    implementation(libs.coil.gif)
    implementation(libs.coil.svg)

    // ── EXIF ──
    implementation(libs.androidx.exifinterface)
    implementation("com.drewnoakes:metadata-extractor:2.19.0")

    // ── Room — Database (stable 2.6.1, FTS5 support) ──
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    implementation(libs.room.paging)
    ksp(libs.room.compiler)

    // ── Paging 3 ──
    implementation(libs.paging.runtime)
    implementation(libs.paging.compose)

    // ── ONNX Runtime (Smart Search, Face Detection/Recognition, OCR) ──
    implementation(libs.onnxruntime.android)


    // ── WorkManager ──
    implementation(libs.androidx.work.runtime.ktx)

    // ── Testing ──
    testImplementation(libs.junit)
    testImplementation("org.json:json:20240303")
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)

    // ── Media3 (ExoPlayer & Transformer) ──
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.ui)
    implementation(libs.androidx.media3.transformer)
    implementation(libs.androidx.media3.effect)

    // ── Biometric (Private Space auth) ──
    implementation(libs.androidx.biometric)

    // ── osmdroid (OpenStreetMap — Photo Map) ──
    implementation(libs.osmdroid)


    implementation(libs.material)
}
