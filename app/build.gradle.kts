plugins { id("com.android.application") }

android {
    namespace = "br.com.identidadeoffroad.gopro"
    compileSdk = 34
    defaultConfig {
        applicationId = "br.com.identidadeoffroad.gopro"
        minSdk = 26
        // 28 de propósito: permite ligar o Wi-Fi e entrar na rede da câmera sem passo manual.
        //noinspection ExpiredTargetSdkVersion
        targetSdk = 28
        versionCode = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()
        versionName = "1.0.$versionCode"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    lint { abortOnError = false }
}
