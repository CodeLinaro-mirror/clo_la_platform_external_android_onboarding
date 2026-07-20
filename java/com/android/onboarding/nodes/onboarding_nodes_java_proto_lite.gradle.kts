/**
 * Generated file - DO NOT EDIT!
 *
 * Blaze:
 * - source_target: onboarding_nodes_java_proto_lite
 * - source_rule: java_lite_proto_library
 * - builder: Lite
 *
 * Gradle:
 * - path: :java:com:android:onboarding:nodes:nodes.onboarding_nodes_java_proto_lite
 * - groupId: com.android.onboarding
 * - artifactId: nodes.onboarding_nodes_java_proto_lite
 * - version: 1
 * - module: com.android.onboarding:nodes.onboarding_nodes_java_proto_lite
 * - dependency: implementation("com.android.onboarding:nodes.onboarding_nodes_java_proto_lite:1")
 */
plugins {
  id("java-library")
  alias(libs.plugins.protobuf)
  id("maven-publish")
}

group = "com.android.onboarding"

// artifactId = "nodes.onboarding_nodes_java_proto_lite"
version = "1"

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
  proto {
    srcDir(setOf<File>())
    setIncludes(setOf())
    tasks.named<Jar>("sourcesJar") { include { it.file in proto } }
  }
}

protobuf {
  protoc { artifact = "com.google.protobuf:protoc:4.35.1" }
  generateProtoTasks { all().configureEach { builtins.named("java") { option("lite") } } }
}

dependencies {
  api(libs.com.google.protobuf.protobuf.javalite)
  protobuf(project(":java:com:android:onboarding:nodes:nodes.onboarding_nodes_proto_lib"))
}

publishing {
  publications {
    create<MavenPublication>("mavenJava") {
      from(components["java"])
      groupId = "com.android.onboarding"
      artifactId = "nodes.onboarding_nodes_java_proto_lite"
      version = "1"
    }
  }
}
