import org.gradle.process.ExecOperations
import java.util.Properties
import javax.inject.Inject

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

// Release signing comes from keystore.properties (git-ignored, see keystore.properties.example) or from
// WHALE_KEYSTORE_FILE / WHALE_KEYSTORE_PASSWORD / WHALE_KEY_ALIAS / WHALE_KEY_PASSWORD. Never commit these.
val keystoreProperties = Properties().apply {
    rootProject.file("keystore.properties").takeIf { it.isFile }?.inputStream()?.use { load(it) }
}

fun signingValue(property: String, environment: String): String? =
    (keystoreProperties.getProperty(property) ?: System.getenv(environment))?.takeIf { it.isNotBlank() }

// APKs are named Whale-<abi>-<build type>.apk; the update check looks for these names.
base.archivesName = "Whale"

android {
    // The Kotlin package stays com.whale.app; only the installed application id changed.
    namespace = "com.whale.app"
    compileSdk = 37
    ndkVersion = "30.0.16248370"

    defaultConfig {
        applicationId = "com.tdeepvision.whale"
        minSdk = 29
        targetSdk = 37
        versionCode = 2
        versionName = "1.0.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    androidResources {
        localeFilters += listOf("ar", "en")
    }

    signingConfigs {
        val storeFilePath = signingValue("storeFile", "WHALE_KEYSTORE_FILE")
        val storePass = signingValue("storePassword", "WHALE_KEYSTORE_PASSWORD")
        val alias = signingValue("keyAlias", "WHALE_KEY_ALIAS")
        val keyPass = signingValue("keyPassword", "WHALE_KEY_PASSWORD")
        if (storeFilePath != null && storePass != null && alias != null && keyPass != null) {
            create("release") {
                storeFile = rootProject.file(storeFilePath)
                storePassword = storePass
                keyAlias = alias
                keyPassword = keyPass
            }
        } else {
            logger.warn("whale: no release keystore configured, release builds are signed with the debug key.")
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            // Without a configured keystore, fall back to the debug key so the optimized build can still be
            // installed and tested. Never distribute an APK signed that way.
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        // yt-dlp, ffmpeg and aria2c are executed from nativeLibraryDir, so they must be extracted to disk.
        jniLibs.useLegacyPackaging = true
        // youtubedl-android ships zip archives named lib*.zip.so; llvm-strip must not touch them.
        jniLibs.keepDebugSymbols += "**/*.zip.so"
        // The JNA AAR also ships ABIs whale does not support.
        jniLibs.excludes += listOf("lib/armeabi/**", "lib/mips/**", "lib/mips64/**")
    }

    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86_64", "x86")
            isUniversalApk = true
        }
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    lint {
        warningsAsErrors = false
        abortOnError = true
        checkDependencies = true
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
    arg("room.generateKotlin", "true")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.splashscreen)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.navigation.compose)

    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)

    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.documentfile)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    implementation(libs.youtubedl.library)
    implementation(libs.youtubedl.ffmpeg)
    implementation(libs.youtubedl.aria2c)

    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.okhttp)

    implementation(libs.jna) { artifact { type = "aar" } }

    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    testImplementation(libs.junit4)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
    testImplementation(libs.mockk)

    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.espresso.core)
}

val rustCrate = rootProject.layout.projectDirectory.dir("rust_core")
val rustSources = files(
    rustCrate.dir("src"),
    rustCrate.file("Cargo.toml"),
    rustCrate.file("Cargo.lock"),
    rustCrate.file(".cargo/config.toml"),
    rustCrate.file("uniffi.toml"),
    rustCrate.file("uniffi-bindgen.rs"),
)

val osName = providers.systemProperty("os.name")
val cargoHome = providers.environmentVariable("CARGO_HOME")
val userHome = providers.systemProperty("user.home")

val cargoExecutable = osName
    .zip(cargoHome.orElse("")) { os, home -> os to home }
    .zip(userHome) { (os, home), userHomeDir ->
        val exe = if (os.startsWith("Windows")) "cargo.exe" else "cargo"
        val fromCargoHome = home.takeIf { it.isNotEmpty() }?.let { File(it, "bin/$exe") }
        val fromUserHome = File(userHomeDir, ".cargo/bin/$exe")
        when {
            fromCargoHome != null && fromCargoHome.isFile -> fromCargoHome.absolutePath
            fromUserHome.isFile -> fromUserHome.absolutePath
            else -> "cargo"
        }
    }

val hostLibrary = osName.map { os ->
    when {
        os.startsWith("Windows") -> "rust_core.dll"
        os.startsWith("Mac") -> "librust_core.dylib"
        else -> "librust_core.so"
    }
}

val cargoNdkBuild = tasks.register<CargoNdkTask>("cargoNdkBuild") {
    sources.from(rustSources)
    crateDir.set(rustCrate)
    cargo.set(cargoExecutable)
    cargoHomeDir.set(cargoHome.orElse(userHome.map { File(it, ".cargo").path }))
    abis.set(listOf("arm64-v8a", "armeabi-v7a", "x86_64", "x86"))
    ndkDir.set(androidComponents.sdkComponents.ndkDirectory)
    outputDir.set(layout.buildDirectory.dir("generated/rust/jniLibs"))
}

val uniffiBindings = tasks.register<UniffiBindingsTask>("uniffiBindings") {
    sources.from(rustSources)
    crateDir.set(rustCrate)
    cargo.set(cargoExecutable)
    hostLibName.set(hostLibrary)
    outputDir.set(layout.buildDirectory.dir("generated/rust/kotlin"))
}

androidComponents {
    onVariants { variant ->
        variant.sources.jniLibs?.addGeneratedSourceDirectory(cargoNdkBuild, CargoNdkTask::outputDir)
        variant.sources.kotlin?.addGeneratedSourceDirectory(uniffiBindings, UniffiBindingsTask::outputDir)
    }
}

abstract class CargoNdkTask : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sources: ConfigurableFileCollection

    @get:Internal
    abstract val crateDir: DirectoryProperty

    @get:Internal
    abstract val cargo: Property<String>

    @get:Internal
    abstract val cargoHomeDir: Property<String>

    @get:Input
    abstract val abis: ListProperty<String>

    @get:Internal
    abstract val ndkDir: DirectoryProperty

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @get:Inject
    abstract val exec: ExecOperations

    @TaskAction
    fun build() {
        val arguments = mutableListOf(cargo.get(), "ndk")
        abis.get().forEach { abi ->
            arguments += listOf("-t", abi)
        }
        arguments += listOf("-o", outputDir.get().asFile.absolutePath, "build", "--release")

        // Panic messages carry source paths. Replace the local folders, or the APK shows who built it and where.
        // Flags are separated by \u001f because the paths may contain spaces.
        val flags = System.getenv("CARGO_ENCODED_RUSTFLAGS")?.split('\u001f')
            ?: System.getenv("RUSTFLAGS")?.split(' ')
            ?: emptyList()
        val remapped = flags.filter { it.isNotBlank() } + listOf(
            "--remap-path-prefix=${cargoHomeDir.get()}=/cargo",
            "--remap-path-prefix=${crateDir.get().asFile.absolutePath}=/whale/rust_core",
        )

        exec.exec {
            workingDir(crateDir.get().asFile)
            environment("ANDROID_NDK_HOME", ndkDir.get().asFile.absolutePath)
            environment("CARGO_ENCODED_RUSTFLAGS", remapped.joinToString("\u001f"))
            commandLine(arguments)
        }
    }
}

abstract class UniffiBindingsTask : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sources: ConfigurableFileCollection

    @get:Internal
    abstract val crateDir: DirectoryProperty

    @get:Internal
    abstract val cargo: Property<String>

    @get:Input
    abstract val hostLibName: Property<String>

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @get:Inject
    abstract val exec: ExecOperations

    @TaskAction
    fun generate() {
        val outDir = outputDir.get().asFile
        outDir.listFiles()?.forEach { it.deleteRecursively() }
        outDir.mkdirs()

        // Bindings must come from the host build: the release Android .so is stripped and carries no UniFFI metadata.
        // `cargo run` below only builds the rlib, so build the host cdylib first.
        exec.exec { workingDir(crateDir.get().asFile); commandLine(cargo.get(), "build", "--features", "bindgen", "--lib") }
        exec.exec {
            workingDir(crateDir.get().asFile)
            commandLine(
                cargo.get(),
                "run",
                "--features",
                "bindgen",
                "--bin",
                "uniffi-bindgen",
                "generate",
                "--library",
                "target/debug/${hostLibName.get()}",
                "--language",
                "kotlin",
                "--out-dir",
                outDir.absolutePath,
                "--no-format",
            )
        }
    }
}



