package com.android.onboarding.control

import android.content.Context
import android.content.Intent
import com.android.onboarding.compatibility.compatGetBoolean
import com.android.onboarding.contracts.OnboardingActivityApiContract
import com.android.onboarding.utils.persistable.Persistable
import com.android.onboarding.utils.removeOnboardingExtras

/**
 * Interface for [OrchestratedTask]s which are able to relaunch themselves with the UI.
 *
 * This should be used on a logic class which can be embedded inside a UI or a task.
 *
 * This is currently only compatible with "lightweight" contracts which use an [Intent] as the
 * argument.
 */
interface CanRelaunchWithUi<
  ActivityContractT : OnboardingActivityApiContract<Intent, *>,
  ResultT : Persistable,
> {

  /** Set the [OrchestratedResult]. */
  fun setResult(result: OrchestratedResult<ResultT>)

  /** True if we are executing with control of the UI. */
  val isUsingUi: Boolean

  /** The intent used to launch this task/screen. */
  val intent: Intent

  /** An application context. */
  val context: Context

  /**
   * The contract to be used (with an intent as the argument) to launch the UI owning this logic.
   */
  val activityContract: ActivityContractT

  /**
   * Will be true if we should force the use of UI for the current execution.
   *
   * If false, then we can decide externally whether to make use of the UI or not.
   */
  val shouldForceUsingUi
    get() = intent.extras?.compatGetBoolean(FORCE_USE_UI_KEY, false) == true

  /**
   * Executes the [callback] if we are running in a context where we have control of the UI.
   *
   * If we do not have use of the UI, then the result will be set to restart this task within a UI
   * context. This will not terminate execution of the current method, so code around it should be
   * structured so that it doesn't accidentally run code when not running with the UI.
   *
   * Note that this will re-start the task entirely from the start. Tasks must be written with this
   * in mind so they do not produce unexpected states.
   */

  fun runWithUiRestartingIfNeeded(callback: Runnable) {
    if (isUsingUi) {
      callback.run()
    } else {
      setResult(
        OrchestratedResult.StartActivity(
          activityContract.prepare(context, createRestartWithUiIntent())
        )
      )
    }
  }

  fun createRestartWithUiIntent(): Intent {
    val intent2 = Intent(intent)

    // Graph extras are added to the intent when starting activities and tasks (e.g. to indicate
    // the node ID). We must remove it from this intent to relaunch to avoid recording bad data
    // in the graph.
    intent2.removeOnboardingExtras()
    intent2.putExtra(FORCE_USE_UI_KEY, true)
    return intent2
  }

  companion object {
    const val FORCE_USE_UI_KEY = "com.android.onboarding.forceUseUi"
  }
}
