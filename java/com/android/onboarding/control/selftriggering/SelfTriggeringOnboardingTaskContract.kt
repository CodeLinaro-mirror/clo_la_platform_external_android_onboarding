package com.android.onboarding.control.selftriggering

import android.content.Context
import com.android.onboarding.contracts.annotations.InternalOnboardingApi
import com.android.onboarding.contracts.annotations.InterruptReason
import com.android.onboarding.control.selftriggering.SelfTriggeringOnboardingTaskContract.TaskTrigger
import com.android.onboarding.tasks.OnboardingTaskContract
import com.android.onboarding.tasks.OnboardingTaskManager
import com.android.onboarding.tasks.OnboardingTaskToken
import com.android.onboarding.utils.logging.OnboardingLog
import kotlinx.coroutines.launch

/**
 * An [OnboardingTaskContract] which will automatically trigger given certain conditions.
 *
 * Use [register] to begin and [TaskTrigger.close] to stop triggering. [TaskTrigger.close] will
 * automatically be called when exiting a try-with-resources block
 */
abstract class SelfTriggeringOnboardingTaskContract<
  TaskI,
  TaskO,
  TaskTriggerI,
  TaskTriggerT : TaskTrigger<TaskI, TaskTriggerI>,
> : OnboardingTaskContract<TaskI, TaskO>() {

  /** Creates a new instance of [TaskTriggerT] */
  protected abstract val taskTriggerConstructor: () -> TaskTriggerT

  /**
   * Register the task so it begins triggering according to [TaskTriggerI] with [triggerInput].
   *
   * This will continue to trigger each time [TaskTriggerI] indicates until [TaskTrigger.close] is
   * called on the returned [TaskTriggerT].
   */
  @OptIn(InternalOnboardingApi::class)
  fun register(
    context: Context,
    taskManager: OnboardingTaskManager,
    triggerInput: TaskTriggerI,
  ): TaskTriggerT {
    log.d("Registering task $this")
    val trigger = taskTriggerConstructor()
    val contract = this
    var lastTriggered: OnboardingTaskToken<*>? = null
    trigger.open(context, triggerInput) { taskInput ->
      log.d("Task $this triggered")
      taskManager.coroutineScope.launch {
        lastTriggered?.let { taskManager.interrupt(it, InterruptReason.RESULT_NO_LONGER_NEEDED) }

        log.d("Running task $this")
        lastTriggered = taskManager.runTask(contract, taskInput)
        log.d("Ran task $this with token $lastTriggered")
      }
    }
    return trigger
  }

  /** A container of the logic to trigger a task in response to some device signal. */
  interface TaskTrigger<TaskInput, TaskTriggerInput> : AutoCloseable {

    /**
     * Start triggering.
     *
     * [trigger] will be called each time the relevant condition is met.
     */
    fun open(context: Context, input: TaskTriggerInput, trigger: (TaskInput) -> Unit)
  }

  companion object {
    private val log = OnboardingLog.logger("SelfTriggeringOnboardingTaskContract")
  }
}

/** See [SelfTriggeringOnboardingTaskContract.register]. */
fun <I, O, T : TaskTrigger<I, Unit>> SelfTriggeringOnboardingTaskContract<I, O, Unit, T>.register(
  context: Context,
  onboardingTaskManager: OnboardingTaskManager,
) = register(context, onboardingTaskManager, Unit)
