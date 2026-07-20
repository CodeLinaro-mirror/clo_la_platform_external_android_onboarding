/**
 * Generated file - DO NOT EDIT!
 *
 * Blaze:
 * - source_target: persistable-jvm
 * - source_rule: kt_jvm_library_helper
 * - builder: JavaLibraryBuilder
 *
 * Gradle:
 * - path: :java:com:android:onboarding:utils:persistable:utils.persistable.persistable-jvm
 * - groupId: com.android.onboarding
 * - artifactId: utils.persistable.persistable-jvm
 * - version: 1
 * - module: com.android.onboarding:utils.persistable.persistable-jvm
 * - dependency: implementation("com.android.onboarding:utils.persistable.persistable-jvm:1")
 */
plugins {
  id("java-library")
  alias(libs.plugins.kotlin.jvm)
  id("maven-publish")
}

group = "com.android.onboarding"

// artifactId = "utils.persistable.persistable-jvm"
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
    setIncludes(
      setOf(
        "host/BundleCompat.kt",
        "host/Persistable.kt",
        "host/PersistableBundle.kt",
        "host/utils.kt",
        "Collections.kt",
        "PersistableEnum.kt",
        "PersistableInt.kt",
        "PersistableLong.kt",
        "PersistablePersistableBundle.kt",
        "PersistableString.kt",
      )
    )
    tasks.named<Jar>("sourcesJar") { include { it.file in kotlin } }
  }
}

dependencies {
  api(project(":java:com:android:onboarding:encoding:encoding.encoding-jvm"))
  api(project(":java:com:android:onboarding:shim"))
  api(project(":java:com:android:onboarding:utils:utils.equality"))
}

publishing {
  publications {
    create<MavenPublication>("mavenJava") {
      from(components["java"])
      groupId = "com.android.onboarding"
      artifactId = "utils.persistable.persistable-jvm"
      version = "1"
    }
  }
}
