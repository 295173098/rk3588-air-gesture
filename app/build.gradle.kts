plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.rk3588.airgesture"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.rk3588.airgesture"
        minSdk = 28
        targetSdk = 34
        versionCode = 4
        versionName = "2.2"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }

    // debug 签名打包 release, 便于 adb 安装
    signingConfigs {
        getByName("debug") {
            storeFile = file("${System.getProperty("user.home")}/.android/debug.keystore")
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")
        }
        debug {
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    buildFeatures {
        viewBinding = true
        buildConfig = true
    }

    androidResources {
        // RKNN 模型本身压缩收益很低, 不压缩可加快打包,
        // 运行时 AssetManager 也能直接映射读取, 不必先解压到内存
        noCompress += listOf("rknn")
    }

}

dependencies {
    // 手势识别库 (外部帧输入 + NPU 推理 + 动作执行)
    implementation(project(":gesturelib"))
    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.appcompat:appcompat:1.6.1")
    implementation("androidx.viewpager:viewpager:1.0.0")
    implementation("com.google.android.material:material:1.11.0")
    implementation("com.gitee.shotter_admin:permission-library:V1.0.8.7")
    testImplementation("junit:junit:4.13.2")
    implementation("com.github.getActivity:Toaster:12.6")

}
