import java.io.FileInputStream
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.androidx.room)
}

android {
    namespace = "dev.karasawaumi.dontforget"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "dev.karasawaumi.dontforget"
        minSdk = 29
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // 每一版的数据库结构导出到 app/schemas，设备端测试用它检查数据库升级。
    room {
        schemaDirectory("$projectDir/schemas")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
    }
    lint {
        // 这个检查要求使用 Fragment 1.3.0 以上版本，而应用只用 Compose，没有 Fragment，所以关闭它。
        disable += "InvalidFragmentVersionForActivityResult"
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            // 正式版的签名信息放在项目根目录的 keystore.properties 里（storeFile、storePassword、keyAlias、keyPassword）。
            // 没有这个文件时生成未签名的安装包。
            val keystore = rootProject.file("keystore.properties")
            if (keystore.exists()) {
                val properties = Properties().apply { FileInputStream(keystore).use(::load) }
                signingConfig = signingConfigs.create("release") {
                    storeFile = rootProject.file(properties.getProperty("storeFile"))
                    storePassword = properties.getProperty("storePassword")
                    keyAlias = properties.getProperty("keyAlias")
                    keyPassword = properties.getProperty("keyPassword")
                }
            }
        }
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.play.services.location)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.room.testing)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.junit)
    implementation(libs.kotlinx.serialization.json)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
