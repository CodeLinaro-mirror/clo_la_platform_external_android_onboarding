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

dependencyResolutionManagement {
  repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
  repositories {
    google()
    mavenCentral()
  }
}

val buildOut: String =
  System.getenv("ANDROID_HOST_OUT") ?: settingsDir.resolve("build").absolutePath

gradle.afterProject {
  layout.buildDirectory = rootProject.layout.projectDirectory.dir("${buildOut}/${group}/${name}")
  extra["buildOut"] = buildOut
}

if (file("../setupcompat").exists()) includeBuild("../setupcompat")

include(":java:com:android:onboarding:activity")

project(":java:com:android:onboarding:activity").apply {
  projectDir = file("java/com/android/onboarding/activity")
  buildFileName = "activity.gradle.kts"
}

include(":java:com:android:onboarding:common")

project(":java:com:android:onboarding:common").apply {
  projectDir = file("java/com/android/onboarding/common")
  buildFileName = "common.gradle.kts"
}

include(":java:com:android:onboarding:common:annotations:common.annotations")

project(":java:com:android:onboarding:common:annotations:common.annotations").apply {
  projectDir = file("java/com/android/onboarding/common/annotations")
  buildFileName = "annotations.gradle.kts"
}

include(":java:com:android:onboarding:common:common.refs")

project(":java:com:android:onboarding:common:common.refs").apply {
  projectDir = file("java/com/android/onboarding/common")
  buildFileName = "refs.gradle.kts"
}

include(":java:com:android:onboarding:compatibility")

project(":java:com:android:onboarding:compatibility").apply {
  projectDir = file("java/com/android/onboarding/compatibility")
  buildFileName = "compatibility.gradle.kts"
}

include(":java:com:android:onboarding:config")

project(":java:com:android:onboarding:config").apply {
  projectDir = file("java/com/android/onboarding/config")
  buildFileName = "config.gradle.kts"
}

include(":java:com:android:onboarding:config:foregroundpriority:config.foregroundpriority")

project(":java:com:android:onboarding:config:foregroundpriority:config.foregroundpriority").apply {
  projectDir = file("java/com/android/onboarding/config/foregroundpriority")
  buildFileName = "foregroundpriority.gradle.kts"
}

include(
  ":java:com:android:onboarding:config:workerforegroundpriority:config.workerforegroundpriority"
)

project(
    ":java:com:android:onboarding:config:workerforegroundpriority:config.workerforegroundpriority"
  )
  .apply {
    projectDir = file("java/com/android/onboarding/config/workerforegroundpriority")
    buildFileName = "workerforegroundpriority.gradle.kts"
  }

include(":java:com:android:onboarding:contracts")

project(":java:com:android:onboarding:contracts").apply {
  projectDir = file("java/com/android/onboarding/contracts")
  buildFileName = "contracts.gradle.kts"
}

include(":java:com:android:onboarding:contracts:annotations:contracts.annotations")

project(":java:com:android:onboarding:contracts:annotations:contracts.annotations").apply {
  projectDir = file("java/com/android/onboarding/contracts/annotations")
  buildFileName = "annotations.gradle.kts"
}

include(":java:com:android:onboarding:contracts:annotations:contracts.annotations.ext")

project(":java:com:android:onboarding:contracts:annotations:contracts.annotations.ext").apply {
  projectDir = file("java/com/android/onboarding/contracts/annotations")
  buildFileName = "ext.gradle.kts"
}

include(":java:com:android:onboarding:contracts:annotations:contracts.annotations.opt_in")

project(":java:com:android:onboarding:contracts:annotations:contracts.annotations.opt_in").apply {
  projectDir = file("java/com/android/onboarding/contracts/annotations")
  buildFileName = "opt_in.gradle.kts"
}

include(":java:com:android:onboarding:contracts:contracts.contract_result")

project(":java:com:android:onboarding:contracts:contracts.contract_result").apply {
  projectDir = file("java/com/android/onboarding/contracts")
  buildFileName = "contract_result.gradle.kts"
}

include(":java:com:android:onboarding:contracts:provisioning:contracts.provisioning")

project(":java:com:android:onboarding:contracts:provisioning:contracts.provisioning").apply {
  projectDir = file("java/com/android/onboarding/contracts/provisioning")
  buildFileName = "provisioning.gradle.kts"
}

include(":java:com:android:onboarding:contracts:setupwizard:contracts.setupwizard")

project(":java:com:android:onboarding:contracts:setupwizard:contracts.setupwizard").apply {
  projectDir = file("java/com/android/onboarding/contracts/setupwizard")
  buildFileName = "setupwizard.gradle.kts"
}

include(
  ":java:com:android:onboarding:contracts:setupwizard:orchestrator:contracts.setupwizard.orchestrator"
)

project(
    ":java:com:android:onboarding:contracts:setupwizard:orchestrator:contracts.setupwizard.orchestrator"
  )
  .apply {
    projectDir = file("java/com/android/onboarding/contracts/setupwizard/orchestrator")
    buildFileName = "orchestrator.gradle.kts"
  }

include(":java:com:android:onboarding:contracts:testing:contracts.testing")

project(":java:com:android:onboarding:contracts:testing:contracts.testing").apply {
  projectDir = file("java/com/android/onboarding/contracts/testing")
  buildFileName = "testing.gradle.kts"
}

include(":java:com:android:onboarding:control")

project(":java:com:android:onboarding:control").apply {
  projectDir = file("java/com/android/onboarding/control")
  buildFileName = "control.gradle.kts"
}

include(":java:com:android:onboarding:control:annotations:control.annotations")

project(":java:com:android:onboarding:control:annotations:control.annotations").apply {
  projectDir = file("java/com/android/onboarding/control/annotations")
  buildFileName = "annotations.gradle.kts"
}

include(":java:com:android:onboarding:control:chained:control.chained")

project(":java:com:android:onboarding:control:chained:control.chained").apply {
  projectDir = file("java/com/android/onboarding/control/chained")
  buildFileName = "chained.gradle.kts"
}

include(":java:com:android:onboarding:control:control.ActivityLaunch")

project(":java:com:android:onboarding:control:control.ActivityLaunch").apply {
  projectDir = file("java/com/android/onboarding/control")
  buildFileName = "ActivityLaunch.gradle.kts"
}

include(":java:com:android:onboarding:control:control.OrchestratedResult")

project(":java:com:android:onboarding:control:control.OrchestratedResult").apply {
  projectDir = file("java/com/android/onboarding/control")
  buildFileName = "OrchestratedResult.gradle.kts"
}

include(":java:com:android:onboarding:control:emulation:control.emulation")

project(":java:com:android:onboarding:control:emulation:control.emulation").apply {
  projectDir = file("java/com/android/onboarding/control/emulation")
  buildFileName = "emulation.gradle.kts"
}

include(":java:com:android:onboarding:control:rollback:control.rollback")

project(":java:com:android:onboarding:control:rollback:control.rollback").apply {
  projectDir = file("java/com/android/onboarding/control/rollback")
  buildFileName = "rollback.gradle.kts"
}

include(":java:com:android:onboarding:control:selftriggering:control.selftriggering")

project(":java:com:android:onboarding:control:selftriggering:control.selftriggering").apply {
  projectDir = file("java/com/android/onboarding/control/selftriggering")
  buildFileName = "selftriggering.gradle.kts"
}

include(":java:com:android:onboarding:control:testing:control.testing")

project(":java:com:android:onboarding:control:testing:control.testing").apply {
  projectDir = file("java/com/android/onboarding/control/testing")
  buildFileName = "testing.gradle.kts"
}

include(":java:com:android:onboarding:datastore")

project(":java:com:android:onboarding:datastore").apply {
  projectDir = file("java/com/android/onboarding/datastore")
  buildFileName = "datastore.gradle.kts"
}

include(":java:com:android:onboarding:datastore:testing:datastore.testing")

project(":java:com:android:onboarding:datastore:testing:datastore.testing").apply {
  projectDir = file("java/com/android/onboarding/datastore/testing")
  buildFileName = "testing.gradle.kts"
}

include(":java:com:android:onboarding:encoding")

project(":java:com:android:onboarding:encoding").apply {
  projectDir = file("java/com/android/onboarding/encoding")
  buildFileName = "encoding.gradle.kts"
}

include(":java:com:android:onboarding:encoding:encoding.encoding-jvm")

project(":java:com:android:onboarding:encoding:encoding.encoding-jvm").apply {
  projectDir = file("java/com/android/onboarding/encoding")
  buildFileName = "encoding-jvm.gradle.kts"
}

include(":java:com:android:onboarding:flags")

project(":java:com:android:onboarding:flags").apply {
  projectDir = file("java/com/android/onboarding/flags")
  buildFileName = "flags.gradle.kts"
}

include(":java:com:android:onboarding:flags:testing:flags.testing")

project(":java:com:android:onboarding:flags:testing:flags.testing").apply {
  projectDir = file("java/com/android/onboarding/flags/testing")
  buildFileName = "testing.gradle.kts"
}

include(":java:com:android:onboarding:metadata")

project(":java:com:android:onboarding:metadata").apply {
  projectDir = file("java/com/android/onboarding/metadata")
  buildFileName = "metadata.gradle.kts"
}

include(":java:com:android:onboarding:nodes")

project(":java:com:android:onboarding:nodes").apply {
  projectDir = file("java/com/android/onboarding/nodes")
  buildFileName = "nodes.gradle.kts"
}

include(":java:com:android:onboarding:nodes:nodes.onboarding_nodes_java_proto_lite")

project(":java:com:android:onboarding:nodes:nodes.onboarding_nodes_java_proto_lite").apply {
  projectDir = file("java/com/android/onboarding/nodes")
  buildFileName = "onboarding_nodes_java_proto_lite.gradle.kts"
}

include(":java:com:android:onboarding:nodes:nodes.onboarding_nodes_proto_lib")

project(":java:com:android:onboarding:nodes:nodes.onboarding_nodes_proto_lib").apply {
  projectDir = file("java/com/android/onboarding/nodes")
  buildFileName = "onboarding_nodes_proto_lib.gradle.kts"
}

include(":java:com:android:onboarding:nodes:nodes.ref")

project(":java:com:android:onboarding:nodes:nodes.ref").apply {
  projectDir = file("java/com/android/onboarding/nodes")
  buildFileName = "ref.gradle.kts"
}

include(":java:com:android:onboarding:pending")

project(":java:com:android:onboarding:pending").apply {
  projectDir = file("java/com/android/onboarding/pending")
  buildFileName = "pending.gradle.kts"
}

include(":java:com:android:onboarding:process")

project(":java:com:android:onboarding:process").apply {
  projectDir = file("java/com/android/onboarding/process")
  buildFileName = "process.gradle.kts"
}

include(":java:com:android:onboarding:shim")

project(":java:com:android:onboarding:shim").apply {
  projectDir = file("java/com/android/onboarding/shim")
  buildFileName = "shim.gradle.kts"
}

include(":java:com:android:onboarding:tasks:aidl:tasks.aidl")

project(":java:com:android:onboarding:tasks:aidl:tasks.aidl").apply {
  projectDir = file("java/com/android/onboarding/tasks/aidl")
  buildFileName = "aidl.gradle.kts"
}

include(
  ":java:com:android:onboarding:tasks:precalculation:annotations:tasks.precalculation.annotations"
)

project(
    ":java:com:android:onboarding:tasks:precalculation:annotations:tasks.precalculation.annotations"
  )
  .apply {
    projectDir = file("java/com/android/onboarding/tasks/precalculation/annotations")
    buildFileName = "annotations.gradle.kts"
  }

include(":java:com:android:onboarding:tasks:precalculation:tasks.precalculation")

project(":java:com:android:onboarding:tasks:precalculation:tasks.precalculation").apply {
  projectDir = file("java/com/android/onboarding/tasks/precalculation")
  buildFileName = "precalculation.gradle.kts"
}

include(
  ":java:com:android:onboarding:tasks:precalculation:tasks.precalculation.PrecalculationTaskContract"
)

project(
    ":java:com:android:onboarding:tasks:precalculation:tasks.precalculation.PrecalculationTaskContract"
  )
  .apply {
    projectDir = file("java/com/android/onboarding/tasks/precalculation")
    buildFileName = "PrecalculationTaskContract.gradle.kts"
  }

include(
  ":java:com:android:onboarding:tasks:precalculation:tasks.precalculation.PrecalculationTrigger"
)

project(
    ":java:com:android:onboarding:tasks:precalculation:tasks.precalculation.PrecalculationTrigger"
  )
  .apply {
    projectDir = file("java/com/android/onboarding/tasks/precalculation")
    buildFileName = "PrecalculationTrigger.gradle.kts"
  }

include(":java:com:android:onboarding:tasks:security:tasks.security")

project(":java:com:android:onboarding:tasks:security:tasks.security").apply {
  projectDir = file("java/com/android/onboarding/tasks/security")
  buildFileName = "security.gradle.kts"
}

include(":java:com:android:onboarding:tasks:service:tasks.service")

project(":java:com:android:onboarding:tasks:service:tasks.service").apply {
  projectDir = file("java/com/android/onboarding/tasks/service")
  buildFileName = "service.gradle.kts"
}

include(":java:com:android:onboarding:tasks:service:tasks.service.OnboardingTaskServiceException")

project(":java:com:android:onboarding:tasks:service:tasks.service.OnboardingTaskServiceException")
  .apply {
    projectDir = file("java/com/android/onboarding/tasks/service")
    buildFileName = "OnboardingTaskServiceException.gradle.kts"
  }

include(":java:com:android:onboarding:tasks:service:tasks.service.PersistableBundleStream")

project(":java:com:android:onboarding:tasks:service:tasks.service.PersistableBundleStream").apply {
  projectDir = file("java/com/android/onboarding/tasks/service")
  buildFileName = "PersistableBundleStream.gradle.kts"
}

include(":java:com:android:onboarding:tasks:service:tasks.service.aidl_builders")

project(":java:com:android:onboarding:tasks:service:tasks.service.aidl_builders").apply {
  projectDir = file("java/com/android/onboarding/tasks/service")
  buildFileName = "aidl_builders.gradle.kts"
}

include(":java:com:android:onboarding:tasks:service:tasks.service.client")

project(":java:com:android:onboarding:tasks:service:tasks.service.client").apply {
  projectDir = file("java/com/android/onboarding/tasks/service")
  buildFileName = "client.gradle.kts"
}

include(":java:com:android:onboarding:tasks:service:tasks.service.server")

project(":java:com:android:onboarding:tasks:service:tasks.service.server").apply {
  projectDir = file("java/com/android/onboarding/tasks/service")
  buildFileName = "server.gradle.kts"
}

include(":java:com:android:onboarding:tasks:service:tasks.service.suspendServerCall")

project(":java:com:android:onboarding:tasks:service:tasks.service.suspendServerCall").apply {
  projectDir = file("java/com/android/onboarding/tasks/service")
  buildFileName = "suspendServerCall.gradle.kts"
}

include(":java:com:android:onboarding:tasks:storage:tasks.storage")

project(":java:com:android:onboarding:tasks:storage:tasks.storage").apply {
  projectDir = file("java/com/android/onboarding/tasks/storage")
  buildFileName = "storage.gradle.kts"
}

include(":java:com:android:onboarding:tasks:tasks.CrossProcessTaskManager")

project(":java:com:android:onboarding:tasks:tasks.CrossProcessTaskManager").apply {
  projectDir = file("java/com/android/onboarding/tasks")
  buildFileName = "CrossProcessTaskManager.gradle.kts"
}

include(":java:com:android:onboarding:tasks:tasks.DefaultOnboardingTaskManager")

project(":java:com:android:onboarding:tasks:tasks.DefaultOnboardingTaskManager").apply {
  projectDir = file("java/com/android/onboarding/tasks")
  buildFileName = "DefaultOnboardingTaskManager.gradle.kts"
}

include(":java:com:android:onboarding:tasks:tasks.DefaultOnboardingTaskManagerServiceBinder")

project(":java:com:android:onboarding:tasks:tasks.DefaultOnboardingTaskManagerServiceBinder")
  .apply {
    projectDir = file("java/com/android/onboarding/tasks")
    buildFileName = "DefaultOnboardingTaskManagerServiceBinder.gradle.kts"
  }

include(":java:com:android:onboarding:tasks:tasks.OnboardingTask")

project(":java:com:android:onboarding:tasks:tasks.OnboardingTask").apply {
  projectDir = file("java/com/android/onboarding/tasks")
  buildFileName = "OnboardingTask.gradle.kts"
}

include(":java:com:android:onboarding:tasks:tasks.OnboardingTaskContract")

project(":java:com:android:onboarding:tasks:tasks.OnboardingTaskContract").apply {
  projectDir = file("java/com/android/onboarding/tasks")
  buildFileName = "OnboardingTaskContract.gradle.kts"
}

include(":java:com:android:onboarding:tasks:tasks.OnboardingTaskManager")

project(":java:com:android:onboarding:tasks:tasks.OnboardingTaskManager").apply {
  projectDir = file("java/com/android/onboarding/tasks")
  buildFileName = "OnboardingTaskManager.gradle.kts"
}

include(":java:com:android:onboarding:tasks:tasks.OnboardingTaskState")

project(":java:com:android:onboarding:tasks:tasks.OnboardingTaskState").apply {
  projectDir = file("java/com/android/onboarding/tasks")
  buildFileName = "OnboardingTaskState.gradle.kts"
}

include(":java:com:android:onboarding:tasks:tasks.OnboardingTaskToken")

project(":java:com:android:onboarding:tasks:tasks.OnboardingTaskToken").apply {
  projectDir = file("java/com/android/onboarding/tasks")
  buildFileName = "OnboardingTaskToken.gradle.kts"
}

include(":java:com:android:onboarding:tasks:tasks.ProviderContracts")

project(":java:com:android:onboarding:tasks:tasks.ProviderContracts").apply {
  projectDir = file("java/com/android/onboarding/tasks")
  buildFileName = "ProviderContracts.gradle.kts"
}

include(":java:com:android:onboarding:tasks:tasks.ProviderTasks")

project(":java:com:android:onboarding:tasks:tasks.ProviderTasks").apply {
  projectDir = file("java/com/android/onboarding/tasks")
  buildFileName = "ProviderTasks.gradle.kts"
}

include(":java:com:android:onboarding:tasks:tasks.server")

project(":java:com:android:onboarding:tasks:tasks.server").apply {
  projectDir = file("java/com/android/onboarding/tasks")
  buildFileName = "server.gradle.kts"
}

include(":java:com:android:onboarding:tasks:testing:tasks.testing")

project(":java:com:android:onboarding:tasks:testing:tasks.testing").apply {
  projectDir = file("java/com/android/onboarding/tasks/testing")
  buildFileName = "testing.gradle.kts"
}

include(":java:com:android:onboarding:tasks:utils:tasks.utils")

project(":java:com:android:onboarding:tasks:utils:tasks.utils").apply {
  projectDir = file("java/com/android/onboarding/tasks/utils")
  buildFileName = "utils.gradle.kts"
}

include(":java:com:android:onboarding:testing")

project(":java:com:android:onboarding:testing").apply {
  projectDir = file("java/com/android/onboarding/testing")
  buildFileName = "testing.gradle.kts"
}

include(":java:com:android:onboarding:testing:data:testing.data")

project(":java:com:android:onboarding:testing:data:testing.data").apply {
  projectDir = file("java/com/android/onboarding/testing/data")
  buildFileName = "data.gradle.kts"
}

include(":java:com:android:onboarding:utils")

project(":java:com:android:onboarding:utils").apply {
  projectDir = file("java/com/android/onboarding/utils")
  buildFileName = "utils.gradle.kts"
}

include(":java:com:android:onboarding:utils:datasplitter:utils.datasplitter")

project(":java:com:android:onboarding:utils:datasplitter:utils.datasplitter").apply {
  projectDir = file("java/com/android/onboarding/utils/datasplitter")
  buildFileName = "datasplitter.gradle.kts"
}

include(":java:com:android:onboarding:utils:logging:utils.logging")

project(":java:com:android:onboarding:utils:logging:utils.logging").apply {
  projectDir = file("java/com/android/onboarding/utils/logging")
  buildFileName = "logging.gradle.kts"
}

include(":java:com:android:onboarding:utils:persistable:annotations:utils.persistable.annotations")

project(":java:com:android:onboarding:utils:persistable:annotations:utils.persistable.annotations")
  .apply {
    projectDir = file("java/com/android/onboarding/utils/persistable/annotations")
    buildFileName = "annotations.gradle.kts"
  }

include(
  ":java:com:android:onboarding:utils:persistable:annotations:utils.persistable.annotations.annotations_lib"
)

project(
    ":java:com:android:onboarding:utils:persistable:annotations:utils.persistable.annotations.annotations_lib"
  )
  .apply {
    projectDir = file("java/com/android/onboarding/utils/persistable/annotations")
    buildFileName = "annotations_lib.gradle.kts"
  }

include(
  ":java:com:android:onboarding:utils:persistable:annotations:utils.persistable.annotations.annotations_lib_android"
)

project(
    ":java:com:android:onboarding:utils:persistable:annotations:utils.persistable.annotations.annotations_lib_android"
  )
  .apply {
    projectDir = file("java/com/android/onboarding/utils/persistable/annotations")
    buildFileName = "annotations_lib_android.gradle.kts"
  }

include(
  ":java:com:android:onboarding:utils:persistable:annotations:utils.persistable.annotations.plugin"
)

project(
    ":java:com:android:onboarding:utils:persistable:annotations:utils.persistable.annotations.plugin"
  )
  .apply {
    projectDir = file("java/com/android/onboarding/utils/persistable/annotations")
    buildFileName = "plugin.gradle.kts"
  }

include(
  ":java:com:android:onboarding:utils:persistable:annotations:utils.persistable.annotations.processor_lib"
)

project(
    ":java:com:android:onboarding:utils:persistable:annotations:utils.persistable.annotations.processor_lib"
  )
  .apply {
    projectDir = file("java/com/android/onboarding/utils/persistable/annotations")
    buildFileName = "processor_lib.gradle.kts"
  }

include(":java:com:android:onboarding:utils:persistable:utils.persistable")

project(":java:com:android:onboarding:utils:persistable:utils.persistable").apply {
  projectDir = file("java/com/android/onboarding/utils/persistable")
  buildFileName = "persistable.gradle.kts"
}

include(":java:com:android:onboarding:utils:persistable:utils.persistable.persistable-jvm")

project(":java:com:android:onboarding:utils:persistable:utils.persistable.persistable-jvm").apply {
  projectDir = file("java/com/android/onboarding/utils/persistable")
  buildFileName = "persistable-jvm.gradle.kts"
}

include(":java:com:android:onboarding:utils:resources:utils.resources")

project(":java:com:android:onboarding:utils:resources:utils.resources").apply {
  projectDir = file("java/com/android/onboarding/utils/resources")
  buildFileName = "resources.gradle.kts"
}

include(":java:com:android:onboarding:utils:suwmetadata:utils.suwmetadata")

project(":java:com:android:onboarding:utils:suwmetadata:utils.suwmetadata").apply {
  projectDir = file("java/com/android/onboarding/utils/suwmetadata")
  buildFileName = "suwmetadata.gradle.kts"
}

include(":java:com:android:onboarding:utils:utils.Either")

project(":java:com:android:onboarding:utils:utils.Either").apply {
  projectDir = file("java/com/android/onboarding/utils")
  buildFileName = "Either.gradle.kts"
}

include(":java:com:android:onboarding:utils:utils.LazyBuilder")

project(":java:com:android:onboarding:utils:utils.LazyBuilder").apply {
  projectDir = file("java/com/android/onboarding/utils")
  buildFileName = "LazyBuilder.gradle.kts"
}

include(":java:com:android:onboarding:utils:utils.equality")

project(":java:com:android:onboarding:utils:utils.equality").apply {
  projectDir = file("java/com/android/onboarding/utils")
  buildFileName = "equality.gradle.kts"
}

include(":java:com:android:onboarding:utils:utils.hash")

project(":java:com:android:onboarding:utils:utils.hash").apply {
  projectDir = file("java/com/android/onboarding/utils")
  buildFileName = "hash.gradle.kts"
}

include(":java:com:android:onboarding:utils:utils.time")

project(":java:com:android:onboarding:utils:utils.time").apply {
  projectDir = file("java/com/android/onboarding/utils")
  buildFileName = "time.gradle.kts"
}

include(":java:com:android:onboarding:utils:utils.user")

project(":java:com:android:onboarding:utils:utils.user").apply {
  projectDir = file("java/com/android/onboarding/utils")
  buildFileName = "user.gradle.kts"
}

include(":java:com:android:onboarding:versions")

project(":java:com:android:onboarding:versions").apply {
  projectDir = file("java/com/android/onboarding/versions")
  buildFileName = "versions.gradle.kts"
}

include(":java:com:android:onboarding:versions:annotations:versions.annotations")

project(":java:com:android:onboarding:versions:annotations:versions.annotations").apply {
  projectDir = file("java/com/android/onboarding/versions/annotations")
  buildFileName = "annotations.gradle.kts"
}

include(":java:com:android:onboarding:versions:change_collector:versions.change_collector")

project(":java:com:android:onboarding:versions:change_collector:versions.change_collector").apply {
  projectDir = file("java/com/android/onboarding/versions/change_collector")
  buildFileName = "change_collector.gradle.kts"
}

include(
  ":java:com:android:onboarding:versions:change_collector:versions.change_collector.change_collector_lib"
)

project(
    ":java:com:android:onboarding:versions:change_collector:versions.change_collector.change_collector_lib"
  )
  .apply {
    projectDir = file("java/com/android/onboarding/versions/change_collector")
    buildFileName = "change_collector_lib.gradle.kts"
  }

include(":java:com:android:onboarding:versions:changes:versions.changes")

project(":java:com:android:onboarding:versions:changes:versions.changes").apply {
  projectDir = file("java/com/android/onboarding/versions/changes")
  buildFileName = "changes.gradle.kts"
}

include(":java:com:android:onboarding:versions:testing:versions.testing")

project(":java:com:android:onboarding:versions:testing:versions.testing").apply {
  projectDir = file("java/com/android/onboarding/versions/testing")
  buildFileName = "testing.gradle.kts"
}

include(":java:com:android:onboarding:versions:versions.BaseMutableOnboardingChanges")

project(":java:com:android:onboarding:versions:versions.BaseMutableOnboardingChanges").apply {
  projectDir = file("java/com/android/onboarding/versions")
  buildFileName = "BaseMutableOnboardingChanges.gradle.kts"
}

include(":java:com:android:onboarding:versions:versions.BaseOnboardingChanges")

project(":java:com:android:onboarding:versions:versions.BaseOnboardingChanges").apply {
  projectDir = file("java/com/android/onboarding/versions")
  buildFileName = "BaseOnboardingChanges.gradle.kts"
}

include(":java:com:android:onboarding:versions:versions.ComplianceDate")

project(":java:com:android:onboarding:versions:versions.ComplianceDate").apply {
  projectDir = file("java/com/android/onboarding/versions")
  buildFileName = "ComplianceDate.gradle.kts"
}

include(":java:com:android:onboarding:versions:versions.OnboardingChanges")

project(":java:com:android:onboarding:versions:versions.OnboardingChanges").apply {
  projectDir = file("java/com/android/onboarding/versions")
  buildFileName = "OnboardingChanges.gradle.kts"
}

include(":java:com:android:onboarding:waiting:waiting.waiting_screen_provider")

project(":java:com:android:onboarding:waiting:waiting.waiting_screen_provider").apply {
  projectDir = file("java/com/android/onboarding/waiting")
  buildFileName = "waiting_screen_provider.gradle.kts"
}

include(":java:com:android:onboarding:wizardmanager:actions:wizardmanager.actions")

project(":java:com:android:onboarding:wizardmanager:actions:wizardmanager.actions").apply {
  projectDir = file("java/com/android/onboarding/wizardmanager/actions")
  buildFileName = "actions.gradle.kts"
}

include(":java:com:google:android:wizardmanager:WizardManagerExtras")

project(":java:com:google:android:wizardmanager:WizardManagerExtras").apply {
  projectDir = file("java/com/google/android/wizardmanager")
  buildFileName = "WizardManagerExtras.gradle.kts"
}
