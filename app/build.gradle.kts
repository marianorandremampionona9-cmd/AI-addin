plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
    id("com.google.gms.google-services")
}

// Bundle pour le Play Store : gradle bundleRelease -PplayStore=true. Google Play gère alors seul les mises à jour,
// donc l'application ne consulte pas GitHub (règle de Google Play sur les mises à jour).
val playStore = providers.gradleProperty("playStore").orNull == "true"

android {
    namespace = "mg.madagestion"
    compileSdk = 35

    defaultConfig {
        applicationId = "mg.madagestion"
        minSdk = 26
        targetSdk = 35
        versionCode = 6
        versionName = "0.6.0"
    }

    // Clé de test fixe : chaque APK de test peut s'installer par-dessus le précédent sans perdre les données.
    // Une version publique doit être signée avec une clé privée, jamais avec celle-ci.
    signingConfigs {
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        // Clé PRIVÉE de la version publiée : fournie par GitHub Secrets (variables d'environnement), jamais dans le dépôt.
        create("release") {
            val path = System.getenv("KEYSTORE_PATH")
            if (path != null) {
                storeFile = file(path)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }

    lint { checkReleaseBuilds = false }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    // Publicité : identifiants de TEST pour les versions de test (debug) afin de ne jamais cliquer sur de vraies pubs ;
    // vrais identifiants AdMob uniquement pour la version publiée (release).
    buildTypes {
        debug {
            manifestPlaceholders["admobAppId"] = "ca-app-pub-3940256099942544~3347511713"
            buildConfigField("String", "ADMOB_BANNER_ID", "\"ca-app-pub-3940256099942544/6300978111\"")
            buildConfigField("boolean", "GITHUB_UPDATES", "true")
            buildConfigField("boolean", "ASSISTANT_ENABLED", "true")
        }
        release {
            manifestPlaceholders["admobAppId"] = "ca-app-pub-4462380778456522~9509677903"
            buildConfigField("String", "ADMOB_BANNER_ID", "\"ca-app-pub-4462380778456522/6456973307\"")
            buildConfigField("boolean", "GITHUB_UPDATES", (!playStore).toString())
            // Assistant IA : retiré de la version Play Store tant que le serveur n'est pas prêt.
            buildConfigField("boolean", "ASSISTANT_ENABLED", (!playStore).toString())
            if (System.getenv("KEYSTORE_PATH") != null) signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

// Schéma exporté à chaque version de la base : sert à écrire et vérifier les migrations.
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    // Firebase (sans version : elle vient du BoM)
    implementation(platform("com.google.firebase:firebase-bom:33.7.0"))
    implementation("com.google.firebase:firebase-analytics")

    // Publicité (AdMob) et message de consentement (UMP)
    implementation("com.google.android.gms:play-services-ads:23.6.0")
    implementation("com.google.android.ump:user-messaging-platform:3.1.0")

    debugImplementation("androidx.compose.ui:ui-tooling")
    testImplementation("junit:junit:4.13.2")
}
