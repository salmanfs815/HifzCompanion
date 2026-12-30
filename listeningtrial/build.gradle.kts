plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// The listening trial: an app of its own, on a branch that is never merged. It installs beside
// Hifz Companion and can't see or change its data. See README.md in this folder.
android {
    namespace = "ca.salmanfs.hifzcompanion.listeningtrial"
    compileSdk = 37

    defaultConfig {
        applicationId = "ca.salmanfs.hifzcompanion.listeningtrial"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "trial"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") } // phones, and the emulators CI uses
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation(project(":core-domain")) // the app's own page map
    implementation("dev.tilawa:tilawa-android:3.0.0")

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)

    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.runner)
}

/**
 * Tilawa 3.0.0's engine with one change, off unless a session asks for it with the refinement "stayInPassage": while
 * the reciter is in the passage the app declared, only places in that passage are considered; after reading on past
 * its end, only places in the surah being read. Unchanged, a phrase from a similar ayah makes Tilawa search the whole
 * Quran, move there and stop checking the page. Fails the build if the engine isn't the one the change was made for.
 */
abstract class StayOnPageEngine : DefaultTask() {
    @get:InputFiles
    abstract val library: ConfigurableFileCollection

    @get:OutputDirectory
    abstract val assets: DirectoryProperty

    @get:Inject
    abstract val archives: ArchiveOperations

    @TaskAction
    fun write() {
        val name = "tilawa/tilawa-embedded.js"
        var engine = archives.zipTree(library.singleFile).matching { include("assets/$name") }.singleFile.readText()
        for ((from, to) in CHANGES) {
            check(engine.split(from).size == 2) { "Tilawa's engine has changed: expected once: $from" }
            engine = engine.replace(from, to)
        }
        assets.file(name).get().asFile.apply { parentFile.mkdirs() }.writeText(engine)
    }

    private companion object {
        val CHANGES = listOf(
            "    const passageWindow = memorization &&" to """
    const stay = memorization && !!passage && refine.stayInPassage === true;
    let stayAt = -1;
    const stayRange = () => {
      if (local) stayAt = index.wordAt(Math.max(0, local.position().offset - 1));
      if (stayAt <= passage.to) return [passage.from, passage.to];
      const { surah } = index.words[stayAt];
      let from = stayAt;
      let to = stayAt;
      while (from > 0 && index.words[from - 1].surah === surah) from--;
      while (to + 1 < index.words.length && index.words[to + 1].surah === surah) to++;
      return [from, to];
    };
    const passageWindow = memorization &&""".drop(1),
            "        const best = fitting.find(inPassage);" to """
        if (stay) {
          const [from, to] = stayRange();
          fitting = fitting.filter((c) => lastWord(c.m) >= from && firstWord(c.m) <= to);
        }
        const best = fitting.find(inPassage);""".drop(1),
            "      const candidates = span.starts.map((st) => {" to """
      const [stayFrom, stayTo] = stay ? stayRange() : [0, Infinity];
      const candidates = span.starts.filter((st) => st === twin.memberStart || st >= stayFrom && st <= stayTo).map((st) => {""".drop(1),
            "      if (c.held) return null;\n      if (fails || rival >= 0) {" to """
      if (c.held) return null;
      if (stay && !fails && rival >= 0 && !nearDeclared(rival)) {
        openingContest = null;
        return null;
      }
      if (fails || rival >= 0) {""".drop(1),
            // Going back to an earlier ayah starts the check over there, rather than judging it against the later one.
            "        if (declared) {\n          if (end - start + 1 < JUMP_WORDS" to """
        if (declared && refine.stayInPassage === true && anchor !== null && words[end].start < lo) {
          dropAnchor(out);
          next = start;
          continue;
        }
        if (declared) {
          if (end - start + 1 < JUMP_WORDS""".drop(1),
        )
    }
}

val tilawaLibrary = configurations.detachedConfiguration(dependencies.create("dev.tilawa:tilawa-android:3.0.0@aar"))

val stayOnPageEngine = tasks.register<StayOnPageEngine>("stayOnPageEngine") {
    library.from(tilawaLibrary)
}

// The app's own assets win over a library's with the same name.
androidComponents {
    onVariants { it.sources.assets?.addGeneratedSourceDirectory(stayOnPageEngine, StayOnPageEngine::assets) }
}
