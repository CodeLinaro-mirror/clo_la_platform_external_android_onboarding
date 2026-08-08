plugins {
  id("com.android.application") version "9.2.1"
  id("org.jetbrains.kotlin.plugin.compose") version "2.3.10"
}

android {
  namespace = "com.android.onboarding.sample"
  compileSdk = 37
  defaultConfig {
    minSdk = 26
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
  buildFeatures {
    compose = true
  }
  lint {
    abortOnError = false
  }
  sourceSets.named("main") {
    manifest.srcFile("../src/main/AndroidManifest.xml")
    kotlin.directories.add("../src/main/kotlin")
  }
}

kotlin.compilerOptions.jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17

dependencies {
  // Onboarding
  implementation("com.android.onboarding:tasks.server:1")
  implementation("com.android.onboarding:control:1")
  implementation("com.android.onboarding:wizardmanager.actions:1")
  implementation("com.android.onboarding:utils.LazyBuilder:1")

  // External
  implementation(platform("androidx.compose:compose-bom:2026.06.00"))
  implementation("androidx.activity:activity-compose")
  implementation("androidx.compose.material3:material3")
  compileOnly("androidx.compose.ui:ui-tooling-preview:1.11.4")
  debugImplementation("androidx.compose.ui:ui-tooling:1.11.4")
}
