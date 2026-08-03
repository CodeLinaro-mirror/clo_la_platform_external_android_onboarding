package com.android.onboarding.control.testing

import android.annotation.SuppressLint
import android.content.Context
import android.os.PersistableBundle
import androidx.activity.result.ActivityResult
import androidx.test.core.app.ApplicationProvider
import com.android.onboarding.contracts.OnboardingActivityApiContract
import com.android.onboarding.contracts.annotations.InternalOnboardingApi
import com.android.onboarding.control.OrchestratedResult
import com.android.onboarding.control.OrchestratedTask
import com.android.onboarding.control.chained.ChainedContract
import com.android.onboarding.encoding.Encoder
import com.android.onboarding.pending.PendingTaskContract
import com.android.onboarding.tasks.OnboardingTaskContract
import com.android.onboarding.tasks.OnboardingTaskManagerServiceBinder
import com.android.onboarding.tasks.OnboardingTaskState
import com.android.onboarding.tasks.testing.FakeOnboardingTaskManagerServiceBinder
import com.android.onboarding.tasks.testing.OnboardingTaskTester
import com.android.onboarding.utils.persistable.Persistable
import java.time.Duration
import java.util.function.Supplier
import kotlin.coroutines.CoroutineContext
import kotlin.test.assertIs
import kotlin.test.fail
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob

/**
 * Test utility for testing [OrchestratedTask] instances.
 *
 * Most of the time you might want to use a newer [OrchestratedTaskRunner.runOrchestratedTask] API
 * instead.
 *
 * @see OrchestratedTaskRunner.runOrchestratedTask
 */
@OptIn(InternalOnboardingApi::class)
@SuppressLint("VisibleForTests")
class OrchestratedTaskTester(
  context: Context,
  private val binder: OnboardingTaskManagerServiceBinder,
) {
  constructor(
    context: Context,
    coroutineContext: CoroutineContext,
  ) : this(
    context,
    FakeOnboardingTaskManagerServiceBinder(
      context,
      CoroutineScope(coroutineContext + SupervisorJob()),
    ),
  )

  constructor(
    coroutineContext: CoroutineContext
  ) : this(ApplicationProvider.getApplicationContext(), coroutineContext)

  private val taskTester = OnboardingTaskTester(binder)
  private val applicationContext = context.applicationContext

  /** Prepare a given [task] for fluent API orchestration with [OrchestratedTaskRunner]. */
  fun <I : Persistable, O : Persistable, T : OrchestratedTask<I, O, *>> prepare(
    task: () -> T
  ): OrchestratedTaskRunner<I, O, T> {
    return OrchestratedTaskRunner(task = task, binder = binder, context = applicationContext)
  }

  private suspend fun <I : Persistable, O : Persistable> runTaskRaw(
    task: OrchestratedTask<I, O, *>,
    input: I,
  ): OrchestratedResult<O> {
    return when (val orchestratedResult = taskTester.runTaskRaw(task, input)) {
      is OnboardingTaskState.Failure<OrchestratedResult<O>> ->
        fail(
          "Got unexpected failure from task $task: ${orchestratedResult.errorMessage}. Had input: $input"
        )
      is OnboardingTaskState.Success<OrchestratedResult<O>> ->
        orchestratedResult.result ?: error("Unexpected null from OrchestratedResult")
      is OnboardingTaskState.InProgress<OrchestratedResult<O>> ->
        error("Shouldn't happen: Can't get inProgress from runTaskRaw")
    }
  }

  private suspend fun <
    TaskT : OrchestratedTask<*, TaskOutputT, *>,
    TaskOutputT : Persistable,
    LaunchedOutputT,
  > continueTaskForOnboardingTaskState(
    task: TaskT,
    chainedContract: ChainedContract<LaunchedOutputT>,
    result: LaunchedOutputT,
  ): OnboardingTaskState<OrchestratedResult<TaskOutputT>> {
    val erasedRelaunch = chainedContract.onResult(result)

    return task.execute(
      applicationContext,
      erasedRelaunch.toPersistableBundle(),
      timeout = Duration.ofDays(100),
    )
  }

  private suspend fun <
    TaskT : OrchestratedTask<*, TaskOutputT, *>,
    TaskOutputT : Persistable,
    LaunchedOutputT,
  > continueTaskRaw(
    task: TaskT,
    chainedContract: ChainedContract<LaunchedOutputT>,
    result: LaunchedOutputT,
  ): OrchestratedResult<TaskOutputT> {
    return when (val result = continueTaskForOnboardingTaskState(task, chainedContract, result)) {
      is OnboardingTaskState.Failure<OrchestratedResult<TaskOutputT>> ->
        fail("Got unexpected failure from task $task with result input $result")
      is OnboardingTaskState.Success<OrchestratedResult<TaskOutputT>> ->
        result.result ?: error("Unexpected null from OrchestratedResult")
      is OnboardingTaskState.InProgress<OrchestratedResult<TaskOutputT>> ->
        error("Shouldn't happen: got InProgress from executeTask during test")
    }
  }

  private suspend fun <
    TaskT : OrchestratedTask<*, TaskOutputT, *>,
    TaskOutputT : Persistable,
    LaunchedOutputT,
  > continueTaskRaw(
    suspension: ContinuableSuspension<TaskT, TaskOutputT, LaunchedOutputT>,
    resultFromLaunch: LaunchedOutputT,
  ) =
    when (suspension) {
      is StartActivityForResultSuspension<TaskT, TaskOutputT, *, *, LaunchedOutputT> -> {
        val typedContract = suspension.contract
        val activityResult: ActivityResult = typedContract.performSetResult(resultFromLaunch)
        continueTaskRaw(suspension.taskSupplier.get(), suspension.chainedContract, activityResult)
      }
      is StartTaskForResultSuspension<TaskT, TaskOutputT, *, *, LaunchedOutputT> -> {
        val typedContract = suspension.contract
        val taskResult: PersistableBundle = typedContract.resultEncoder.encode(resultFromLaunch)
        continueTaskRaw(suspension.taskSupplier.get(), suspension.chainedContract, taskResult)
      }
    }

  private suspend fun <
    TaskT : OrchestratedTask<*, TaskOutputT, *>,
    TaskOutputT : Persistable,
    LaunchedOutputT,
  > continueTaskForOnboardingTaskState(
    suspension: ContinuableSuspension<TaskT, TaskOutputT, LaunchedOutputT>,
    resultFromLaunch: LaunchedOutputT,
  ) =
    when (suspension) {
      is StartActivityForResultSuspension<TaskT, TaskOutputT, *, *, LaunchedOutputT> -> {
        val typedContract = suspension.contract
        val activityResult: ActivityResult = typedContract.performSetResult(resultFromLaunch)
        continueTaskForOnboardingTaskState(
          suspension.taskSupplier.get(),
          suspension.chainedContract,
          activityResult,
        )
      }
      is StartTaskForResultSuspension<TaskT, TaskOutputT, *, *, LaunchedOutputT> -> {
        val typedContract = suspension.contract
        val taskResult: PersistableBundle = typedContract.resultEncoder.encode(resultFromLaunch)
        continueTaskForOnboardingTaskState(
          suspension.taskSupplier.get(),
          suspension.chainedContract,
          taskResult,
        )
      }
    }

  /**
   * Run a task expecting success and return the output.
   *
   * This will fail the test if the task fails or suspends.
   */
  suspend fun <I : Persistable, O : Persistable> runTaskAndSucceed(
    task: OrchestratedTask<I, O, *>,
    input: I,
  ): O = dealWithSuccessResult(runTaskRaw(task, input))

  suspend fun <I : Persistable, O : Persistable> runTaskAndSucceed(
    task: Supplier<OrchestratedTask<I, O, *>>,
    input: I,
  ): O = runTaskAndSucceed(task.get(), input)

  /**
   * Continue executing a task expecting success and return the output.
   *
   * This will fail the test if the task fails or suspends.
   */
  suspend fun <
    TaskT : OrchestratedTask<*, TaskOutputT, *>,
    TaskOutputT : Persistable,
    LaunchedOutputT,
  > continueTaskAndSucceed(
    suspension: ContinuableSuspension<TaskT, TaskOutputT, LaunchedOutputT>,
    resultFromLaunch: LaunchedOutputT,
  ): TaskOutputT = dealWithSuccessResult(continueTaskRaw(suspension, resultFromLaunch))

  private fun <O : Persistable> dealWithSuccessResult(result: OrchestratedResult<O>): O =
    when (result) {
      is OrchestratedResult.Result -> result.result
      is OrchestratedResult.StartActivity ->
        fail("Expected task to succeed but got StartActivity $result.")
      is OrchestratedResult.StartActivityForResult ->
        fail("Expected task to succeed but got StartActivityForResult $result.")
      is OrchestratedResult.StartTaskForResult ->
        fail("Expected task to succeed but got StartTaskForResult $result.")
    }

  /**
   * Same as [runTaskAndFail] except that the [OrchestratedResult] is not unpacked.
   *
   * This will likely only be useful in exceptional circumstances.
   */
  suspend fun <I : Persistable, O : Persistable> runTaskAndFailRaw(
    task: OrchestratedTask<I, O, *>,
    input: I,
  ): OnboardingTaskState.Failure<OrchestratedResult<O>> = taskTester.runTaskAndFail(task, input)

  /**
   * Run a task expecting failure and return the failure state.
   *
   * This assumes that the result attached to the failure is either an OrchestratedResult or is
   * null. If this is not the case then [runTaskAndFailRaw] should be used.
   *
   * This will fail the test if the task does not fail.
   */
  suspend fun <I : Persistable, O : Persistable> runTaskAndFail(
    task: OrchestratedTask<I, O, *>,
    input: I,
  ): OnboardingTaskState.Failure<O> =
    unpackOrchestratedResultInFailure(task, runTaskAndFailRaw(task, input))

  private fun <O : Persistable> unpackOrchestratedResultInFailure(
    task: OrchestratedTask<*, O, *>,
    result: OnboardingTaskState.Failure<OrchestratedResult<O>>,
  ): OnboardingTaskState.Failure<O> {
    val orchestratedResult = result.result
    @Suppress("UNCHECKED_CAST")
    return when (orchestratedResult) {
      null -> result
      is OrchestratedResult.Result<O> -> {
        // This is pretty awful type hacking. the "as O" is fine because we know the contract
        // of the task must match the output type of the task
        val correctParser =
          Encoder<PersistableBundle, O> { task.contract.outputType.fromPersistableBundle(it) }
        // Then this one is fine because we're also forcing the overall type to be of type
        // <O> instead of OrchestratedResult<O> below
        result.copy(
          resultBundle = orchestratedResult.result.toPersistableBundle(),
          parser = correctParser as Encoder<PersistableBundle, OrchestratedResult<O>>,
        )
      }
      else ->
        error("Shouldn't happen: Task failed but it contained a non-Result OrchestratedResult.")
    }
      as OnboardingTaskState.Failure<O>
  }

  /**
   * Same as [continueTaskAndFail] except that the [OrchestratedResult] is not unpacked. This will
   * likely only be useful in exceptional circumstances.
   */
  @SuppressLint("VisibleForTests")
  suspend fun <
    TaskT : OrchestratedTask<*, TaskOutputT, *>,
    TaskOutputT : Persistable,
    LaunchedOutputT,
  > continueTaskAndFailRaw(
    suspension: ContinuableSuspension<TaskT, TaskOutputT, LaunchedOutputT>,
    resultFromLaunch: LaunchedOutputT,
  ): OnboardingTaskState.Failure<OrchestratedResult<TaskOutputT>> =
    assertIsFailure(continueTaskForOnboardingTaskState(suspension, resultFromLaunch))

  /**
   * Continue executing a task expecting failure and return the failure state.
   *
   * This will fail the test if the task does not fail.
   *
   * @see runTaskAndFail
   */
  @SuppressLint("VisibleForTests")
  suspend fun <
    TaskT : OrchestratedTask<*, TaskOutputT, *>,
    TaskOutputT : Persistable,
    LaunchedOutputT,
  > continueTaskAndFail(
    suspension: ContinuableSuspension<TaskT, TaskOutputT, LaunchedOutputT>,
    resultFromLaunch: LaunchedOutputT,
  ): OnboardingTaskState.Failure<TaskOutputT> {
    val taskState =
      assertIsFailure(continueTaskForOnboardingTaskState(suspension, resultFromLaunch))
    return unpackOrchestratedResultInFailure(suspension.taskSupplier.get(), taskState)
  }

  private fun <TaskOutputT : Persistable> assertIsFailure(
    output: OnboardingTaskState<TaskOutputT>
  ): OnboardingTaskState.Failure<TaskOutputT> {
    assertIs<OnboardingTaskState.Failure<TaskOutputT>>(output)
    return output
  }

  /**
   * Run a task expecting it to start a particular [activity].
   *
   * This will fail the test if the task does not start this activity. Otherwise, you can inspect
   * the returned [StartActivitySuspension] for details of the activity start.
   */
  suspend fun <
    InputT : Persistable,
    OutputT : Persistable,
    LaunchedInputT,
    LaunchedT : OnboardingActivityApiContract<LaunchedInputT, Unit>,
  > runTaskAndStartActivity(
    task: OrchestratedTask<InputT, OutputT, *>,
    input: InputT,
    activity: LaunchedT,
  ): StartActivitySuspension<LaunchedT, LaunchedInputT> =
    dealWithStartActivityResult(runTaskRaw(task, input), activity)

  /**
   * Continue executing a task expecting it to start a particular [activity].
   *
   * This will fail the test if the task does not start this activity. Otherwise, you can inspect
   * the returned [StartActivitySuspension] for details of the activity start.
   */
  suspend fun <
    TaskT : OrchestratedTask<*, TaskOutputT, *>,
    TaskOutputT : Persistable,
    PreviouslyLaunchedOutputT,
    LaunchedInputT,
    LaunchedT : OnboardingActivityApiContract<LaunchedInputT, Unit>,
  > continueTaskAndStartActivity(
    suspension: ContinuableSuspension<TaskT, TaskOutputT, PreviouslyLaunchedOutputT>,
    resultFromLaunch: PreviouslyLaunchedOutputT,
    activity: LaunchedT,
  ): StartActivitySuspension<LaunchedT, LaunchedInputT> =
    dealWithStartActivityResult(continueTaskRaw(suspension, resultFromLaunch), activity)

  private fun <
    OutputT : Persistable,
    LaunchedInputT,
    LaunchedT : OnboardingActivityApiContract<LaunchedInputT, Unit>,
  > dealWithStartActivityResult(
    result: OrchestratedResult<OutputT>,
    activity: LaunchedT,
  ): StartActivitySuspension<LaunchedT, LaunchedInputT> =
    when (result) {
      is OrchestratedResult.StartActivity -> {
        val activityIntent = result.activity.createIntent(applicationContext)
        // Same as com.android.onboarding.pending.PendingContractMetadata.Companion.EXTRA_NODE
        val contractName = activityIntent.getStringExtra("com.android.onboarding.pending.NODE")
        // Same as com.android.onboarding.pending.PendingContractMetadata.Companion.EXTRA_COMPONENT
        val contractComponent =
          activityIntent.getStringExtra("com.android.onboarding.pending.COMPONENT")

        if (activity.nodeComponent != contractComponent) {
          fail(
            "Expected task to startActivity for $activity but started different activity $contractComponent $contractName."
          )
        }

        if (activity.nodeName != contractName) {
          fail(
            "Expected task to startActivity for $activity but started different activity $contractComponent $contractName."
          )
        }

        StartActivitySuspension(activity, activity.extractArgument(activityIntent))
      }
      is OrchestratedResult.Result ->
        fail("Expected task to startActivity but succeeded with result ${result.result}.")
      is OrchestratedResult.StartActivityForResult ->
        fail("Expected task to startActivity but got StartActivityForResult $result.")
      is OrchestratedResult.StartTaskForResult ->
        fail("Expected task to startActivity but got StartTaskForResult $result.")
    }

  /**
   * Run a task expecting it to start a particular [activity] for result.
   *
   * This will fail the test if the task does not start this activity for result. Otherwise, you can
   * inspect the returned [StartActivityForResultSuspension] for details of the activity start.
   */
  suspend fun <
    TaskT : OrchestratedTask<TaskInputT, TaskOutputT, *>,
    TaskInputT : Persistable,
    TaskOutputT : Persistable,
    LaunchedInputT,
    LaunchedOutputT,
    LaunchedT : OnboardingActivityApiContract<LaunchedInputT, LaunchedOutputT>,
  > runTaskAndStartActivityForResult(
    taskSupplier: Supplier<TaskT>,
    input: TaskInputT,
    activity: LaunchedT,
  ): StartActivityForResultSuspension<
    TaskT,
    TaskOutputT,
    LaunchedT,
    LaunchedInputT,
    LaunchedOutputT,
  > =
    dealWithStartActivityForResultResult(
      taskSupplier,
      runTaskRaw(taskSupplier.get(), input),
      activity,
    )

  /**
   * Continue executing a task expecting it to start a particular [activity] for result.
   *
   * This will fail the test if the task does not start this activity for result. Otherwise, you can
   * inspect the returned [StartActivityForResultSuspension] for details of the activity start.
   */
  suspend fun <
    TaskT : OrchestratedTask<*, TaskOutputT, *>,
    TaskOutputT : Persistable,
    LaunchedInputT,
    LaunchedOutputT,
    LaunchedT : OnboardingActivityApiContract<LaunchedInputT, LaunchedOutputT>,
    PreviouslyLaunchedOutputT,
  > continueTaskAndStartActivityForResult(
    suspension: ContinuableSuspension<TaskT, TaskOutputT, PreviouslyLaunchedOutputT>,
    input: PreviouslyLaunchedOutputT,
    activity: LaunchedT,
  ): StartActivityForResultSuspension<
    TaskT,
    TaskOutputT,
    LaunchedT,
    LaunchedInputT,
    LaunchedOutputT,
  > =
    dealWithStartActivityForResultResult(
      suspension.taskSupplier,
      continueTaskRaw(suspension, input),
      activity,
    )

  private fun <
    TaskT : OrchestratedTask<*, TaskOutputT, *>,
    TaskOutputT : Persistable,
    LaunchedInputT,
    LaunchedOutputT,
    LaunchedT : OnboardingActivityApiContract<LaunchedInputT, LaunchedOutputT>,
  > dealWithStartActivityForResultResult(
    taskSupplier: Supplier<TaskT>,
    result: OrchestratedResult<TaskOutputT>,
    activity: LaunchedT,
  ): StartActivityForResultSuspension<
    TaskT,
    TaskOutputT,
    LaunchedT,
    LaunchedInputT,
    LaunchedOutputT,
  > =
    when (result) {
      is OrchestratedResult.StartActivityForResult -> {
        val activityIntent = result.activity.target.createIntent(applicationContext)
        // Same as com.android.onboarding.pending.PendingContractMetadata.Companion.EXTRA_NODE
        val contractName = activityIntent.getStringExtra("com.android.onboarding.pending.NODE")
        // Same as com.android.onboarding.pending.PendingContractMetadata.Companion.EXTRA_COMPONENT
        val contractComponent =
          activityIntent.getStringExtra("com.android.onboarding.pending.COMPONENT")

        if (activity.nodeComponent != contractComponent) {
          fail(
            "Expected task to startActivityForResult for $activity but started different activity $contractComponent $contractName."
          )
        }

        if (activity.nodeName != contractName) {
          fail(
            "Expected task to startActivityForResult for $activity but started different activity $contractComponent $contractName."
          )
        }

        StartActivityForResultSuspension(
          contract = activity,
          argument = activity.extractArgument(activityIntent),
          taskSupplier = { taskSupplier.get().also(binder::initialiseTask) },
          chainedContract = result.activity,
        )
      }
      is OrchestratedResult.Result ->
        fail("Expected task to startActivityForResult but succeeded with result ${result.result}.")
      is OrchestratedResult.StartActivity ->
        fail("Expected task to startActivityForResult but got StartActivity $result.")
      is OrchestratedResult.StartTaskForResult ->
        fail("Expected task to startActivityForResult but got StartTaskForResult $result.")
    }

  /**
   * Run a task expecting it to start a particular [TaskT] for result.
   *
   * This will fail the test if the task does not start this task for result. Otherwise, you can
   * inspect the returned [StartTaskForResultSuspension] for details of the task start.
   */
  suspend fun <
    TaskT : OrchestratedTask<TaskInputT, TaskOutputT, *>,
    TaskInputT : Persistable,
    TaskOutputT : Persistable,
    LaunchedInputT,
    LaunchedOutputT,
    LaunchedT : OnboardingTaskContract<LaunchedInputT, LaunchedOutputT>,
  > runTaskAndStartTaskForResult(
    taskSupplier: Supplier<TaskT>,
    input: TaskInputT,
    startedTask: LaunchedT,
  ): StartTaskForResultSuspension<TaskT, TaskOutputT, LaunchedT, LaunchedInputT, LaunchedOutputT> =
    dealWithStartTaskForResultResult(
      taskSupplier,
      runTaskRaw(taskSupplier.get(), input),
      startedTask,
    )

  /**
   * Continue executing a task expecting it to start a particular [TaskT] for result.
   *
   * This will fail the test if the task does not start this task for result. Otherwise, you can
   * inspect the returned [StartTaskForResultSuspension] for details of the task start.
   */
  suspend fun <
    TaskT : OrchestratedTask<*, TaskOutputT, *>,
    TaskOutputT : Persistable,
    PreviouslyLaunchedOutputT,
    LaunchedInputT,
    LaunchedOutputT,
    LaunchedT : OnboardingTaskContract<LaunchedInputT, LaunchedOutputT>,
  > continueTaskAndStartTaskForResult(
    suspension: ContinuableSuspension<TaskT, TaskOutputT, PreviouslyLaunchedOutputT>,
    resultFromLaunch: PreviouslyLaunchedOutputT,
    startedTask: LaunchedT,
  ): StartTaskForResultSuspension<TaskT, TaskOutputT, LaunchedT, LaunchedInputT, LaunchedOutputT> =
    dealWithStartTaskForResultResult(
      suspension.taskSupplier,
      continueTaskRaw(suspension, resultFromLaunch),
      startedTask,
    )

  private fun <
    TaskT : OrchestratedTask<*, TaskOutputT, *>,
    TaskOutputT : Persistable,
    LaunchedInputT,
    LaunchedOutputT,
    LaunchedT : OnboardingTaskContract<LaunchedInputT, LaunchedOutputT>,
  > dealWithStartTaskForResultResult(
    taskSupplier: Supplier<TaskT>,
    result: OrchestratedResult<TaskOutputT>,
    startedTask: LaunchedT,
  ): StartTaskForResultSuspension<TaskT, TaskOutputT, LaunchedT, LaunchedInputT, LaunchedOutputT> =
    when (result) {
      is OrchestratedResult.StartTaskForResult -> {
        val contractName = result.task.target.nodeName
        val contractComponent = result.task.target.nodeComponent

        if (startedTask.nodeComponent != contractComponent) {
          fail(
            "Expected task to startTaskForResult for $startedTask but started different task $contractComponent $contractName."
          )
        }

        if (startedTask.nodeName != contractName) {
          fail(
            "Expected task to startTaskForResult for $startedTask but started different task $contractComponent $contractName."
          )
        }

        // There is only one subtype of ErasedTask
        val r = result.task.target as PendingTaskContract

        StartTaskForResultSuspension(
          contract = startedTask,
          argument = startedTask.inputDecoder.encode(r.bundle),
          taskSupplier = { taskSupplier.get().also(binder::initialiseTask) },
          chainedContract = result.task,
        )
      }
      is OrchestratedResult.Result ->
        fail("Expected task to startTaskForResult but succeeded with result ${result.result}.")
      is OrchestratedResult.StartActivity ->
        fail("Expected task to startTaskForResult but got StartActivity $result.")
      is OrchestratedResult.StartActivityForResult ->
        fail("Expected task to startTaskForResult but got StartActivityForResult $result.")
    }

  /** Result of executing an [OrchestratedTask] which starts an activity. */
  data class StartActivitySuspension<C : OnboardingActivityApiContract<I, *>, I>(
    val contract: C,
    val argument: I,
  )

  /**
   * Object used to hold the suspension state of an [OrchestratedTask].
   *
   * This can be passed into `continueTaskAnd...` methods to pass a result that the task is
   * suspended waiting for and continue execution until the next suspension point.
   */
  sealed interface ContinuableSuspension<
    TaskT : OrchestratedTask<*, TaskOutputT, *>,
    TaskOutputT : Persistable,
    LaunchedOutputT,
  > {
    /** Implementation detail, not to be used in tests. */
    @InternalOnboardingApi val taskSupplier: Supplier<TaskT>
  }

  /** [ContinuableSuspension] used when an activity was started for result. */
  data class StartActivityForResultSuspension<
    TaskT : OrchestratedTask<*, TaskOutputT, *>,
    TaskOutputT : Persistable,
    LaunchedT : OnboardingActivityApiContract<LaunchedInputT, LaunchedOutputT>,
    LaunchedInputT,
    LaunchedOutputT,
  >(
    val contract: LaunchedT,
    val argument: LaunchedInputT,
    override val taskSupplier: Supplier<TaskT>,
    internal val chainedContract: ChainedContract.Activity,
  ) : ContinuableSuspension<TaskT, TaskOutputT, LaunchedOutputT>

  /** [ContinuableSuspension] used when a task was started for result. */
  data class StartTaskForResultSuspension<
    TaskT : OrchestratedTask<*, TaskOutputT, *>,
    TaskOutputT : Persistable,
    LaunchedT : OnboardingTaskContract<LaunchedInputT, LaunchedOutputT>,
    LaunchedInputT,
    LaunchedOutputT,
  >(
    val contract: LaunchedT,
    val argument: LaunchedInputT,
    override val taskSupplier: Supplier<TaskT>,
    internal val chainedContract: ChainedContract.Task,
  ) : ContinuableSuspension<TaskT, TaskOutputT, LaunchedOutputT>
}
