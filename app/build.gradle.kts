plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "pl.cubetimer"
    compileSdk = 35

    defaultConfig {
        applicationId = "pl.cubetimer.app"
        minSdk = 26
        targetSdk = 35
        // Numer kolejnego buildu z GitHuba – każda nowa wersja ma wyższy numer.
        val build = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()
        versionCode = build
        versionName = "0.1.$build"
    }

    // Stały klucz podpisu zapisany w repozytorium: dzięki niemu każda nowa wersja
    // instaluje się jako aktualizacja (bez odinstalowania i bez utraty danych).
    signingConfigs {
        create("fixed") {
            storeFile = rootProject.file("keystore/app.keystore")
            storePassword = "cubetimer"
            keyAlias = "cubetimer"
            keyPassword = "cubetimer"
        }
    }

    buildTypes {
        getByName("debug") {
            signingConfig = signingConfigs.getByName("fixed")
        }
        getByName("release") {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("fixed")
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
    }

    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }

    packaging {
        resources {
            excludes += setOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "META-INF/LICENSE*",
                "META-INF/NOTICE*",
                "META-INF/DEPENDENCIES",
                "META-INF/versions/9/previous-compilation-data.bin",
            )
        }
    }
}

dependencies {
    implementation(project(":core"))

    // Oficjalny generator scrambli WCA (TNoodle) – ten sam kod, którego używa się na zawodach.
    implementation("org.worldcubeassociation.tnoodle:lib-scrambles:0.20.0") {
        exclude(group = "com.google.gwt")
    }
    // Rysowanie podglądu scrambla (TNoodle generuje SVG).
    implementation("com.caverock:androidsvg-aar:1.4")

    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
}
