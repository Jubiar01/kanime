import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

val localProps = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}
val tmdbApiKey: String = (localProps.getProperty("TMDB_API_KEY") ?: System.getenv("TMDB_API_KEY") ?: "").trim()

fun accountSetting(key: String) = (localProps.getProperty(key) ?: System.getenv(key)).orEmpty().trim()
// One public OAuth ID per distribution. Without it, manual token sign-in still works.
val aniListClient = accountSetting("ANILIST_CLIENT_ID").also {
    require(it.isEmpty() || it.matches(Regex("[1-9][0-9]{0,9}")))
}
val aniListHost = accountSetting("ANILIST_REDIRECT_HOST").lowercase().also {
    require(it.isEmpty() || it.matches(Regex("[a-z0-9.-]+[.][a-z]+")))
}
val extensionSigners = accountSetting("ANILIST_EXTENSION_SIGNERS").lowercase()
    .split(',').map { it.trim() }.filter { it.isNotBlank() }.onEach {
        require(it.matches(Regex("[a-f0-9]{64}"))) { "Expected a SHA-256 extension signer" }
    }.joinToString(",")

// Load release signing credentials from private app/info.txt (gitignored)
val releaseSigningInfo: Map<String, String> = run {
    val infoFile = file("info.txt")
    if (!infoFile.exists()) {
        emptyMap()
    } else {
        infoFile.readLines().mapNotNull { line ->
            val match = Regex("""^\s*(\w+)\s+['"]([^'"]+)['"]\s*$""").find(line)
            match?.let { it.groupValues[1] to it.groupValues[2] }
        }.toMap()
    }
}
val releaseKeystoreFile = file("marvin-J.jks")

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

android {
    namespace = "com.kanime.app"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.kanime.app"
        minSdk = 24
        buildConfigField("boolean", "WRAPPED", "true")
        buildConfigField("String", "ANILIST_CLIENT_ID", "\"$aniListClient\"")
        buildConfigField("String", "ANILIST_HOST", "\"$aniListHost\"")
        buildConfigField("String", "ANILIST_SIGNERS", "\"$extensionSigners\"")
        buildConfigField("boolean", "MANGA_CONTINUATIONS", "true")
        targetSdk = 37
        versionCode = 1
        versionName = "1.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "TMDB_API_KEY", "\"${tmdbApiKey.replace("\"", "\\\"")}\"")
    }

    signingConfigs {
        if (releaseKeystoreFile.exists() && releaseSigningInfo.isNotEmpty()) {
            create("release") {
                storeFile = releaseKeystoreFile
                storePassword = releaseSigningInfo["storePassword"]
                keyAlias = releaseSigningInfo["keyAlias"]
                keyPassword = releaseSigningInfo["keyPassword"]
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfigs.findByName("release")?.let { signingConfig = it }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    // Share just the extension API declarations and their notices, never the pilot registry.
    sourceSets.getByName("main") {
        kotlin.srcDir("../kkeiyoushi-plugin/src/main/java/eu")
        assets.srcDir("../kkeiyoushi-plugin/src/main/assets")
    }
    packaging.resources {
        excludes += "META-INF/INDEX.LIST"
        merges += setOf("META-INF/LICENSE*", "META-INF/NOTICE*")
    }

    testOptions.unitTests.isIncludeAndroidResources = true
}

// Robolectric and Compose tests outgrow Gradle's default 512 MB test heap.
tasks.withType<Test>().configureEach {
    maxHeapSize = "3g"
    // Restart the test JVM now and then so memory held by Robolectric sandboxes is released.
    forkEvery = 20
}

composeCompiler {
    // Treat immutable-by-convention types (e.g. kotlin.collections.List) as stable so
    // list-holding composables can skip recomposition.
    stabilityConfigurationFiles.add(rootProject.layout.projectDirectory.file("compose_stability.conf"))
    // Opt-in reports: ./gradlew :app:assembleRelease -PcomposeReports=true
    if (project.findProperty("composeReports") == "true") {
        reportsDestination = layout.buildDirectory.dir("compose_compiler")
        metricsDestination = layout.buildDirectory.dir("compose_compiler")
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_11)
        freeCompilerArgs.addAll(
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api",
            "-opt-in=androidx.media3.common.util.UnstableApi"
        )
    }
}

dependencies {
    implementation("androidx.webkit:webkit:1.13.0")
    implementation("com.google.code.gson:gson:2.13.2")
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.work.runtime)
    // Installs bundled baseline profiles (Compose, Media3, app) on sideloaded installs
    // so first scrolls/navigations run AOT-compiled instead of interpreted.
    implementation(libs.androidx.profileinstaller)
    implementation(libs.okhttp)
    implementation(libs.jsoup)
    implementation("com.google.protobuf:protobuf-javalite:4.33.5")
    implementation("com.github.null2264.injekt:injekt-core:4135455a2a")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.11.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json-okio:1.11.0")
    implementation("com.squareup.okhttp3:okhttp-brotli:${libs.versions.okhttp.get()}")
    implementation("com.squareup.okhttp3:okhttp-zstd:${libs.versions.okhttp.get()}")
    implementation("io.reactivex:rxjava:1.3.8")
    implementation("androidx.preference:preference-ktx:1.2.1")
    implementation("androidx.appcompat:appcompat:1.7.1")
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.exoplayer.hls)
    implementation("androidx.media3:media3-exoplayer-dash:${libs.versions.media3.get()}")
    implementation("androidx.media3:media3-datasource-okhttp:${libs.versions.media3.get()}")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-protobuf:1.11.0")
    implementation("com.github.zhanghai.quickjs-java:quickjs-android:547f5b1597")
    implementation(libs.androidx.media3.ui)
    implementation(libs.androidx.media3.effect)
    // Watch Together v1.5: P2P voice mesh (WebRTC audio-only). The ONLY new dependency.
    implementation(libs.stream.webrtc.android)
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.29.0")

    constraints {
        implementation("com.squareup.zstd:zstd-kmp-okio:0.4.0")
        implementation("androidx.graphics:graphics-path:1.0.1")
        implementation("io.getstream:stream-webrtc-android:1.3.10")
    }

    debugImplementation(libs.androidx.compose.ui.tooling)
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    testImplementation("org.robolectric:robolectric:4.17")
    testImplementation("androidx.test:core:1.5.0")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
}
