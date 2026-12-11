plugins {
    alias(libs.plugins.kotlin.jvm)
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
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("com.hifzcompanion.scheduler.simulation.SchedulerSimulationKt")
    args(layout.buildDirectory.dir("simulation").get().asFile.absolutePath)
}
