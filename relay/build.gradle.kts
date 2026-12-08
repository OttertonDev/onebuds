plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

// Deliberately a plain JVM module: the message vocabulary and the ownership
// rules are logic, not Android. Both APKs depend on it and both can test it.
kotlin {
    jvmToolchain(21)
}

dependencies {
    // Commands speak the wire vocabulary (NoiseMode, EqPreset) rather than
    // redefining it, so the two layers cannot drift apart.
    api(project(":protocol"))
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.core)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
