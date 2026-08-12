/**
 * Generated file - DO NOT EDIT!
 *
 * Blaze:
 * - source_target: testing
 * - source_rule: android_library
 * - builder: AndroidLibraryBuilder
 *
 * Gradle:
 * - path: :java:com:android:onboarding:contracts:testing:contracts.testing
 * - groupId: com.android.onboarding
 * - artifactId: contracts.testing
 * - version: 1
 * - module: com.android.onboarding:contracts.testing
 * - dependency: implementation("com.android.onboarding:contracts.testing:1")
 */
plugins {
  alias(libs.plugins.android.library)
  alias(libs.plugins.kotlin.android) apply false
  alias(libs.plugins.android.kapt)
  id("maven-publish")
}

group = "com.android.onboarding"

// artifactId = "contracts.testing"
version = "1"

kotlin {
  compilerOptions {
    jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17
    freeCompilerArgs.add("-Xannotation-default-target=param-property")
  }
}

android {
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
}

java {
  toolchain { languageVersion = JavaLanguageVersion.of(17) }
  withSourcesJar()
  sourceCompatibility = JavaVersion.VERSION_17
  targetCompatibility = JavaVersion.VERSION_17
}

android {
  namespace = "com.android.onboarding.contracts.testing"
  compileSdk = 37
  publishing {
    multipleVariants {
      allVariants()
      withSourcesJar()
    }
  }
  lint { abortOnError = false }
  buildFeatures {}
  defaultConfig {
    minSdk = 24
    consumerProguardFiles()
  }
  sourceSets.named<com.android.build.api.dsl.AndroidSourceSet>("main") {
    manifest.srcFile(layout.buildDirectory.file("tmp/manifest/AndroidManifest.tmp.xml"))
    java.directories.clear()
    kotlin.directories.clear()
    aidl.directories.clear()
  }
  tasks {
    val kotlinSourceFilter =
      register<Sync>("kotlinSourceFilter") {
        from(projectDir)
        include("IntentSerializerTest.kt", "Launch.kt", "OnboardingActivityApiContractTester.kt")
        into(temporaryDir)
      }
    withType<com.android.build.gradle.tasks.ProcessLibraryManifest> {
      inputs.file(
        rootDir.resolve("java/com/android/onboarding/contracts/testing/AndroidManifest.xml")
      )
      mainManifest = layout.buildDirectory.file("tmp/manifest/AndroidManifest.tmp.xml")
      doFirst {
        val tmpFile = mainManifest.get().asFile
        tmpFile.parentFile.mkdirs()
        var content =
          rootDir
            .resolve("java/com/android/onboarding/contracts/testing/AndroidManifest.xml")
            .readText()
        if (content.contains("package=")) content = content.replace(Regex("package=\"[^\"]*\""), "")
        tmpFile.writeText(content)
      }
    }
    androidComponents.onVariants {
      it.sources.kotlin?.addGeneratedSourceDirectory(kotlinSourceFilter) {
        objects.directoryProperty().fileProvider(kotlinSourceFilter.map(Sync::getDestinationDir))
      }
    }
  }
}

dependencies {
  api(project(":java:com:android:onboarding:contracts"))
  api(project(":java:com:android:onboarding:nodes"))
  api(project(":java:com:android:onboarding:testing"))
  api(libs.androidx.test.core)
  api(libs.androidx.test.espresso.espresso.core)
  api(libs.androidx.test.ext.junit)
  api(libs.androidx.activity.activity.ktx)
  api(libs.androidx.appcompat.appcompat)
  api(libs.androidx.fragment.fragment.ktx)
  api(libs.junit.junit)
  api(libs.org.robolectric.robolectric)
  api(libs.com.google.truth.truth)
  api(libs.org.jetbrains.kotlin.kotlin.reflect)
  kapt(
    project(
      ":java:com:android:onboarding:utils:persistable:annotations:utils.persistable.annotations.plugin"
    )
  )
  kapt(libs.com.google.auto.service.auto.service)
}

publishing {
  publications {
    afterEvaluate {
      create<MavenPublication>("allVariants") {
        from(components["default"])
        groupId = "com.android.onboarding"
        artifactId = "contracts.testing"
        version = "1"
      }
    }
  }
}
