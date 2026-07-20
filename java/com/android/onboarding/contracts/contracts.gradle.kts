/**
 * Generated file - DO NOT EDIT!
 *
 * Blaze:
 * - source_target: contracts
 * - source_rule: android_library
 * - builder: AndroidLibraryBuilder
 *
 * Gradle:
 * - path: :java:com:android:onboarding:contracts
 * - groupId: com.android.onboarding
 * - artifactId: contracts
 * - version: 1
 * - module: com.android.onboarding:contracts
 * - dependency: implementation("com.android.onboarding:contracts:1")
 */
plugins {
  alias(libs.plugins.android.library)
  alias(libs.plugins.kotlin.android) apply false
  alias(libs.plugins.android.kapt)
  id("maven-publish")
}

group = "com.android.onboarding"

// artifactId = "contracts"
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
  namespace = "com.android.onboarding.contracts"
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
    consumerProguardFiles("proguard.pgcfg")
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
          "ActivityLauncher.kt",
          "ArgumentFreeOnboardingActivityApiContract.kt",
          "ArgumentFreeVoidOnboardingActivityApiContract.kt",
          "ArgumentValidator.kt",
          "AttachedResult.kt",
          "DefaultActivityLauncher.kt",
          "ExternalOnboardingActivityContract.kt",
          "IdentifyExecutingContract.kt",
          "IntentSerializer.kt",
          "NodeAwareIntentScope.kt",
          "OnboardingActivity.kt",
          "OnboardingActivityApiContract.kt",
          "ResultRedirectionConfig.kt",
          "SuccessFail.kt",
          "VoidOnboardingActivityApiContract.kt",
          "SystemApisForGradle.kt",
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
  api(project(":java:com:android:onboarding:contracts:contracts.contract_result"))
  api(project(":java:com:android:onboarding:common"))
  api(project(":java:com:android:onboarding:compatibility"))
  api(project(":java:com:android:onboarding:contracts:annotations:contracts.annotations"))
  api(project(":java:com:android:onboarding:control:chained:control.chained"))
  api(project(":java:com:android:onboarding:encoding"))
  api(project(":java:com:android:onboarding:nodes"))
  api(project(":java:com:android:onboarding:pending"))
  api(project(":java:com:android:onboarding:utils:utils.equality"))
  api(project(":java:com:android:onboarding:utils:utils.hash"))
  api(project(":java:com:android:onboarding:utils:utils.user"))
  api(project(":java:com:android:onboarding:utils:logging:utils.logging"))
  api(project(":java:com:android:onboarding:utils:persistable:utils.persistable"))
  api(libs.com.google.guava.guava)
  api(libs.androidx.activity.activity.ktx)
  api(libs.androidx.annotation.annotation)
  api(libs.androidx.lifecycle.lifecycle.common)
  api(libs.com.google.errorprone.error.prone.annotations)
  api(libs.org.jetbrains.kotlinx.kotlinx.coroutines.core)
  api(libs.org.jetbrains.kotlinx.kotlinx.coroutines.guava)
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
        artifactId = "contracts"
        version = "1"
      }
    }
  }
}
