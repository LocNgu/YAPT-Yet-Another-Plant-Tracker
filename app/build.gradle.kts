import java.util.Properties
import org.gradle.process.CommandLineArgumentProvider
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    // Kotlin compilation is provided by AGP 9's built-in Kotlin support — the
    // org.jetbrains.kotlin.android plugin is intentionally not applied (AGP 9
    // rejects it). https://developer.android.com/build/migrate-to-built-in-kotlin
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
    id("io.gitlab.arturbosch.detekt")
}

detekt {
    config.setFrom(files("$rootDir/config/detekt/detekt.yml"))
    baseline = file("$rootDir/config/detekt/baseline.xml")
    buildUponDefaultConfig = true
    parallel = true
}

val versionProps = Properties().apply {
    rootProject.file("version.properties").inputStream().use { load(it) }
}

android {
    namespace = "com.yapt.planttracker"
    // Compose BOM 2026.11.01 (Compose 1.13) requires compileSdk 37.1+ (AAR metadata check).
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.yapt.planttracker"
        minSdk = 26
        targetSdk = 35
        versionCode = providers.exec {
            commandLine("git", "rev-list", "--count", "HEAD")
        }.standardOutput.asText.get().trim().toIntOrNull() ?: 1
        versionName = "${versionProps["MAJOR"]}.${versionProps["MINOR"]}.${versionProps["PATCH"]}"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    val debugKeystore = file("debug.keystore")
    val releaseKeystore = file("release.keystore")

    signingConfigs {
        getByName("debug") {
            if (debugKeystore.exists()) {
                storeFile = debugKeystore
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            }
        }
        create("release") {
            if (releaseKeystore.exists()) {
                storeFile = releaseKeystore
                storePassword = System.getenv("RELEASE_STORE_PASSWORD") ?: ""
                keyAlias = System.getenv("RELEASE_KEY_ALIAS") ?: ""
                keyPassword = System.getenv("RELEASE_KEY_PASSWORD") ?: ""
            }
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("debug")
            enableUnitTestCoverage = true
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            if (releaseKeystore.exists()) {
                signingConfig = signingConfigs.getByName("release")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    ksp {
        arg("room.schemaLocation", "$projectDir/schemas")
    }

    sourceSets {
        getByName("main") {
            assets.srcDirs("$projectDir/schemas")
        }
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }

    lint {
        // Every English string needs a German entry (or translatable="false"), and values-de may
        // not carry keys the default locale lacks (#1005). MissingTranslation is pinned to error
        // explicitly so a future lint default change can't silently relax the gate.
        error += setOf("MissingTranslation", "ExtraTranslation")
    }

    packaging {
        resources {
            excludes += setOf(
                "META-INF/LICENSE.md",
                "META-INF/LICENSE-notice.md",
                "META-INF/NOTICE.md"
            )
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

// Informational unit-test benchmarks (#841) print one `YAPT_BENCH` line; promote just those lines to
// the console so CI logs carry the numbers without dumping every test's stdout.
tasks.withType<Test>().configureEach {
    addTestOutputListener(
        TestOutputListener { _, event ->
            if (event.message.startsWith("YAPT_BENCH")) logger.lifecycle(event.message.trimEnd())
        }
    )
}

// With org.gradle.caching on, test results must never come from the build cache: this project has date- and
// clock-dependent tests (#921 clock race in a unit test; #936 date-dependent rounding in an instrumented test),
// so a cached test pass from another day could hide a real failure (technical ADR-0039).
tasks.withType<Test>().configureEach {
    outputs.cacheIf("tests depend on the calendar date and the clock") { false }
}

// Robolectric runs offline from a Gradle-resolved android-all jar, so unit tests never download a framework jar
// from Maven Central at test time (#1064, technical ADR-0046). The jar is resolved (with Gradle's retries and
// cache) into this directory, which every Test task hands to Robolectric as robolectric.dependency.dir.
val robolectricAndroidAll: Configuration by configurations.creating {
    isCanBeConsumed = false
    isCanBeResolved = true
    isTransitive = false
}
val robolectricAndroidAllDir = layout.buildDirectory.dir("robolectric-android-all")
val syncRobolectricAndroidAll by tasks.registering(Sync::class) {
    from(robolectricAndroidAll)
    into(robolectricAndroidAllDir)
}

abstract class RobolectricOfflineArgs : CommandLineArgumentProvider {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val jarDir: DirectoryProperty

    override fun asArguments(): Iterable<String> = listOf(
        "-Drobolectric.offline=true",
        "-Drobolectric.dependency.dir=${jarDir.get().asFile.absolutePath}"
    )
}

tasks.withType<Test>().configureEach {
    dependsOn(syncRobolectricAndroidAll)
    jvmArgumentProviders.add(
        objects.newInstance<RobolectricOfflineArgs>().apply {
            jarDir.set(robolectricAndroidAllDir)
        }
    )
}

dependencies {
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5")

    val composeBom = platform("androidx.compose:compose-bom:2026.12.00")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")

    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.11.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.0")

    implementation("androidx.navigation:navigation-compose:2.10.2")

    implementation("com.patrykandpatrick.vico:compose-m3:2.5.2")
    implementation("com.kizitonwose.calendar:compose:2.10.1")

    implementation("androidx.room:room-runtime:2.8.5")
    implementation("androidx.room:room-ktx:2.8.5")
    ksp("androidx.room:room-compiler:2.8.5")

    implementation("androidx.work:work-runtime-ktx:2.12.0")

    // Care home-screen widget (#923, product ADR-0088). Keep both Glance artifacts on the same version.
    implementation("androidx.glance:glance-appwidget:1.2.0")
    implementation("androidx.glance:glance-material3:1.2.0")

    implementation("androidx.core:core-ktx:1.19.1")

    implementation("io.coil-kt:coil-compose:2.7.0")

    implementation("androidx.datastore:datastore-preferences:1.3.0")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("io.mockk:mockk:1.14.13")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")
    testImplementation("app.cash.turbine:turbine:1.2.1")
    testImplementation("androidx.room:room-testing:2.8.5")
    // The Robolectric version and robolectricAndroidAllVersion change together. For a new Robolectric release use
    // its API 35 android-all-instrumented version (a failing offline run names the jar it wants), then check
    // build/robolectric-android-all holds it (technical ADR-0046 and technical ADR-0048, rules/ci-build.md).
    val robolectricAndroidAllVersion = "15-robolectric-14663667-2-i7"
    testImplementation("org.robolectric:robolectric:4.18.1")
    robolectricAndroidAll("org.robolectric:android-all-instrumented:$robolectricAndroidAllVersion")
    testImplementation("androidx.test:core:1.7.0")
    testImplementation("androidx.work:work-testing:2.12.0")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.7.0")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.navigation:navigation-testing:2.10.2")
    androidTestImplementation("io.mockk:mockk-android:1.14.13")
    androidTestImplementation("androidx.datastore:datastore-preferences-core:1.3.0")

    detektPlugins("io.gitlab.arturbosch.detekt:detekt-formatting:1.23.8")
}
