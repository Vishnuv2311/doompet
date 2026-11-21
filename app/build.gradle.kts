import java.io.FileInputStream
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.google.devtools.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.google.services)
    alias(libs.plugins.firebase.crashlytics)
    // Lists the open-source licences of every library in the build, for Settings' licences screen
    alias(libs.plugins.oss.licenses)
}

val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties()
if (keystorePropertiesFile.exists()) {
    keystoreProperties.load(FileInputStream(keystorePropertiesFile))
}

// Whether a build reports at all: Firebase Analytics, Crashlytics and Meta's SDK through the manifest's ${statsOn},
// and our own calls through BuildConfig.STATS_ON
fun com.android.build.api.dsl.VariantDimension.stats(on: Boolean) {
    manifestPlaceholders["statsOn"] = on.toString()
    buildConfigField("boolean", "STATS_ON", on.toString())
}

android {
    namespace = "dev.vishnuv.realitycheck"
    compileSdk = 37

    defaultConfig {
        applicationId = "dev.vishnuv.realitycheck"
        minSdk = 26
        targetSdk = 36
        // The release workflow (.github/workflows/release.yml) passes both; local builds keep these
        versionCode = (findProperty("versionCode") as String?)?.toInt() ?: 6
        versionName = (findProperty("versionName") as String?) ?: "2.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Firebase Analytics, Crashlytics and Meta's SDK collect (AndroidManifest.xml); off for debug below
        stats(true)
        // -PtesterBuild: builds for remote testers show the version above the pet, so their recordings say which
        // build they ran. Production never passes it (the release workflow doesn't): rebuild without it to ship.
        buildConfigField("boolean", "TESTER", project.hasProperty("testerBuild").toString())
    }

    signingConfigs {
        create("release") {
            if (keystorePropertiesFile.exists()) {
                val storeFilePath = keystoreProperties["storeFile"] as String?
                if (!storeFilePath.isNullOrEmpty()) {
                    storeFile = file(storeFilePath)
                    storePassword = keystoreProperties["storePassword"] as String
                    keyAlias = keystoreProperties["keyAlias"] as String
                    keyPassword = keystoreProperties["keyPassword"] as String
                }
            }
        }
    }

    testOptions {
        // Firebase's exception classes read Android collections when they load; their values aren't what the tests check
        unitTests.isReturnDefaultValues = true
    }

    buildTypes {
        // Testing on our own phones stays out of the crash reports, the statistics and Meta's install numbers
        debug {
            stats(false)
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (keystorePropertiesFile.exists()) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
        // Release code (R8, not debuggable) signed with the debug key: installs over a debug build to
        // measure CPU and battery as users would see them
        create("profile") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
            // -PnoStats: for runs that install this build fresh on an emulator (tools/smoke/release_smoke.sh), which
            // would otherwise count as an install and a new user each time. The release build never reads it.
            if (project.hasProperty("noStats")) stats(false)
        }
    }
    // The Motion Lab's test scenes (tools/motion-lab/to_app.py), never in release
    sourceSets {
        getByName("debug").assets.directories += "src/labScenes/assets"
        getByName("profile").assets.directories += "src/labScenes/assets"
        // MigrationTestHelper reads the exported Room schemas
        getByName("androidTest").assets.directories += "$projectDir/schemas"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.navigation.compose)

    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.lottie)
    implementation(libs.kotlinx.serialization.json)

    // Meta: install and activation events for Instagram install ads
    implementation(libs.facebook.core)

    // Firebase
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.analytics)
    implementation(libs.firebase.crashlytics)
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)
    implementation(libs.firebase.storage)
    implementation(libs.firebase.functions)
    implementation(libs.firebase.messaging)
    implementation(libs.firebase.appcheck.playintegrity)
    // Debug builds get App Check tokens from a debug provider (register its token in the console)
    debugImplementation(libs.firebase.appcheck.debug)
    implementation(libs.kotlinx.coroutines.play.services)

    // Google Sign-In, credit packs, and downloading Our AI results in the background
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services)
    implementation(libs.googleid)
    implementation(libs.billing)
    implementation(libs.androidx.work)
    // Play's in-app review, asked after a happy moment (ReviewRule): at most 3 times, 30 days apart
    implementation(libs.play.review.ktx)
    // Play's in-app update, when config/app says this version must or should be updated
    implementation(libs.play.app.update.ktx)
    // Settings' "Open-source licences" (the list the oss-licenses plugin makes)
    implementation(libs.oss.licenses)
    // Debug builds only: reports leaked views, bitmaps and services (the service runs for hours)
    debugImplementation(libs.leakcanary)
    
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.json.schema.validator)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.room.testing)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.ui.test.junit4)
    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.ui.test.manifest)
}
