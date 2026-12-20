plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "br.com.identidadeoffroad.launcher"
    compileSdk = 34

    defaultConfig {
        applicationId = "br.com.identidadeoffroad.launcher"
        minSdk = 26
        // targetSdk 28 de propósito: é o que permite a um app comum ligar o Wi-Fi sozinho
        // (a partir do 29 o Android bloqueia setWifiEnabled). Instala normal no Android 14.
        //noinspection ExpiredTargetSdkVersion
        targetSdk = 28
        versionCode = 31
        versionName = "3.0.1"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // assinado com a chave de debug para poder instalar direto na central
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
}
