plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

kotlin { jvmToolchain(17) }

dependencies {
    api(libs.serialization.json)
    testImplementation(libs.junit)
}

tasks.register<JavaExec>("vectors") {
    description = "Regenerates shared/test-vectors from the committed test keys."
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("saakshi.shared.passport.VectorsKt")
    workingDir = projectDir
}
