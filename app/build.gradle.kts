import groovy.json.JsonSlurper
import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// google-services.json is deliberately not committed. The Firebase plugin is
// applied only when the file is present so the skeleton builds before Phase 1.
if (file("google-services.json").exists()) {
    apply(plugin = "com.google.gms.google-services")
}

// The join link lives on the project's free Firebase Hosting domain. It is read from
// google-services.json so that no project ID is committed.
val joinHost: String = file("google-services.json").takeIf { it.exists() }?.let {
    val json = JsonSlurper().parse(it) as Map<*, *>
    val project = json["project_info"] as Map<*, *>
    "${project["project_id"]}.web.app"
}.orEmpty()

// Optional, from the git-ignored local.properties. Without it the Google view is hidden.
val mapsApiKey: String = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}.getProperty("MAPS_API_KEY", "")

android {
    namespace = "com.vjashwin.tripsync"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.vjashwin.tripsync"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"

        buildConfigField("String", "JOIN_HOST", "\"$joinHost\"")
        buildConfigField("boolean", "HAS_GOOGLE_MAPS", mapsApiKey.isNotEmpty().toString())
        manifestPlaceholders["mapsApiKey"] = mapsApiKey
        manifestPlaceholders["joinHost"] = joinHost.ifEmpty { "unconfigured.invalid" }

        vectorDrawables {
            useSupportLibrary = true
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    // Lets tested code write to the Android log.
    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.database)

    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services.auth)
    implementation(libs.googleid)

    implementation(libs.play.services.location)
    implementation(libs.maplibre)
    implementation(libs.play.services.maps)
    implementation(libs.zxing.core)
    implementation(libs.kotlinx.coroutines.play.services)

    testImplementation(libs.junit)
}
