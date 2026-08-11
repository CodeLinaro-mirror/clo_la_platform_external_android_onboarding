/**
 * Generated file - DO NOT EDIT!
 *
 * Blaze:
 * - source_target: orchestrator
 * - source_rule: android_library
 * - builder: AndroidLibraryBuilder
 *
 * Gradle:
 * - path:
 *   :java:com:android:onboarding:contracts:setupwizard:orchestrator:contracts.setupwizard.orchestrator
 * - groupId: com.android.onboarding
 * - artifactId: contracts.setupwizard.orchestrator
 * - version: 1
 * - module: com.android.onboarding:contracts.setupwizard.orchestrator
 * - dependency: implementation("com.android.onboarding:contracts.setupwizard.orchestrator:1")
 */
plugins {
  alias(libs.plugins.android.library)
  alias(libs.plugins.kotlin.android) apply false
  alias(libs.plugins.android.kapt)
  id("maven-publish")
}

group = "com.android.onboarding"

// artifactId = "contracts.setupwizard.orchestrator"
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
  namespace = "com.android.onboarding.contracts.setupwizard.orchestrator"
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
          "ComposableIowaWaitingScreenContract.kt",
          "ComposableSpinnerWaitingScreenContract.kt",
          "IowaWaitingScreenContract.kt",
          "RecordActionResultContract.kt",
          "SetupWizardOrchestratorContract.kt",
          "SpinnerWaitingScreenContract.kt",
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
  api(project(":java:com:android:onboarding:compatibility"))
  api(project(":java:com:android:onboarding:contracts:annotations:contracts.annotations"))
  api(project(":java:com:android:onboarding:control:control.ActivityLaunch"))
  api(project(":java:com:android:onboarding:metadata"))
  api(project(":java:com:android:onboarding:pending"))
  api(project(":java:com:android:onboarding:tasks:tasks.OnboardingTaskContract"))
  api(project(":java:com:android:onboarding:utils:persistable:utils.persistable"))
  api(project(":java:com:android:onboarding:waiting:waiting.waiting_screen_provider"))
  api(project(":java:com:android:onboarding:wizardmanager:actions:wizardmanager.actions"))
  api(project(":java:com:google:android:wizardmanager:WizardManagerExtras"))
  api(libs.com.google.android.setupcompat.setupcompat)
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
        artifactId = "contracts.setupwizard.orchestrator"
        version = "1"
      }
    }
  }
}
