import java.util.Properties


plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("com.google.devtools.ksp")
}

var composeVersion = "1.5.4"
val roomVersion = "2.5.2"

// Supabase settings come from local.properties (gitignored) or the environment (CI), never from git.
// Only the URL and the publishable key go into the app: the secret key bypasses every access rule.
val localProperties = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}
fun localSetting(name: String): String = (localProperties.getProperty(name) ?: System.getenv(name) ?: "").trim()
fun supabaseSetting(name: String): String {
    val value = localSetting(name)
    check(!value.startsWith("sb_secret_")) { "$name holds a secret key. Only the publishable key may go in the app." }
    return value
}

// Release signing: the keystore and its passwords live in local.properties (or the environment), never in git.
// Without all four, release builds are signed with the debug key, which is fine for trying one but not for Play.
val releaseSigningKeys = listOf("RELEASE_STORE_FILE", "RELEASE_STORE_PASSWORD", "RELEASE_KEY_ALIAS", "RELEASE_KEY_PASSWORD")
// -PdebugSignRelease signs the release build with the debug key even when the real one is set, so it can be
// installed over a debug install (keeping its data) to try out what R8 did to it.
val releaseSigningReady = !project.hasProperty("debugSignRelease") && releaseSigningKeys.all { localSetting(it).isNotEmpty() }

android {
    namespace = "com.example.taikoban"
    compileSdk = 34

    defaultConfig {
        // The id on Play and what Google sign-in is registered against, so don't change it again.
        // The code package (namespace) is still com.example.taikoban; that only names R and BuildConfig.
        applicationId = "com.niisoks.taikoban"
        minSdk = 24
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"

        // Puts every device test on the offline account, so tests never reach the backend.
        testInstrumentationRunner = "com.example.taikoban.OfflineTestRunner"
        buildConfigField("String", "SUPABASE_URL", "\"${supabaseSetting("SUPABASE_URL")}\"")
        buildConfigField("String", "SUPABASE_PUBLISHABLE_KEY", "\"${supabaseSetting("SUPABASE_PUBLISHABLE_KEY")}\"")
        // Public by design: it names the app to Google, it doesn't grant anything.
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"${supabaseSetting("GOOGLE_WEB_CLIENT_ID")}\"")
        // Where the privacy policy is published (public by nature). Blank hides the link in the app.
        buildConfigField("String", "PRIVACY_POLICY_URL", "\"${supabaseSetting("PRIVACY_POLICY_URL")}\"")
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    configurations{
        all {
            exclude(group = "com.intellij", module = "annotations")
        }
    }

    signingConfigs {
        if (releaseSigningReady) {
            create("release") {
                storeFile = file(localSetting("RELEASE_STORE_FILE"))
                storePassword = localSetting("RELEASE_STORE_PASSWORD")
                keyAlias = localSetting("RELEASE_KEY_ALIAS")
                keyPassword = localSetting("RELEASE_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            // R8: removes unused code and resources and shortens names. Rules for what must stay are in proguard-rules.pro.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = if (releaseSigningReady) {
                signingConfigs.getByName("release")
            } else {
                logger.warn("Release signing keys aren't set (see RELEASE_* in local.properties): signing with the debug key.")
                signingConfigs.getByName("debug")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
    kotlinOptions {
        jvmTarget = "1.8"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    composeOptions {
        kotlinCompilerExtensionVersion = "1.4.3"
    }
    testOptions {
        // Same for JVM tests (read by OfflineOnly).
        unitTests.all { it.systemProperty("taikoban.offlineOnly", "true") }
    }
    sourceSets {
        // MigrationTestHelper reads the exported schemas from here.
        getByName("androidTest").assets.srcDir("$projectDir/schemas")
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

// KSP's task doesn't take kotlinOptions, so set the target for every Kotlin task to match Java's.
tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
    kotlinOptions.jvmTarget = "1.8"
}

ksp {
    // Committed, so later versions can migrate saved scores instead of wiping them.
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation("com.quickbirdstudios:opencv:4.5.3.0")
    implementation("androidx.core:core-ktx:1.9.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.6.2")
    implementation("androidx.activity:activity-compose:1.8.1")
    implementation(platform("androidx.compose:compose-bom:2023.03.00"))
    implementation("androidx.navigation:navigation-compose:2.7.7")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.6.2")
    implementation("androidx.room:room-runtime:$roomVersion")
    implementation("androidx.room:room-ktx:$roomVersion")
    // Sends saved scores and songs when there is a connection, and refreshes the leaderboards.
    implementation("androidx.work:work-runtime-ktx:2.8.1")
    ksp("androidx.room:room-compiler:$roomVersion")
    // Reads new song titles off results photos. Bundled model: on the device, works offline.
    implementation("com.google.mlkit:text-recognition-japanese:16.0.1")
    // Google sign-in through Android's Credential Manager.
    implementation("androidx.credentials:credentials:1.3.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.3.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
    testImplementation("junit:junit:4.13.2")
    // The real org.json: Android's is only a stub in JVM tests.
    testImplementation("org.json:json:20240303")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4:$composeVersion")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.5.1")
    androidTestImplementation("androidx.room:room-testing:$roomVersion")
    androidTestImplementation(platform("androidx.compose:compose-bom:2023.03.00"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest:$composeVersion")
}