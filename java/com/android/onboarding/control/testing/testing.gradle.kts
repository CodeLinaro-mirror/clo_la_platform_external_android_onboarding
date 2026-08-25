/**
 * Generated file - DO NOT EDIT!
 *
 * Blaze:
 * - source_target: testing
 * - source_rule: android_library
 * - builder: AndroidLibraryBuilder
 *
 * Gradle:
 * - path: :java:com:android:onboarding:control:testing:control.testing
 * - groupId: com.android.onboarding
 * - artifactId: control.testing
 * - version: 1
 * - module: com.android.onboarding:control.testing
 * - dependency: implementation("com.android.onboarding:control.testing:1")
 */
plugins {
  alias(libs.plugins.android.library)
  alias(libs.plugins.kotlin.android) apply false
  alias(libs.plugins.android.kapt)
  id("maven-publish")
}

group = "com.android.onboarding"

// artifactId = "control.testing"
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
  namespace = "com.android.onboarding.control.testing"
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
        include(
          "FakeNextActionController.kt",
          "FakeOrchestrator.kt",
          "FakeOrchestratorViewModel.kt",
          "OrchestratedTaskRunner.kt",
          "OrchestratedTaskTester.kt",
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
  api(project(":java:com:android:onboarding:compatibility"))
  api(project(":java:com:android:onboarding:config"))
  api(project(":java:com:android:onboarding:contracts"))
  api(project(":java:com:android:onboarding:contracts:annotations:contracts.annotations"))
  api(project(":java:com:android:onboarding:control"))
  api(project(":java:com:android:onboarding:control:control.OrchestratedResult"))
  api(project(":java:com:android:onboarding:control:chained:control.chained"))
  api(project(":java:com:android:onboarding:control:selftriggering:control.selftriggering"))
  api(project(":java:com:android:onboarding:encoding"))
  api(project(":java:com:android:onboarding:nodes:nodes.ref"))
  api(project(":java:com:android:onboarding:pending"))
  api(project(":java:com:android:onboarding:tasks:tasks.OnboardingTaskContract"))
  api(project(":java:com:android:onboarding:tasks:tasks.OnboardingTaskManager"))
  api(project(":java:com:android:onboarding:tasks:tasks.OnboardingTaskState"))
  api(project(":java:com:android:onboarding:tasks:tasks.server"))
  api(project(":java:com:android:onboarding:tasks:testing:tasks.testing"))
  api(project(":java:com:android:onboarding:testing"))
  api(project(":java:com:android:onboarding:utils:utils.equality"))
  api(project(":java:com:android:onboarding:utils:utils.time"))
  api(project(":java:com:android:onboarding:utils:persistable:utils.persistable"))
  api(project(":java:com:android:onboarding:versions"))
  api(libs.androidx.test.core)
  api(libs.androidx.activity.activity.ktx)
  api(libs.androidx.lifecycle.lifecycle.viewmodel.savedstate)
  api(libs.com.google.errorprone.error.prone.annotations)
  api(libs.com.google.truth.truth)
  api(libs.org.jetbrains.kotlin.kotlin.test)
  api(libs.org.jetbrains.kotlinx.kotlinx.coroutines.core)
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
        artifactId = "control.testing"
        version = "1"
      }
    }
  }
}
