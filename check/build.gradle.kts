plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "saakshi.check"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "in.saakshi.check"
        minSdk = 29
        targetSdk = 37
        versionCode = 1
        versionName = "0.2.0"
        val pin = providers.gradleProperty("SAAKSHI_RIDER_CERT_SHA256").getOrElse("")
        buildConfigField("String", "RIDER_CERT_SHA256", "\"$pin\"")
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
}

tasks.matching { it.name == "packageRelease" || it.name == "packageReleaseBundle" }.configureEach {
    val pin = providers.gradleProperty("SAAKSHI_RIDER_CERT_SHA256").getOrElse("")
    doFirst {
        if (pin.isEmpty()) throw GradleException("Release verifier needs SAAKSHI_RIDER_CERT_SHA256 (comma-separated hex SHA-256 of the rider release cert) in gradle.properties")
    }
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
    implementation(libs.coroutines.android)
    implementation(libs.camera.camera2)
    implementation(libs.camera.lifecycle)
    implementation(libs.camera.view)
    implementation(libs.mlkit.barcode)
    testImplementation(libs.junit)
}
