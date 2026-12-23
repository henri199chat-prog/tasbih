import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// the key lives in the private repo app-keys, cloned next to this one; without it a release build stops on purpose
val keyDir = listOf("../../app-keys/galart", "../app-keys/galart").map { rootProject.file(it) }.firstOrNull { it.resolve("keystore.properties").exists() }

android {
    namespace = "com.ayman.galart"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.ayman.galart"
        minSdk = 33
        targetSdk = 36
        versionCode = 4
        versionName = "0.3.0"
    }
    // his own picture for his own build, kept outside this public repo; without it the app simply starts with the black sun
    rootProject.file("../../galart-private").takeIf { it.isDirectory }?.let { sourceSets["main"].assets.srcDir(it) }
    signingConfigs {
        if (keyDir != null) create("release") {
            val p = Properties().apply { keyDir.resolve("keystore.properties").inputStream().use { load(it) } }
            storeFile = keyDir.resolve(p.getProperty("storeFile")); storePassword = p.getProperty("storePassword")
            keyAlias = p.getProperty("keyAlias"); keyPassword = p.getProperty("keyPassword")
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.findByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            it.maxHeapSize = "3g"
            it.maxParallelForks = 3
            it.systemProperty("robolectric.dependency.repo.url", "https://maven-central.storage-download.googleapis.com/maven2")
            it.systemProperty("shots.dir", layout.buildDirectory.dir("shots").get().asFile.path)
        }
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.12.01"))
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("androidx.datastore:datastore-preferences:1.1.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.16")
    // stand-in glyphs for the test screenshots only; the app draws the icons of the real installed apps
    testImplementation("androidx.compose.material:material-icons-extended:1.7.8")
}

// an unsigned release would install nowhere: say why instead
gradle.taskGraph.whenReady {
    if (keyDir == null && allTasks.any { it.name == "packageRelease" }) throw GradleException("No signing key: clone the private repo app-keys next to this one")
}
