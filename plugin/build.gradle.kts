// 计算器插件本体。界面全部用宿主 API 的 UiNode 描述，插件自己不带任何 UI 依赖。
plugins {
    id("com.android.application")
}

android {
    namespace = "top.dzhz.plugin.calculator"
    compileSdk {
        version = release(37) {
        }
    }
    defaultConfig {
        applicationId = "top.dzhz.plugin.calculator"
        minSdk = 31
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }
}

dependencies {
    implementation(project(":plugin-api"))
    implementation("com.ezylang:EvalEx:3.8.0")
    implementation("ch.obermuhlner:big-math:2.3.2")
    testImplementation("junit:junit:4.13.2")
}
