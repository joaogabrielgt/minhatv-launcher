import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.minhatv.launcher"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.minhatv.tv"   // diferente da versão pessoal: as duas não se sobrescrevem
        minSdk = 29          // Android 10 ou mais novo
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
    }

    // Chave oficial de publicação: fica FORA do repositório (keystore.properties na raiz do projeto ou em
    // ~/.minhatv/). Sem ela, o APK sai assinado com a chave de debug de quem compila.
    val keystoreProps = listOf(rootProject.file("keystore.properties"), File(System.getProperty("user.home"), ".minhatv/keystore.properties"))
        .firstOrNull { it.exists() }?.let { f -> Properties().apply { f.inputStream().use { load(it) } } }
    signingConfigs {
        if (keystoreProps != null) create("oficial") {
            storeFile = file(keystoreProps.getProperty("storeFile"))
            storePassword = keystoreProps.getProperty("storePassword")
            keyAlias = keystoreProps.getProperty("keyAlias")
            keyPassword = keystoreProps.getProperty("keyPassword")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.findByName("oficial") ?: signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true; buildConfig = true }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.10.01")
    implementation(composeBom)
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.tv:tv-material:1.0.0")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("com.google.accompanist:accompanist-drawablepainter:0.36.0")
    implementation("dev.mobile:dadb:1.2.10")          // ADB do próprio aparelho: controle remoto virtual (uhid)
    implementation("com.google.zxing:core:3.5.3")   // só gera o QR code do "controle pelo celular"
}
