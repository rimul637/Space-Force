plugins {
    id("com.android.application")
    kotlin("android")
    id("org.jetbrains.kotlin.plugin.compose")
}
val releaseKey = providers.environmentVariable("SPACE_FORCE_KEYSTORE")
android {
    namespace = "com.spaceforce.shooter"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.spaceforce.shooter"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"
    }
    signingConfigs {
        if (releaseKey.isPresent) create("distribution") {
            storeFile = file(releaseKey.get())
            storeType = "PKCS12"
            storePassword = providers.environmentVariable("SPACE_FORCE_PASSWORD").get()
            keyAlias = "space-force"
            keyPassword = storePassword
        }
    }
    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("distribution")
            isMinifyEnabled = true
            isShrinkResources = true
            ndk.debugSymbolLevel = "FULL"
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.10.01"))
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.datastore:datastore-preferences:1.1.7")
    testImplementation("junit:junit:4.13.2")
}

// Neither optional native path is reachable from the release build.
// R8 checks in proguard-rules.pro guard these exclusions.
androidComponents.onVariants(androidComponents.selector().withBuildType("release")) { variant ->
    variant.packaging.jniLibs.excludes.addAll(
        "**/libdatastore_shared_counter.so",
        "**/libandroidx.graphics.path.so"
    )
}
