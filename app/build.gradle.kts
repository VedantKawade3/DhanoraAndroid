plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.vedant.dhanora"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.vedant.dhanora"
        minSdk = 24
        targetSdk = 37
        versionCode = 2
        versionName = "2.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    bundle {
        language {
            enableSplit = false
        }
    }
    // Run the same invoice flow in Robolectric and on a disposable emulator.
    sourceSets.getByName("test").kotlin.directories.add("src/visionTest/kotlin")
    sourceSets.getByName("androidTest").kotlin.directories.add("src/visionTest/kotlin")
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
    buildFeatures {
        compose = true
    }
}

abstract class PackageDemoAssets : DefaultTask() {
    @get:InputDirectory abstract val handoff: DirectoryProperty
    @get:OutputDirectory abstract val output: DirectoryProperty
    @get:javax.inject.Inject abstract val files: FileSystemOperations

    @TaskAction
    fun packageAssets() = files.sync {
        from(handoff) { include("demo.json", "samples/**") }
        into(output)
    }
}

val packageDemoAssets = tasks.register<PackageDemoAssets>("packageDemoAssets") {
    handoff.set(rootProject.layout.projectDirectory.dir("fixtures/dhanora/shared"))
    output.set(layout.buildDirectory.dir("generated/dhanoraDemoAssets"))
}
androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(packageDemoAssets, PackageDemoAssets::output)
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material3.adaptive.navigation.suite)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:${libs.versions.lifecycleRuntimeKtx.get()}")
    implementation("androidx.core:core-splashscreen:1.2.0")
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}

// Keep native graphics for normal builds. The explicit portable profile lets
// developers run the connected checks without downloading the native library.
val portableTests = providers.gradleProperty("dhanoraPortable").orNull == "true"
if (portableTests) {
    configurations.configureEach {
        exclude(group = "org.robolectric", module = "nativeruntime-dist-compat")
    }
}
tasks.withType<Test>().configureEach {
    systemProperty("robolectric.graphicsMode", if (portableTests) "LEGACY" else "NATIVE")
    if (portableTests) {
        logger.lifecycle("Portable tests use legacy graphics and exclude BrandLaunchTest (native pixels).")
        exclude("**/BrandLaunchTest*")
    }
    // A local Android framework cache is independent of the graphics mode.
    System.getenv("ROBOLECTRIC_FRAMEWORK_DIR")?.let {
        systemProperty("robolectric.usePreinstrumentedJars", "false")
        systemProperty("robolectric.dependency.dir", it)
    }
}
