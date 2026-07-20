/**
 * Generated file - DO NOT EDIT!
 *
 * Blaze:
 * - source_target: plugin
 * - source_rule: kt_codegen_plugin
 * - builder: JavaPluginBuilder
 *
 * Gradle:
 * - path:
 *   :java:com:android:onboarding:utils:persistable:annotations:utils.persistable.annotations.plugin
 * - groupId: com.android.onboarding
 * - artifactId: utils.persistable.annotations.plugin
 * - version: 1
 * - module: com.android.onboarding:utils.persistable.annotations.plugin
 * - dependency: implementation("com.android.onboarding:utils.persistable.annotations.plugin:1")
 */
plugins {
  id("java-library")
  alias(libs.plugins.kotlin.jvm)
  alias(libs.plugins.kotlin.kapt)
  id("maven-publish")
}

group = "com.android.onboarding"

// artifactId = "utils.persistable.annotations.plugin"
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
    srcDir(setOf<File>())
    setIncludes(setOf())
    tasks.named<Jar>("sourcesJar") { include { it.file in kotlin } }
  }
}

val generateProcessorProvider =
  tasks.register("generateProcessorProvider") {
    val serviceFile =
      layout.buildDirectory.file(
        "generated/services/META-INF/services/javax.annotation.processing.Processor"
      )
    outputs.file(serviceFile)
    doLast {
      serviceFile.get().asFile.apply {
        parentFile.mkdirs()
        writeText(
          "com.android.onboarding.utils.persistable.annotations.PersistableAnnotationProcessor\n"
        )
      }
    }
  }

sourceSets {
  named("main") {
    resources.srcDir(
      generateProcessorProvider.map { it.outputs.files.singleFile.parentFile.parentFile }
    )
  }
}

dependencies {
  api(
    project(
      ":java:com:android:onboarding:utils:persistable:annotations:utils.persistable.annotations.processor_lib"
    )
  )
  kapt(libs.com.google.auto.service.auto.service)
}

publishing {
  publications {
    create<MavenPublication>("mavenJava") {
      from(components["java"])
      groupId = "com.android.onboarding"
      artifactId = "utils.persistable.annotations.plugin"
      version = "1"
    }
  }
}
