/**
 * Generated file - DO NOT EDIT!
 *
 * Blaze:
 * - source_target: annotations
 * - source_rule: kt_jvm_library_helper
 * - builder: JavaLibraryBuilder
 *
 * Gradle:
 * - path: :java:com:android:onboarding:common:annotations:common.annotations
 * - groupId: com.android.onboarding
 * - artifactId: common.annotations
 * - version: 1
 * - module: com.android.onboarding:common.annotations
 * - dependency: implementation("com.android.onboarding:common.annotations:1")
 */
plugins {
  id("java-library")
  alias(libs.plugins.kotlin.jvm)
  id("maven-publish")
}

group = "com.android.onboarding"

// artifactId = "common.annotations"
version = "1"

kotlin {
  compilerOptions {
    jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17
    freeCompilerArgs.add("-Xannotation-default-target=param-property")
  }
}

java {
  toolchain { languageVersion = JavaLanguageVersion.of(17) }
  withSourcesJar()
  sourceCompatibility = JavaVersion.VERSION_17
  targetCompatibility = JavaVersion.VERSION_17
}

sourceSets.named("main") {
  java {
    srcDir(setOf<File>())
    setIncludes(setOf())
    tasks.named<Jar>("sourcesJar") { include { it.file in java } }
  }
  kotlin {
    srcDir(setOf<File>(projectDir))
    setIncludes(setOf("OnboardingComponent.kt", "StableEnvironmentReason.kt", "UniqueKey.kt"))
    tasks.named<Jar>("sourcesJar") { include { it.file in kotlin } }
  }
}

dependencies {}

publishing {
  publications {
    create<MavenPublication>("mavenJava") {
      from(components["java"])
      groupId = "com.android.onboarding"
      artifactId = "common.annotations"
      version = "1"
    }
  }
}
