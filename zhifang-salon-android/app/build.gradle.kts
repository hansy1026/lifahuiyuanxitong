plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

android {
    namespace = "com.zhifang.salon"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.zhifang.salon"
        minSdk = 28
        targetSdk = 35
        versionCode = 8
        versionName = "1.1.1"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        ndk {
            abiFilters += listOf("arm64-v8a")
        }

        externalNativeBuild {
            cmake {
                arguments += listOf(
                    "-DANDROID_STL=c++_shared",
                    "-DLLAMA_CURL=OFF",
                    "-DLLAMA_BUILD_TESTS=OFF",
                    "-DLLAMA_BUILD_EXAMPLES=OFF",
                    "-DLLAMA_BUILD_SERVER=OFF",
                    "-DLLAMA_BUILD_COMMON=OFF",
                    "-DGGML_OPENMP=OFF",
                    "-DGGML_LLAMAFILE=OFF"
                )
                cppFlags += listOf("-O3", "-fexceptions", "-frtti")
            }
        }
    }

    flavorDimensions += "device"
    productFlavors {
        create("tablet") {
            dimension = "device"
            buildConfigField("Boolean", "IS_PHONE", "false")
            manifestPlaceholders["appOrientation"] = "sensorLandscape"
            manifestPlaceholders["appLabel"] = "志芳发艺"
        }
        create("phone") {
            dimension = "device"
            buildConfigField("Boolean", "IS_PHONE", "true")
            manifestPlaceholders["appOrientation"] = "portrait"
            manifestPlaceholders["appLabel"] = "志芳发艺"
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // 使用默认 debug 签名方便老板在平板与手机上直接覆盖安装更新
            signingConfig = signingConfigs.getByName("debug")
        }
        debug {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    androidResources {
        noCompress += listOf("onnx", "gguf", "txt", "bin")
    }

    packaging {
        jniLibs {
            useLegacyPackaging = true
            pickFirsts += listOf("lib/arm64-v8a/libc++_shared.so")
        }
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

// 手机轻量版排除原生 llama.cpp 与 C++ 运行时库，将安装包瘦身至约 18MB
androidComponents {
    onVariants(selector().withFlavor("device" to "phone")) { variant ->
        variant.packaging.jniLibs.excludes.add("**/libzhifang_llama.so")
        variant.packaging.jniLibs.excludes.add("**/libc++_shared.so")
    }
}

dependencies {
    // 离线语音库 Sherpa-ONNX AAR 仅打入平板完整版
    "tabletImplementation"(files("libs/sherpa-onnx-1.12.15.aar"))

    // Jetpack Compose BOM
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")

    // Core & Coroutines
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    // Room SQLite 数据库
    val roomVersion = "2.6.1"
    implementation("androidx.room:room-runtime:$roomVersion")
    implementation("androidx.room:room-ktx:$roomVersion")
    ksp("androidx.room:room-compiler:$roomVersion")

    // DataStore 本地配置
    implementation("androidx.datastore:datastore-preferences:1.1.1")

    // 本地图片加载（自定义海报与二维码）
    implementation("io.coil-kt:coil-compose:2.7.0")
    // WebDAV 云同步网络客户端（支持 MKCOL 等扩展方法，Coil 已共享此库无额外体积增加）
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    // 汉字转带声调拼音（支持自定义中文语音唤醒词 + 姓名同音字容错匹配）
    implementation("com.belerweb:pinyin4j:2.5.1")

    // 单元测试
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
    testImplementation("org.json:json:20240303")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
