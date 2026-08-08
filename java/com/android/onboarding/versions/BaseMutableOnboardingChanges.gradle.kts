/**
 * Generated file - DO NOT EDIT!
 *
 * Blaze:
 * - source_target: BaseMutableOnboardingChanges
 * - source_rule: android_library
 * - builder: AndroidLibraryBuilder
 *
 * Gradle:
 * - path: :java:com:android:onboarding:versions:versions.BaseMutableOnboardingChanges
 * - groupId: com.android.onboarding
 * - artifactId: versions.BaseMutableOnboardingChanges
 * - version: 1
 * - module: com.android.onboarding:versions.BaseMutableOnboardingChanges
 * - dependency: implementation("com.android.onboarding:versions.BaseMutableOnboardingChanges:1")
 */
plugins {
  alias(libs.plugins.android.library)
  alias(libs.plugins.kotlin.android) apply false
  id("maven-publish")
}

group = "com.android.onboarding"

// artifactId = "versions.BaseMutableOnboardingChanges"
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
  namespace = "com.android.onboarding.versions.basemutableonboardingchanges"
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
        include("BaseMutableOnboardingChanges.kt")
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
  api(project(":java:com:android:onboarding:versions:versions.BaseOnboardingChanges"))
  api(project(":java:com:android:onboarding:versions:versions.OnboardingChanges"))
  api(project(":java:com:android:onboarding:contracts:annotations:contracts.annotations.opt_in"))
  api(project(":java:com:android:onboarding:nodes:nodes.ref"))
  api(libs.androidx.annotation.annotation)
}

publishing {
  publications {
    afterEvaluate {
      create<MavenPublication>("allVariants") {
        from(components["default"])
        groupId = "com.android.onboarding"
        artifactId = "versions.BaseMutableOnboardingChanges"
        version = "1"
      }
    }
  }
}
