package com.android.onboarding.tasks.testing

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.android.onboarding.contracts.annotations.InternalOnboardingApi
import com.android.onboarding.metadata.OnboardingMetadata
import com.android.onboarding.metadata.SensitiveString
import com.android.onboarding.nodes.UniqueNodeRef
import com.android.onboarding.tasks.OnboardingTask
import com.android.onboarding.tasks.OnboardingTaskContract
import com.android.onboarding.tasks.OnboardingTaskInitialiser
import com.android.onboarding.tasks.OnboardingTaskManagerServiceBinder
import com.android.onboarding.tasks.OnboardingTaskState
import com.android.onboarding.tasks.OnboardingTaskWithSynchronousExecution
import com.android.onboarding.utils.minutes
import com.android.onboarding.utils.persistable.PersistableDeserializer
import com.google.errorprone.annotations.CanIgnoreReturnValue
import java.time.Duration
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.properties.Delegates
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext

/**
 * A fluent alternative to [OnboardingTaskTester] for testing [OnboardingTasks][OnboardingTask].
 *
 * This class provides a way to test the execution of an [OnboardingTask] by emulating the task
 * execution flow without IPC It allows for asserting on the expected outcomes to extract and
 * provide convenient accessors to various onboarding state properties relevant to each particular
 * output.
 *
 * ```kotlin
 * val output = runOnboardingTask("input", ::MyOnboardingTaskWithStringInput)
 *   .expectResult()
 *
 * assertThat(output.result).isEqualTo(69)
 * ```
 *
 * @property task The task initializer to provide task instances between executions.
 * @property binder The [OnboardingTaskManagerServiceBinder] to use for task initialisation.
 * @property defaultTimeout The default task execution timeout for all task invocations managed by
 *   this runner.
 * @sample com.android.onboarding.control.testing.OrchestratedTaskRunnerTest.continueTaskAndStartActivityForResult_afterActivityResult_returnsSuspension
 * @see runOnboardingTask
 * @see com.android.onboarding.control.testing.OrchestratedTaskRunner
 */
@OptIn(InternalOnboardingApi::class)
class OnboardingTaskRunner<I, O>(
  private val task: () -> OnboardingTask<I, O, out OnboardingTaskContract<I, O>>,
  private val binder: OnboardingTaskManagerServiceBinder,
  private val defaultTimeout: Duration = DEFAULT_TIMEOUT,
  context: Context = ApplicationProvider.getApplicationContext(),
) {
  constructor(
    task: () -> OnboardingTask<I, O, out OnboardingTaskContract<I, O>>,
    coroutineContext: CoroutineContext,
    defaultTimeout: Duration = DEFAULT_TIMEOUT,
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
  private var contract: OnboardingTaskContract<I, O> by Delegates.notNull()

  /**
   * Starts the execution of the [task] with the given [input].
   *
   * This function initializes the task and runs it, returning an [Output] that allows asserting on
   * the task's outcomes.
   *
   * @param input The input to the onboarding task.
   * @param timeout The duration to wait before the task should be forcefully terminated.
   * @return An [Output] object representing the current state of the onboarding task.
   */
  suspend fun start(input: I, timeout: Duration = defaultTimeout): Output {
    val task = task()
    contract = task.contract
    binder.initialiseTask(task)
    val result =
      try {
        task.execute(contract.inputEncoder.encode(input), timeout = timeout)
      } finally {
        task.onDestroy()
      }
    return Output(task, result)
  }

  /**
   * Starts the execution of the [task] with the given [input].
   *
   * This function initializes the task and runs it, returning an [Output] that allows asserting on
   * the task's outcomes.
   *
   * Unlike [start], this forces async task execution even if task implements
   * [OnboardingTaskWithSynchronousExecution].
   *
   * @param input The input to the onboarding task.
   * @param timeout The duration to wait before the task should be forcefully terminated.
   * @param forceAsync Should the task be executed asynchronously even if it implement
   *   [OnboardingTaskWithSynchronousExecution].
   * @return An [Output] object representing the current state of the onboarding task.
   */
  suspend fun startAsync(input: I, timeout: Duration = defaultTimeout): Output {
    val task = task()
    contract = task.contract
    binder.initialiseTask(task, forceAsync = true)
    val result =
      try {
        task.execute(contract.inputEncoder.encode(input), timeout = timeout)
      } finally {
        task.onDestroy()
      }
    return Output(task, result)
  }

  /**
   * Starts the execution of the synchronous [task] with the given [input].
   *
   * This function initializes the task and runs it, returning an [Output] that allows asserting on
   * the task's outcomes.
   *
   * @param input The input to the onboarding task.
   * @return An [Output] object representing the current state of the onboarding task.
   */
  fun startSynchronous(input: I): Output {
    val task = task()
    contract = task.contract
    binder.initialiseTask(task, forceAsync = false)
    @Suppress("UNCHECKED_CAST") // We're using `as?`
    val syncTask =
      task as? OnboardingTaskWithSynchronousExecution<I, O, out OnboardingTaskContract<I, O>>
    assertNotNull(
      syncTask,
      "Task ${task.identity()} does not implement OnboardingTaskWithSynchronousExecution and as such cannot be executed synchronously.",
    )
    val result =
      try {
        syncTask.runTaskSynchronous(contract.inputEncoder.encode(input))
      } finally {
        task.onDestroy()
      }
    return Output(task, result)
  }

  inner class Output(
    private val instance: OnboardingTask<I, O, out OnboardingTaskContract<I, O>>,
    private val state: OnboardingTaskState<O>?,
  ) : UniqueNodeRef by instance {
    /** The contract of the source task that was executed to spawn this output. */
    val sourceContract = instance.contract

    /**
     * Asserts that the onboarding task has completed successfully with a result.
     *
     * This is a terminal task output.
     *
     * @return A [ResultOutput] for further assertions on the result.
     */
    @CanIgnoreReturnValue
    fun expectResult(): ResultOutput {
      return ResultOutput(
        instance = instance,
        state = assertIs<OnboardingTaskState.Success<O>>(state, "State should be success: $state"),
      )
    }

    /**
     * Asserts that the onboarding task has completed with a failure.
     *
     * This is a terminal task output.
     *
     * @return A [FailureOutput] for further assertions on the failure.
     */
    @CanIgnoreReturnValue
    fun expectFailure(): FailureOutput {
      val state =
        state
          ?: OnboardingTaskState.Failure(
            parser = instance.contract.resultDecoder,
            nodeRef = instance,
            nodeId = nodeId,
            resultBundle = null,
            errorMessage =
              SensitiveString(
                "Task ${instance.identity()} returned null result. This might be expected if the task was synchronous."
              ),
          )
      return FailureOutput(
        instance = instance,
        state = assertIs<OnboardingTaskState.Failure<O>>(state, "State should be failure: $state"),
      )
    }
  }

  /** Common base for all completed [Outputs][Output]. */
  abstract inner class CompletedOutput
  internal constructor(
    protected val instance: OnboardingTask<I, O, out OnboardingTaskContract<I, O>>
  ) : UniqueNodeRef by instance {
    /** The underlying [OnboardingTaskState] of the task. */
    abstract val state: OnboardingTaskState<O>

    /** The contract of the source task that was executed to spawn this output. */
    val sourceContract = instance.contract

    /** @see com.android.onboarding.metadata.OnboardingMetadataStore.get */
    fun <T : OnboardingMetadata> metadataOrNull(
      clazz: Class<T>,
      metadataType: PersistableDeserializer<T>,
    ): T? = instance.metadataStore.get(clazz, metadataType)

    /** @see com.android.onboarding.metadata.OnboardingMetadataStore.get */
    inline fun <reified T : OnboardingMetadata> metadataOrNull(
      metadataType: PersistableDeserializer<T>
    ) = metadataOrNull(T::class.java, metadataType)

    /** @see com.android.onboarding.metadata.OnboardingMetadataStore.get */
    fun <T : OnboardingMetadata> metadata(
      clazz: Class<T>,
      metadataType: PersistableDeserializer<T>,
    ): T =
      assertNotNull(
        metadataOrNull(clazz, metadataType),
        "OnboardingMetadata<${clazz.name}> not found in ${instance.identity()}",
      )

    /** @see com.android.onboarding.metadata.OnboardingMetadataStore.get */
    inline fun <reified T : OnboardingMetadata> metadata(metadataType: PersistableDeserializer<T>) =
      metadata(T::class.java, metadataType)
  }

  /**
   * Represents the state after a task has completed successfully with a result.
   *
   * This is a terminal state.
   *
   * @property state The underlying [OnboardingTaskState.Success] of the task.
   */
  inner class ResultOutput
  internal constructor(
    instance: OnboardingTask<I, O, out OnboardingTaskContract<I, O>>,
    override val state: OnboardingTaskState.Success<O>,
  ) : CompletedOutput(instance) {
    /** The decoded output of the task. */
    @Suppress("UNCHECKED_CAST") // Success results are never expected to be `O?`
    val result: O = state.result as O
  }

  /**
   * Represents the state after a task has completed with a failure.
   *
   * This is a terminal state.
   *
   * @property state The underlying [OnboardingTaskState.Failure] of the task.
   */
  inner class FailureOutput(
    instance: OnboardingTask<I, O, out OnboardingTaskContract<I, O>>,
    override val state: OnboardingTaskState.Failure<O>,
  ) : CompletedOutput(instance) {
    /** The decoded output of the task, if any. */
    val result: O? = state.result

    /** The unpacked [OnboardingTaskState.Failure.errorMessage]. */
    val errorMessage: String = state.errorMessage.value
  }

  companion object {
    val DEFAULT_TIMEOUT = 1.minutes

    /**
     * Builds an [OnboardingTaskInitialiser] returning fresh initialised instance of [T] each call.
     */
    fun <T : OnboardingTask<*, *, *>> onboardingTaskInitialiser(
      binder: OnboardingTaskManagerServiceBinder,
      task: () -> T,
    ): OnboardingTaskInitialiser<T> = OnboardingTaskInitialiser {
      task().also(binder::initialiseTask)
    }

    /**
     * Builds an [OnboardingTaskInitialiser] returning fresh initialised instance of [T] each call.
     */
    fun <T : OnboardingTask<*, *, *>> onboardingTaskInitialiser(
      coroutineContext: CoroutineContext,
      context: Context = ApplicationProvider.getApplicationContext(),
      task: () -> T,
    ): OnboardingTaskInitialiser<T> {
      val binder =
        FakeOnboardingTaskManagerServiceBinder(
          context = context,
          coroutineScope = CoroutineScope(coroutineContext + SupervisorJob()),
        )
      return onboardingTaskInitialiser(binder, task)
    }

    /**
     * Builds an [OnboardingTaskInitialiser] returning fresh initialised instance of [T] each call.
     */
    suspend fun <T : OnboardingTask<*, *, *>> onboardingTaskInitialiser(
      context: Context = ApplicationProvider.getApplicationContext(),
      task: () -> T,
    ): OnboardingTaskInitialiser<T> =
      onboardingTaskInitialiser(currentCoroutineContext(), context, task)

    /**
     * A shorthand entrypoint into [OnboardingTaskRunner.start] to setup the [OnboardingTaskRunner]
     * with the current coroutineContext and start its execution.
     *
     * @param input [I] The input to the task.
     * @param task The task initializer to provide task instances between executions.
     */
    suspend fun <I, O> runOnboardingTask(
      input: I,
      defaultTimeout: Duration = DEFAULT_TIMEOUT,
      context: Context = ApplicationProvider.getApplicationContext(),
      task: () -> OnboardingTask<I, O, out OnboardingTaskContract<I, O>>,
    ): OnboardingTaskRunner<I, O>.Output =
      OnboardingTaskRunner(
          task = task,
          coroutineContext = currentCoroutineContext(),
          defaultTimeout = defaultTimeout,
          context = context,
        )
        .start(input)

    /** @see runOnboardingTask */
    suspend fun <O> runOnboardingTask(
      defaultTimeout: Duration = DEFAULT_TIMEOUT,
      context: Context = ApplicationProvider.getApplicationContext(),
      task: () -> OnboardingTask<Unit, O, out OnboardingTaskContract<Unit, O>>,
    ): OnboardingTaskRunner<Unit, O>.Output = runOnboardingTask(Unit, defaultTimeout, context, task)

    /**
     * A shorthand entrypoint into [OnboardingTaskRunner.startAsync] to setup the
     * [OnboardingTaskRunner] with the current coroutineContext and start its execution.
     *
     * Unlike [runOnboardingTask], this forces async task execution even if task implements
     * [OnboardingTaskWithSynchronousExecution].
     *
     * Unlike [runOnboardingTask], this method forces async task execution even if it implements
     * [OnboardingTaskWithSynchronousExecution].
     *
     * @param input [I] The input to the task.
     * @param task The task initializer to provide task instances between executions.
     */
    suspend fun <I, O> runAsyncOnboardingTask(
      input: I,
      defaultTimeout: Duration = DEFAULT_TIMEOUT,
      context: Context = ApplicationProvider.getApplicationContext(),
      task: () -> OnboardingTask<I, O, out OnboardingTaskContract<I, O>>,
    ): OnboardingTaskRunner<I, O>.Output =
      OnboardingTaskRunner(
          task = task,
          coroutineContext = currentCoroutineContext(),
          defaultTimeout = defaultTimeout,
          context = context,
        )
        .startAsync(input)

    /** @see runAsyncOnboardingTask */
    suspend fun <O> runAsyncOnboardingTask(
      defaultTimeout: Duration = DEFAULT_TIMEOUT,
      context: Context = ApplicationProvider.getApplicationContext(),
      task: () -> OnboardingTask<Unit, O, out OnboardingTaskContract<Unit, O>>,
    ): OnboardingTaskRunner<Unit, O>.Output =
      runAsyncOnboardingTask(Unit, defaultTimeout, context, task)

    /**
     * A shorthand entrypoint into [OnboardingTaskRunner.startSynchronous] to setup the
     * [OnboardingTaskRunner] with the [EmptyCoroutineContext] and start its execution.
     *
     * @param input [I] The input to the task.
     * @param task The task initializer to provide task instances between executions.
     */
    fun <I, O, T> runSynchronousOnboardingTask(
      input: I,
      defaultTimeout: Duration = DEFAULT_TIMEOUT,
      context: Context = ApplicationProvider.getApplicationContext(),
      task: () -> T,
    ): OnboardingTaskRunner<I, O>.Output
      where
        T : OnboardingTaskWithSynchronousExecution<I, O, out OnboardingTaskContract<I, O>>,
        T : OnboardingTask<I, O, out OnboardingTaskContract<I, O>> =
      OnboardingTaskRunner(
          task = task,
          coroutineContext = EmptyCoroutineContext,
          context = context,
          defaultTimeout = defaultTimeout,
        )
        .startSynchronous(input)

    /** @see runSynchronousOnboardingTask */
    fun <O, T> runSynchronousOnboardingTask(
      defaultTimeout: Duration = DEFAULT_TIMEOUT,
      context: Context = ApplicationProvider.getApplicationContext(),
      task: () -> T,
    ): OnboardingTaskRunner<Unit, O>.Output
      where
        T : OnboardingTaskWithSynchronousExecution<Unit, O, out OnboardingTaskContract<Unit, O>>,
        T : OnboardingTask<Unit, O, out OnboardingTaskContract<Unit, O>> =
      runSynchronousOnboardingTask(Unit, defaultTimeout, context, task)
  }
}
