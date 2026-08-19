package com.android.onboarding.control

import android.app.Activity
import android.content.Intent
import android.os.PersistableBundle
import androidx.activity.result.ActivityResult
import com.android.onboarding.compatibility.InstantSource
import com.android.onboarding.config.OnboardingConfig
import com.android.onboarding.contracts.annotations.InterruptReason
import com.android.onboarding.metadata.NonSensitiveString
import com.android.onboarding.metadata.OnboardingMetadataStore
import com.android.onboarding.nodes.NodeRef
import com.android.onboarding.pending.PendingContract
import com.android.onboarding.tasks.OnboardingTaskManager
import com.android.onboarding.tasks.OnboardingTaskState
import com.android.onboarding.tasks.OnboardingTaskToken
import com.android.onboarding.utils.StableEquality
import com.android.onboarding.utils.logging.OnboardingLog as Log
import com.android.onboarding.utils.persistable.Persistable
import com.android.onboarding.utils.persistable.PersistableDeserializer
import com.android.onboarding.versions.OnboardingChanges
import com.google.errorprone.annotations.CanIgnoreReturnValue
import java.time.Instant
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import kotlin.coroutines.CoroutineContext
import kotlin.time.Duration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Encapsulates all logic and state around managing a single worker.
 *
 * Each worker can execute a single task at a time. The general way by which Onboarding runs in
 * parallel is that an [Orchestrator] controls multiple [OrchestratorWorker]s.
 *
 * The model of [OrchestratorWorker] is a state machine, with all state changes emitted to listeners
 * registered with [registerWorkerUpdateListener]. The current state can be fetched using [state].
 *
 * A new [OrchestratorWorker] starts with a state of [State.Available].
 *
 * When executing an activity via [startActivity], the state will change to
 * [State.WaitingForActivityLaunch]. This state can be used to peek on the launch, but the activity
 * should not be launched without calling [getPendingActivityLaunch]. The result of calling
 * [getPendingActivityLaunch] is that the state will change to
 * [OrchestratedNodeResolverState.WaitingForActivityResult].
 *
 * With the state as [State.WaitingForActivityResult], when that result has been received, you
 * should call [setResult] passing in the context and result. This will move the state to
 * [State.Succeeded].
 *
 * When executing a task via [executeOrchestratedTask], the state will change to
 * [State.ExecutingTask]. This object contains metadata for the currently executing task and any
 * task or activities which were executed as part of executing the task. This state will persist
 * until either the task succeeds or fails, at which point the state will be updated to
 * [State.Succeeded] or [State.Failed].
 *
 * If during the execution of an orchestrated task we are required to run other tasks, this will
 * happen invisibly. If an orchestrated task requires launching an activity, then
 * [State.WaitingForActivityLaunch] will be emitted with a requestCode. This activity must be
 * launched and the result sent back in via [onActivityResult]. Once the appropriate result is
 * received the state will change back to [State.ExecutingTask].
 *
 * All states except for [State.Available] and [State.CleaningUp] contain the current metadata for
 * the context. This object is mutable. It contains all metadata emitted by all tasks and activities
 * launched by this worker while executing the current job.
 *
 * At any point [clearState] can be called. This is no-op if the passed in context doesn't match the
 * current context being executed, otherwise it will cause the task to move to [State.Available],
 * possibly after first moving to [State.CleaningUp] to give time for things to finish.
 *
 * The worker operates in a synchronous way where possible. Which means, for example, that if a
 * caller were to register for updates, then execute a synchronous task - then the update handler
 * will be executed synchronously before returning from the [executeOrchestratedTask] call.
 *
 * @param id A numeric ID identifying this worker. This is useful for logging.
 */
class OrchestratorWorker<ResultT : Persistable, ContextT : Persistable>(
  val id: Int,
  private val onboardingTaskManager: OnboardingTaskManager,
  val scope: CoroutineScope,
  private val onboardingChanges: OnboardingChanges,
  private val dispatcher: CoroutineContext,
  private val resultDeserializer: PersistableDeserializer<ResultT>,
  private val contextDeserializer: PersistableDeserializer<ContextT>,
  private val instantSource: InstantSource,
) : OrchestratedNodeResolver.UpdateListener<StackSession<ContextT>, ResultT> {

  /**
   * The [OnboardingConfig] associated with the current or most recent action assigned to this
   * worker.
   */
  var onboardingConfig: OnboardingConfig? = null

  /** Do not directly use this lock, instead use [stateLock]. */
  private val lock = ReentrantLock()

  // We store the ExecutingTask to avoid garbage collecting the nodeResolver
  private val cleaningUpContexts = mutableMapOf<ContextT, State.ExecutingTask<ContextT, ResultT>>()

  private var stateOnlyReadWhileHoldingLock: State<ContextT, ResultT> = State.Available()

  /**
   * The estimated duration stage of the task execution.
   *
   * This is an estimate, and is likely to be inaccurate frequently. It also does not represent the
   * time until this worker emits an update, or time before this worker becomes available, as
   * several stages can silently follow each other without showing any state changes.
   *
   * This will be null when an estimate cannot be made.
   */
  var currentTaskEstimatedDuration: Duration? = null
    private set

  /** If true, will emit an update even if the state hasn't changed. */
  private var shouldForceUpdate = false
  /**
   * The current state of the worker.
   *
   * See the class-level documentation for an explanation of how this state changes.
   */
  val state: State<ContextT, ResultT>
    get() {
      return lock.withLock { stateOnlyReadWhileHoldingLock }
    }

  data class Quadruple<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

  /**
   * Use as a lock around state. This will automatically update listeners if the state changes
   * during the block.
   */
  @CanIgnoreReturnValue
  private inline fun <T> stateLock(f: () -> T): T {
    val (stateBefore, stateAfter, shouldForceUpdate, ret) =
      lock.withLock {
        val before = stateOnlyReadWhileHoldingLock
        val ret = f()
        val after = stateOnlyReadWhileHoldingLock
        val beforeShouldForceUpdate = shouldForceUpdate
        shouldForceUpdate = false

        Quadruple(before, after, beforeShouldForceUpdate, ret)
      }
    // We check lock.isHeldByCurrentThread to avoid issues if there are embedded calls to stateLock
    // so only the final release updates listeners
    Log.d(TAG, "Considering update ${lock.isHeldByCurrentThread} - ${stateBefore != stateAfter}")
    if (!lock.isHeldByCurrentThread && (shouldForceUpdate || (stateBefore != stateAfter))) {
      updateListeners()
    }

    return ret
  }

  private fun initNodeResolver(): OrchestratedNodeResolver<StackSession<ContextT>, ResultT> {
    val a =
      OrchestratedNodeResolver.createInMemory(
          StackSession.deserializer(contextDeserializer),
          OrchestratedResult.deserializer(resultDeserializer),
          onboardingChanges,
        )
        .apply { registerUpdateListener(this@OrchestratorWorker) }

    Log.d(TAG, "$id initNodeResolver=$a")
    return a
  }

  private val updateListeners = CopyOnWriteArraySet<UpdateListener<ResultT, ContextT>>()

  /** This should not be called while holding the lock. */
  private fun updateListeners() {
    check(!lock.isHeldByCurrentThread)
    Log.d(TAG, "updateListeners()")
    for (listener in updateListeners) {
      listener.update(this)
    }
  }

  /**
   * Register a callback to be informed whenever this workers [state] changes.
   *
   * Note that this does not guarantee that the state which triggered the update will be available
   * when the callback is executed, nor that every intermediate state will trigger an update.
   */
  fun registerWorkerUpdateListener(updateListener: UpdateListener<ResultT, ContextT>) {
    updateListeners.add(updateListener)
  }

  /**
   * Get an activity ready to launch.
   *
   * If this is called and the state is not [State.WaitingForActivityLaunch], then null will be
   * returned.
   *
   * After this is called, the state will be [State.WaitingForActivityResult]. If you need to see
   * the launch without changing the state use [peekPendingActivityLaunch] or look at the current
   * [state]. You should not actually launch an activity without calling [getPendingActivityLaunch].
   */
  fun getPendingActivityLaunch(): ActivityLaunch? = stateLock {
    maybeTimeoutActivityLaunch()
    val s = stateOnlyReadWhileHoldingLock
    if (s !is State.WaitingForActivityLaunch) {
      return null
    }

    stateOnlyReadWhileHoldingLock =
      State.WaitingForActivityResult(
        s.context,
        s.launch,
        s.metadata,
        s.nodeResolver,
        s.launch.asNodeRef(),
        instantSource.instant(),
        confirmed = false,
        activityLaunchTimeoutCount = s.activityLaunchTimeoutCount,
      )
    return s.launch
  }

  /**
   * Confirm that the activity launch was successful.
   *
   * If this is called and the state is not [State.WaitingForActivityResult], then nothing will
   * happen.
   *
   * After this is called, the state will be [State.WaitingForActivityResult] with the confirmed
   * flag set to true.
   *
   * If this is not called before the timeout, the state will change to
   * [State.WaitingForActivityLaunch].
   */
  @CanIgnoreReturnValue
  fun confirmActivityLaunch(requestCode: Int): Boolean = stateLock {
    Log.d(TAG, "$id confirmActivityLaunch($requestCode)=$stateOnlyReadWhileHoldingLock")
    val s = stateOnlyReadWhileHoldingLock
    if (s !is State.WaitingForActivityResult) {
      return false
    }
    if (s.launch.requestCode != requestCode) {
      return false
    }
    Log.d(TAG, "$id confirmActivityLaunch($requestCode)=true")
    stateOnlyReadWhileHoldingLock =
      State.WaitingForActivityResult(
        s.context,
        s.launch,
        s.metadata,
        s.nodeResolver,
        s.node,
        s.scheduled,
        confirmed = true,
        activityLaunchTimeoutCount = s.activityLaunchTimeoutCount,
      )
    return true
  }

  /**
   * Look at an activity ready to launch without changing the state.
   *
   * The result of this call should not be launched. [getPendingActivityLaunch] must be called
   * before launching the activity to ensure correct state management.
   */
  fun peekPendingActivityLaunch(): ActivityLaunch? = stateLock {
    maybeTimeoutActivityLaunch()
    val s = stateOnlyReadWhileHoldingLock
    if (s !is State.WaitingForActivityLaunch) {
      return null
    }
    return s.launch
  }

  private fun maybeTimeoutActivityLaunch() {
    check(lock.isHeldByCurrentThread)
    val s = stateOnlyReadWhileHoldingLock
    if (
      s is State.WaitingForActivityResult &&
        !s.confirmed &&
        java.time.Duration.between(s.scheduled, instantSource.instant()) >
          DURATION_TO_LAUNCH_ACTIVITY
    ) {
      if (s.activityLaunchTimeoutCount + 1 >= MAX_ACTIVITY_LAUNCH_TIMEOUTS) {
        stateOnlyReadWhileHoldingLock =
          State.Failed(
            s.context,
            OrchestrationError.OrchestratorError(NonSensitiveString("Activity launch timed out")),
            s.metadata,
          )
      } else {
        cancelActivityLaunch(s)
      }
    }
  }

  private fun cancelActivityLaunch(state: State.WaitingForActivityResult<ContextT, ResultT>) {
    check(lock.isHeldByCurrentThread)
    stateOnlyReadWhileHoldingLock =
      State.WaitingForActivityLaunch(
        state.context,
        state.launch,
        state.metadata,
        state.nodeResolver,
        activityLaunchTimeoutCount = state.activityLaunchTimeoutCount + 1,
      )
  }

  /**
   * Request that this worker starts an activity.
   *
   * This will result in the [state] changing to [State.WaitingForActivityLaunch].
   *
   * If this is called when the [state] is not [State.Available], an exception will be thrown.
   */
  fun startActivity(context: ContextT, launch: ActivityLaunch) = stateLock {
    Log.d(TAG, "$id startActivity($context, $launch)")
    if (stateOnlyReadWhileHoldingLock !is State.Available) {
      error("Cannot startActivity when state is not Available")
    }

    startActivitySkipAvailableCheck(
      context,
      launch,
      WorkerMetadata(),
      initNodeResolver(),
    ) // The node resolver will never be used
  }

  /**
   * Same as [startActivity] except it can be called without the worker being available.
   *
   * Be careful when calling this that it is only called when changing the state to
   * [State.WaitingForActivityLaunch] is allowed (e.g. do not call it when we are in
   * [State.CleaningUp]).
   */
  private fun startActivitySkipAvailableCheck(
    context: ContextT,
    launch: ActivityLaunch,
    metadata: WorkerMetadata,
    orchestratedNodeResolver: OrchestratedNodeResolver<StackSession<ContextT>, ResultT>,
  ) {
    check(lock.isHeldByCurrentThread)
    stateOnlyReadWhileHoldingLock =
      State.WaitingForActivityLaunch(
        context,
        launch,
        metadata,
        orchestratedNodeResolver,
        activityLaunchTimeoutCount = 0,
      )
  }

  /**
   * Set the state to [State.Available] if the current state relates to the given [context].
   *
   * For example, this can be used if the current state is [State.WaitingForActivityResult] and the
   * result has been recorded - so the worker should make itself available for more work.
   */
  fun clearState(context: ContextT) = stateLock {
    Log.d(TAG, "$id clearState($context)=$stateOnlyReadWhileHoldingLock")
    when (val s = stateOnlyReadWhileHoldingLock) {
      is State.Available -> {}
      is State.CleaningUp -> {
        if (s.context == context) {
          clearState()
        }
      }
      is State.WaitingForActivityLaunch -> {
        if (s.context == context) {
          clearState()
        }
      }
      is State.WaitingForActivityResult -> {
        if (s.context == context) {
          clearState()
        }
      }
      is State.ExecutingTask<ContextT, ResultT> -> {
        if (s.context == context) {
          // Now when the task finishes executing we will become available immediately
          cleaningUpContexts[s.context] = s
          clearState()

          // This asynchronously tries to speed up the task completion - but it's not required for
          // everything to function - whenever the task finishes the CleanUp will be complete
          executingTaskToken?.let { token ->
            scope.launch {
              Log.d(
                TAG,
                "Attempting to interrupt task $token with RESULT_NO_LONGER_NEEDED due to clearState",
              )
              try {
                onboardingTaskManager.interrupt(token, InterruptReason.RESULT_NO_LONGER_NEEDED)
                Log.d(TAG, "Successfully sent interrupt to task $token")
              } catch (e: Exception) {
                Log.w(TAG, "Failed to interrupt task $token: ${e.message}")
              }
            }
          }
        }
      }
      is State.Failed<*, *> -> {
        if (s.context == context) {
          clearState()
        }
      }
      is State.Succeeded<*, *> -> {
        if (s.context == context) {
          clearState()
        }
      }
    }
  }

  private fun clearState() {
    check(lock.isHeldByCurrentThread)
    Log.d(TAG, "$id clearState()")
    stateOnlyReadWhileHoldingLock = State.Available()
  }

  /** This should not be called while holding the lock. */
  private fun updateMetadata(taskIdentity: String, newMetadata: OnboardingMetadataStore) {
    check(!lock.isHeldByCurrentThread)

    lock.withLock {
      val metadata =
        stateOnlyReadWhileHoldingLock.metadataOrNull()
          ?: run {
            Log.d(TAG, "Trying to update metadata on worker without metadata")
            return
          }

      metadata.update(taskIdentity, newMetadata)
    }

    updateListeners()
  }

  private fun handleFailure(
    context: ContextT,
    error: OrchestrationError,
    metadata: WorkerMetadata,
  ) = stateLock { stateOnlyReadWhileHoldingLock = State.Failed(context, error, metadata) }

  /**
   * Execute an **orchestrated** task.
   *
   * This must only be called when the [state] is [State.Available]. It will result in the state
   * becoming [State.ExecutingTask]. See the class-level documentation for details on how the state
   * will change from there.
   */
  fun executeOrchestratedTask(context: ContextT, task: PendingContract.Task<*>) {
    Log.d(TAG, "$id executeOrchestratedTask($context, $task)")
    stateLock {
      Log.d(TAG, "$id-inLock executeOrchestratedTask($context, $task)")
      if (stateOnlyReadWhileHoldingLock !is State.Available) {
        error("Cannot executeOrchestratedTask when the worker is not Available")
      }

      if (cleaningUpContexts.contains(context)) {
        stateOnlyReadWhileHoldingLock = State.CleaningUp(context, task)
        return
      }

      executeNonCleanupOrchestratedTask(context, WorkerMetadata(), task)
    }
  }

  private fun executeNonCleanupOrchestratedTask(
    context: ContextT,
    metadata: WorkerMetadata,
    task: PendingContract.Task<*>,
  ) {
    check(lock.isHeldByCurrentThread)
    tryRunTaskSynchronously(metadata, task)?.let { result ->
      Log.d(TAG, "Executed task synchronously. Task=$task Result=$result")
      when (result) {
        is OrchestratedResult.Result<ResultT> -> {
          Log.d(TAG, "Task execution succeeded synchronously result=${result.result}")
          stateOnlyReadWhileHoldingLock = State.Succeeded(context, result.result, metadata)
          return
        }
        is OrchestratedResult.StartActivity -> {
          startActivitySkipAvailableCheck(
            context,
            ActivityLaunch(result.activity, isForResult = false),
            state.metadataOrNewMetadata(),
            initNodeResolver(),
          )
          return
        }
        else -> {
          Log.w(TAG, "Executed task synchronously with unhandled result. Task=$task Result=$result")
        }
      }
    }

    val executingState =
      State.ExecutingTask(context, metadata, initNodeResolver(), task.asNodeRef())
    stateOnlyReadWhileHoldingLock = executingState
    executingState.nodeResolver.start(StackSession(context, onFailure = null), task.erase())
  }

  /**
   * Tries to run [task] synchronously. Updates [metadata] if applicable.
   *
   * Returns the result if it was run synchronously. Returns `null` otherwise.
   */
  private fun tryRunTaskSynchronously(
    metadata: WorkerMetadata,
    task: PendingContract.Task<*>,
  ): OrchestratedResult<ResultT>? {
    check(lock.isHeldByCurrentThread)
    val token = onboardingTaskManager.runTaskSynchronous(task, Unit) ?: return null

    onboardingTaskManager
      .getTaskMetadataSynchronous(token)
      ?.takeIf { !it.isEmpty }
      ?.let { taskMetadata -> metadata.update(token.taskDefinitionIdentity, taskMetadata) }

    val state =
      onboardingTaskManager
        .getTaskStateSynchronous(token)
        ?.resolve(OrchestratedResult.deserializer(resultDeserializer))
        as? OnboardingTaskState.Completed<OrchestratedResult<ResultT>> ?: return null
    return state.result
  }

  override fun onStackState(
    orchestratedNodeResolver: OrchestratedNodeResolver<StackSession<ContextT>, ResultT>,
    state: OrchestratedNodeResolverState<StackSession<ContextT>, ResultT>,
  ) = stateLock {
    Log.d(TAG, "onStackState($state)")

    // We emit an update when stack state changes to communicate progress - ensuring that the
    // orchestrator doesn't give up
    shouldForceUpdate = true

    if (cleaningUpContexts.remove(state.session.context) != null) {
      val currentState = this.stateOnlyReadWhileHoldingLock
      // Now we can start running the new instance
      if (currentState is State.CleaningUp<ContextT, *>) {
        executeNonCleanupOrchestratedTask(currentState.context, WorkerMetadata(), currentState.task)
      }
      return
    }

    val currentState = this.stateOnlyReadWhileHoldingLock
    val processingContext = state.session.context
    val isRelevant =
      when (currentState) {
        is State.ExecutingTask -> currentState.context == processingContext
        is State.WaitingForActivityResult -> currentState.context == processingContext
        is State.WaitingForActivityLaunch -> currentState.context == processingContext
        // If we are Available or Succeeded/Failed, we shouldn't accept new stack updates
        else -> false
      }
    if (!isRelevant) {
      Log.w(TAG, "Ignoring stale stack update for $processingContext while state is $currentState")
      return
    }

    when (state) {
      is OrchestratedNodeResolverState.FinishedWithResult -> {
        this.stateOnlyReadWhileHoldingLock =
          State.Succeeded(state.session.context, state.result, currentState.metadataOrNewMetadata())
      }
      is OrchestratedNodeResolverState.FinishedWithActivity -> {
        startActivitySkipAvailableCheck(
          state.session.context,
          ActivityLaunch(state.target, isForResult = false),
          currentState.metadataOrNewMetadata(),
          orchestratedNodeResolver,
        )
      }
      is OrchestratedNodeResolverState.WaitingForActivityResult -> {
        currentTaskEstimatedDuration = state.estimatedRuntime

        startActivitySkipAvailableCheck(
          state.session.context,
          ActivityLaunch(state.target, isForResult = true, requestCode = state.requestCode),
          currentState.metadataOrNewMetadata(),
          orchestratedNodeResolver,
        )
      }
      is OrchestratedNodeResolverState.WaitingForTaskResult -> {
        currentTaskEstimatedDuration = state.estimatedRuntime

        val nodeResolver =
          when (val currentState = this.stateOnlyReadWhileHoldingLock) {
            is State.ExecutingTask<ContextT, ResultT> -> {
              currentState.nodeResolver
            }

            is State.WaitingForActivityResult<ContextT, ResultT> -> {
              currentState.nodeResolver
            }

            else -> {
              Log.wtf(
                TAG,
                "Requested task start when not currently executing task or waiting for activity result ($currentState)",
              )
              null
            }
          }

        if (nodeResolver != null) {
          onTaskRequest(
            context = state.session.context,
            requestCode = state.requestCode,
            task = state.target,
            propagateFailures = state.propagateFailures,
            metadata = currentState.metadataOrNewMetadata(),
            orchestratedNodeResolver = nodeResolver,
          )
        }
      }
    }
  }

  @CanIgnoreReturnValue
  private fun checkCanResumeAfterCleanup(context: ContextT): Boolean {
    check(lock.isHeldByCurrentThread)
    if (cleaningUpContexts.remove(context) != null) {
      // Now we can start running the new instance
      val currentState = this@OrchestratorWorker.stateOnlyReadWhileHoldingLock
      if (currentState is State.CleaningUp<ContextT, *> && currentState.context == context) {
        executeNonCleanupOrchestratedTask(currentState.context, WorkerMetadata(), currentState.task)
      }
      return true
    }
    return false
  }

  /** Process task request and invoke [orchestratedNodeResolver] with the produced result. */
  private fun onTaskRequest(
    context: ContextT,
    requestCode: Int,
    task: PendingContract.ErasedTask,
    propagateFailures: Boolean = false,
    metadata: WorkerMetadata,
    orchestratedNodeResolver: OrchestratedNodeResolver<StackSession<ContextT>, ResultT>,
  ) {
    stateLock {
      Log.d(TAG, "onTaskRequest($requestCode,${task.identity()})")
      stateOnlyReadWhileHoldingLock =
        State.ExecutingTask(context, metadata, orchestratedNodeResolver, task.asNodeRef())
      scope.launch(dispatcher) {
        try {
          executeTaskForState(context, task) { state ->
            val shouldReturn = stateLock {
              if (checkCanResumeAfterCleanup(context)) {
                true
              } else {
                when (state) {
                  is OnboardingTaskState.Failure<PersistableBundle> -> {
                    if (propagateFailures) {
                      Log.e(
                        TAG,
                        "Propagating task execution failure result back to parent from task=${task.identity()} state=$state",
                      )
                      val result = state.result ?: PersistableBundle()
                      orchestratedNodeResolver.onResult(requestCode, result, failure = true)
                    } else {
                      Log.e(
                        TAG,
                        "Got task execution failure result task=${task.identity()} state=$state",
                      )

                      handleFailure(
                        context = context,
                        OrchestrationError.TaskExecutionError(state.errorMessage, state.result),
                        this@OrchestratorWorker.state.metadataOrNewMetadata(),
                      )
                    }
                  }
                  is OnboardingTaskState.Success<PersistableBundle> -> {
                    Log.v(
                      TAG,
                      "Task execution finished successfully task=${task.identity()} state=$state",
                    )
                    orchestratedNodeResolver.onResult(requestCode, state.result, failure = false)
                  }
                }
                false
              }
            }
            if (shouldReturn) return@executeTaskForState
          }
        } catch (e: Exception) {
          // We catch all exceptions so they're not eaten in the coroutine resulting in a worker
          // stuck ExecutingTask
          Log.wtf(TAG, "Error executing task", e)
          handleFailure(
            context,
            OrchestrationError.TaskExecutionError(
              NonSensitiveString("Error executing task"),
              result = null,
            ),
            this@OrchestratorWorker.state.metadataOrNewMetadata(),
          )
        }
      }
    }
  }

  private var executingTaskToken: OnboardingTaskToken<PersistableBundle>? = null

  private suspend fun executeTaskForState(
    context: ContextT,
    task: PendingContract.ErasedTask,
    onState: suspend (state: OnboardingTaskState.Completed<PersistableBundle>) -> Unit,
  ) {
    check(!lock.isHeldByCurrentThread) // We don't want to hold the lock while the task runs
    Log.d(TAG, "About to execute loading task $task")
    val taskToken = onboardingTaskManager.runTask(task, Unit)
    val shouldCancel = stateLock {
      val currentState = stateOnlyReadWhileHoldingLock

      if (currentState is State.ExecutingTask<*, *> && currentState.context == context) {
        executingTaskToken = taskToken
        false
      } else {
        Log.w(TAG, "Task started but state changed to $currentState. Interrupting token.")
        true // Cancel immediately
      }
    }

    if (shouldCancel) {
      // The launch was cancelled while spinning up - interrupt immediately
      scope.launch {
        onboardingTaskManager.interrupt(taskToken, InterruptReason.RESULT_NO_LONGER_NEEDED)
        onboardingTaskManager.waitForCompleted(taskToken)
        stateLock { checkCanResumeAfterCleanup(context) }
      }
      return
    }

    Log.d(TAG, "Got taskToken $taskToken")
    val metadataJob =
      scope.launch(dispatcher) {
        onboardingTaskManager.getTaskMetadataFlow(taskToken).collect { onboardingMetadataStore ->
          updateMetadata(taskToken.taskDefinitionIdentity, onboardingMetadataStore)
        }
      }

    val taskState = onboardingTaskManager.waitForCompleted(taskToken)
    Log.d(TAG, "Got result from task $task: $taskState")

    // Ensure all metadata emitted by the task has been processed before reporting task completion.
    // This prevents a race condition where the Orchestrator processes the result with stale
    // metadata.
    metadataJob.join()

    onState(taskState)
  }

  /**
   * Set the final result of the current execution.
   *
   * This should be used when [getPendingActivityLaunch] has returned an [ActivityLaunch] which does
   * not have a resultCode. In any other circumstances, calling this method will throw an exception.
   *
   * If [getPendingActivityLaunch] returned an [ActivityLaunch] with a resultCode, then
   * [onActivityResult] must be called instead.
   *
   * After calling this, the state will be changed to [State.Succeeded].
   *
   * @param newMetadata Any metadata which has built up while executing the activity. This will be
   *   added to the overall metadata for this worker.
   */
  fun setResult(
    context: ContextT,
    result: ResultT,
    newMetadata: Map<String, OnboardingMetadataStore>,
  ) = stateLock {
    val s = stateOnlyReadWhileHoldingLock
    if (s !is State.WaitingForActivityResult || s.launch.isForResult) {
      error("Cannot setResult when not waiting for a final result.")
    }
    val updatingMetadata = this.state.metadataOrNewMetadata()
    for (m in newMetadata) {
      updatingMetadata.update(m.key, m.value)
    }

    stateOnlyReadWhileHoldingLock = State.Succeeded(context, result, updatingMetadata)
  }

  /**
   * Pass in an Activity result from an Activity launched triggered by a previous call to
   * [getPendingActivityLaunch].
   *
   * @return If the [requestCode] does not match a request code we are waiting for, then
   *   [ActivityResultStatus.Rejected] will be returned and no state will change. Otherwise, if
   *   [ActivityResultStatus.Accepted] is returned, the state will change to [State.ExecutingTask].
   */
  fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?): ActivityResultStatus =
    stateLock {
      val currentState = stateOnlyReadWhileHoldingLock
      if (currentState !is State.WaitingForActivityResult) {
        Log.d(
          TAG,
          "Got ActivityResult(requestCode=$requestCode,resultCode=$resultCode) while state is $currentState - rejecting (currentState state is not WaitingForActivityResult)",
        )
        return ActivityResultStatus.Rejected
      }
      if (currentState.nodeResolver.isRequestCodeRelevant(requestCode)) {
        try {

          return if (
            resultCode == Activity.RESULT_CANCELED &&
              currentState.nodeComponent != "com.google.android.gms/smartdevice"
          ) {
            Log.w(
              TAG,
              "Got RESULT_CANCELLED(requestCode=$requestCode), requesting the host activity to go back",
            )
            stateOnlyReadWhileHoldingLock =
              State.WaitingForActivityLaunch(
                context = currentState.context,
                launch = currentState.launch,
                metadata = currentState.metadata,
                nodeResolver = currentState.nodeResolver,
                activityLaunchTimeoutCount = currentState.activityLaunchTimeoutCount,
              )
            ActivityResultStatus.NeedsToGoBack
          } else {
            currentState.nodeResolver.onResult(requestCode, ActivityResult(resultCode, data))
            ActivityResultStatus.Accepted(currentTaskEstimatedDuration)
          }
        } catch (e: Exception) {
          Log.e(
            TAG,
            "Failure during sub-orchestrated result resolution for requestCode=$requestCode",
            e,
          )
        }
      } else {
        Log.d(
          TAG,
          "ActivityResult rejected: requestCode=$requestCode is not relevant for $currentState",
        )
      }
      return ActivityResultStatus.Rejected
    }

  companion object {
    private const val TAG = "OrchestratorWorker"
    private val DURATION_TO_LAUNCH_ACTIVITY = java.time.Duration.ofSeconds(10)
    private const val MAX_ACTIVITY_LAUNCH_TIMEOUTS = 3
  }

  /** The status of [OrchestratorWorker.onActivityResult] call. */
  sealed interface ActivityResultStatus {
    /**
     * Result was rejected. This mostly happens due to requestCode being different from what the
     * orchestrator is expecting.
     */
    data object Rejected : ActivityResultStatus

    /**
     * Result was accepted and consumed. This implies that the worker state is updating.
     *
     * @property currentTaskEstimatedDuration The estimated duration of the worker task. Not to be
     *   confused with onboarding task runtime as the next worker task does not necessarily imply
     *   onboarding task launch. Instead, this represents the duration between the last worker state
     *   update and the next expected state update.
     */
    data class Accepted(val currentTaskEstimatedDuration: Duration?) : ActivityResultStatus

    data object NeedsToGoBack : ActivityResultStatus
  }

  fun interface UpdateListener<ResultT : Persistable, ContextT : Persistable> {
    fun update(worker: OrchestratorWorker<ResultT, ContextT>)
  }

  sealed interface State<ContextT : Persistable, ResultT : Persistable> {

    val contextOrNull: ContextT?
      @Suppress("UNCHECKED_CAST")
      get() =
        when (this) {
          is Available -> null
          is CleaningUp<*, *> -> context as ContextT
          is ExecutingTask<*, *> -> context as ContextT
          is Failed<*, *> -> context as ContextT
          is Succeeded<*, *> -> context as ContextT
          is WaitingForActivityLaunch<*, *> -> context as ContextT
          is WaitingForActivityResult<*, *> -> context as ContextT
        }

    fun metadataOrNull(): WorkerMetadata? =
      when (this) {
        is Available -> null
        is CleaningUp<*, *> -> null
        is ExecutingTask<*, *> -> metadata
        is Failed<*, *> -> metadata
        is Succeeded<*, *> -> metadata
        is WaitingForActivityLaunch<*, *> -> metadata
        is WaitingForActivityResult<*, *> -> metadata
      }

    fun metadataOrNewMetadata() = metadataOrNull() ?: WorkerMetadata()

    /**
     * State indicating that the worker is currently not busy and is ready to accept new work via
     * either [OrchestratorWorker.startActivity] or [OrchestratorWorker.executeOrchestratedTask].
     */
    class Available<ContextT : Persistable, ResultT : Persistable> : State<ContextT, ResultT> {
      override fun toString(): String = "Available"
    }

    /**
     * State indicating that the worker is waiting to launch the given activity.
     *
     * To deal with this state, you must use [OrchestratorWorker.getPendingActivityLaunch], which
     * will move the state to [WaitingForActivityResult]. If you launch without doing this then the
     * worker state will not be set correctly.
     */
    data class WaitingForActivityLaunch<ContextT : Persistable, ResultT : Persistable>(
      val context: ContextT,
      val launch: ActivityLaunch,
      val metadata: WorkerMetadata,
      val nodeResolver: OrchestratedNodeResolver<StackSession<ContextT>, ResultT>,
      val activityLaunchTimeoutCount: Int = 0,
    ) : State<ContextT, ResultT>, NodeRef by launch

    /**
     * State indicating that an activity was launched with the given context and the worker is
     * waiting for the result.
     */
    data class WaitingForActivityResult<ContextT : Persistable, ResultT : Persistable>(
      val context: ContextT,
      val launch: ActivityLaunch,
      val metadata: WorkerMetadata,
      val nodeResolver: OrchestratedNodeResolver<StackSession<ContextT>, ResultT>,
      val node: NodeRef.Stable,
      val scheduled: Instant,
      val confirmed: Boolean,
      val activityLaunchTimeoutCount: Int,
    ) : State<ContextT, ResultT>, NodeRef by node {
      val requestCode: Int? = launch.requestCode
    }

    /**
     * State indicating that the worker is currently executing a task.
     *
     * You must wait for the task to complete before further interacting with the worker.
     */
    data class ExecutingTask<ContextT : Persistable, ResultT : Persistable>(
      val context: ContextT,
      val metadata: WorkerMetadata,
      val nodeResolver: OrchestratedNodeResolver<StackSession<ContextT>, ResultT>,
      val node: NodeRef.Stable,
    ) : State<ContextT, ResultT>, NodeRef by node

    /** State indicating that the worker succeeded in its current execution. */
    data class Succeeded<ContextT : Persistable, ResultT : Persistable>(
      val context: ContextT,
      val result: ResultT,
      val metadata: WorkerMetadata,
    ) : State<ContextT, ResultT>

    /** State indicating that the worker failed in its current execution. */
    data class Failed<ContextT : Persistable, ResultT : Persistable>(
      val context: ContextT,
      val error: OrchestrationError,
      val metadata: WorkerMetadata,
    ) : State<ContextT, ResultT>

    /**
     * State indicating that we are waiting to start a task but need the previous instance to clean
     * up first.
     */
    data class CleaningUp<ContextT : Persistable, ResultT : Persistable>(
      val context: ContextT,
      val task: PendingContract.Task<*>,
    ) : State<ContextT, ResultT>
  }

  /**
   * Wrapper around all of the metadata emitted by any tasks and activities executed by a single
   * worker.
   */
  class WorkerMetadata(initialMetadatas: Map<String, OnboardingMetadataStore> = emptyMap()) :
    Persistable, StableEquality {
    private val lock = ReentrantLock()
    private val metadatas = LinkedHashMap<String, OnboardingMetadataStore>(initialMetadatas)

    override fun equals(other: Any?): Boolean {
      if (this === other) return true
      if (other !is WorkerMetadata) return false

      // To avoid deadlocks we don't hold both locks at once
      val thisMetadatas = lock.withLock { metadatas.toMap() }
      val otherMetadatas = other.lock.withLock { other.metadatas.toMap() }

      return thisMetadatas == otherMetadatas
    }

    override fun hashCode(): Int {
      return lock.withLock { metadatas.hashCode() }
    }

    override fun toPersistableBundle(): PersistableBundle = lock.withLock {
      PersistableBundle().apply {
        val keys = metadatas.keys.toTypedArray()
        putStringArray(KEY_KEYS, keys)
        val valuesBundle = PersistableBundle()
        for ((key, value) in metadatas) {
          valuesBundle.putPersistableBundle(key, value.toPersistableBundle())
        }
        putPersistableBundle(KEY_VALUES, valuesBundle)
      }
    }

    override fun toString(): String {
      return lock.withLock { "WorkerMetadata(metadatas=$metadatas)" }
    }

    /**
     * Access the metadata of the tasks and activities which have been executed by this worker. Keys
     * are task or activity identities. For insertion order use [insertionOrder].
     */
    val individualMetadata: Map<String, OnboardingMetadataStore>
      get() = lock.withLock { metadatas.toMap() }

    /** Returns the keys of [individualMetadata] in the order they were first inserted. */
    val insertionOrder: List<String>
      get() = lock.withLock { metadatas.keys.toList() }

    /** Add or update the metadata associated with a single task or activity. */
    fun update(taskIdentity: String, metadata: OnboardingMetadataStore) = lock.withLock {
      metadatas[taskIdentity] = metadata
    }

    /** Update the metadata with all passed in metadata, indexed by taskIdentity */
    fun update(metadata: Map<String, OnboardingMetadataStore>) = lock.withLock {
      for (entry in metadata.entries) {
        update(entry.key, entry.value)
      }
    }

    companion object : PersistableDeserializer<WorkerMetadata> {
      private const val KEY_KEYS = "keys"
      private const val KEY_VALUES = "values"

      override fun fromPersistableBundle(persistableBundle: PersistableBundle): WorkerMetadata {
        val keys = persistableBundle.getStringArray(KEY_KEYS) ?: emptyArray()
        val valuesBundle = persistableBundle.getPersistableBundle(KEY_VALUES) ?: PersistableBundle()
        val map = LinkedHashMap<String, OnboardingMetadataStore>()
        for (key in keys) {
          val valueBundle = valuesBundle.getPersistableBundle(key)
          if (valueBundle != null) {
            map[key] = OnboardingMetadataStore.fromPersistableBundle(valueBundle)
          }
        }
        return WorkerMetadata(map)
      }
    }
  }
}
