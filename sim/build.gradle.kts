plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "saakshi.sim"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "in.saakshi.payoutsim"
        minSdk = 29
        targetSdk = 37
        versionCode = 1
        versionName = "0.2.0"
    }

    buildFeatures { compose = true }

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

    sourceSets["main"].assets.directories += rootProject.file("samples").path
}

dependencies {
    implementation(project(":shared"))
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.compose.ui)
    implementation(libs.core)
    implementation(libs.activity.compose)
    testImplementation(libs.junit)
}
