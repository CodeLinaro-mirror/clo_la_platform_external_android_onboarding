package com.android.onboarding.control

import android.content.Intent
import android.os.PersistableBundle
import androidx.annotation.VisibleForTesting
import com.android.onboarding.compatibility.InstantSource
import com.android.onboarding.config.OnboardingConfig
import com.android.onboarding.control.OrchestratorWorker.ActivityResultStatus
import com.android.onboarding.control.selftriggering.SelfTriggeringManager
import com.android.onboarding.metadata.OnboardingMetadataStore
import com.android.onboarding.tasks.OnboardingTaskManager
import com.android.onboarding.utils.StableEquality
import com.android.onboarding.utils.logging.OnboardingLog as Log
import com.android.onboarding.utils.persistable.Persistable
import com.android.onboarding.utils.persistable.PersistableDeserializer
import com.android.onboarding.utils.persistable.getPersistableMap
import com.android.onboarding.utils.persistable.putPersistableMap
import com.android.onboarding.versions.OnboardingChanges
import com.android.onboarding.versions.changes.MAXIMUM_CONCURRENCY
import com.android.onboarding.versions.changes.PRIMARY_CONFIG
import com.google.errorprone.annotations.CanIgnoreReturnValue
import java.time.Instant
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.locks.ReentrantLock
import kotlin.collections.set
import kotlin.concurrent.withLock
import kotlin.coroutines.CoroutineContext
import kotlin.time.Duration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch

/**
 * Class used to orchestrate an Onboarding flow.
 *
 * This should be subclassed, with the [nextActionController] provided and the abstract methods
 * overridden.
 *
 * The intention is that the Orchestrator subclass will exist in memory throughout the onboarding
 * flow, so that it can be responsible for scheduling of all foreground and background work.
 *
 * @see com.android.onboarding.control.OrchestratorViewModel
 * @see com.android.onboarding.control.activity.OrchestratorActivity
 */
abstract class Orchestrator<ResultT : Persistable, ContextT>(
  protected val selfTriggeringManager: SelfTriggeringManager,
  private val onboardingTaskManager: OnboardingTaskManager,
  private val onboardingChanges: OnboardingChanges,
  private val dispatcher: CoroutineContext,
  val resultDeserializer: PersistableDeserializer<ResultT>,
  val contextDeserializer: PersistableDeserializer<ContextT>,
  val instantSource: InstantSource,
  open val maxConcurrentWorkers: Int = DEFAULT_MAX_CONCURRENT_WORKERS,
) where ContextT : Persistable, ContextT : StableEquality {

  //  instead of OrchestratorViewModel
  abstract val nextActionController: NextActionController<ResultT, ContextT>

  open val scope = CoroutineScope(dispatcher + SupervisorJob())

  /**
   * This should not be updated from subclasses. Once we have a better solution for managing
   * dependencies from metadata this will be made private.
   */
  protected val allMetadata = AllMetadata<ContextT>()

  // Can be made private when a long-term solution for b/470292280 is discovered
  protected val lock = ReentrantLock()

  // Can be made private when a long-term solution for b/470292280 is discovered
  protected var shouldEmitUpdate = false

  private var reservedWorker: OrchestratorWorker<ResultT, ContextT>? = null
  private var reservedExpiry: Instant? = null
  private var reservedJob: Job? = null

  /** Clears any active worker reservation and cancels its expiration timer. */
  internal fun clearReservedWorker() {
    lock {
      if (reservedWorker != null) {
        Log.d(TAG, "Clearing reserved worker ${reservedWorker?.id}")
        reservedWorker = null
        reservedExpiry = null
        reservedJob?.cancel()
        reservedJob = null
      }
    }
  }

  /**
   * Temporarily reserves exclusive execution time for [worker] so that other workers do not preempt
   * UI launches while [worker] asynchronously processes an activity result.
   *
   * This prevents race conditions where fallback or lower-priority worker screens could prematurely
   * launch before [worker] has finished executing its follow-up task.
   *
   * Note: Activity results are delivered sequentially on the main thread and processed under
   * [lock], so only one worker can process a result and claim a reservation at a time.
   *
   * See b/532314925 for more details.
   */
  private fun reserveTimeForWorker(
    worker: OrchestratorWorker<ResultT, ContextT>,
    duration: Duration?,
  ) {
    check(lock.isHeldByCurrentThread)
    if (
      worker.state !is OrchestratorWorker.State.ExecutingTask<ContextT, *> &&
        worker.state !is OrchestratorWorker.State.CleaningUp<ContextT, *>
    ) {
      Log.d(
        TAG,
        "Not reserving time for worker ${worker.id} because it is not executing a task (${worker.state})",
      )
      return
    }
    val reservedTimeInMs =
      (duration?.takeIf { it > Duration.ZERO } ?: OrchestratedTask.CALLBACK_SHORT)
        .inWholeMilliseconds
    reservedWorker = worker
    reservedExpiry = instantSource.instant().plusMillis(reservedTimeInMs)
    Log.d(
      TAG,
      "Reserving time for worker ${worker.id} until $reservedExpiry ($reservedTimeInMs ms)",
    )
    reservedJob?.cancel()
    reservedJob = scope.launch {
      delay(reservedTimeInMs)
      lock {
        val worker = reservedWorker
        if (worker != null) {
          if (instantSource.instant() >= (reservedExpiry ?: Instant.MIN)) {
            Log.d(TAG, "Reserved time expired for worker ${worker.id}")
            clearReservedWorker()
            shouldEmitUpdate = true
          }
        }
      }
    }
  }

  /**
   * Returns the worker that currently has an active, unexpired time reservation, or null if no
   * worker is reserved.
   *
   * If a worker reservation exists but its time has expired, this method clears the reservation
   * before returning null.
   *
   * While a worker is reserved, only that worker is permitted to launch UIs.
   */
  fun getReservedWorker(): OrchestratorWorker<ResultT, ContextT>? {
    lock {
      val worker = reservedWorker ?: return null
      return if (instantSource.instant() >= (reservedExpiry ?: Instant.MIN)) {
        Log.d(TAG, "Reserved time expired for worker ${worker.id}")
        clearReservedWorker()
        null
      } else {
        worker
      }
    }
  }

  /** When true, all external methods are ignored and orchestration is stopped. */
  private var isShutdown = false

  /** The current onboarding config that's updated [onNextAction]. */
  private var currentOnboardingConfig: OnboardingConfig? = null

  /**
   * The [Instant] the last time an update was emitted from this Orchestrator.
   *
   * A large time between [lastChangedState] and [Instant.now] would typically be because the user
   * is sitting on a screen, and there is nothing happening in the background.
   *
   * If there is nothing in the foreground, and no progress is being made in the background, then it
   * is possible that setup will never complete.
   */
  var lastChangedState: Instant = instantSource.instant()
    private set

  /**
   * Use when we need to lock. This will automatically update listeners if the state changes during
   * the block.
   */
  // Can be made private when a long-term solution for b/470292280 is discovered
  @CanIgnoreReturnValue
  protected inline fun <T> lock(f: () -> T): T {
    val ret = lock.withLock {
      val ret = f()
      ret
    }
    // We check lock.isHeldByCurrentThread to avoid issues if there are embedded calls to stateLock
    // so only the final release updates listeners
    Log.d(TAG, "Considering update ${lock.isHeldByCurrentThread} - $shouldEmitUpdate")
    if (!lock.isHeldByCurrentThread) {
      val shouldUpdate = lock.withLock {
        val before = shouldEmitUpdate
        shouldEmitUpdate = false
        before
      }
      if (shouldUpdate) {
        updateListeners()
      }
    }

    return ret
  }

  // Lazy to allow nextActionController initialisation (also requires everything which depends on
  // worker to be lazy)
  @VisibleForTesting(VisibleForTesting.PROTECTED)
  val fixedWorkers by lazy {
    (0 until nextActionController.supportedWorkers).map { constructWorker() }
  }

  private val nextWorkerId = AtomicInteger(0)

  private fun constructWorker(): OrchestratorWorker<ResultT, ContextT> =
    OrchestratorWorker(
        nextWorkerId.getAndIncrement(),
        onboardingTaskManager,
        scope,
        onboardingChanges,
        dispatcher,
        resultDeserializer,
        contextDeserializer,
        instantSource,
      )
      .apply { registerWorkerUpdateListener(this@Orchestrator::onWorkerUpdate) }

  val dynamicWorkers = CopyOnWriteArrayList<OrchestratorWorker<ResultT, ContextT>>()

  /**
   * The number of workers actively executing tasks or waiting for activity results.
   *
   * Workers in [OrchestratorWorker.State.WaitingForActivityLaunch] are intentionally excluded from
   * this count so that pending UI launches do not block execution of other actions. This is to
   * avoid lockup when all workers are waiting for activity launches which are not permitted due to
   * the config.
   */
  val activeWorkerCount: Int
    get() = workers.count {
      it.state !is OrchestratorWorker.State.Available &&
        it.state !is OrchestratorWorker.State.WaitingForActivityLaunch
    }

  val workers: List<OrchestratorWorker<ResultT, ContextT>>
    get() =
      if (onboardingChanges.currentProcessSupportsChange(MAXIMUM_CONCURRENCY)) {
        dynamicWorkers
      } else {
        fixedWorkers
      }

  /**
   * Once we have a better solution for managing dependencies from metadata this will be made
   * private.
   */
  protected open fun updateMetadata(
    context: ContextT,
    workerMetadata: OrchestratorWorker.WorkerMetadata,
  ) {
    lastChangedState = instantSource.instant()
    allMetadata.update(context, workerMetadata)
    scope.launch { metadataUpdatesInternal.emit(allMetadata) }
  }

  private fun onWorkerUpdate(worker: OrchestratorWorker<ResultT, ContextT>) {
    lock {
      if (
        reservedWorker == worker &&
          worker.state !is OrchestratorWorker.State.ExecutingTask<*, *> &&
          worker.state !is OrchestratorWorker.State.CleaningUp<*, *> &&
          worker.state !is OrchestratorWorker.State.WaitingForActivityLaunch<*, *>
      ) {
        Log.d(
          TAG,
          "Reserved time for worker ${worker.id} fulfilled because state changed to ${worker.state}",
        )
        clearReservedWorker()
      }
      when (val state = worker.state) {
        is OrchestratorWorker.State.Succeeded -> {
          recordActionResult(state.context, state.result)
          updateMetadata(state.context, state.metadata)
        }
        is OrchestratorWorker.State.Failed -> {
          when (state.error) {
            is OrchestrationError.OrchestratorError -> {
              Log.e(TAG, "Got OrchestratorError from task ${state.context} ${state.error}")
              recordOrchestrationError(state.error)
            }
            is OrchestrationError.TaskExecutionError ->
              recordActionError(state.context, state.error)
          }
          updateMetadata(state.context, state.metadata)
        }
        is OrchestratorWorker.State.ExecutingTask<ContextT, *> ->
          updateMetadata(state.context, state.metadata)
        is OrchestratorWorker.State.WaitingForActivityLaunch<ContextT, *> -> {
          updateMetadata(state.context, state.metadata)
          if (onboardingChanges.currentProcessSupportsChange(MAXIMUM_CONCURRENCY)) {
            // As WaitingForActivityLaunch removes the worker from the active worker count, there
            // may
            // be new actions which can be executed.
            executeNextInsideLock()
          }
        }
        is OrchestratorWorker.State.WaitingForActivityResult<ContextT, *> ->
          updateMetadata(state.context, state.metadata)
        is OrchestratorWorker.State.Available -> {
          executeNextInsideLock()
        }
        is OrchestratorWorker.State.CleaningUp -> {}
      }
      shouldEmitUpdate = true
    }
  }

  // Can be made private when a long-term solution for b/470292280 is discovered
  protected fun updateListeners() {
    lastChangedState = instantSource.instant()
    Log.d(TAG, "Updating listeners: $updateListeners")
    updateListeners.forEach { it.update() }
  }

  private val updateListeners = CopyOnWriteArraySet<UpdateListener>()

  /**
   * Register an [UpdateListener] which will be called whenever the state of the Orchestrator
   * changes.
   */
  fun registerUpdateListener(updateListener: UpdateListener) {
    updateListeners.add(updateListener)
  }

  /**
   * Gets the most important activity to launch, or null if there isn't one.
   *
   * If this method returns a non-null value, it is important that the launch is executed.
   * Subsequent calls to [getPendingActivityLaunch] will not return the same value, as it is assumed
   * that the previous value has launched.
   *
   * The result of the launch must be passed into [recordActionResult] if the returned
   * [ActivityLaunch] had a null requestCode, and [onActivityResult] otherwise.
   *
   * If you want to see if there is a pending launch without launching it, use
   * [peekPendingActivityLaunch].
   */
  fun getPendingActivityLaunch(): ActivityLaunch? {
    lock {
      if (checkIsShutdown()) return null

      val topPriorityWorker = getTopPriorityWorkerWithPendingActivity()
      Log.d(TAG, "Returns (get)pending activity from worker: ${topPriorityWorker?.id}")
      return topPriorityWorker?.getPendingActivityLaunch()
    }
  }

  /**
   * Gets the most important activity to launch, or null if there isn't one.
   *
   * Unlike [getPendingActivityLaunch] this does not modify state. Callers must not launch the
   * result of this call, and must call [getPendingActivityLaunch] to get the one to launch.
   */
  fun peekPendingActivityLaunch(): ActivityLaunch? {
    lock {
      if (checkIsShutdown()) return null

      val topPriorityWorker = getTopPriorityWorkerWithPendingActivity()
      Log.d(TAG, "Returns (peek)pending activity from worker: ${topPriorityWorker?.id}")
      return topPriorityWorker?.peekPendingActivityLaunch()
    }
  }

  /**
   * Returns the worker with the top priority that has a pending activity launch.
   *
   * If a worker currently has an active time reservation (e.g. after receiving an activity result),
   * only that reserved worker is evaluated for pending activity launches until its reservation
   * expires.
   *
   * Otherwise, the priority of each worker is determined by worker 0's
   * [WorkerForegroundPriorityConfig]. If no priority is specified for a worker, it defaults to 0.
   * Workers with a priority of -1 are ignored. If multiple workers share the same highest priority,
   * the worker with the largest worker ID is chosen.
   *
   * @return The [OrchestratorWorker] with the highest priority and a pending activity launch, or
   *   null if no such worker exists.
   */
  private fun getTopPriorityWorkerWithPendingActivity(): OrchestratorWorker<ResultT, ContextT>? {
    check(lock.isHeldByCurrentThread)
    val reserved = getReservedWorker()
    val candidateWorkers =
      if (reserved != null) {
        Log.d(
          TAG,
          "Only evaluating reserved worker ${reserved.id} for pending activity launch (state: ${reserved.state}).",
        )
        listOf(reserved)
      } else {
        Log.d(
          TAG,
          "No worker reservation active. Evaluating all workers for pending activity launch.",
        )
        workers
      }

    val currentConfig =
      if (onboardingChanges.currentProcessSupportsChange(PRIMARY_CONFIG)) {
        getActiveConfig()
      } else {
        getConfigForWorker(0)
      }
    val priorityConfig = currentConfig?.workerForegroundPriorityConfig

    Log.d(
      TAG,
      "Current foreground priority config : $priorityConfig while determining top priority worker.",
    )
    val candidates = candidateWorkers.mapNotNull { worker ->
      worker.peekPendingActivityLaunch()?.let {
        val state =
          worker.state as? OrchestratorWorker.State.WaitingForActivityLaunch<ContextT, *>
            ?: return@let null

        val contextPriority =
          nextActionController.getForegroundPriority(state.context, currentConfig)
            ?: return@let null

        val priority =
          if (onboardingChanges.currentProcessSupportsChange(MAXIMUM_CONCURRENCY)) {
            contextPriority
          } else {
            val legacy = priorityConfig?.getPriority(worker.id) ?: 0
            if (legacy == -1) null else legacy
          }

        if (priority == null) {
          null
        } else {
          Pair(worker, priority)
        }
      }
    }

    val bestCandidate =
      candidates.maxWithOrNull(
        compareBy<Pair<OrchestratorWorker<ResultT, ContextT>, Int>> { it.second }
          .thenBy { it.first.id }
      )
    return bestCandidate?.first
  }

  /**
   * Confirm that the activity launch was successful.
   *
   * If this is not called before the timeout, the launch will become available again.
   */
  @CanIgnoreReturnValue
  open fun confirmActivityLaunch(requestCode: Int): Boolean {
    Log.i(TAG, "call confirmActivityLaunch in orchestrator")
    lock {
      if (checkIsShutdown()) return false
      for (worker in workers) {
        if (worker.confirmActivityLaunch(requestCode)) {
          if (reservedWorker == worker) {
            Log.d(TAG, "Clearing reserved worker ${worker.id} after activity launch confirmed")
            clearReservedWorker()
          }
          return true
        }
      }

      return false
    }
  }

  @VisibleForTesting // Used in the fake
  protected val metadataUpdatesInternal = MutableSharedFlow<AllMetadata<ContextT>>(replay = 1)

  /** A flow of all metadata emitted during this Onboarding flow. */
  val metadataUpdates: SharedFlow<AllMetadata<ContextT>> = metadataUpdatesInternal.asSharedFlow()

  /**
   * To be called with the result of any activity launches triggered by a result from a
   * [getPendingActivityLaunch] call where the launch has a [requestCode].
   *
   * If the launch does not have a [requestCode], [recordActionResult] should be called instead.
   *
   * If this method is called with a [requestCode] that is not expected by the Orchestrator, an
   * exception will be thrown.
   */
  fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?): ActivityResultStatus {
    lock {
      if (checkIsShutdown()) return ActivityResultStatus.Rejected

      Log.d(TAG, "${Thread.currentThread().id} onActivityResult($requestCode, $resultCode)")
      for (worker in workers) {
        // Pass the result to the first worker expecting it
        return when (val status = worker.onActivityResult(requestCode, resultCode, data)) {
          is ActivityResultStatus.Rejected -> continue
          is ActivityResultStatus.Accepted -> {
            if (
              onboardingChanges.currentProcessSupportsChange(MAXIMUM_CONCURRENCY) ||
                worker.id == ESIM_WORKER_ID
            ) {
              reserveTimeForWorker(worker, status.currentTaskEstimatedDuration)
            }
            status
          }
          is ActivityResultStatus.NeedsToGoBack -> status
        }
      }

      Log.wtf(TAG, "Got unexpected result with requestCode $requestCode")
      return ActivityResultStatus.Rejected
    }
  }

  /**
   * To be called with the result of any activity launches triggered by a result from a
   * [getPendingActivityLaunch] call where the launch does not have a [requestCode].
   *
   * If the launch has a [requestCode], [onActivityResult] should be called instead.
   *
   * If this method is called with a [context] that is not expected by the Orchestrator, an
   * exception will be thrown.
   */
  // This is only open due to a specific hack for b/470292280 - it should not be further extended
  // and this should be made closed once we have a better solution for people pressing 'back' when
  // on a breakout activity
  open fun recordActionResult(
    context: ContextT,
    result: ResultT,
    metadata: Map<String, OnboardingMetadataStore>,
  ) {
    lock {
      if (checkIsShutdown()) return

      Log.d(TAG, "${Thread.currentThread().id} recordActionResult($context, $result, metadata)")
      val worker = workers.firstOrNull {
        val state = it.state
        state is OrchestratorWorker.State.WaitingForActivityResult<ContextT, ResultT> &&
          !state.launch.isForResult &&
          state.context == context
      }
      if (worker == null) {
        Log.d(TAG, "Got unexpected result with context $context - we're likely going back")
        recordActionResult(context, result)
        // If we are going back, workers waiting for activity results will never receive them - so
        // we clear them
        for (worker in workers) {
          val state = worker.state
          if (state is OrchestratorWorker.State.WaitingForActivityResult<ContextT, *>) {
            worker.clearState(state.context)
          }
        }
        updateMetadata(context, OrchestratorWorker.WorkerMetadata().apply { update(metadata) })
        return
      }
      worker.setResult(context, result, metadata)
    }
  }

  private fun recordActionError(context: ContextT, error: OrchestrationError.TaskExecutionError) {
    check(lock.isHeldByCurrentThread)
    Log.d(TAG, "${Thread.currentThread().id} recordActionError($context, $error)")

    // Defensively clear any active reservation so task failures immediately unblock worker
    // evaluation.
    clearReservedWorker()

    val toClear = nextActionController.recordError(context, error)
    clearWorkersWaitingForContext(context, removeMetadata = false)
    for (t in toClear) {
      clearWorkersWaitingForContext(t)
    }

    executeNextInsideLock()
  }

  /**
   * Record an [error] which is related to the overall orchestration system rather than a specific
   * action.
   */
  fun recordOrchestrationError(error: OrchestrationError.OrchestratorError) {
    lock {
      if (checkIsShutdown()) return

      // Defensively clear any active reservation on system error so worker evaluation is not
      // blocked.
      clearReservedWorker()

      nextActionController.recordError(null, error)
      executeNextInsideLock()
    }
  }

  private fun recordActionResult(context: ContextT, result: ResultT) {
    check(lock.isHeldByCurrentThread)
    Log.d(TAG, "${Thread.currentThread().id} recordActionResult($context, $result)")

    val toClear = nextActionController.recordActionResult(context, result)
    clearWorkersWaitingForContext(context, removeMetadata = false)
    for (t in toClear) {
      clearWorkersWaitingForContext(t)
    }

    executeNextInsideLock()
  }

  private fun clearWorkersWaitingForContext(context: ContextT, removeMetadata: Boolean = true) {
    Log.d(TAG, "${Thread.currentThread().id} clearWorkersWaitingForContext($context)")
    if (removeMetadata) {
      allMetadata.remove(context)
    }
    workers.forEach { it.clearState(context) }
  }

  /**
   * Initialise this Orchestrator.
   *
   * This should be called before interacting with any other methods on the Orchestrator. It may
   * result in tasks executing or activities being made available for launch.
   */
  fun startExecution() {
    Log.i(TAG, "call startExecution in orchestrator")
    shutdown()
    lock {
      isShutdown = false

      Log.d(TAG, "${Thread.currentThread().id} startExecution()")
      executeNextInsideLock()
    }
  }

  /**
   * Stop all execution.
   *
   * After this is called, this Orchestrator will clear all workers and stop making any new calls
   */
  fun shutdown() {
    Log.i(TAG, "call shutdown in orchestrator")
    lock {
      isShutdown = true
      clearReservedWorker()

      for (worker in workers) {
        val state = worker.state
        when (state) {
          is OrchestratorWorker.State.Available<ContextT, *> -> {}
          is OrchestratorWorker.State.CleaningUp<ContextT, *> -> worker.clearState(state.context)
          is OrchestratorWorker.State.ExecutingTask<ContextT, *> -> worker.clearState(state.context)
          is OrchestratorWorker.State.Failed<ContextT, *> -> worker.clearState(state.context)
          is OrchestratorWorker.State.Succeeded<ContextT, *> -> worker.clearState(state.context)
          is OrchestratorWorker.State.WaitingForActivityLaunch<ContextT, *> ->
            worker.clearState(state.context)
          is OrchestratorWorker.State.WaitingForActivityResult<ContextT, *> ->
            worker.clearState(state.context)
        }
      }

      allMetadata.clear()
    }
  }

  /** Returns the current [OnboardingConfig] for the given [workerId], or null if not available. */
  @Deprecated("Use getActiveConfig instead.")
  fun getConfigForWorker(workerId: Int): OnboardingConfig? {
    lock {
      if (checkIsShutdown()) return null
      return workers.getOrNull(workerId)?.onboardingConfig
    }
  }

  /** Returns the currently active [OnboardingConfig]. */
  fun getActiveConfig(): OnboardingConfig? {
    if (onboardingChanges.currentProcessSupportsChange(PRIMARY_CONFIG)) {
      return lock { nextActionController.getActiveConfig() }
    }
    return currentOnboardingConfig
  }

  /**
   * Returns the current contract for a waiting screen. For example:
   * "com.package.OnboardingWaitingScreenContract". Returns null if not available.
   */
  fun getWaitingScreen(): String? =
    getActiveConfig()?.waitingScreenConfig?.contract?.substringAfter(delimiter = "contract:")

  /**
   * Evaluates all available workers to see if any new actions can be started.
   *
   * Subclasses can invoke this when external conditions change (e.g., virtual nodes being added to
   * a graph) to safely trigger a re-evaluation of the next actions.
   */
  protected fun executeNext() {
    lock {
      if (checkIsShutdown()) return@lock
      executeNextInsideLock()
    }
  }

  /**
   * This is used to prevent concurrent executions of [executeNextInsideLock].
   *
   * If we are already executingNext then we will not run it again, and will instead return quickly
   * and trust that the existing execution will process any pending work
   */
  private var isExecutingNext = false
  private var hasPendingNextExecution = false

  private fun executeNextInsideLock() {
    check(lock.isHeldByCurrentThread)
    if (checkIsShutdown()) return
    if (isExecutingNext) {
      hasPendingNextExecution = true
      return
    }
    isExecutingNext = true
    try {
      do {
        hasPendingNextExecution = false
        val callId = UUID.randomUUID().mostSignificantBits
        Log.d(TAG, "${Thread.currentThread().id} $callId executeNext()")

        if (onboardingChanges.currentProcessSupportsChange(MAXIMUM_CONCURRENCY)) {
          var nextAction =
            nextActionController.nextAction(
              workers.mapNotNull { it.state.contextOrNull }.toMutableSet()
            )

          while (nextAction != null) {
            if (nextAction.backgroundAction != null && activeWorkerCount >= maxConcurrentWorkers) {
              Log.d(
                TAG,
                "Active worker count ($activeWorkerCount) reached or exceeded maxConcurrentWorkers ($maxConcurrentWorkers). Postponing background task dispatch.",
              )
              break
            }
            val worker = getAvailableWorker()
            onNextAction(worker, nextAction)
            nextAction =
              nextActionController.nextAction(
                workers.mapNotNull { it.state.contextOrNull }.toMutableSet()
              )
          }
        } else {
          for ((index, worker) in workers.withIndex()) {
            if (worker.state !is OrchestratorWorker.State.Available) {
              Log.d(TAG, "worker $index is not available (${worker.state})")
              continue
            }
            val nextAction = nextActionController.nextAction(index)

            if (nextAction == null) {
              Log.d(TAG, "no next action for worker $index")
              continue
            }

            onNextAction(worker, nextAction)
          }
        }
        Log.d(TAG, "${Thread.currentThread().id} $callId /executeNext()")
      } while (hasPendingNextExecution)
    } finally {
      isExecutingNext = false
      hasPendingNextExecution = false
    }
  }

  private fun getAvailableWorker(): OrchestratorWorker<ResultT, ContextT> {
    for (worker in dynamicWorkers) {
      if (worker.state is OrchestratorWorker.State.Available) {
        return worker
      }
    }
    val newWorker = constructWorker()
    dynamicWorkers.add(newWorker)
    return newWorker
  }

  /**
   * Called when the [nextAction] is determined, the [worker] config is updated, before the `worker`
   * executes the `nextAction`.
   */
  open fun onNextActionDetermined(
    worker: OrchestratorWorker<ResultT, ContextT>,
    nextAction: NextAction.Local<ContextT>,
  ) {}


  open fun onNextAction(
    worker: OrchestratorWorker<ResultT, ContextT>,
    nextAction: NextAction.Local<ContextT>,
  ) {
    Log.d(TAG, "${Thread.currentThread().id} onNextAction(${worker.id}, $nextAction)")
    worker.onboardingConfig = nextAction.config
    currentOnboardingConfig = nextAction.config

    onNextActionDetermined(worker, nextAction)

    if (nextAction.backgroundAction != null) {
      worker.executeOrchestratedTask(nextAction.context, nextAction.backgroundAction)
    } else if (nextAction.foregroundAction != null) {
      worker.startActivity(
        nextAction.context,
        ActivityLaunch(nextAction.foregroundAction, isForResult = false),
      )
    } else {
      Log.wtf(TAG, "No background nor foreground nextAction")
    }
  }

  companion object {
    const val TAG = "Orchestrator"
    const val DEFAULT_MAX_CONCURRENT_WORKERS = 8
    private const val ESIM_WORKER_ID = 4
  }

  /** Interface used to listen for changes to an [Orchestrator]. */
  fun interface UpdateListener {
    /** Called whenever the state of the [Orchestrator] changes. */
    fun update()
  }

  private fun checkIsShutdown(): Boolean {
    if (isShutdown) {
      Log.e(
        TAG,
        "Attempted to execute something in Orchestrator when shutdown",
        IllegalStateException(),
      )
    }
    return isShutdown
  }

  /** Collection of all metadata seen during this Onboarding flow. */
  class AllMetadata<ContextT : Persistable>(
    initialData: Map<out ContextT, OrchestratorWorker.WorkerMetadata> = emptyMap()
  ) : Persistable, StableEquality {

    private val lock = ReentrantLock()
    private val allMetadata =
      mutableMapOf<ContextT, OrchestratorWorker.WorkerMetadata>().apply { putAll(initialData) }

    override fun toPersistableBundle(): PersistableBundle {
      return lock.withLock { PersistableBundle().apply { putPersistableMap(KEY_MAP, allMetadata) } }
    }

    override fun equals(other: Any?): Boolean {
      if (this === other) return true
      if (other !is AllMetadata<*>) return false

      val thisMap = lock.withLock { allMetadata.toMap() }
      val otherMap = other.lock.withLock { other.allMetadata.toMap() }

      return thisMap == otherMap
    }

    override fun hashCode(): Int {
      return lock.withLock { allMetadata.hashCode() }
    }

    /** Returns a set where each element is a single [OrchestratorWorker.WorkerMetadata]. */
    @Deprecated("This will be removed soon once ViewModel is refactored")
    fun allWorkers(): Set<OrchestratorWorker.WorkerMetadata> {
      return lock.withLock { allMetadata.values.toSet() }
    }

    /** Returns all metadata ordered by when it was last updated. */
    fun orderedMetadata(): List<OnboardingMetadataStore> {
      return lock.withLock {
        allMetadata.values
          .flatMap { it.individualMetadata.values }
          .sortedBy { it.lastUpdate }
          .toList()
      }
    }

    /** Returns a set of all the [ContextT]s currently in the metadata. */
    fun contexts(): Set<ContextT> {
      return lock.withLock { allMetadata.keys.toSet() }
    }

    /**
     * Returns the [OrchestratorWorker.WorkerMetadata] for the given [context], or null if not
     * found.
     */
    fun get(context: ContextT): OrchestratorWorker.WorkerMetadata? {
      return lock.withLock { allMetadata[context] }
    }

    /** Update the stored [OrchestratorWorker.WorkerMetadata] for the given [context]. */
    fun update(context: ContextT, metadata: OrchestratorWorker.WorkerMetadata) {
      lock.withLock {
        Log.d(TAG, "Updating metadata to $metadata.")
        allMetadata[context] = metadata
      }
    }

    /**
     * Remove any metadata indexed with [context].
     *
     * If there was no metadata for the [context], this is no-op.
     */
    fun remove(context: ContextT) {
      lock.withLock { allMetadata.remove(context) }
    }

    /** Remove all metadata */
    fun clear() {
      lock.withLock { allMetadata.clear() }
    }

    companion object {
      private const val KEY_MAP = "map"

      fun <ContextT : Persistable> deserializer(
        contextDeserializer: PersistableDeserializer<ContextT>
      ): PersistableDeserializer<AllMetadata<ContextT>> {
        return PersistableDeserializer<AllMetadata<ContextT>> { persistableBundle ->
          AllMetadata(
            persistableBundle.getPersistableMap(
              KEY_MAP,
              contextDeserializer,
              OrchestratorWorker.WorkerMetadata,
            ) ?: error("Missing map")
          )
        }
      }
    }
  }
}
