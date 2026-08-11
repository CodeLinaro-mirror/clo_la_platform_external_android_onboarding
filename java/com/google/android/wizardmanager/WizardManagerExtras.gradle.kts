/**
 * Generated file - DO NOT EDIT!
 *
 * Blaze:
 * - source_target: WizardManagerExtras
 * - source_rule: android_library
 * - builder: AndroidLibraryBuilder
 *
 * Gradle:
 * - path: :java:com:google:android:wizardmanager:WizardManagerExtras
 * - groupId: com.google.android.wizardmanager
 * - artifactId: WizardManagerExtras
 * - version: 1
 * - module: com.google.android.wizardmanager:WizardManagerExtras
 * - dependency: implementation("com.google.android.wizardmanager:WizardManagerExtras:1")
 */
plugins {
  alias(libs.plugins.android.library)
  alias(libs.plugins.kotlin.android) apply false
  id("maven-publish")
}

group = "com.google.android.wizardmanager"

// artifactId = "WizardManagerExtras"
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
  namespace = "com.google.android.wizardmanager.wizardmanagerextras"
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
    val javaSourceFilter =
      register<Sync>("javaSourceFilter") {
        from(projectDir)
        include(
          "WizardAction.java",
          "WizardBranchArray.java",
          "WizardScript.java",
          "WizardStack.java",
          "WzmLog.java",
        )
        into(temporaryDir)
      }
    val kotlinSourceFilter =
      register<Sync>("kotlinSourceFilter") {
        from(projectDir)
        include(
          "Deserializers.kt",
          "WizardActionDependency.kt",
          "WizardBundle.kt",
          "WizardManagerConstants.kt",
          "WizardManagerExtras.kt",
        )
        into(temporaryDir)
      }
    withType<com.android.build.gradle.tasks.ProcessLibraryManifest> {
      inputs.file(rootDir.resolve("java/com/google/android/wizardmanager/AndroidManifest.xml"))
      mainManifest = layout.buildDirectory.file("tmp/manifest/AndroidManifest.tmp.xml")
      doFirst {
        val tmpFile = mainManifest.get().asFile
        tmpFile.parentFile.mkdirs()
        var content =
          rootDir.resolve("java/com/google/android/wizardmanager/AndroidManifest.xml").readText()
        if (content.contains("package=")) content = content.replace(Regex("package=\"[^\"]*\""), "")
        tmpFile.writeText(content)
      }
    }
    androidComponents.onVariants {
      it.sources.java?.addGeneratedSourceDirectory(javaSourceFilter) {
        objects.directoryProperty().fileProvider(javaSourceFilter.map(Sync::getDestinationDir))
      }
      it.sources.kotlin?.addGeneratedSourceDirectory(kotlinSourceFilter) {
        objects.directoryProperty().fileProvider(kotlinSourceFilter.map(Sync::getDestinationDir))
      }
    }
  }
}

dependencies {
  api(project(":java:com:android:onboarding:config"))
  api(project(":java:com:android:onboarding:metadata"))
  api(project(":java:com:android:onboarding:utils"))
  api(project(":java:com:android:onboarding:utils:utils.equality"))
  api(project(":java:com:android:onboarding:utils:persistable:utils.persistable"))
  api(libs.com.google.guava.guava)
  api(libs.com.google.android.setupcompat.setupcompat)
  api(libs.androidx.annotation.annotation)
  api(libs.androidx.appcompat.appcompat)
  api(libs.com.google.errorprone.error.prone.annotations)
}

publishing {
  publications {
    afterEvaluate {
      create<MavenPublication>("allVariants") {
        from(components["default"])
        groupId = "com.google.android.wizardmanager"
        artifactId = "WizardManagerExtras"
        version = "1"
      }
    }
  }
}
