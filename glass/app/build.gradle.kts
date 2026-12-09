import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
}

kotlin {
    androidTarget()

    // iOS 目标预留（后续再加，源码结构 src/iosMain 已预留）：
    // listOf(iosArm64(), iosSimulatorArm64(), iosX64()).forEach { iosTarget ->
    //     iosTarget.binaries.framework {
    //         baseName = "CipReader"
    //         isStatic = true
    //     }
    // }

    jvmToolchain(21)

    sourceSets {
        val commonMain by getting {
            dependencies {
                implementation(compose.runtime)
            }
        }
        val androidMain by getting {
            dependencies {
                implementation(project(":backdrop"))
                implementation(compose.foundation)
                implementation(compose.ui)
                implementation(compose.material3)
                implementation(libs.androidx.activity.compose)
                implementation(libs.androidx.core.ktx)
                implementation(libs.kotlinx.coroutines.android)
            }
        }
        // iosMain 预留：
        // val iosMain by getting {
        //     dependencies {
        //         implementation(compose.runtime)
        //         implementation(compose.foundation)
        //         implementation(compose.material3)
        //         implementation(project(":backdrop"))
        //     }
        // }
    }
}

android {
    namespace = "com.dsh.cipreader"
    compileSdk = 35

    // KMP androidTarget 布局：manifest 在 androidMain，res/assets/java 沿用 src/main
    sourceSets["main"].apply {
        manifest.srcFile("src/androidMain/AndroidManifest.xml")
        res.srcDirs("src/main/res")
        assets.srcDirs("src/main/assets")
        java.srcDirs("src/main/java")
    }

    defaultConfig {
        applicationId = "com.dsh.cipreader"
        minSdk = 24
        targetSdk = 35
        versionCode = 20
        versionName = "4.7"
        resConfigs("zh", "en")
    }

    signingConfigs {
        create("release") {
            storeFile = file("../keystore/release.jks")
            storePassword = "cipreader123"
            keyAlias = "cipreader"
            keyPassword = "cipreader123"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            isShrinkResources = false
            signingConfig = signingConfigs.getByName("release")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        debug {
            signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
}
