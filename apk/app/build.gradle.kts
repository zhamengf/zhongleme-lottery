import org.gradle.api.tasks.Copy
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.chaquo.python")
}

android {
    namespace = "app.zhongjiangme"
    compileSdk = 35

    defaultConfig {
        applicationId = "app.zhongjiangme"
        minSdk = 26
        targetSdk = 35
        versionCode = 23
        versionName = "1.0.23"
        ndk {
            abiFilters += listOf("arm64-v8a", "x86_64")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

android.applicationVariants.configureEach {
    val apkVersion = versionName
    outputs.configureEach {
        val output = this as com.android.build.gradle.internal.api.BaseVariantOutputImpl
        output.outputFileName = "zhongleme-lottery-$apkVersion.apk"
    }
}

val localProperties = Properties().apply {
    val propertiesFile = rootProject.file("local.properties")
    if (propertiesFile.isFile) {
        propertiesFile.inputStream().use { load(it) }
    }
}

chaquopy {
    defaultConfig {
        version = "3.11"
        // Allow Android Studio to use a local interpreter even when it is not on PATH.
        localProperties.getProperty("chaquopy.buildPython")?.takeIf { it.isNotBlank() }?.let {
            buildPython(rootProject.file(it).absolutePath)
        }
        pip {
            install("numpy==1.26.2")
            install("requests")
            install("beautifulsoup4")
        }
    }
}

val lotteryRoot = rootProject.projectDir.resolve("../lottery")

tasks.register<Copy>("syncLotteryPython") {
    from(lotteryRoot) {
        include("analysis/**/*.py")
        include("services/**/*.py")
        include("sources/**/*.py")
        include("fetch.py")
        include("skills/**")
    }
    into(layout.projectDirectory.dir("src/main/python"))
}

tasks.register<Copy>("syncLotterySeed") {
    from(lotteryRoot.resolve("data")) {
        include("ssq.csv")
        include("dlt.csv")
    }
    into(layout.projectDirectory.dir("src/main/assets/seed"))
}

tasks.named("preBuild").configure {
    dependsOn("syncLotteryPython", "syncLotterySeed")
}

afterEvaluate {
    tasks.matching {
        it.name != "syncLotteryPython" && (
            it.name.contains("Python") || it.name.contains("python") || it.name.contains("ChaQuo")
            )
    }.configureEach {
        dependsOn("syncLotteryPython")
    }
    tasks.matching { it.name.contains("Assets") }.configureEach {
        dependsOn("syncLotterySeed")
    }
}

dependencies {
    val bom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(bom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    val camera = "1.4.1"
    implementation("androidx.camera:camera-core:$camera")
    implementation("androidx.camera:camera-camera2:$camera")
    implementation("androidx.camera:camera-lifecycle:$camera")
    implementation("androidx.camera:camera-view:$camera")
    implementation("com.google.mlkit:text-recognition-chinese:16.0.1")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
