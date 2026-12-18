import java.time.Instant
import java.time.temporal.ChronoUnit

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ktlint)
    alias(libs.plugins.detekt)
}

val resolvedVersionName: String =
    providers.gradleProperty("versionName").orElse("0.1.0-dev").get()

val resolvedVersionCode: Int =
    providers.gradleProperty("versionCode").map { it.toInt() }.orElse(1).get()

val resolvedGitSha: String =
    providers.exec {
        commandLine("git", "rev-parse", "--short=7", "HEAD")
        isIgnoreExitValue = true
    }.standardOutput.asText.map { raw ->
        raw.trim().ifEmpty { "unknown" }
    }.orElse("unknown").get()

val resolvedBuildTimeUtc: String =
    providers.gradleProperty("buildTimeUtc")
        .orElse(Instant.now().truncatedTo(ChronoUnit.SECONDS).toString())
        .get()

val releaseKeystoreFile: File? =
    providers.environmentVariable("RELEASE_KEYSTORE_PATH").orNull?.let { path ->
        require(path.isNotBlank()) { "RELEASE_KEYSTORE_PATH is set but empty" }
        file(path).also { keystore ->
            require(keystore.isFile) { "RELEASE_KEYSTORE_PATH is set but there is no file at $path" }
        }
    }

android {
    namespace = "com.dewijones.outdoorar"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.dewijones.outdoorar"
        minSdk = 26
        targetSdk = 35
        versionCode = resolvedVersionCode
        versionName = resolvedVersionName

        buildConfigField("String", "GIT_SHA", "\"$resolvedGitSha\"")
        buildConfigField("String", "BUILD_TIME_UTC", "\"$resolvedBuildTimeUtc\"")
        buildConfigField("String", "DEFAULT_CAPTURE_REPO", "\"dewijones92/outdoor-ar-captures\"")
    }

    signingConfigs {
        if (releaseKeystoreFile != null) {
            val keystorePassword = providers.environmentVariable("RELEASE_KEYSTORE_PASSWORD").orNull
            require(!keystorePassword.isNullOrBlank()) {
                "RELEASE_KEYSTORE_PATH is set but RELEASE_KEYSTORE_PASSWORD is missing"
            }
            create("stable") {
                storeFile = releaseKeystoreFile
                storeType = "PKCS12"
                storePassword = keystorePassword
                keyAlias = "outdoor-ar-poc"
                keyPassword = keystorePassword
            }
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.findByName("stable") ?: signingConfigs.getByName("debug")
        }
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    kotlinOptions {
        jvmTarget = "21"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    sourceSets {
        getByName("test") {
            kotlin.srcDir("$rootDir/shared/src/testFixtures/kotlin")
        }
    }

    lint {
        abortOnError = true
        warningsAsErrors = false
        checkReleaseBuilds = false
    }
}

ktlint {
    android.set(true)
    ignoreFailures.set(false)
    reporters {
        reporter(org.jlleitschuh.gradle.ktlint.reporter.ReporterType.PLAIN)
        reporter(org.jlleitschuh.gradle.ktlint.reporter.ReporterType.HTML)
    }
}

detekt {
    buildUponDefaultConfig = true
    allRules = false
    config.setFrom(files("$rootDir/config/detekt/detekt.yml"))
}

dependencies {
    implementation(project(":shared"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.google.ar.core)
    implementation(libs.kotlinx.coroutines.android)

    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
}
