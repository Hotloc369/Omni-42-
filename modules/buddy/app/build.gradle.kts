plugins { id("com.android.library") }
android {
  namespace = "app.buddy.assistant"
  compileSdk { version = release(36) { minorApiLevel = 1 } }
  defaultConfig { minSdk = 30 }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
  sourceSets.getByName("main") {
    java.srcDirs("src/fdroid/java", "../third_party/jlatexmath/java")
    jniLibs.srcDir("src/github/jniLibs")
    assets.srcDir("src/github/assets")
  }
}
dependencies {
  api(project(":orbit"))
}
