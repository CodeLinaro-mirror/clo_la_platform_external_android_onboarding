/**
 * Generated file - DO NOT EDIT!
 *
 * Blaze:
 * - source_target: change_collector_lib
 * - source_rule: kt_jvm_library_helper
 * - builder: JavaLibraryBuilder
 *
 * Gradle:
 * - path:
 *   :java:com:android:onboarding:versions:change_collector:versions.change_collector.change_collector_lib
 * - groupId: com.android.onboarding
 * - artifactId: versions.change_collector.change_collector_lib
 * - version: 1
 * - module: com.android.onboarding:versions.change_collector.change_collector_lib
 * - dependency:
 *   implementation("com.android.onboarding:versions.change_collector.change_collector_lib:1")
 */
plugins {
  id("java-library")
  alias(libs.plugins.kotlin.jvm)
  alias(libs.plugins.kotlin.kapt)
  id("maven-publish")
}

group = "com.android.onboarding"

// artifactId = "versions.change_collector.change_collector_lib"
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
    setIncludes(setOf("ChangeCollector.kt"))
    tasks.named<Jar>("sourcesJar") { include { it.file in kotlin } }
  }
}

dependencies {
  api(project(":java:com:android:onboarding:versions:annotations:versions.annotations"))
  api(libs.com.google.auto.service.auto.service.annotations)
  api(libs.com.squareup.kotlinpoet)
  kapt(libs.com.google.auto.service.auto.service)
}

publishing {
  publications {
    create<MavenPublication>("mavenJava") {
      from(components["java"])
      groupId = "com.android.onboarding"
      artifactId = "versions.change_collector.change_collector_lib"
      version = "1"
    }
  }
}
