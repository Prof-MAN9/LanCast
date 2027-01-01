plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.services)
}

android {
  namespace = "com.example"
  compileSdk { version = release(37) { minorApiLevel = 0 } }

  defaultConfig {
    applicationId = "com.aistudio.lancast.xktqvb"
    minSdk = 24
    targetSdk = 37
    versionCode = 13
    versionName = "13.0"

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    if (providers.gradleProperty("enableAbiSplits").orNull != "true") {
      ndk {
        abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
      }
    }

    val dotEnvMap = mutableMapOf<String, String>()
    val dotEnvFile = rootProject.file(".env")
    if (dotEnvFile.isFile) {
      dotEnvFile.readLines().forEach { line ->
        val trimmed = line.trim()
        if (trimmed.isNotEmpty() && !trimmed.startsWith("#") && trimmed.contains("=")) {
          val eq = trimmed.indexOf('=')
          val key = trimmed.substring(0, eq).trim()
          val value = trimmed.substring(eq + 1).trim().trim('"', '\'')
          if (key.isNotEmpty()) dotEnvMap[key] = value
        }
      }
    }
    fun buildConfigSecret(name: String): String {
      val raw = System.getenv(name)?.takeIf { it.isNotBlank() }
        ?: dotEnvMap[name].orEmpty()
      val escaped = raw.replace("\\", "\\\\").replace("\"", "\\\"")
      return "\"$escaped\""
    }
    buildConfigField("String", "ONEDRIVE_CLIENT_ID", buildConfigSecret("ONEDRIVE_CLIENT_ID"))
    buildConfigField("String", "GOOGLE_SLIDES_CLIENT_ID", buildConfigSecret("GOOGLE_SLIDES_CLIENT_ID"))
  }

  // Do not remove or modify these signingConfigs. They are necessary for building, installing,
  // and updating Android apps in AI Studio.
  signingConfigs {
    create("release") {
      val keystorePath = System.getenv("KEYSTORE_PATH") ?: "${rootDir}/my-upload-key.jks"
      storeFile = file(keystorePath)
      storePassword = System.getenv("STORE_PASSWORD")
      keyAlias = "upload"
      keyPassword = System.getenv("KEY_PASSWORD")
    }
    create("debugConfig") {
      storeFile = file("${rootDir}/debug.keystore")
      storePassword = "android"
      keyAlias = "androiddebugkey"
      keyPassword = "android"
    }
  }

  buildTypes {
    release {
      isCrunchPngs = false
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("release")
    }
    debug {
      if (providers.gradleProperty("minifyDebug").orNull == "true") {
        isDebuggable = false
        isMinifyEnabled = true
        isShrinkResources = true
        proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      }
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("debugConfig")
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }
  buildFeatures {
    compose = true
    buildConfig = true
  }
  testOptions { unitTests { isIncludeAndroidResources = true } }
  dependenciesInfo {
    includeInApk = false
    includeInBundle = false
  }
  androidResources {
    localeFilters += "en"
  }
  packaging {
    jniLibs {
      // Required so embedded yt-dlp Python archives extract cleanly to nativeLibraryDir.
      useLegacyPackaging = true
      excludes += setOf("lib/x86/**")
    }
    resources {
      excludes += setOf(
        "DebugProbesKt.bin",
        "kotlin-tooling-metadata.json",
        "META-INF/*.version",
        "META-INF/versions/**",
        "META-INF/proguard/**",
        "META-INF/CHANGES",
        "META-INF/README.md",
        "META-INF/DEPENDENCIES",
      )
    }
  }
  // Opt-in ABI splits for on-demand releases (does not affect normal builds or Play bundles).
  if (providers.gradleProperty("enableAbiSplits").orNull == "true") {
    splits {
      abi {
        isEnable = true
        reset()
        include("arm64-v8a", "armeabi-v7a", "x86_64")
        isUniversalApk = true
      }
    }
  }
}

dependencies {
  implementation(platform(libs.androidx.compose.bom))
  // implementation(libs.accompanist.permissions)
  implementation(libs.androidx.activity.compose)
  // implementation(libs.androidx.camera.camera2)
  // implementation(libs.androidx.camera.core)
  // implementation(libs.androidx.camera.lifecycle)
  // implementation(libs.androidx.camera.view)
  implementation(libs.androidx.compose.material.icons.core)
  // implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  // implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  // implementation(libs.androidx.navigation.compose)
  // implementation(libs.androidx.room.ktx)
  // implementation(libs.androidx.room.runtime)
  // implementation(libs.coil.compose)
  // implementation(libs.converter.moshi)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.okhttp)
  // implementation(libs.retrofit)
  implementation(libs.zxing.core)
  implementation(libs.stream.webrtc)
  implementation(platform(libs.firebase.bom))
  implementation(libs.firebase.firestore)
  implementation(libs.firebase.auth)
  implementation(libs.androidx.credentials)
  implementation(libs.androidx.credentials.play.services)
  implementation(libs.googleid)
  implementation("io.github.junkfood02.youtubedl-android:library:0.18.1") {
    exclude(group = "androidx.appcompat")
    exclude(group = "androidx.fragment")
    exclude(group = "androidx.viewpager")
    exclude(group = "androidx.drawerlayout")
    exclude(group = "androidx.vectordrawable")
    exclude(group = "androidx.cursoradapter")
  }
  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.robolectric)
  // androidTestImplementation(platform(libs.androidx.compose.bom))
  // androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  // androidTestImplementation(libs.androidx.espresso.core)
  // androidTestImplementation(libs.androidx.junit)
  // androidTestImplementation(libs.androidx.runner)
  // debugImplementation(libs.androidx.compose.ui.test.manifest)
  // debugImplementation(libs.androidx.compose.ui.tooling)
  // "ksp"(libs.androidx.room.compiler)
  // "ksp"(libs.moshi.kotlin.codegen)
}
