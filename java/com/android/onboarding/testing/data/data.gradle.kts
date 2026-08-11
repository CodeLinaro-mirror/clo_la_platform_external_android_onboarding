/**
 * Generated file - DO NOT EDIT!
 *
 * Blaze:
 * - source_target: data
 * - source_rule: android_library
 * - builder: AndroidLibraryBuilder
 *
 * Gradle:
 * - path: :java:com:android:onboarding:testing:data:testing.data
 * - groupId: com.android.onboarding
 * - artifactId: testing.data
 * - version: 1
 * - module: com.android.onboarding:testing.data
 * - dependency: implementation("com.android.onboarding:testing.data:1")
 */
plugins {
  alias(libs.plugins.android.library)
  alias(libs.plugins.kotlin.android) apply false
  alias(libs.plugins.android.kapt)
  id("maven-publish")
}

group = "com.android.onboarding"

// artifactId = "testing.data"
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
  namespace = "com.android.onboarding.testing.data"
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
          "Data.kt",
          "InterruptTestNode.kt",
          "MetadataTestNode.kt",
          "Precalculation.kt",
          "StringTestNode.kt",
          "TaskResultNode.kt",
          "TestOnboardingActivity.kt",
          "TestOnboardingNode.kt",
          "TestOnboardingTask.kt",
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
  api(project(":java:com:android:onboarding:activity"))
  api(project(":java:com:android:onboarding:common:annotations:common.annotations"))
  api(project(":java:com:android:onboarding:compatibility"))
  api(project(":java:com:android:onboarding:contracts"))
  api(project(":java:com:android:onboarding:contracts:annotations:contracts.annotations"))
  api(project(":java:com:android:onboarding:metadata"))
  api(project(":java:com:android:onboarding:nodes"))
  api(project(":java:com:android:onboarding:tasks:tasks.OnboardingTask"))
  api(project(":java:com:android:onboarding:tasks:tasks.OnboardingTaskContract"))
  api(project(":java:com:android:onboarding:tasks:tasks.OnboardingTaskState"))
  api(project(":java:com:android:onboarding:tasks:precalculation:tasks.precalculation"))
  api(project(":java:com:android:onboarding:tasks:utils:tasks.utils"))
  api(project(":java:com:android:onboarding:utils:utils.equality"))
  api(project(":java:com:android:onboarding:utils:logging:utils.logging"))
  api(project(":java:com:android:onboarding:utils:persistable:utils.persistable"))
  api(project(":java:com:android:onboarding:utils:resources:utils.resources"))
  api(libs.androidx.activity.activity.ktx)
  api(libs.androidx.appcompat.appcompat)
  api(libs.androidx.core.core.ktx)
  api(libs.androidx.lifecycle.lifecycle.common)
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
        artifactId = "testing.data"
        version = "1"
      }
    }
  }
}
