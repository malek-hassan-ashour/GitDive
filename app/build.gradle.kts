plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

fun secretOrProp(name: String): String? =
    (project.findProperty(name) as String?)?.takeIf { it.isNotBlank() }
        ?: System.getenv(name)?.takeIf { it.isNotBlank() }

android {
    namespace = "com.gitdive.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.gitdive.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 4
        versionName = "1.1.1"

        vectorDrawables { useSupportLibrary = true }
    }

    val releaseKeystorePath = secretOrProp("GITDIVE_KEYSTORE_PATH")
    val releaseStorePassword = secretOrProp("GITDIVE_STORE_PASSWORD")
    val releaseKeyAlias = secretOrProp("GITDIVE_KEY_ALIAS")
    val releaseKeyPassword = secretOrProp("GITDIVE_KEY_PASSWORD")
    val hasReleaseSigning = !releaseKeystorePath.isNullOrBlank() &&
        !releaseStorePassword.isNullOrBlank() &&
        !releaseKeyAlias.isNullOrBlank() &&
        !releaseKeyPassword.isNullOrBlank()

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(releaseKeystorePath!!)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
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
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }
}

dependencies {
    // AndroidX core
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    // Compose
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons)
    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)

    // Navigation
    implementation(libs.androidx.navigation.compose)

    // Network: Retrofit + OkHttp + kotlinx.serialization
    implementation(libs.retrofit)
    implementation(libs.retrofit.kotlinx.serialization)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)

    // Images
    implementation(libs.coil.compose)

    // Local storage: DataStore (settings only) + Room 2.7.0
    implementation(libs.datastore.preferences)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)

    // Verified background downloads
    implementation(libs.work.runtime.ktx)

    // Markdown rendering (README)
    implementation(libs.markwon.core)
    implementation(libs.markwon.image.coil)

    // Silent installer (Shizuku) & offline on-device translation (ML Kit)
    implementation(libs.shizuku.api)
    implementation(libs.shizuku.provider)
    implementation(libs.mlkit.translate)

    // Unit & Robolectric Compose UI tests
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core.ktx)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.room.testing)
    testImplementation(libs.work.testing)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
}


// Each Robolectric test class gets its own JVM. The Robolectric + Compose test setup leaves
// background coroutines that can fail while the environment is being torn down; without this,
// such a failure is collected by kotlinx-coroutines-test and fails the first test that starts a
// coroutine scope in the next class (StartupAndHomeTest.homeScreen_...). Isolating the classes
// keeps one class's teardown noise out of another's results.
tasks.withType<org.gradle.api.tasks.testing.Test>().configureEach {
    forkEvery = 1
}
