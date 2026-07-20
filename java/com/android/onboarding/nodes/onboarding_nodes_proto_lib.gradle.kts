/**
 * Generated file - DO NOT EDIT!
 *
 * Blaze:
 * - source_target: onboarding_nodes_proto_lib
 * - source_rule: proto_library
 * - builder: ProtoLibraryBuilder
 *
 * Gradle:
 * - path: :java:com:android:onboarding:nodes:nodes.onboarding_nodes_proto_lib
 * - groupId: com.android.onboarding
 * - artifactId: nodes.onboarding_nodes_proto_lib
 * - version: 1
 * - module: com.android.onboarding:nodes.onboarding_nodes_proto_lib
 * - dependency: implementation("com.android.onboarding:nodes.onboarding_nodes_proto_lib:1")
 */
plugins { id("base") }

group = "com.android.onboarding"

// artifactId = "nodes.onboarding_nodes_proto_lib"
version = "1"

artifacts { add("default", file("onboarding_nodes.proto")) }
