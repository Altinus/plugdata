import java.util.Properties

plugins {
    id("com.android.application")
}

fun resolveInstalledNdkVersion(): String? {
    providers.gradleProperty("ndkVersion")
        .orElse(providers.environmentVariable("ANDROID_NDK_VERSION"))
        .orNull?.takeIf { it.isNotBlank() }?.let { return it }

    val localProps = Properties().apply {
        rootProject.file("local.properties").takeIf { it.isFile }?.inputStream()?.use(::load)
    }
    val sdkPath = localProps.getProperty("sdk.dir")
        ?: System.getenv("ANDROID_HOME")
        ?: System.getenv("ANDROID_SDK_ROOT")
        ?: return null

    return File(sdkPath, "ndk").listFiles()
        ?.filter { it.isDirectory && File(it, "source.properties").isFile }
        ?.map { it.name }
        ?.maxWithOrNull(compareBy(
            { it.split('.').getOrNull(0)?.toIntOrNull() ?: 0 },
            { it.split('.').getOrNull(1)?.toIntOrNull() ?: 0 },
            { it.split('.').getOrNull(2)?.toIntOrNull() ?: 0 }
        ))
}

android {
    namespace = "org.plugdata.android"
    compileSdk = 35
    resolveInstalledNdkVersion()?.let { ndkVersion = it }

    defaultConfig {
        applicationId = "org.plugdata.android"
        minSdk = 29
        targetSdk = 34
        versionCode = 1
        versionName = "0.9.4"

        ndk {
            abiFilters += "arm64-v8a"
        }

        externalNativeBuild {
            cmake {
                targets += "juce_jni"
                arguments += listOf("-DANDROID_STL=c++_shared", "-DANDROID_PLATFORM=android-29")
                cppFlags += "-std=c++20"
                cFlags += "-std=gnu11"
            }
        }
    }

    val generatedAssetsRoot = layout.buildDirectory.dir("generated/plugdataAssets").get().asFile

    sourceSets {
        getByName("main") {
            val juceModules = file("../../Libraries/JUCE/modules")
            java.srcDirs(
                "src/main/java",
                File(juceModules, "juce_core/native/javacore/init"),
                File(juceModules, "juce_core/native/javacore/app"),
                File(juceModules, "juce_core/native/java/app"),
                File(juceModules, "juce_audio_devices/native/java/app"),
                File(juceModules, "juce_audio_devices/native/javaopt/app"),
                File(juceModules, "juce_gui_basics/native/java/app"),
                File(juceModules, "juce_gui_basics/native/javaopt/app"),
                File(juceModules, "juce_opengl/native/java/app")
            )
        }
        getByName("debug") { assets.srcDir(File(generatedAssetsRoot, "debug")) }
        getByName("release") { assets.srcDir(File(generatedAssetsRoot, "release")) }
    }

    externalNativeBuild {
        cmake {
            path = file("CMakeLists.txt")
            version = "3.22.1+"
        }
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")
            externalNativeBuild.cmake.arguments +=
                "-DPD_ASSETS_OUTPUT_DIR=${File(generatedAssetsRoot, "release").invariantSeparatorsPath}"
        }
        getByName("debug") {
            isJniDebuggable = true
            externalNativeBuild.cmake.arguments +=
                "-DPD_ASSETS_OUTPUT_DIR=${File(generatedAssetsRoot, "debug").invariantSeparatorsPath}"
        }
    }

    androidResources {
        noCompress += "bin"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

tasks.withType<JavaCompile>().configureEach {
    // PlugDataActivity replaces JUCE's optional JuceActivity (which expects push-notification JNI hooks).
    exclude("com/rmsl/juce/JuceActivity.java")
}

// Ensure CMake packages plugdata-resources.bin matching BinaryData.h before Gradle merges APK assets.
tasks.configureEach {
    val match = Regex("^merge(.+)Assets$").matchEntire(name)
    if (match != null) {
        dependsOn("externalNativeBuild${match.groupValues[1]}")
    }
}
