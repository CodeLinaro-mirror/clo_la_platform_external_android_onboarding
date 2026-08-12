/**
 * Generated file - DO NOT EDIT!
 *
 * Blaze:
 * - source_target: provisioning
 * - source_rule: android_library
 * - builder: AndroidLibraryBuilder
 *
 * Gradle:
 * - path: :java:com:android:onboarding:contracts:provisioning:contracts.provisioning
 * - groupId: com.android.onboarding
 * - artifactId: contracts.provisioning
 * - version: 1
 * - module: com.android.onboarding:contracts.provisioning
 * - dependency: implementation("com.android.onboarding:contracts.provisioning:1")
 */
plugins {
  alias(libs.plugins.android.library)
  alias(libs.plugins.kotlin.android) apply false
  alias(libs.plugins.android.kapt)
  id("maven-publish")
}

group = "com.android.onboarding"

// artifactId = "contracts.provisioning"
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
  namespace = "com.android.onboarding.contracts.provisioning"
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
          "ACTIONS.kt",
          "CustomUserConsentDetails.kt",
          "EXTRAS.kt",
          "FLAGS.kt",
          "GetOemProvisioningCustomizationsContract.kt",
          "GetOemProvisioningCustomizationsInput.kt",
          "LocalizationOverrides.kt",
          "OemProvisioningCustomizations.kt",
          "ProvisioningDisclaimer.kt",
          "ProvisioningMode.kt",
          "ProvisioningTrigger.kt",
          "RESULTS.kt",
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
  api(project(":java:com:android:onboarding:metadata"))
  api(project(":java:com:android:onboarding:tasks:tasks.OnboardingTaskContract"))
  api(project(":java:com:android:onboarding:utils:utils.equality"))
  api(project(":java:com:android:onboarding:utils:logging:utils.logging"))
  api(project(":java:com:android:onboarding:utils:persistable:utils.persistable"))
  api(libs.com.google.android.setupcompat.setupcompat)
  api(libs.androidx.annotation.annotation)
  api(libs.androidx.core.core.ktx)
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
        artifactId = "contracts.provisioning"
        version = "1"
      }
    }
  }
}
