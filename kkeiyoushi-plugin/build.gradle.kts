import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

val releaseSigningInfo: Map<String, String> = run {
    val infoFile = rootProject.file("app/info.txt")
    if (!infoFile.exists()) {
        emptyMap()
    } else {
        infoFile.readLines().mapNotNull { line ->
            val match = Regex("""^\s*(\w+)\s+['"]([^'"]+)['"]\s*$""").find(line)
            match?.let { it.groupValues[1] to it.groupValues[2] }
        }.toMap()
    }
}
val releaseKeystoreFile = releaseSigningInfo["storeFile"]?.let { rootProject.file(it) }
    ?: rootProject.file("app").listFiles { file -> file.isFile && file.extension == "jks" }?.singleOrNull()

android {
    namespace = "com.kanime.plugin.kkeiyoushi"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.kanime.plugin.kkeiyoushi"
        // The two upstream API 1.6 extensions require Android 8.0.
        minSdk = 26
        targetSdk = 37
        versionCode = 2
        versionName = "1.1.0"
    }

    signingConfigs {
        if (releaseKeystoreFile?.isFile == true && releaseSigningInfo.isNotEmpty()) {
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
            // Installed extensions link against host classes and reflect on headers$delegate.
            isMinifyEnabled = false
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
        debug {
            isMinifyEnabled = false
        }
    }

    buildFeatures {
        compose = true
        buildConfig = false
        resValues = false
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    packaging {
        resources {
            excludes += "META-INF/INDEX.LIST"
            merges += setOf("META-INF/LICENSE*", "META-INF/NOTICE*")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_11)
    }
}

dependencies {
    implementation(libs.jsoup)
    implementation(libs.okhttp)
    implementation(libs.kotlinx.coroutines.android)
    implementation("com.squareup.okhttp3:okhttp-brotli:${libs.versions.okhttp.get()}")
    implementation("com.squareup.okhttp3:okhttp-zstd:${libs.versions.okhttp.get()}")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.11.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json-okio:1.11.0")
    implementation("com.github.null2264.injekt:injekt-core:4135455a2a")
    implementation("com.google.protobuf:protobuf-javalite:4.33.5")
    implementation("androidx.core:core:1.15.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.compose.material3:material3:1.3.2")
    implementation("androidx.compose.material:material-icons-extended:1.7.8")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
