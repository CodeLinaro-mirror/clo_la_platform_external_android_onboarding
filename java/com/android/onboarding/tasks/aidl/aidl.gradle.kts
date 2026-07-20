/**
 * Generated file - DO NOT EDIT!
 *
 * Blaze:
 * - source_target: aidl
 * - source_rule: android_library
 * - builder: AndroidLibraryBuilder
 *
 * Gradle:
 * - path: :java:com:android:onboarding:tasks:aidl:tasks.aidl
 * - groupId: com.android.onboarding
 * - artifactId: tasks.aidl
 * - version: 1
 * - module: com.android.onboarding:tasks.aidl
 * - dependency: implementation("com.android.onboarding:tasks.aidl:1")
 */
plugins {
  alias(libs.plugins.android.library)
  alias(libs.plugins.kotlin.android) apply false
  alias(libs.plugins.android.kapt)
  id("maven-publish")
}

group = "com.android.onboarding"

// artifactId = "tasks.aidl"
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
  namespace = "com.android.onboarding.tasks.aidl"
  compileSdk = 37
  publishing {
    multipleVariants {
      allVariants()
      withSourcesJar()
    }
  }
  lint { abortOnError = false }
  buildFeatures { aidl = true }
  defaultConfig {
    minSdk = 23
    consumerProguardFiles()
  }
  sourceSets.named<com.android.build.api.dsl.AndroidSourceSet>("main") {
    manifest.srcFile(layout.buildDirectory.file("tmp/manifest/AndroidManifest.tmp.xml"))
    java.directories.clear()
    kotlin.directories.clear()
    aidl.directories.clear()
  }
  tasks {
    val aidlSourceFilter =
      register<Sync>("aidlSourceFilter") {
        from(projectDir)
        include(
          "com/android/onboarding/tasks/IGetTaskStateListener.aidl",
          "com/android/onboarding/tasks/IOnboardingTaskManagerService.aidl",
          "com/android/onboarding/tasks/IOnboardingTaskManagerServiceListener.aidl",
          "com/android/onboarding/tasks/service/IObserver.aidl",
          "com/android/onboarding/tasks/service/IObserverHandle.aidl",
          "com/android/onboarding/tasks/service/IPersistableBundleStream.aidl",
          "com/android/onboarding/tasks/service/IResultCallback.aidl",
          "com/android/onboarding/tasks/service/IUnitCallback.aidl",
          "com/android/onboarding/tasks/ErasedOnboardingTaskState.aidl",
          "com/android/onboarding/tasks/ErasedOnboardingTaskToken.aidl",
        )
        into(temporaryDir)
      }
    withType<com.android.build.gradle.tasks.ProcessLibraryManifest> {
      inputs.file(rootDir.resolve("AndroidManifest.xml"))
      mainManifest = layout.buildDirectory.file("tmp/manifest/AndroidManifest.tmp.xml")
      doFirst {
        val tmpFile = mainManifest.get().asFile
        tmpFile.parentFile.mkdirs()
        var content = rootDir.resolve("AndroidManifest.xml").readText()
        if (content.contains("package=")) content = content.replace(Regex("package=\"[^\"]*\""), "")
        tmpFile.writeText(content)
      }
    }
    androidComponents.onVariants {
      it.sources.aidl?.addGeneratedSourceDirectory(aidlSourceFilter) {
        objects.directoryProperty().fileProvider(aidlSourceFilter.map(Sync::getDestinationDir))
      }
    }
  }
}

dependencies {
  api(project(":java:com:android:onboarding:tasks:tasks.OnboardingTaskState"))
  api(project(":java:com:android:onboarding:tasks:tasks.OnboardingTaskToken"))
  api(libs.com.google.errorprone.error.prone.annotations)
  kapt(
    project(
      ":java:com:android:onboarding:utils:persistable:annotations:utils.persistable.annotations.plugin"
    )
  )
}

publishing {
  publications {
    afterEvaluate {
      create<MavenPublication>("allVariants") {
        from(components["default"])
        groupId = "com.android.onboarding"
        artifactId = "tasks.aidl"
        version = "1"
      }
    }
  }
}
