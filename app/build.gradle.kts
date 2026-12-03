plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.kapt)
    alias(libs.plugins.hilt)
}
android {
    namespace = "org.azin.vpn"
    compileSdk = 35
    defaultConfig {
        applicationId = "org.azin.vpn"
        minSdk = 24
        targetSdk = 35
        versionCode = 6
        versionName = "1.0.0"
    }
    val signingPath = System.getenv("AZIN_KEYSTORE_PATH")
    signingConfigs {
        if (!signingPath.isNullOrBlank()) create("distribution") {
            storeFile = file(signingPath)
            storePassword = requireNotNull(System.getenv("AZIN_STORE_PASSWORD"))
            keyAlias = requireNotNull(System.getenv("AZIN_KEY_ALIAS"))
            keyPassword = requireNotNull(System.getenv("AZIN_KEY_PASSWORD"))
        }
    }
    splits {
        abi {
            isEnable = !providers.gradleProperty("azinBundle").map { it.toBoolean() }.getOrElse(false)
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86", "x86_64")
            isUniversalApk = true
        }
    }
    buildTypes {
        debug { applicationIdSuffix = ".debug" }
        release {
            if (!signingPath.isNullOrBlank()) signingConfig = signingConfigs.getByName("distribution")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
}
kotlin { jvmToolchain(17) }
kapt { correctErrorTypes = true }

dependencies {
    implementation(project(":domain"))
    implementation(files("libs/libbox.aar"))
    implementation(libs.okhttp)
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.journeyapps:zxing-android-embedded:4.3.0")
    implementation(libs.androidx.datastore)
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.compose.animation:animation")
    implementation(project(":data"))
    implementation(libs.androidx.work)
    implementation(libs.androidx.hilt.work)
    implementation(libs.coroutines.android)
    implementation(libs.androidx.core)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime)
    implementation(libs.androidx.lifecycle.compose)
    implementation(libs.androidx.lifecycle.viewmodel)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.preview)
    implementation(libs.hilt.android)
    kapt(libs.hilt.compiler)
    debugImplementation(libs.androidx.compose.tooling)
    testImplementation(libs.junit)
}

// Do not silently produce a VPN APK without its native engine.
tasks.named("preBuild") {
    doFirst {
        check(file("libs/libbox.aar").isFile) { "Missing libbox.aar: run bash scripts/build-core.sh first." }
        check(listOf("regular", "medium", "bold").all { file("src/main/assets/fonts/vazirmatn_$it.ttf").isFile }) { "Run bash scripts/fetch-fonts.sh first." }
    }
}
