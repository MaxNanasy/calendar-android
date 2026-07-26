import java.time.Instant
import org.gradle.api.tasks.compile.JavaCompile
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("de.mannodermaus.android-junit5")
}

val sourceMoonPhaseCsv =
    layout.projectDirectory.file("src/main/data/moon_phase_data_1700_2100.csv")
val generatedMoonPhaseResDirectory = layout.buildDirectory.dir("generated/res/moonPhaseData")
val generatedMoonPhaseCsv = generatedMoonPhaseResDirectory.map { directory ->
    directory.file("raw/moon_phase_epoch_seconds_2026_2100.csv")
}
private val generatedMoonPhaseStart = Instant.parse("2026-01-01T00:00:00Z")
private val generatedMoonPhaseEndExclusive = Instant.parse("2101-01-01T00:00:00Z")

// Validate the source CSV at build time and emit only the epoch seconds needed at runtime.
val generateMoonPhaseEpochSeconds = tasks.register("generateMoonPhaseEpochSeconds") {
    inputs.file(sourceMoonPhaseCsv)
    outputs.file(generatedMoonPhaseCsv)

    doLast {
        val outputFile = generatedMoonPhaseCsv.get().asFile
        outputFile.parentFile.mkdirs()

        sourceMoonPhaseCsv.asFile.bufferedReader().use { reader ->
            outputFile.bufferedWriter().use { writer ->
                val expectedHeader = "phase,instant_utc,source"
                val header = reader.readLine()
                check(header == expectedHeader) {
                    "Expected moon phase data header $expectedHeader but found $header"
                }

                val validPhases = setOf(
                    "NEW_MOON",
                    "FIRST_QUARTER",
                    "FULL_MOON",
                    "LAST_QUARTER",
                )
                var previousEpochSecond: Long? = null
                var sourceEventCount = 0
                var generatedEventCount = 0

                writer.appendLine("epoch_second")
                reader.lineSequence().forEachIndexed { rowIndex, line ->
                    if (line.isBlank()) return@forEachIndexed

                    val lineNumber = rowIndex + 2
                    val columns = line.split(',').map { column -> column.trim() }
                    check(columns.size == 3) {
                        "Expected 3 columns in moon phase data row $lineNumber but found " +
                            "${columns.size}: $line"
                    }
                    check(columns[0] in validPhases) {
                        "Unknown moon phase ${columns[0]} in moon phase data row $lineNumber"
                    }
                    check(columns[2].isNotBlank()) {
                        "Missing source in moon phase data row $lineNumber"
                    }

                    val epochSecond = runCatching { Instant.parse(columns[1]).epochSecond }.getOrElse {
                        error("Invalid moon phase instant ${columns[1]} in row $lineNumber")
                    }
                    val previous = previousEpochSecond
                    check(previous == null || previous < epochSecond) {
                        "Moon phase data instants must be strictly increasing, but row $lineNumber " +
                            "has $epochSecond at or before $previous"
                    }

                    if (
                        epochSecond >= generatedMoonPhaseStart.epochSecond &&
                        epochSecond < generatedMoonPhaseEndExclusive.epochSecond
                    ) {
                        writer.appendLine(epochSecond.toString())
                        generatedEventCount += 1
                    }
                    previousEpochSecond = epochSecond
                    sourceEventCount += 1
                }

                check(sourceEventCount > 0) { "Moon phase data is empty" }
                check(generatedEventCount > 0) {
                    "Moon phase data has no events from 2026 through 2100"
                }
            }
        }
    }
}

android {
    namespace = "io.github.maxnanasy.calendar"
    compileSdk = 35

    defaultConfig {
        applicationId = "io.github.maxnanasy.calendar"
        minSdk = 31
        targetSdk = 35
        versionCode = 1
        versionName =
            providers.gradleProperty("appVersionName")
                .orElse("0.0.0")
                .get()

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        getByName("debug") {
            storeFile = rootProject.file("keystores/debug.keystore")
        }
        create("env") {
            storeFile = System.getenv("SIGNING_STORE_FILE")?.let(::file)
            storePassword = System.getenv("SIGNING_STORE_PASSWORD")
            keyAlias = System.getenv("SIGNING_KEY_ALIAS")
            keyPassword = System.getenv("SIGNING_KEY_PASSWORD")
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
        }
        create("uiTest") {
            initWith(getByName("debug"))
        }
        release {
            signingConfig = signingConfigs.getByName("env")
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    testBuildType = "uiTest"

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    sourceSets.getByName("main").res.srcDir(generatedMoonPhaseResDirectory)

    lint {
        warningsAsErrors = true
        abortOnError = true
        checkDependencies = true
        disable += setOf(
            "GradleDependency",
            "HardcodedText",
            "SetTextI18n",
        )
    }
}

tasks.named("preBuild").configure {
    dependsOn(generateMoonPhaseEpochSeconds)
}

tasks.withType<KotlinCompile>().configureEach {
    compilerOptions {
        allWarningsAsErrors.set(true)
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.compilerArgs.add("-Xlint:all")
    options.compilerArgs.add("-Werror")
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    testImplementation("org.junit.jupiter:junit-jupiter-api:5.14.3")
    testRuntimeOnly("org.junit.jupiter:junit-jupiter-engine:5.14.3")
    androidTestImplementation("androidx.test:core-ktx:1.6.1")
    androidTestImplementation("androidx.test:runner:1.6.1")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.6.1")
    androidTestImplementation("org.junit.jupiter:junit-jupiter-api:5.14.3")
}
