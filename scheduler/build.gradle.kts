plugins {
    alias(libs.plugins.kotlin.jvm)
    // The scheduler simulation, shared with core-domain's tests of the review-history suggestions.
    `java-test-fixtures`
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(11))
    }
}

dependencies {
    implementation(libs.kotlinx.coroutines.core)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}

tasks.register<JavaExec>("simulateScheduler") {
    group = "verification"
    description = "Simulates months of reviews and writes daily review counts to build/simulation."
    classpath = sourceSets["testFixtures"].runtimeClasspath
    mainClass.set("com.hifzcompanion.scheduler.simulation.SchedulerSimulationKt")
    args(layout.buildDirectory.dir("simulation").get().asFile.absolutePath)
}
