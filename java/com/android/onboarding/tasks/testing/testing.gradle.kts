/**
 * Generated file - DO NOT EDIT!
 *
 * Blaze:
 * - source_target: testing
 * - source_rule: android_library
 * - builder: AndroidLibraryBuilder
 *
 * Gradle:
 * - path: :java:com:android:onboarding:tasks:testing:tasks.testing
 * - groupId: com.android.onboarding
 * - artifactId: tasks.testing
 * - version: 1
 * - module: com.android.onboarding:tasks.testing
 * - dependency: implementation("com.android.onboarding:tasks.testing:1")
 */
plugins {
  alias(libs.plugins.android.library)
  alias(libs.plugins.kotlin.android) apply false
  alias(libs.plugins.android.kapt)
  id("maven-publish")
}

group = "com.android.onboarding"

// artifactId = "tasks.testing"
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
  namespace = "com.android.onboarding.tasks.testing"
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
    val kotlinSourceFilter =
      register<Sync>("kotlinSourceFilter") {
        from(projectDir)
        include(
          "BaseOnboardingTaskComponentsTest.kt",
          "FakeCrossProcessTaskManager.kt",
          "FakeOnboardingTask.kt",
          "FakeOnboardingTaskManager.kt",
          "FakeOnboardingTaskManagerServiceBinder.kt",
          "OnboardingTaskContractTester.kt",
          "OnboardingTaskRunner.kt",
          "OnboardingTaskTester.kt",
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
      it.sources.kotlin?.addGeneratedSourceDirectory(kotlinSourceFilter) {
        objects.directoryProperty().fileProvider(kotlinSourceFilter.map(Sync::getDestinationDir))
      }
    }
  }
}

dependencies {
  api(project(":java:com:android:onboarding:common"))
  api(project(":java:com:android:onboarding:contracts:annotations:contracts.annotations"))
  api(project(":java:com:android:onboarding:datastore"))
  api(project(":java:com:android:onboarding:datastore:testing:datastore.testing"))
  api(project(":java:com:android:onboarding:metadata"))
  api(project(":java:com:android:onboarding:nodes"))
  api(project(":java:com:android:onboarding:pending"))
  api(project(":java:com:android:onboarding:process"))
  api(project(":java:com:android:onboarding:tasks:tasks.CrossProcessTaskManager"))
  api(project(":java:com:android:onboarding:tasks:tasks.DefaultOnboardingTaskManager"))
  api(project(":java:com:android:onboarding:tasks:tasks.OnboardingTask"))
  api(project(":java:com:android:onboarding:tasks:tasks.OnboardingTaskContract"))
  api(project(":java:com:android:onboarding:tasks:tasks.OnboardingTaskManager"))
  api(project(":java:com:android:onboarding:tasks:tasks.OnboardingTaskState"))
  api(project(":java:com:android:onboarding:tasks:tasks.OnboardingTaskToken"))
  api(project(":java:com:android:onboarding:tasks:tasks.server"))
  api(project(":java:com:android:onboarding:tasks:aidl:tasks.aidl"))
  api(project(":java:com:android:onboarding:tasks:security:tasks.security"))
  api(project(":java:com:android:onboarding:testing"))
  api(project(":java:com:android:onboarding:testing:data:testing.data"))
  api(project(":java:com:android:onboarding:utils:utils.time"))
  api(project(":java:com:android:onboarding:utils:utils.user"))
  api(project(":java:com:android:onboarding:utils:datasplitter:utils.datasplitter"))
  api(project(":java:com:android:onboarding:utils:logging:utils.logging"))
  api(project(":java:com:android:onboarding:utils:persistable:utils.persistable"))
  api(project(":java:com:android:onboarding:versions"))
  api(project(":java:com:android:onboarding:versions:changes:versions.changes"))
  api(project(":java:com:android:onboarding:versions:testing:versions.testing"))
  api(libs.androidx.test.core)
  api(libs.com.google.guava.guava)
  api(libs.androidx.annotation.annotation)
  api(libs.com.google.errorprone.error.prone.annotations)
  api(libs.junit.junit)
  api(libs.com.google.truth.truth)
  api(libs.org.jetbrains.kotlin.kotlin.test)
  api(libs.org.jetbrains.kotlinx.kotlinx.coroutines.android)
  api(libs.org.jetbrains.kotlinx.kotlinx.coroutines.core)
  api(libs.org.jetbrains.kotlinx.kotlinx.coroutines.test)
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
        artifactId = "tasks.testing"
        version = "1"
      }
    }
  }
}
