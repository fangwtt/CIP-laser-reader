plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
}

kotlin {
    androidTarget()

    // iOS 目标预留（后续再加，源码在 iosMain 时补回 skiaMain）：
    // iosArm64()
    // iosSimulatorArm64()
    // iosX64()

    jvmToolchain(21)

    compilerOptions {
        freeCompilerArgs.addAll(
            // LayerRecorder.kt 使用 context(node: DelegatableNode)，必须保留
            "-Xcontext-parameters",
            "-Xexpect-actual-classes"
        )
    }

    sourceSets {
        val commonMain by getting {
            dependencies {
                implementation(compose.runtime)
                implementation(compose.foundation)
                implementation(compose.ui)
            }
        }
        val androidMain by getting {
            dependencies {
                implementation(libs.androidx.annotation)
            }
        }
    }
}

android {
    namespace = "com.kashif_e.backdrop"
    compileSdk = 35

    defaultConfig {
        minSdk = 24
        consumerProguardFiles("consumer-rules.pro")
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    buildFeatures {
        compose = true
    }
}
