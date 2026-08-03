package com.android.onboarding.control.testing

import android.content.Context
import android.os.PersistableBundle
import androidx.test.core.app.ApplicationProvider
import com.android.onboarding.contracts.OnboardingActivityApiContract
import com.android.onboarding.contracts.annotations.InternalOnboardingApi
import com.android.onboarding.control.OrchestratedResult
import com.android.onboarding.control.OrchestratedTask
import com.android.onboarding.control.OrchestratedTaskContract
import com.android.onboarding.nodes.NodeRef
import com.android.onboarding.pending.PendingContract
import com.android.onboarding.tasks.OnboardingTaskContract
import com.android.onboarding.tasks.OnboardingTaskManagerServiceBinder
import com.android.onboarding.tasks.OnboardingTaskState
import com.android.onboarding.tasks.testing.FakeOnboardingTaskManagerServiceBinder
import com.android.onboarding.testing.ComponentRefSubject.Companion.assertThat
import com.android.onboarding.utils.minutes
import com.android.onboarding.utils.persistable.Persistable
import com.android.onboarding.utils.persistable.PersistableUnit
import com.google.common.truth.Truth.assertWithMessage
import com.google.errorprone.annotations.CanIgnoreReturnValue
import java.time.Duration
import kotlin.coroutines.CoroutineContext
import kotlin.properties.Delegates
import kotlin.test.assertIs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext

/**
 * A fluent alternative to [OrchestratedTaskTester] for testing
 * [OrchestratedTasks][OrchestratedTask].
 *
 * This class provides a way to test the execution flow of an [OrchestratedTask] by simulating the
 * Android framework's behavior in launching activities and tasks, and resuming the orchestrated
 * task with results. It allows for asserting on the expected outcomes of each step in the
 * orchestration.
 *
 * Usual test flow alternates between asserting for a specific orchestrated outcome, then resuming
 * the orchestration with the result of the previous step and asserting for the next orchestration
 * output. The flow can be split at each step for further assertions on each continuation point.
 *
 * ```kotlin
 * val result = runOrchestratedTask(PersistableString("input"), ::MyOrchestratedTaskWithStringInput)
 *   .expectActivityLaunch(TestActivityContractWithIntResult)
 *   .resume(69)
 *   .expectResult()
 *
 * assertThat(result.result).isEqualTo(PersistableInt(69))
 * ```
 *
 * @property task The task initializer to provide task instances between suspensions.
 * @property binder The [OnboardingTaskManagerServiceBinder] to use for task initialisation.
 * @property defaultTimeout The default task execution timeout for all task invocations managed by
 *   this runner.
 * @sample com.android.onboarding.control.testing.OrchestratedTaskRunnerTest.continueTaskAndStartActivityForResult_afterActivityResult_returnsSuspension
 * @see runOrchestratedTask
 */
@OptIn(InternalOnboardingApi::class)
class OrchestratedTaskRunner<I : Persistable, O : Persistable, T : OrchestratedTask<I, O, *>>(
  private val task: () -> T,
  private val binder: OnboardingTaskManagerServiceBinder,
  private val defaultTimeout: Duration = DEFAULT_TIMEOUT,
  context: Context = ApplicationProvider.getApplicationContext(),
) {
  constructor(
    task: () -> T,
    coroutineContext: CoroutineContext,
    defaultTimeout: Duration = 1.minutes,
    context: Context = ApplicationProvider.getApplicationContext(),
  ) : this(
    task = task,
    binder =
      FakeOnboardingTaskManagerServiceBinder(
        context = context,
        coroutineScope = CoroutineScope(coroutineContext + SupervisorJob()),
      ),
    context = context,
    defaultTimeout = defaultTimeout,
  )

  private val applicationContext = context.applicationContext
  private var contract: OrchestratedTaskContract<I, O> by Delegates.notNull()

  /**
   * Starts the execution of the [task] with the given [input].
   *
   * This function initializes the task and runs it, returning a [Continuation] that allows
   * asserting on the task's outcome and resuming the orchestration.
   *
   * @param input The input to the orchestrated task.
   * @return A [Continuation] object representing the current state of the suspended orchestrated
   *   task.
   */
  suspend fun start(input: I, timeout: Duration = defaultTimeout): Continuation {
    val taskInstance = task()
    contract = taskInstance.contract
    return Continuation(
      taskInstance,
      runTask(taskInstance, contract.inputEncoder.encode(input), timeout),
    )
  }

  private suspend fun runTask(
    instance: OrchestratedTask<*, O, *>,
    input: PersistableBundle,
    timeout: Duration,
  ): OnboardingTaskState<OrchestratedResult<O>> {
    binder.initialiseTask(instance)
    return try {
      instance.execute(applicationContext, input, timeout = timeout)
    } finally {
      instance.onDestroy()
    }
  }

  /**
   * Represents the current state of the suspended orchestrated task, allowing for assertions on the
   * outcome and resumption of the orchestration.
   *
   * @property instance The instance of [T] which produced this continuation.
   * @property state The underlying [OnboardingTaskState] of the orchestrated task.
   */
  inner class Continuation(
    private val instance: T,
    private val state: OnboardingTaskState<OrchestratedResult<O>>,
  ) : NodeRef by state {
    /** The contract of the source task that was executed to spawn this continuation. */
    val sourceContract = this@OrchestratedTaskRunner.contract

    /**
     * Asserts that the orchestrated task has completed successfully with a result.
     *
     * This is a terminal task output.
     *
     * @return A [ResultContinuation] for further assertions on the result.
     */
    @CanIgnoreReturnValue
    fun expectResult(): ResultContinuation {
      val state =
        assertIs<OnboardingTaskState.Success<OrchestratedResult.Result<O>>>(
          state,
          "State $state is OnboardingTaskState.Success.",
        )
      val orchestratedResult =
        assertIs<OrchestratedResult.Result<O>>(
          state.result,
          "Result ${state.result} is OrchestratedResult.Result",
        )
      return ResultContinuation(instance, state, orchestratedResult)
    }

    /**
     * Asserts that the orchestrated task has completed with a failure.
     *
     * This is a terminal task output.
     *
     * @return A [FailureContinuation] for further assertions on the failure.
     */
    @CanIgnoreReturnValue
    fun expectFailure(): FailureContinuation {
      val state =
        assertIs<OnboardingTaskState.Failure<OrchestratedResult.Result<O>>>(
          state,
          "State $state is OnboardingTaskState.Failure.",
        )
      val orchestratedResult =
        assertIs<OrchestratedResult.Result<O>?>(
          state.result,
          "Result ${state.result} is OrchestratedResult.Result",
        )
      return FailureContinuation(instance, state, orchestratedResult)
    }

    /**
     * Asserts that the orchestrated task has started an activity.
     *
     * Note that this is different from [expectActivityLaunch] in that it is not expecting a result
     * and in itself represents a terminal task output.
     *
     * This is a terminal task output.
     *
     * @param contract The contract of the expected activity.
     * @return A [StartActivityContinuation] for further assertions on the started activity.
     */
    @CanIgnoreReturnValue
    fun <LI> expectActivityStart(
      contract: OnboardingActivityApiContract<LI, *>
    ): StartActivityContinuation<LI> {
      val state = assertIs<OnboardingTaskState.Success<OrchestratedResult.StartActivity>>(state)
      val orchestratedResult = assertIs<OrchestratedResult.StartActivity>(state.result)
      assertThat(orchestratedResult.activity).refersTo(contract)
      return StartActivityContinuation(instance, state, orchestratedResult, contract)
    }

    /**
     * Asserts that the orchestrated task has launched an activity for a result.
     *
     * This is an intermediate task output.
     *
     * @param contract The contract of the expected activity.
     * @return A [PendingActivityContinuation] for resuming the orchestration with an activity
     *   result.
     */
    fun <LI, LO> expectActivityLaunch(
      contract: OnboardingActivityApiContract<LI, LO>
    ): PendingActivityContinuation<LI, LO> {
      val state =
        assertIs<OnboardingTaskState.Success<OrchestratedResult.StartActivityForResult>>(state)
      val orchestratedResult = assertIs<OrchestratedResult.StartActivityForResult>(state.result)
      assertThat(orchestratedResult.activity.target).refersTo(contract)
      return PendingActivityContinuation(instance, state, orchestratedResult, contract)
    }

    /**
     * Asserts that the orchestrated task has launched another task for a result.
     *
     * This is an intermediate task output.
     *
     * @param contract The contract of the expected task.
     * @return A [PendingTaskContinuation] for resuming the orchestration with a task result.
     */
    fun <LI, LO> expectTaskLaunch(
      contract: OnboardingTaskContract<LI, LO>
    ): PendingTaskContinuation<LI, LO> {
      val state =
        assertIs<OnboardingTaskState.Success<OrchestratedResult.StartTaskForResult>>(state)
      val orchestratedResult = assertIs<OrchestratedResult.StartTaskForResult>(state.result)
      assertThat(orchestratedResult.task.target).refersTo(contract)
      return PendingTaskContinuation(instance, state, orchestratedResult, contract)
    }
  }

  /**
   * Represents the state after an orchestrated task has completed successfully with a result.
   *
   * This is a terminal state.
   *
   * @property instance The instance of [T] which produced this continuation.
   * @property state The underlying [OnboardingTaskState.Success] of the orchestrated task.
   * @property orchestratedResult The [OrchestratedResult.Result] containing the output.
   */
  inner class ResultContinuation
  internal constructor(
    val instance: T,
    val state: OnboardingTaskState.Success<OrchestratedResult.Result<O>>,
    val orchestratedResult: OrchestratedResult.Result<O>,
  ) : NodeRef by state {
    /** The contract of the source task that was executed to spawn this continuation. */
    val sourceContract = this@OrchestratedTaskRunner.contract

    /** The decoded output of the orchestrated task. */
    val result: O = orchestratedResult.result
  }

  /**
   * Represents the state after an orchestrated task has completed with a failure.
   *
   * This is a terminal state.
   *
   * @property instance The instance of [T] which produced this continuation.
   * @property state The underlying [OnboardingTaskState.Failure] of the orchestrated task.
   * @property orchestratedResult The [OrchestratedResult.Result] containing the output, if any.
   */
  inner class FailureContinuation
  internal constructor(
    val instance: T,
    val state: OnboardingTaskState.Failure<OrchestratedResult.Result<O>>,
    val orchestratedResult: OrchestratedResult.Result<O>?,
  ) : NodeRef by state {
    /** The contract of the source task that was executed to spawn this continuation. */
    val sourceContract = this@OrchestratedTaskRunner.contract

    /** The decoded output of the orchestrated task, if any. */
    val result: O? = orchestratedResult?.result

    /** The unpacked [OnboardingTaskState.Failure.errorMessage]. */
    val errorMessage: String = state.errorMessage.value
  }

  /**
   * Represents the state after an orchestrated task has started an activity without expecting a
   * result.
   *
   * This is a terminal state.
   *
   * @property instance The instance of [T] which produced this continuation.
   * @property state The underlying [OnboardingTaskState.Success] of the orchestrated task.
   * @property orchestratedResult The [OrchestratedResult.StartActivity] containing the activity
   *   details.
   * @property contract The contract of the started activity.
   */
  inner class StartActivityContinuation<I>
  internal constructor(
    val instance: T,
    val state: OnboardingTaskState.Success<OrchestratedResult.StartActivity>,
    val orchestratedResult: OrchestratedResult.StartActivity,
    val contract: OnboardingActivityApiContract<I, *>,
  ) : NodeRef by contract {
    /** The contract of the source task that was executed to spawn this continuation. */
    val sourceContract = this@OrchestratedTaskRunner.contract

    /** The [PendingContract.ErasedActivity] representing the started activity. */
    val activity: PendingContract.ErasedActivity = orchestratedResult.activity.erase()

    /** The decoded input argument for the started activity. */
    val input by lazy { contract.extractArgument(activity.toIntent()) }
  }

  /**
   * Represents the state after an orchestrated task has launched an activity for a result.
   *
   * This is an intermediate state.
   *
   * @property instance The instance of [T] which produced this continuation.
   * @property state The underlying [OnboardingTaskState.Completed] of the orchestrated task.
   * @property orchestratedResult The [OrchestratedResult.StartActivityForResult] containing the
   *   activity details.
   * @property contract The contract of the launched activity.
   */
  inner class PendingActivityContinuation<LI, LO>
  internal constructor(
    val instance: T,
    val state: OnboardingTaskState.Completed<OrchestratedResult.StartActivityForResult>,
    val orchestratedResult: OrchestratedResult.StartActivityForResult,
    val contract: OnboardingActivityApiContract<LI, LO>,
  ) : NodeRef by contract {
    /** The contract of the source task that was executed to spawn this continuation. */
    val sourceContract = this@OrchestratedTaskRunner.contract

    /** The [PendingContract.ErasedActivity] representing the launched activity. */
    val activity: PendingContract.ErasedActivity = orchestratedResult.activity.target

    /** The decoded input argument for the launched activity. */
    val input by lazy { contract.extractArgument(activity.toIntent()) }

    /**
     * Resumes the orchestrated task with a successful result from the launched activity.
     *
     * @param result The result from the activity.
     * @return A [Continuation] object representing the next state of the suspended orchestrated
     *   task.
     */
    suspend fun resume(result: LO, timeout: Duration = defaultTimeout): Continuation {
      val next =
        orchestratedResult.activity.onResult(
          result = contract.resultEncoder.encode(result),
          failure = false,
        )
      val nextInstance = this@OrchestratedTaskRunner.task()
      return Continuation(nextInstance, runTask(nextInstance, next.toPersistableBundle(), timeout))
    }

    /**
     * Resumes the orchestrated task with a failure result from the launched activity.
     *
     * @param result The result from the activity.
     * @return A [Continuation] object representing the next state of the suspended orchestrated
     *   task.
     */
    suspend fun resumeWithFailure(result: LO, timeout: Duration = defaultTimeout): Continuation {
      assertWithMessage(
          "Callback target ${orchestratedResult.activity.callbackRef.identity()} is registered" +
            " to handle failures from ${activity.identity()}."
        )
        .that(orchestratedResult.activity.handlesFailure)
        .isTrue()
      val next =
        orchestratedResult.activity.onResult(
          result = contract.resultEncoder.encode(result),
          failure = true,
        )
      val nextInstance = this@OrchestratedTaskRunner.task()
      return Continuation(nextInstance, runTask(nextInstance, next.toPersistableBundle(), timeout))
    }
  }

  /**
   * Represents the state after an orchestrated task has launched another task for a result.
   *
   * This is an intermediate state.
   *
   * @property instance The instance of [T] which produced this continuation.
   * @property state The underlying [OnboardingTaskState.Completed] of the orchestrated task.
   * @property orchestratedResult The [OrchestratedResult.StartTaskForResult] containing the task
   *   details.
   * @property contract The contract of the launched task.
   */
  inner class PendingTaskContinuation<LI, LO>
  internal constructor(
    val instance: T,
    val state: OnboardingTaskState.Completed<OrchestratedResult.StartTaskForResult>,
    val orchestratedResult: OrchestratedResult.StartTaskForResult,
    val contract: OnboardingTaskContract<LI, LO>,
  ) : NodeRef by contract {
    /** The contract of the source task that was executed to spawn this continuation. */
    val sourceContract = this@OrchestratedTaskRunner.contract

    /** The [PendingContract.ErasedTask] representing the launched task. */
    val task = orchestratedResult.task.target

    /** The decoded input argument for the launched task. */
    val input by lazy { contract.inputDecoder.encode(task.toPersistableBundle()) }

    /**
     * Resumes the orchestrated task with a successful result from the launched task.
     *
     * @param result The result from the task.
     * @return A [Continuation] object representing the next state of the suspended orchestrated
     *   task.
     */
    suspend fun resume(result: LO, timeout: Duration = defaultTimeout): Continuation {
      val next =
        orchestratedResult.task.onResult(
          result = contract.resultEncoder.encode(result),
          failure = false,
        )
      val nextInstance = this@OrchestratedTaskRunner.task()
      return Continuation(nextInstance, runTask(nextInstance, next.toPersistableBundle(), timeout))
    }

    /**
     * Resumes the orchestrated task with a failure result from the launched task.
     *
     * @param result The result from the task.
     * @return A [Continuation] object representing the next state of the suspended orchestrated
     *   task.
     */
    suspend fun resumeWithFailure(result: LO, timeout: Duration = defaultTimeout): Continuation {
      assertWithMessage(
          "Callback target ${orchestratedResult.task.callbackRef.identity()} is registered" +
            " to handle failures from ${task.identity()}."
        )
        .that(orchestratedResult.task.handlesFailure)
        .isTrue()
      val next =
        orchestratedResult.task.onResult(
          result = contract.resultEncoder.encode(result),
          failure = true,
        )
      val nextInstance = this@OrchestratedTaskRunner.task()
      return Continuation(nextInstance, runTask(nextInstance, next.toPersistableBundle(), timeout))
    }
  }

  companion object {
    /** Default timeout used by the runner when none is specified. */
    val DEFAULT_TIMEOUT = 1.minutes

    /**
     * A shorthand entrypoint into [OrchestratedTaskRunner.start] to setup the
     * [OrchestratedTaskRunner] with the current coroutineContext and start its execution.
     *
     * @param input [I] The input to the task.
     * @param task The task initializer to provide task instances between suspensions.
     */
    suspend fun <
      I : Persistable,
      O : Persistable,
      T : OrchestratedTask<I, O, *>,
    > runOrchestratedTask(
      input: I,
      defaultTimeout: Duration = DEFAULT_TIMEOUT,
      context: Context = ApplicationProvider.getApplicationContext(),
      task: () -> T,
    ): OrchestratedTaskRunner<I, O, T>.Continuation =
      OrchestratedTaskRunner(
          task = task,
          coroutineContext = currentCoroutineContext(),
          context = context,
          defaultTimeout = defaultTimeout,
        )
        .start(input)

    /** @see runOrchestratedTask */
    suspend fun <O : Persistable, T : OrchestratedTask<PersistableUnit, O, *>> runOrchestratedTask(
      defaultTimeout: Duration = DEFAULT_TIMEOUT,
      context: Context = ApplicationProvider.getApplicationContext(),
      task: () -> T,
    ): OrchestratedTaskRunner<PersistableUnit, O, T>.Continuation =
      runOrchestratedTask(
        PersistableUnit,
        defaultTimeout = defaultTimeout,
        context = context,
        task = task,
      )
  }
}
