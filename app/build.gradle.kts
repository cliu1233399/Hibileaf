import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// The existing Actions workflow produces unsigned artifacts and never needs a local key.
val unsignedCiBuild = providers.environmentVariable("GITHUB_ACTIONS").orNull == "true"
val signingFile = rootProject.file("keystore.properties")
val releaseProperties = Properties().apply {
    if (!unsignedCiBuild && signingFile.isFile) {
        signingFile.reader(Charsets.UTF_8).use { load(it) }
    }
}

fun signingValue(name: String): String? =
    releaseProperties.getProperty(name)?.takeUnless { it.isBlank() || it == "__FILL_ME__" }

val releaseStore = signingValue("storeFile")?.let { rootProject.file(it) }
val signingReady = releaseStore?.isFile == true &&
    listOf("keyAlias", "storePassword", "keyPassword").all { signingValue(it) != null }

// F-Droid signs its own builds. Only require credentials when a local signing file exists.
if (!unsignedCiBuild && signingFile.isFile && !signingReady) {
    tasks.matching { it.name == "preReleaseBuild" }.configureEach {
        doFirst {
            throw GradleException("正式签名未配置完整。请在项目根目录的 keystore.properties 中检查密钥路径、别名和两项密码。")
        }
    }
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(25))
    }
}

android {
    namespace = "io.github.cliu1233399.hibileaf"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "ink.riji.diary"
        minSdk = 26
        targetSdk = 37
        versionCode = 6
        versionName = "1.0.5"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // Make all three choices available immediately, even on a first launch offline.
    bundle {
        language { enableSplit = false }
    }

    signingConfigs {
        if (signingReady) {
            create("release") {
                storeFile = releaseStore
                keyAlias = signingValue("keyAlias")
                storePassword = signingValue("storePassword")
                keyPassword = signingValue("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            if (signingReady) signingConfig = signingConfigs.getByName("release")
            optimization {
                // Optimize the whole app. Partial packageScope split Kotlin's package-private
                // collection hierarchy across packages during AndroidX Startup in 1.0.1.
                enable = true
            }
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
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
