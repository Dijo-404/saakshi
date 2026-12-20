import java.net.URI
import java.security.MessageDigest

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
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
        versionCode = 3
        versionName = "0.3.1"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    flavorDimensions += "mode"
    productFlavors {
        create("dev") {
            dimension = "mode"
            ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
            buildConfigField("boolean", "LOGGER", "true")
            buildConfigField("boolean", "TOOLS", "true")
        }
        create("demo") {
            dimension = "mode"
            ndk { abiFilters += "arm64-v8a" }
            buildConfigField("boolean", "LOGGER", "false")
            buildConfigField("boolean", "TOOLS", "true")
        }
        create("prod") {
            dimension = "mode"
            ndk { abiFilters += "arm64-v8a" }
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

    // The in-app language picker needs every locale in the install, so bundles must not split by language.
    bundle { language { enableSplit = false } }

    sourceSets["main"].assets.directories += rootProject.file("ml/data/sample").path
    sourceSets["dev"].assets.directories += rootProject.file("samples").path
    sourceSets["demo"].assets.directories += rootProject.file("samples").path
    sourceSets["androidTest"].assets.directories += rootProject.file("shared/test-vectors").path
}

val sherpa = rootProject.layout.projectDirectory.file(".gradle/sherpa/sherpa-onnx-2.0.4.aar").asFile
val fetchSherpa by tasks.registering {
    val out = sherpa
    outputs.file(out)
    doLast {
        val url = "https://github.com/k2-fsa/sherpa-onnx/releases/download/v2.0.4/sherpa-onnx-2.0.4.aar"
        val bytes = URI(url).toURL().openStream().use { it.readBytes() }
        val sha = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        check(sha == "1a0408dd0b315e20c2f7a340476c56e5581e923f44e0dc38e9f7750640905efc") { "sherpa-onnx AAR checksum mismatch" }
        out.parentFile.mkdirs()
        out.writeBytes(bytes)
    }
    onlyIf { !out.exists() }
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
    implementation(libs.camera.camera2)
    implementation(libs.camera.lifecycle)
    implementation(libs.camera.view)
    implementation(libs.mlkit.barcode)
    implementation(libs.litert)
    implementation(libs.litertlm)
    implementation(libs.play.location)
    implementation(files(sherpa).builtBy(fetchSherpa))
    // Bouncy Castle is only for certificate-encrypted PDFs, which statement import does not open.
    implementation(libs.pdfbox.android) { exclude(group = "org.bouncycastle") }
    testImplementation(libs.junit)
    testImplementation(libs.pdfbox)
    androidTestImplementation(libs.test.runner)
    androidTestImplementation(libs.test.rules)
    androidTestImplementation(libs.test.ext.junit)
}
