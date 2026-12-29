plugins { id("com.android.application") }

android {
    namespace = "fr.kado.anniversaires"
    compileSdk = 37
    defaultConfig {
        applicationId = "fr.kado.anniversaires"
        minSdk = 31
        targetSdk = 37
        versionCode = 3
        versionName = "0.2.1"
    }
    // La version d'essai s'installe à côté de la vraie, signée avec une autre clé.
    buildTypes { debug { applicationIdSuffix = ".essai" } }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    // Bloc chiffré destiné à Google Play, refusé par F-Droid.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
}

dependencies { testImplementation("junit:junit:4.13.2") }
