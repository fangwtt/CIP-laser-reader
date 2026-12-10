plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    // Kotlin 2.2.21：默认层级模板不再自动应用，显式开启以生成 iosMain 等中间源集
    applyDefaultHierarchyTemplate()

    androidTarget()

    sourceSets.getByName("androidUnitTest").dependencies {
        implementation("junit:junit:4.13.2")
    }

    // iOS 目标：本机为 Linux 无法编译（K/N 将 iOS 目标限定在 macOS host），
    // 由 GitHub Actions（macos-15）执行 :app:linkReleaseFrameworkIosArm64 验证。
    listOf(
        iosArm64(),
        iosSimulatorArm64(),
        iosX64()
    ).forEach { iosTarget ->
        iosTarget.binaries.framework {
            baseName = "CipReader"
            isStatic = true
        }
    }

    jvmToolchain(21)

    compilerOptions {
        freeCompilerArgs.addAll(
            "-Xexpect-actual-classes"
        )
    }

    sourceSets {
        val commonMain by getting {
            dependencies {
                implementation(compose.runtime)
                implementation(compose.foundation)
                implementation(compose.ui)
                implementation(compose.material3)
                implementation(project(":backdrop"))
                implementation(libs.kotlinx.coroutines.core)
                implementation(libs.kotlinx.serialization.json)
            }
        }
        val androidMain by getting {
            dependencies {
                implementation(libs.androidx.activity.compose)
                implementation(libs.androidx.core.ktx)
                implementation(libs.kotlinx.coroutines.android)
            }
        }
        val iosMain by getting {
            dependencies {
                // 共享 UI/数据层/协议层全部在 commonMain；iOS 仅补平台 actual
            }
        }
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
        versionCode = 26
        versionName = "5.3"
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
