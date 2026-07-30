pluginManagement {
  repositories {
    google {
      content {
        includeGroupByRegex("com\\.android.*")
        includeGroupByRegex("com\\.google.*")
        includeGroupByRegex("androidx.*")
      }
    }
    mavenCentral()
    gradlePluginPortal()
  }
}

plugins {
  id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

dependencyResolutionManagement {
  repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
  repositories {
    google()
    mavenCentral()
  }
}

val buildOut: String = System.getenv("ANDROID_HOST_OUT") ?: settingsDir.resolve("build").absolutePath

gradle.afterProject {
  layout.buildDirectory = rootProject.layout.projectDirectory.dir("${buildOut}/${group}/${name}")
  extra["buildOut"] = buildOut
}

includeBuild("../../../android_onboarding")
includeBuild("../../../setupcompat")
