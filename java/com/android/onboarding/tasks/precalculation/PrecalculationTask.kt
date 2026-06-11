package com.android.onboarding.tasks.precalculation

import android.content.Context
import android.os.PersistableBundle
import android.util.Log
import com.android.onboarding.contracts.annotations.InterruptReason
import com.android.onboarding.tasks.OnboardingTask
import com.android.onboarding.utils.persistable.Persistable
import kotlinx.coroutines.cancel

/**
 * A task which is used to precalculate data for use by an activity.
 *
 * This task is expected to be run early in the setup flow and the result will be cached. Any
 * subsequent runs of this task will trigger an interrupt to be sent with the reason
 * [InterruptReason.RESULT_NO_LONGER_NEEDED]. This interrupt will only be received if the task
 * contract accepts [InterruptReason.RESULT_NO_LONGER_NEEDED] in the
 * [OnboardingNode.background.acceptsInterrupts] property.
 *
 * Without accepting [InterruptReason.RESULT_NO_LONGER_NEEDED] the task will continue to completion,
 * even if is determined that the result will be stale. Accepting this reason will cause the thread
 * executing the task to terminate immediately when interrupted. Overriding [onInterrupt] will allow
 * for more graceful handling of the interrupt.
 */
abstract class PrecalculationTask<
  O : Persistable,
  C : PrecalculationTaskContract,
  T : TypedPrecalculationTaskContract<C, O>,
> : OnboardingTask<PersistableBundle, PrecalculatedData, C>() {
  final override suspend fun runTask(
    context: Context,
    input: PersistableBundle,
  ): PrecalculatedData = PrecalculatedData(runTaskWithExtras(context, input))

  /**
   * Runs the precalculation task with the provided intent extras.
   *
   * By default, this delegates to [runTask] and ignores the extras. Override this method if your
   * task requires access to the intent extras during its execution.
   *
   * @param context The context used to execute the task.
   * @param intentExtras The intent extras provided when triggering the precalculation.
   * @return The precalculated data.
   */
  open suspend fun runTaskWithExtras(context: Context, intentExtras: PersistableBundle): O =
    runTask(context)

  abstract suspend fun runTask(context: Context): O

  override suspend fun onInterrupt(reason: InterruptReason) {
    when (reason) {
      InterruptReason.RESULT_NO_LONGER_NEEDED -> {
        Log.i(TAG, "Terminating stale precalculation task: $contract")
        this.lifecycleScope.cancel()
      }
      else -> {
        Log.wtf(
          TAG,
          "Ignoring interrupt for precalculation task: $contract," +
            "no handling for reason: $reason defined.",
        )
      }
    }
  }

  private companion object {
    const val TAG = "PrecalculationTask"
  }
}
