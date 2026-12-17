import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.huntertraffic.cams"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.huntertraffic.cams"
        minSdk = 26
        targetSdk = 35
        versionCode = 4
        versionName = "1.3"
    }

    // One fixed key for every build, so new APKs install over old ones.
    // Source: HT_KEYSTORE_* env vars (GitHub secrets in CI), else signing/keystore.properties (local only,
    // git-ignored). If neither exists the build falls back to the debug key and warns.
    val signingProps = Properties().apply {
        val f = rootProject.file("signing/keystore.properties")
        if (f.exists()) f.inputStream().use { load(it) }
    }
    fun signingValue(env: String, key: String): String? =
        System.getenv(env)?.takeIf { it.isNotBlank() } ?: signingProps.getProperty(key)

    val releaseStore = signingValue("HT_KEYSTORE_FILE", "storeFile")?.let { path ->
        rootProject.file("signing").resolve(path).takeIf { it.exists() } ?: file(path).takeIf { it.exists() }
    }

    signingConfigs {
        if (releaseStore != null) {
            create("release") {
                storeFile = releaseStore
                storePassword = signingValue("HT_KEYSTORE_PASSWORD", "storePassword")
                keyAlias = signingValue("HT_KEY_ALIAS", "keyAlias")
                keyPassword = signingValue("HT_KEY_PASSWORD", "keyPassword")
            }
        } else {
            logger.warn("Hunter Traffic: release keystore not found - signing with the DEBUG key. " +
                "This APK will NOT install over builds signed with the release key.")
        }
    }
    val appSigning = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")

    buildTypes {
        debug {
            signingConfig = appSigning
        }
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = appSigning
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
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")

    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    // OpenStreetMap map view (no API key needed)
    implementation("org.osmdroid:osmdroid-android:6.1.20")
}
