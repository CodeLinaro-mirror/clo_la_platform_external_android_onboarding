package com.android.onboarding.tasks.testing

import android.os.PersistableBundle
import androidx.annotation.VisibleForTesting
import com.android.onboarding.common.TEST_APP
import com.android.onboarding.contracts.annotations.InternalOnboardingApi
import com.android.onboarding.contracts.annotations.InterruptReason
import com.android.onboarding.datastore.OnboardingDataStore
import com.android.onboarding.datastore.testing.FakeOnboardingDataStore
import com.android.onboarding.metadata.NonSensitiveString
import com.android.onboarding.metadata.OnboardingMetadata
import com.android.onboarding.metadata.OnboardingMetadataStore
import com.android.onboarding.metadata.SensitiveString
import com.android.onboarding.nodes.NodeRef
import com.android.onboarding.nodes.UniqueNodeRef
import com.android.onboarding.nodes.generateNodeId
import com.android.onboarding.nodes.refersTo
import com.android.onboarding.pending.BackgroundLaunchableForResult
import com.android.onboarding.tasks.BaseOnboardingTaskContract
import com.android.onboarding.tasks.DefaultOnboardingTaskManager.TaskExecutionHistory
import com.android.onboarding.tasks.ERROR_FAILED_BIND_TASK_SERVICE
import com.android.onboarding.tasks.ERROR_FOREIGN_TASK_MANAGER_TOKEN
import com.android.onboarding.tasks.ERROR_RUNNING_TASK
import com.android.onboarding.tasks.ERROR_TASK_CANNOT_BE_FOUND
import com.android.onboarding.tasks.ErasedOnboardingTaskState
import com.android.onboarding.tasks.ErasedOnboardingTaskToken
import com.android.onboarding.tasks.OnboardingTaskContract
import com.android.onboarding.tasks.OnboardingTaskManager
import com.android.onboarding.tasks.OnboardingTaskState
import com.android.onboarding.tasks.OnboardingTaskToken
import com.android.onboarding.tasks.UnresolvedOnboardingTaskToken
import com.android.onboarding.utils.TimeSource
import com.android.onboarding.utils.currentUserIdentifier
import com.android.onboarding.utils.logging.OnboardingLog as Log
import com.android.onboarding.utils.persistable.PersistableMapDeserializer
import com.android.onboarding.utils.persistable.PersistableMapSerializer
import com.android.onboarding.utils.persistable.PersistablePersistableBundle
import com.android.onboarding.utils.persistable.getPersistableList
import com.android.onboarding.utils.persistable.putPersistableList
import com.android.onboarding.versions.OnboardingChanges
import com.android.onboarding.versions.changes.SETUP_SESSION_BASED_STORAGE_CHANGE_ID
import com.android.onboarding.versions.changes.STORE_TASK_STATES_CHANGE_ID
import com.android.onboarding.versions.testing.FakeOnboardingChanges
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.errorprone.annotations.CanIgnoreReturnValue
import java.util.Objects
import kotlin.Pair
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope

/** A [OnboardingTaskManager] for use in tests. open for mocking in tests. */
@OptIn(InternalOnboardingApi::class)
open class FakeOnboardingTaskManager
@JvmOverloads
constructor(
  private val timeout: Duration = 20.seconds,
  private val onboardingChanges: OnboardingChanges = FakeOnboardingChanges(TEST_APP),
  private val taskDataStore: OnboardingDataStore = FakeOnboardingDataStore(),
  private val fakeTimeSource: TimeSource = TimeSource.system(),
  private val component: String = TEST_APP,
  override val coroutineScope: CoroutineScope = TestScope(StandardTestDispatcher()),
) : OnboardingTaskManager {

  constructor(
    component: String
  ) : this(onboardingChanges = FakeOnboardingChanges(component), component = component)

  override val id = generateNodeId()

  override fun <I, O> generateToken(
    contract: BackgroundLaunchableForResult<I, O>,
    input: I,
  ): OnboardingTaskToken<O> =
    OnboardingTaskToken(
      taskManagerId = id,
      contract = contract,
      nodeId = generateNodeId(),
      targetUserId = contract.getTargetUserId(input),
      targetPackageName = contract.getTargetComponent(input),
    )

  private fun <O> validateToken(
    token: UnresolvedOnboardingTaskToken<O>
  ): OnboardingTaskState.Failure<O>? {
    return if (id != token.taskManagerId) {
      OnboardingTaskState.Failure(token, NonSensitiveString(ERROR_FOREIGN_TASK_MANAGER_TOKEN))
    } else if (INVALID_COMPONENTS.contains(token.nodeComponent)) {
      OnboardingTaskState.Failure(token, NonSensitiveString(ERROR_FAILED_BIND_TASK_SERVICE))
    } else null
  }

  override fun close() {
    Log.d(TAG, "close")
    super.close()
  }

  override fun clearCachedTaskStates() {
    Log.d(TAG, "clearCachedTaskStates")
    taskExecutionHistory.clear()
    taskCompletedStateMap.clear()
    restoredTaskResults = false
  }

  override val nodeComponent: String = TEST_APP

  /** Class used to provide the capabilities to add additional configuration to a [FakeTask] */
  class FakeTaskCustomiser internal constructor(private val fakeTask: FakeTask) {
    fun withInterrupt(callback: (reason: InterruptReason) -> Unit) {
      if (fakeTask.interrupt != null) error("You can only set one interrupt method per fake task")
      fakeTask.interrupt = callback
    }
  }

  /** Container of information about a faked task. */

  data class FakeTask
  internal constructor(
    val contract: BaseOnboardingTaskContract<*, *>,
    val taskContext: TaskContext,
    val isSynchronous: Boolean = false,
    private val action: (token: OnboardingTaskToken<*>, input: Any?) -> OnboardingTaskState<*>,
  ) {
    var interrupt: ((reason: InterruptReason) -> Unit)? = null

    /** Execute this task. */
    operator fun invoke(
      token: ErasedOnboardingTaskToken,
      input: PersistableBundle,
    ): ErasedOnboardingTaskState =
      action(token.resolve(contract), contract.inputDecoder.encode(input)).toErased()
  }

  private class TaskRef(private val node: NodeRef) : NodeRef by node {
    override fun equals(other: Any?): Boolean = other is NodeRef && other.refersTo(node)

    override fun hashCode(): Int = Objects.hash(nodeComponent, nodeName)

    override fun toString(): String = identity()
  }

  private val taskRegistry = mutableMapOf<TaskRef, FakeTask>()
  private val taskTokens = mutableMapOf<OnboardingTaskToken<*>, ExecutingTaskToken<*>>()
  private val taskExecutionHistory = mutableListOf<TaskExecutionHistory>()
  private val taskCompletedStateMap =
    mutableMapOf<UniqueNodeRef.Stable, ErasedOnboardingTaskState>()
  private var restoredTaskResults = false
  /**
   * A mutable list that stores interrupted tasks along with the reason for interruption. Each
   * element in the list is a pair consisting of the [OnboardingTaskToken] and the
   * [InterruptReason].
   */
  val interruptedTasksWithReason = mutableListOf<Pair<OnboardingTaskToken<*>, InterruptReason>>()

  /** Reset the state of this manager. */
  fun reset() {
    taskRegistry.clear()
    taskTokens.clear()
    clearCachedTaskStates()
  }

  private data class ExecutingTaskToken<O>(
    val token: OnboardingTaskToken<O>,
    val input: PersistableBundle,
    val latestState: OnboardingTaskState<*>,
    val task: FakeTask?,
    val taskContext: TaskContext,
  ) : UniqueNodeRef by latestState

  /**
   * A simplified version of [addTask] which assumes [OnboardingTaskState.Success] whenever
   * [callback] returns without errors.
   */
  @CanIgnoreReturnValue
  fun <I, O> addTask(contract: BaseOnboardingTaskContract<I, O>, callback: TaskContext.(I) -> O) =
    addStatefulTask(contract) { token, input ->
      OnboardingTaskState.Success(token, callback(input))
    }

  /**
   * Equivalent to [addTask] except that it marks the task as being synchronous.
   *
   * In actuality all tasks run synchronously when using the fake - but synchronous methods will act
   * like any tasks which were not added using addSynchronousTask
   */
  @CanIgnoreReturnValue
  fun <I, O> addSynchronousTask(
    contract: OnboardingTaskContract<I, O>,
    callback: TaskContext.(I) -> O,
  ) =
    addStatefulTask(contract, isSynchronous = true) { token, input ->
      OnboardingTaskState.Success(token, callback(input))
    }

  /** An object used to store state that can be updated by a fake task for the purposes of tests. */
  class TaskContext(ref: UniqueNodeRef) : UniqueNodeRef by ref {
    val latestMetadataStore = MutableStateFlow(OnboardingMetadataStore())

    /** See [OnboardingTask.updateMetadata]. */
    inline fun <reified T : OnboardingMetadata> updateMetadata(metadata: T) {
      val newMetadataStore = latestMetadataStore.value.copy()
      newMetadataStore.put(T::class.java, metadata)
      runBlocking { latestMetadataStore.emit(newMetadataStore) }
    }

    /** See [OnboardingTask.clearMetadata]. */
    fun <T : OnboardingMetadata> clearMetadata(metadataClass: Class<T>) {
      val newMetadataStore = latestMetadataStore.value.copy()
      newMetadataStore.clear(metadataClass)
      runBlocking { latestMetadataStore.emit(newMetadataStore) }
    }
  }

  /**
   * Register a [callback] to be used when the given [contract] is ran using this task manager.
   *
   * The [callback] must return an [OnboardingTaskState]. While that is
   * [OnboardingTaskState.InProgress], the callback will be repeatedly called each time the task
   * manager is polled for its status. This allows for faking of long-running processes. Once a
   * terminal result is returned, the callback will not be re-called unless [runTask] is called
   * again.
   */
  @CanIgnoreReturnValue
  fun <I, O> addStatefulTask(
    contract: BaseOnboardingTaskContract<I, O>,
    isSynchronous: Boolean,
    callback: TaskContext.(token: OnboardingTaskToken<O>, I) -> OnboardingTaskState<O>,
  ) =
    addTaskInternal(contract, isSynchronous = isSynchronous) { token, input ->
      callback(token, input)
    }

  // Overloaded to allow optional argument in the middle of the parameter list
  @CanIgnoreReturnValue
  fun <I, O> addStatefulTask(
    contract: BaseOnboardingTaskContract<I, O>,
    callback: TaskContext.(token: OnboardingTaskToken<O>, I) -> OnboardingTaskState<O>,
  ) = addStatefulTask(contract, isSynchronous = false, callback)

  private fun <I, O> addTaskInternal(
    contract: BaseOnboardingTaskContract<I, O>,
    isSynchronous: Boolean = false,
    callback: TaskContext.(OnboardingTaskToken<O>, I) -> OnboardingTaskState<O>,
  ): FakeTaskCustomiser {
    val taskContext = TaskContext(UniqueNodeRef(contract, generateNodeId()))
    val fakeTask =
      FakeTask(contract, taskContext, isSynchronous = isSynchronous) { token, input ->
        try {
          @Suppress("UNCHECKED_CAST")
          taskContext.callback(token as OnboardingTaskToken<O>, input as I)
        } catch (e: Throwable) {
          OnboardingTaskState.Failure(token, SensitiveString("Task failed: ${e.message}"))
        }
      }
    taskRegistry[TaskRef(contract)] = fakeTask
    return FakeTaskCustomiser(fakeTask)
  }

  /** Cause all currently in-progress tasks to time out. */
  fun timeoutInProgressTasks() {
    for ((key, token) in taskTokens.entries) {
      if (token.latestState is OnboardingTaskState.InProgress) {
        taskTokens[key] =
          token.copy(
            latestState = OnboardingTaskState.Failure(token, NonSensitiveString("Task timed out"))
          )
      }
    }
  }

  private fun <I, O> runTaskSync(
    contract: BackgroundLaunchableForResult<I, O>,
    input: I,
    token: UnresolvedOnboardingTaskToken<*> = generateToken(contract, input),
    suppressTokenValidation: Boolean = false,
  ): OnboardingTaskToken<O> {
    val localToken = token.resolve(contract)
    if (!suppressTokenValidation && validateToken(localToken) != null) return localToken

    val task = taskRegistry[TaskRef(contract)]
    val encodedInput = contract.inputEncoder.encode(input)
    val state =
      task?.invoke(localToken.toErased(), encodedInput)
        ?: OnboardingTaskState.Failure(
          nodeRef = token,
          errorMessage =
            NonSensitiveString(
              if (INVALID_COMPONENTS.contains(TaskRef(contract).nodeComponent))
                ERROR_FAILED_BIND_TASK_SERVICE
              else ERROR_TASK_CANNOT_BE_FOUND
            ),
        )

    // It's possible this new TaskContext will cause issues if the task is not found in some edge
    // cases - we can investigate it if it ever happens (it should be 100% repro in test)
    taskTokens[localToken] =
      ExecutingTaskToken(
        localToken,
        encodedInput,
        state.resolve(localToken),
        task,
        task?.taskContext ?: TaskContext(token),
      )
    val contractInputHash = contract.generateHash(input)
    taskExecutionHistory.add(
      TaskExecutionHistory(
        contractInputHash = contractInputHash,
        token = localToken.toErased(),
        executionTime = fakeTimeSource.instant(),
      )
    )

    if (state.toErased().isCompleted) {
      taskCompletedStateMap.put(localToken.asUniqueNodeRef(), state.toErased())
      runBlocking { persistTaskExecutionResults() }
    }

    return localToken
  }

  private suspend fun persistTaskExecutionHistory() {
    if (!onboardingChanges.currentProcessSupportsChange(SETUP_SESSION_BASED_STORAGE_CHANGE_ID)) {
      return
    }
    Log.d(TAG, "Persisting task execution history to disk.")
    val bundle =
      PersistableBundle().apply {
        putPersistableList(KEY_TASK_EXECUTION_HISTORY_LIST, taskExecutionHistory)
      }
    taskDataStore.write(
      KEY_TASK_EXECUTION_HISTORY_BUNDLE,
      PersistablePersistableBundle(bundle),
      PersistablePersistableBundle::toPersistableBundle,
    )
    Log.d(TAG, "Persisted task execution history: $taskExecutionHistory")
  }

  private suspend fun restorePersistedTaskExecutionIfNecessary() {
    if (!onboardingChanges.currentProcessSupportsChange(SETUP_SESSION_BASED_STORAGE_CHANGE_ID)) {
      return
    }
    Log.d(TAG, "Restoring task execution history from disk.")
    taskExecutionHistory.clear()
    taskDataStore
      .read(KEY_TASK_EXECUTION_HISTORY_BUNDLE, PersistablePersistableBundle)
      ?.persistableBundle
      ?.let { bundle ->
        if (!bundle.isEmpty) {
          bundle
            .getPersistableList(KEY_TASK_EXECUTION_HISTORY_LIST, TaskExecutionHistory)
            ?.filterNotNull()
            ?.let { taskExecutionHistory.addAll(it) }
          Log.i(TAG, "Restored task execution history: $taskExecutionHistory")
        }
      }
  }

  private suspend fun persistTaskExecutionResults() {
    if (
      !onboardingChanges.currentProcessSupportsChange(SETUP_SESSION_BASED_STORAGE_CHANGE_ID) ||
        !onboardingChanges.currentProcessSupportsChange(STORE_TASK_STATES_CHANGE_ID)
    ) {
      return
    }
    taskDataStore.write(KEY_TASK_STATES, taskCompletedStateMap, PersistableMapSerializer)
    Log.i(TAG, "Persisted task execution results.")
  }

  private suspend fun restorePersistedTaskResultsIfNecessary() {
    if (
      !onboardingChanges.currentProcessSupportsChange(SETUP_SESSION_BASED_STORAGE_CHANGE_ID) ||
        !onboardingChanges.currentProcessSupportsChange(STORE_TASK_STATES_CHANGE_ID)
    ) {
      return
    }
    if (restoredTaskResults) {
      Log.d(TAG, "restorePersistedTaskResultsIfNecessary#Skip - already restored.")
      return
    }
    Log.d(TAG, "Restoring persisted task results if necessary.")
    val persistableTaskStates =
      taskDataStore.read(
        KEY_TASK_STATES,
        PersistableMapDeserializer(UniqueNodeRef, ErasedOnboardingTaskState),
      )
    persistableTaskStates?.let {
      Log.d(TAG, "Restored task state from disk: $it")
      taskCompletedStateMap.putAll(it.mapValues { entry -> entry.value })
    }
    restoredTaskResults = true
  }

  override suspend fun <I, O> runTask(
    contract: BackgroundLaunchableForResult<I, O>,
    input: I,
  ): OnboardingTaskToken<O> {
    restorePersistedTaskExecutionIfNecessary()
    val token = runTaskSync(contract, input)
    persistTaskExecutionHistory()
    return token
  }

  override fun <O> runTaskSynchronous(
    contract: BackgroundLaunchableForResult<Unit, O>
  ): OnboardingTaskToken<O>? = runTaskSynchronous(contract, Unit)

  override fun <I, O> runTaskSynchronous(
    contract: BackgroundLaunchableForResult<I, O>,
    input: I,
  ): OnboardingTaskToken<O>? {
    val task = taskRegistry[TaskRef(contract)]
    if (task?.isSynchronous != true) {
      return null
    }

    return runTaskSync(contract, input)
  }

  override suspend fun <I, O> runOrResumeTask(
    contract: BackgroundLaunchableForResult<I, O>,
    input: I,
  ): OnboardingTaskToken<O> {
    restorePersistedTaskExecutionIfNecessary()
    val contractInputHash = contract.generateHash(input)
    taskExecutionHistory
      .filter { it.contractInputHash == contractInputHash }
      .maxByOrNull { it.executionTime }
      ?.let {
        Log.d(TAG, "Returning existing token: ${it.token} for hash $contractInputHash")
        return it.token.resolve(contract)
      }
    return runTask(contract, input)
  }

  override fun <I, O> runOrResumeTaskSynchronous(
    contract: BackgroundLaunchableForResult<I, O>,
    input: I,
  ): OnboardingTaskToken<O>? {
    val contractInputHash = contract.generateHash(input)
    val existingToken =
      taskExecutionHistory
        .filter { it.contractInputHash == contractInputHash }
        .maxByOrNull { it.executionTime }

    if (existingToken == null) {
      return runTaskSynchronous(contract, input)
    }

    val resolvedToken = existingToken.token.resolve(contract)
    if (waitForCompletedSynchronous(resolvedToken) == null) {
      return null
    }

    return resolvedToken
  }

  override fun <I, O> runTaskAsync(
    contract: BackgroundLaunchableForResult<I, O>,
    input: I,
  ): ListenableFuture<OnboardingTaskToken<O>> = runBlocking {
    Futures.immediateFuture(runTask(contract, input))
  }

  override fun <I, O> runOrResumeTaskAsync(
    contract: BackgroundLaunchableForResult<I, O>,
    input: I,
  ): ListenableFuture<OnboardingTaskToken<O>> = runBlocking {
    Futures.immediateFuture(runOrResumeTask(contract, input))
  }

  override suspend fun <I, O> runTaskAndGetResult(
    contract: BackgroundLaunchableForResult<I, O>,
    input: I,
  ): OnboardingTaskState.Completed<O> {
    restorePersistedTaskExecutionIfNecessary()
    val token = runTaskSync(contract, input)
    persistTaskExecutionHistory()
    return waitForCompleted(token)
  }

  override suspend fun <I, O> runOrResumeTaskAndGetResult(
    contract: BackgroundLaunchableForResult<I, O>,
    input: I,
  ): OnboardingTaskState.Completed<O> = waitForCompleted(runOrResumeTask(contract, input))

  override fun <I, O> runTaskAndGetResultAsync(
    contract: BackgroundLaunchableForResult<I, O>,
    input: I,
  ): ListenableFuture<OnboardingTaskState.Completed<O>> = runBlocking {
    Futures.immediateFuture(runTaskAndGetResult(contract, input))
  }

  override fun <I, O> runOrResumeTaskAndGetResultAsync(
    contract: BackgroundLaunchableForResult<I, O>,
    input: I,
  ): ListenableFuture<OnboardingTaskState.Completed<O>> = runBlocking {
    Futures.immediateFuture(runOrResumeTaskAndGetResult(contract, input))
  }

  private fun <O> getTaskStateSync(token: OnboardingTaskToken<O>): OnboardingTaskState<O> {
    val validationFailure = validateToken(token)
    if (validationFailure != null) return validationFailure

    // Restore result from disk.
    runBlocking { restorePersistedTaskResultsIfNecessary() }
    taskCompletedStateMap[token.asUniqueNodeRef()]?.let {
      val resolvedResult = it.resolve(token)
      Log.d(TAG, "Returning cached result: $resolvedResult")
      return resolvedResult
    }
    Log.d(TAG, "Finish parsing results - no results found.")

    val initialExecutingTaskToken =
      taskTokens[token]
        ?: return OnboardingTaskState.Failure(token, NonSensitiveString(ERROR_TASK_CANNOT_BE_FOUND))

    val latestState = initialExecutingTaskToken.latestState
    if (latestState is OnboardingTaskState.Failure) return latestState.resolve(token)

    val task =
      taskRegistry[TaskRef(initialExecutingTaskToken.token)]
        ?: error("There should never be a valid task token without a valid task")

    val newExecutingTaskToken =
      if (initialExecutingTaskToken.latestState is OnboardingTaskState.InProgress) {
        val state = task(token.toErased(), initialExecutingTaskToken.input)
        initialExecutingTaskToken.copy(latestState = state.resolve(token)).also {
          taskTokens[token] = it
        }
      } else {
        initialExecutingTaskToken
      }

    @Suppress("UNCHECKED_CAST")
    return (newExecutingTaskToken.latestState as OnboardingTaskState<O>)
  }

  override suspend fun <O> getTaskState(token: OnboardingTaskToken<O>): OnboardingTaskState<O> =
    getTaskStateSync(token)

  override fun <O> getTaskStateSynchronous(token: OnboardingTaskToken<O>): OnboardingTaskState<O>? {
    if (token.nodeComponent != component) {
      return null
    }

    val task = taskTokens[token] ?: return null

    return getTaskStateSync(token)
  }

  override fun <O> getTaskStateAsync(
    token: OnboardingTaskToken<O>
  ): ListenableFuture<OnboardingTaskState<O>> = runBlocking {
    Futures.immediateFuture(getTaskState(token))
  }

  override suspend fun <O> waitForCompleted(
    token: OnboardingTaskToken<O>
  ): OnboardingTaskState.Completed<O> {
    val delay = 250.milliseconds
    val tries = timeout / delay
    repeat(tries.toInt()) {
      delay(delay)
      val state = getTaskState(token)
      if (state is OnboardingTaskState.Completed) {
        return state
      }
    }
    Log.e(TAG, "Ran out of retries in waitForComplete (retried $tries times)")
    return OnboardingTaskState.Failure(
      token = token,
      result = null,
      errorMessage = NonSensitiveString(ERROR_RUNNING_TASK),
    )
  }

  override fun <O> waitForCompletedSynchronous(
    token: OnboardingTaskToken<O>
  ): OnboardingTaskState.Completed<O>? {
    val state = getTaskStateSynchronous(token)

    if (state is OnboardingTaskState.Completed<O>) {
      return state
    }

    return null
  }

  override fun <O> waitForCompletedAsync(
    token: OnboardingTaskToken<O>
  ): ListenableFuture<OnboardingTaskState.Completed<O>> = runBlocking {
    Futures.immediateFuture(waitForCompleted(token))
  }

  override fun <O> getTaskMetadataFlow(
    token: OnboardingTaskToken<O>
  ): Flow<OnboardingMetadataStore> {
    val validationFailure = validateToken(token)
    if (validationFailure != null) return flow { emit(OnboardingMetadataStore()) }

    val initialExecutingTaskToken =
      taskTokens[token] ?: return flow { emit(OnboardingMetadataStore()) }

    Log.d(TAG, "Start polling for task metadata changes. [$token]")
    var previousMetadata: OnboardingMetadataStore? = null

    return flow {
      while (true) {
        val state = getTaskState(token)
        val taskMetadata = initialExecutingTaskToken.taskContext.latestMetadataStore.value

        if (taskMetadata != previousMetadata) {
          previousMetadata = taskMetadata

          Log.d(TAG, "Emitting metadata: $taskMetadata")
          emit(taskMetadata.copy())
        }
        if (state.isCompleted) {
          Log.d(TAG, "Stop polling because task has finished with $state. [$token]")
          break
        }
        delay(250.milliseconds)
      }
    }
  }

  override fun <O> getTaskMetadataSynchronous(
    token: OnboardingTaskToken<O>
  ): OnboardingMetadataStore? {
    if (token.nodeComponent != component) {
      Log.d(
        TAG,
        "Attempted to get task metadata synchronously but $token (${token.nodePackage}) is not running in same process ($nodePackage)",
      )
      return null
    }

    val task = taskTokens[token] ?: return null

    task.task?.let {
      if (!it.isSynchronous) {
        Log.d(
          TAG,
          "Attempted to run task metadata synchronously but $token is not implemented synchronously",
        )
        return null
      }
    }

    return task.taskContext.latestMetadataStore.value
  }

  override suspend fun interrupt(token: OnboardingTaskToken<*>, reason: InterruptReason) {
    taskTokens[token]?.task?.interrupt?.invoke(reason)
    interruptedTasksWithReason.add(Pair(token, reason))
  }

  companion object {
    private const val TAG: String = "FakeOTM"

    /** A wrong component to be used by a task contract. Any attempt to connect to it will fail. */
    const val WRONG_COMPONENT: String = "wrongComponent"

    /** Invalid node components specified by tokens that we can't connect to. */
    private val INVALID_COMPONENTS: Set<String> = setOf(WRONG_COMPONENT)

    private const val KEY_TASK_EXECUTION_HISTORY_BUNDLE: String = "TaskExecutionHistoryBundle"
    private const val KEY_TASK_EXECUTION_HISTORY_LIST: String = "TaskExecutionHistoryList"
    private const val KEY_TASK_STATES = "task_states"
  }
}

/**
 * Generates an [OnboardingTaskToken] for a given [contract] from an arbitrary
 * [OnboardingTaskManager] for testing purposes.
 *
 * Assumes [android.os.Process.myUserHandle].
 */

@OptIn(InternalOnboardingApi::class)
@VisibleForTesting
fun <O> OnboardingTaskManager.generateToken(
  contract: BackgroundLaunchableForResult<*, O>
): OnboardingTaskToken<O> =
  OnboardingTaskToken(
    taskManagerId = id,
    contract = contract,
    nodeId = generateNodeId(),
    targetUserId = currentUserIdentifier,
    targetPackageName = contract.nodePackage,
  )

/**
 * For use with [FakeOnboardingTaskManager.addStatefulTask] to set up a task which returns in
 * progress for [numDelays] queries and then eventually returns the given [result] as a
 * [OnboardingTaskState.Success].
 */
fun <I, O> delayResult(
  result: O,
  numDelays: Int = 2,
): (FakeOnboardingTaskManager.TaskContext.(OnboardingTaskToken<O>, I) -> OnboardingTaskState<O>) {
  var i = 0
  return { token, input ->
    if (i >= numDelays) {
      OnboardingTaskState.Success(token, result)
    } else {
      i++
      OnboardingTaskState.InProgress(token)
    }
  }
}
