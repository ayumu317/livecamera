import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
}

val localProperties = Properties().apply {
    val localFile = rootProject.file("local.properties")
    if (localFile.exists()) {
        localFile.inputStream().use(::load)
    }
}

fun buildConfigString(name: String, defaultValue: String = ""): String {
    val value = (project.findProperty(name) as String?)
        ?: localProperties.getProperty(name)
        ?: defaultValue
    return value
        .replace("\\", "\\\\")
        .replace("\"", "\\\"")
}

android {
    namespace = "com.example.livecamera"
    compileSdk {
        version = release(36) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.example.livecamera"
        minSdk = 24
        targetSdk = 36
        versionCode = 20
        versionName = "2.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        val sitesBaseUrl = buildConfigString(
            "SITES_BASE_URL",
            "https://api.xunli.work"
        )
        val doubaoModelId = buildConfigString(
            "DOUBAO_MODEL_ID",
            "doubao-seed-evolving"
        )
        val opencodeGoBaseUrl = buildConfigString(
            "OPENCODE_GO_BASE_URL",
            "https://opencode.ai/zen/go/v1"
        )
        buildConfigField("String", "SITES_BASE_URL", "\"$sitesBaseUrl\"")
        buildConfigField("String", "MANAGEMENT_BASE_URL", "\"$sitesBaseUrl\"")
        buildConfigField("String", "DOUBAO_MODEL_ID", "\"$doubaoModelId\"")
        buildConfigField("String", "OPENCODE_GO_BASE_URL", "\"$opencodeGoBaseUrl\"")
    }

    val enableLocalOpenCodeDebugKey = (project.findProperty("ENABLE_LOCAL_OPENCODE_DEBUG_KEY") as String?)
        ?.trim()
        ?.equals("true", ignoreCase = true) == true
    val debugOpenCodeGoApiKey = if (enableLocalOpenCodeDebugKey) {
        buildConfigString("OPENCODE_GO_API_KEY", "")
    } else {
        ""
    }

    buildTypes {
        debug {
            if (project.findProperty("ISOLATED_MAPS_QA") == "true") {
                applicationIdSuffix = ".mapsqa"
            }
            buildConfigField("String", "OPENCODE_GO_API_KEY", "\"$debugOpenCodeGoApiKey\"")
        }
        release {
            buildConfigField("String", "OPENCODE_GO_API_KEY", "\"\"")
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    buildFeatures {
        buildConfig = true
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation(libs.appcompat)
    implementation(libs.material)
    implementation(libs.activity)
    implementation(libs.constraintlayout)
    implementation("androidx.drawerlayout:drawerlayout:1.2.0")
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.work:work-runtime:2.10.5")
    implementation("com.github.bumptech.glide:glide:4.16.0")
    implementation("com.google.code.gson:gson:2.11.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.squareup.okhttp3:logging-interceptor:4.12.0")
    implementation("org.chromium.net:cronet-embedded:500.0.2")
    implementation("com.google.net.cronet:cronet-okhttp:0.1.1")
    implementation("androidx.exifinterface:exifinterface:1.3.7")
    annotationProcessor("androidx.room:room-compiler:2.6.1")
    testImplementation(libs.junit)
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
    testImplementation("org.json:json:20240303")
    androidTestImplementation(libs.ext.junit)
    androidTestImplementation(libs.espresso.core)
}
