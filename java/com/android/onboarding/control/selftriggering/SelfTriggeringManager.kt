package com.android.onboarding.control.selftriggering

import android.content.Context
import com.android.onboarding.tasks.OnboardingTaskManager

/** Manager for registering and unregistering self-triggering tasks. */
class SelfTriggeringManager(
  private val context: Context,
  private val taskManager: OnboardingTaskManager,
) {
  private val triggers =
    mutableMapOf<
      SelfTriggeringOnboardingTaskContract<*, *, *, *>,
      SelfTriggeringOnboardingTaskContract.TaskTrigger<*, *>,
    >()

  /** Start a task self-triggering. */
  fun <TriggerI> addTask(
    contract: SelfTriggeringOnboardingTaskContract<*, *, TriggerI, *>,
    triggerInput: TriggerI,
  ) {
    if (triggers.containsKey(contract)) return
    triggers[contract] = contract.register(context, taskManager, triggerInput)
  }

  /** Stop a task from self-triggering. */
  fun removeTask(contract: SelfTriggeringOnboardingTaskContract<*, *, *, *>) {
    triggers.remove(contract)?.close()
  }
}

/** See [SelfTriggeringManager.addTask]. */
fun SelfTriggeringManager.addTask(contract: SelfTriggeringOnboardingTaskContract<*, *, Unit, *>) =
  addTask(contract, Unit)
