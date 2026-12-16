plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

android {
    namespace = "saakshi.rider"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "in.saakshi.rider"
        minSdk = 29
        targetSdk = 37
        versionCode = 1
        versionName = "0.2.0"
    }

    flavorDimensions += "mode"
    productFlavors {
        create("dev") {
            dimension = "mode"
            buildConfigField("boolean", "LOGGER", "true")
            buildConfigField("boolean", "TOOLS", "true")
        }
        create("demo") {
            dimension = "mode"
            buildConfigField("boolean", "LOGGER", "false")
            buildConfigField("boolean", "TOOLS", "true")
        }
        create("prod") {
            dimension = "mode"
            buildConfigField("boolean", "LOGGER", "false")
            buildConfigField("boolean", "TOOLS", "false")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    providers.gradleProperty("SAAKSHI_KEYSTORE").orNull?.let { store ->
        buildTypes["release"].signingConfig = signingConfigs.create("release") {
            storeFile = rootProject.file(store)
            storePassword = providers.gradleProperty("SAAKSHI_KEYSTORE_PASSWORD").get()
            keyAlias = providers.gradleProperty("SAAKSHI_KEY_ALIAS").get()
            keyPassword = providers.gradleProperty("SAAKSHI_KEY_PASSWORD").get()
        }
    }

    androidResources { noCompress += "tflite" }

    sourceSets["main"].assets.directories += rootProject.file("ml/data/sample").path
}

dependencies {
    implementation(project(":shared"))
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.compose.ui)
    implementation(libs.compose.preview)
    debugImplementation(libs.compose.tooling)
    implementation(libs.core)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.compose)
    implementation(libs.lifecycle.service)
    implementation(libs.coroutines.android)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.sqlite)
    implementation(libs.sqlcipher)
    implementation(libs.zxing)
    implementation(libs.litert)
    testImplementation(libs.junit)
}
