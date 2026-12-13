import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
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
    namespace = "com.kanime.plugin.kanikoto"
    compileSdk {
        version = release(37)
    }

    // Local decoder sources may be used for development. Published builds use provider-issued streams.
    val useLocalDecoder = file("src/local/kotlin").isDirectory &&
        !providers.gradleProperty("kanimePublicPlugins").isPresent
    sourceSets.getByName("main").kotlin.srcDir(if (useLocalDecoder) "src/local/kotlin" else "src/public/kotlin")

    defaultConfig {
        applicationId = "com.kanime.plugin.kanikoto"
        minSdk = 24
        targetSdk = 37
        versionCode = 12
        versionName = "1.0.11"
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

    buildFeatures {
        buildConfig = false
        resValues = false
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    packaging {
        resources {
            excludes += listOf(
                "META-INF/LICENSE*",
                "META-INF/NOTICE*",
                "META-INF/AL2.0",
                "META-INF/LGPL2.1",
                "META-INF/*.kotlin_module",
                "META-INF/jsoup/**",
                "META-INF/androidx/**",
                "kotlin/*.kotlin_builtins",
                "kotlin/**/*.kotlin_builtins",
                "DebugProbesKt.bin"
            )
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
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
