plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
}

kotlin {
    // Kotlin 2.2.21：默认层级模板不再自动应用，显式开启
    applyDefaultHierarchyTemplate()

    androidTarget()

    // iOS 目标（Skia 实现位于 src/skiaMain，与上游 KMPLiquidGlass 同构）。
    // 本机为 Linux，iOS 目标由 macOS CI（linkReleaseFrameworkIosArm64）验证。
    iosArm64()
    iosSimulatorArm64()
    iosX64()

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

        // Skia 平台（iOS / Desktop）共用的 expect 实现：org.jetbrains.skia 后端。
        // 源码从上游 KMPLiquidGlass（Apache-2.0）skiaMain 移植，适配 Compose 1.8.2。
        val skiaMain by creating {
            dependsOn(commonMain)
        }
        val iosArm64Main by getting {
            dependsOn(skiaMain)
        }
        val iosSimulatorArm64Main by getting {
            dependsOn(skiaMain)
        }
        val iosX64Main by getting {
            dependsOn(skiaMain)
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
