package com.android.onboarding.control.emulation

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.PersistableBundle
import com.android.onboarding.contracts.OnboardingActivityApiContract
import com.android.onboarding.contracts.VoidOnboardingActivityApiContract
import com.android.onboarding.contracts.annotations.InterruptReason
import com.android.onboarding.control.CanRelaunchWithUi
import com.android.onboarding.control.OrchestratedResult
import com.android.onboarding.control.annotations.HasTaskAlternative
import com.android.onboarding.pending.PendingContract
import com.android.onboarding.tasks.OnboardingTask
import com.android.onboarding.tasks.OnboardingTaskContract
import com.android.onboarding.tasks.OnboardingTaskManager
import com.android.onboarding.tasks.OnboardingTaskState
import com.android.onboarding.tasks.OnboardingTaskToken
import com.android.onboarding.utils.logging.OnboardingLog as Log
import com.android.onboarding.utils.persistable.Persistable
import com.android.onboarding.utils.persistable.PersistableDeserializer
import com.android.onboarding.utils.persistable.PersistableIntent

/**
 * Concept used during migration of [Activity] based loading screens to those using background
 * tasks.
 *
 * This should be used alongside [ActivityDuringBackgroundMigration].
 *
 * @param ContractT The activity contract which represents this logic with a UI
 */
abstract class ActivityLogic<
  ContractT : OnboardingActivityApiContract<Intent, *>,
  ResultT : Persistable,
> : ActivityLifecycle<OrchestratedResult<ResultT>>(), CanRelaunchWithUi<ContractT, ResultT> {
  // This unfortunately needs to be a public var because of the method of construction. We need
  // the Activity to be able to reference this logic and this logic to be able to reference
  // the Activity. So the Activity must create this logic and then update this var.
  var activity: Activity? = null

  abstract override val activityContract: ContractT

  abstract val resultDeserializer: PersistableDeserializer<ResultT>

  private val orchestratedResultDeserializer by lazy {
    OrchestratedResult.deserializer(resultDeserializer)
  }

  abstract val onboardingTaskManager: OnboardingTaskManager?

  /** The task executing this logic. */
  // This must also be injected via the same method as above
  var task: OnboardingTask<*, *, *>? = null

  /**
   * Task token for the subtask that was started, this is used to propagate task interruptions from
   * the parent task.
   */
  private var subTaskToken: OnboardingTaskToken<PersistableBundle>? = null

  /** The application context used to execute the logic. */
  // This must also be injected via the same method as above
  override lateinit var context: Context

  /** The intent used to launch this task/activity. */
  // This must also be injected via the same method as above
  override lateinit var intent: Intent

  protected var relaunchPendingContract: PendingContract.Activity<*>? = null

  /** True if this logic is executing in a context where direct access to the UI is available. */
  override val isUsingUi: Boolean
    get() = activity != null

  /** See [Activity#startActivity]. */
  open fun startActivity(intent: Intent) {
    activity?.startActivity(intent)
  }

  /** See [Activity#finish]. */
  fun finish() {
    activity?.finish()
  }

  fun startActivity(contract: VoidOnboardingActivityApiContract<Intent>, intent: Intent) {
    if (isUsingUi) {
      activity?.startActivity(intent)
    } else {
      // call background task if one exists otherwise restart with needUI to call startSubActivity
      val taskAlternativeAnnotation =
        contract.javaClass.getAnnotation(HasTaskAlternative::class.java)
      if (taskAlternativeAnnotation != null) {
        val backgroundAction =
          prepareTaskContractClass(
            taskAlternativeAnnotation.task.java,
            PersistableIntent(contract.createIntent(context, intent)),
          )
        startSubTask(backgroundAction)
      } else {
        runWithUiRestartingIfNeeded { activity?.startActivity(intent) }
      }
    }
  }


  private fun startSubTask(taskContract: PendingContract.ErasedTask) {
    Log.d(TAG, "Logic is running without UI, launching backgroundAction $taskContract.")
    checkNotNull(task) { "Task not initialised in $this" }
      .async { executeTaskAndBlockForResult(taskContract) }
  }


  protected fun <
    T : OnboardingTaskContract<PersistableIntent, out OrchestratedResult<*>>
  > prepareTaskContractClass(cls: Class<T>, intent: PersistableIntent): PendingContract.ErasedTask {
    val instance =
      try {
        (cls.getDeclaredField("INSTANCE").get("null") as T)
      } catch (e: NoSuchFieldException) {
        // Expected when it's not a kotlin object
        cls.newInstance()
      }
    return instance.prepare(intent).erase()
  }

  private suspend fun executeTaskAndBlockForResult(taskContract: PendingContract.ErasedTask) {
    Log.d(TAG, "About to execute taskForResult $taskContract")
    val otm =
      requireNotNull(onboardingTaskManager) {
        "onboardingTaskManager must be instantiated if running from the background"
      }
    val token = otm.runTask(taskContract, Unit)
    subTaskToken = token
    val state = otm.waitForCompleted(token).resolve(orchestratedResultDeserializer)
    subTaskToken = null

    Log.d(TAG, "Got result from task $taskContract: $state")

    when (state) {
      is OnboardingTaskState.Success<OrchestratedResult<*>> -> {

        val orchestratedResult = state.result ?: error("Missing result from task")

        when (orchestratedResult) {
          is OrchestratedResult.Result<ResultT> -> {
            setResult(orchestratedResult)
            return
          }
          is OrchestratedResult.StartActivityForResult -> {
            // Restarts the wrapper again in the foreground
            runWithUiRestartingIfNeeded {}
          }
          is OrchestratedResult.StartActivity -> {

            //  task.
            // This is used when relaunching esim to go to the desired activity straight away.
            relaunchPendingContract = orchestratedResult.activity
            // Restarts the wrapper again in the foreground
            runWithUiRestartingIfNeeded {}
          }
          is OrchestratedResult.StartTaskForResult ->
            throw UnsupportedOperationException(
              "Launching subtasks from logic classes is not supported"
            )
        }
      }
      is OnboardingTaskState.Failure<OrchestratedResult<*>> -> {
        error("Task failed $state")
      }
    }
  }

  /** Force stops the task and the subtask if it was running. */
  override suspend fun forceStop(reason: String) {
    var unusedResult =
      subTaskToken?.let { onboardingTaskManager?.interrupt(it, InterruptReason.USER_CANCELLED) }
    super.forceStop(reason)
  }

  companion object {
    private const val TAG = "ActivityLogic"
  }
}
