plugins { id("com.android.library") }
android {
  namespace = "com.orbit.assistant"
  compileSdk { version = release(36) { minorApiLevel = 1 } }
  defaultConfig { minSdk = 30 }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
  buildFeatures { aidl = true; buildConfig = true }
  defaultConfig {
    buildConfigField("String", "VERSION_NAME", "\"0.8.5.0\"")
    buildConfigField("int", "VERSION_CODE", "822")
  }
  sourceSets.getByName("main") {
    java.srcDirs("src/github/java", "../local/src/main/java")
    aidl.srcDir("../ipc")
  }
}
dependencies {
  implementation("androidx.core:core:1.18.0")
  implementation("androidx.work:work-runtime:2.11.2")
  implementation("com.tom-roush:pdfbox-android:2.0.27.0")
  implementation("com.google.android.gms:play-services-mlkit-text-recognition:19.0.1")
  implementation("com.google.mediapipe:tasks-genai:0.10.35")
}
