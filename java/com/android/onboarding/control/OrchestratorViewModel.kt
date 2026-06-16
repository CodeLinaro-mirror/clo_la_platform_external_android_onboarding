package com.android.onboarding.control

import android.app.Activity.RESULT_CANCELED
import android.app.Application
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PersistableBundle
import androidx.activity.result.ActivityResult
import androidx.annotation.VisibleForTesting
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.android.onboarding.compatibility.compatGetBoolean
import com.android.onboarding.compatibility.compatPutBoolean
import com.android.onboarding.contracts.ExternalOnboardingActivityContract
import com.android.onboarding.contracts.annotations.InternalOnboardingApi
import com.android.onboarding.contracts.annotations.InterruptReason
import com.android.onboarding.control.Orchestrator.UpdateListener
import com.android.onboarding.control.rollback.TaskRollbackMetadata
import com.android.onboarding.metadata.NonSensitiveString
import com.android.onboarding.metadata.OnboardingMetadataStore
import com.android.onboarding.nodes.NodeAware
import com.android.onboarding.nodes.NodeId
import com.android.onboarding.nodes.NodeRef
import com.android.onboarding.nodes.UNKNOWN_NODE_ID
import com.android.onboarding.nodes.UniqueNodeRef
import com.android.onboarding.pending.PendingContract
import com.android.onboarding.tasks.OnboardingTaskManager
import com.android.onboarding.tasks.OnboardingTaskState
import com.android.onboarding.tasks.OnboardingTaskToken
import com.android.onboarding.utils.StableEquality
import com.android.onboarding.utils.logging.OnboardingLog as Log
import com.android.onboarding.utils.persistable.Persistable
import com.android.onboarding.utils.persistable.PersistableBundle
import com.android.onboarding.utils.persistable.PersistableDeserializer
import com.android.onboarding.utils.persistable.PersistableIntent
import com.android.onboarding.utils.persistable.getPersistable
import com.android.onboarding.utils.persistable.getPersistableList
import com.android.onboarding.utils.persistable.putPersistable
import com.android.onboarding.utils.persistable.putPersistableList
import com.android.onboarding.utils.resources.StringResource
import com.android.onboarding.versions.OnboardingChanges
import com.android.onboarding.versions.changes.JOINED_UP_LOADING
import com.android.onboarding.versions.changes.ORCHESTRATED_VISIBILITY_CHANGE_ID
import com.android.onboarding.versions.changes.USE_ORCHESTRATOR_CHANGE_ID
import com.android.onboarding.versions.changes.UX_DVT_IMPROVEMENTS_AND_BUG_FIXES
import com.google.errorprone.annotations.CanIgnoreReturnValue
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.CoroutineContext
import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.toJavaDuration
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex

/**
 * ViewModel used to orchestrate an Onboarding flow.
 *
 * This should be subclassed, with the [orchestrator] provided and the abstract methods overridden.
 * Then the subclass can be used for an [Activity][android.app.Activity] which hosts a loading
 * screen.
 *
 * @see com.android.onboarding.control.activity.OrchestratorActivity
 */
@OptIn(InternalOnboardingApi::class)
abstract class OrchestratorViewModel<ResultT : Persistable, ContextT>(
  protected val application: Application,
  private val onboardingTaskManager: OnboardingTaskManager,
  val onboardingChanges: OnboardingChanges,
  private val state: SavedStateHandle,
  protected val dispatcher: CoroutineContext,
) : ViewModel(), NodeAware, OrchestratedNodeResolver.UpdateListener<StackSession<ContextT>, ResultT>
  where ContextT : Persistable, ContextT : StableEquality {

  protected abstract val orchestrator: Orchestrator<ResultT, ContextT>

  protected val mutableNextToast: MutableLiveData<StringResource> by lazy { MutableLiveData() }

  // Job which checks in case the orchestrator has stalled
  private var checkProgressJob: Job? = null

  val id = nextId++

  /** Must be set to true in onPause and false in onResume. */
  var activityIsPaused = false
    set(value) {
      field = value

      if (onboardingChanges.currentProcessSupportsChange(USE_ORCHESTRATOR_CHANGE_ID)) {
        if (value) {
          // Activity is paused, stop watching for stalls
          checkProgressJob?.cancel()
          checkProgressJob = null
        } else {
          // Activity is on screen (resumed), start watching for stalls
          if (checkProgressJob?.isActive != true) {
            checkProgressJob =
              viewModelScope.launch(dispatcher) {
                while (true) {
                  // The loop will stop if the activity finishes (because an error is discovered via
                  // this check)
                  delay(CHECK_PROGRESS_INTERVAL)
                  // We simulate an update every 10 seconds to kickstart progress incase we've
                  // missed a previous update
                  onOrchestratorUpdate()
                  if (!isWaitingForUserInteraction && !isWaitingForExemptedBackgroundWork) {
                    checkOrchestratorIsMakingProgress()
                  }
                }
              }
          }
        }
      } else {
        refreshNoProgressJob()
      }
    }

  private fun checkOrchestratorIsMakingProgress() {
    if (
      orchestrator.lastChangedState.isBefore(
        orchestrator.instantSource.instant().minus(ORCHESTRATOR_STALL_TIMEOUT.toJavaDuration())
      )
    ) {
      val errorMessage = "Made no progress in $ORCHESTRATOR_STALL_TIMEOUT"
      Log.e(TAG, errorMessage)
      orchestrator.recordOrchestrationError(
        OrchestrationError.OrchestratorError(NonSensitiveString("Made no progress in 120 seconds"))
      )
    }
  }

  /**
   * Must be set to true if we are waiting for some exempted background work to complete.
   *
   * This should only be used for very short periods of time, like when a task is waiting for a
   * response from a server and where it is not possible for the task to manage its own progress. A
   * better solution to avoiding stalling is for tasks to emit progress updates more frequently.
   */
  protected open val isWaitingForExemptedBackgroundWork = false

  /**
   * Must be set to true if we are waiting for some user interaction and false when we are not.
   *
   * This could be due to a button on screen for example.
   */
  var isWaitingForUserInteraction = false
    set(value) {
      field = value
      if (!onboardingChanges.currentProcessSupportsChange(USE_ORCHESTRATOR_CHANGE_ID)) {
        refreshNoProgressJob()
      }
    }

  /** [LiveData] which will emit strings which should be shown as toast messages. */
  val nextToast: LiveData<StringResource> by lazy { mutableNextToast }

  final override var nodeId: NodeId = UNKNOWN_NODE_ID

  /**
   * Returns true if there is evidence that this screen will ultimately terminate.
   *
   * E.g. a task is executing, or it is waiting for user interaction. If this returns false for an
   * extended period of time then it will be assumed that progress has stalled and the process will
   * fail.
   */
  @VisibleForTesting
  protected fun isProgressBeingMade(): Boolean {
    val orchestratorProgress =
      if (onboardingChanges.currentProcessSupportsChange(USE_ORCHESTRATOR_CHANGE_ID)) {
        true // Progress will be handled at the Orchestrator level so will be ultimately
        // removed from here
      } else {
        currentlyExecutingTaskToken.get() != null
      }
    return orchestratorProgress ||
      activityIsPaused ||
      isWaitingForUserInteraction ||
      isWaitingForExemptedBackgroundWork
  }

  /**
   * Mutex used to ensure that we don't start a new task when we're evaluating if we need to go
   * back.
   */
  private val orchestratorStateLock = Mutex()

  private val orchestratedNodeResolver by lazy {
    OrchestratedNodeResolver(
      state,
      StackSession.deserializer(orchestrator.contextDeserializer),
      OrchestratedResult.deserializer(orchestrator.resultDeserializer),
      onboardingChanges,
    )
  }

  /** Do not call this directly, instead use [postNextActivityLaunch]. */
  private val mutableNextActivityLaunch = SingleMutableLiveData<ActivityLaunch>()

  @VisibleForTesting(otherwise = VisibleForTesting.PROTECTED)
  fun postNextActivityLaunch(launch: ActivityLaunch) {
    mutableNextActivityLaunch.postValue(prepareActivityLaunchByOrchestrator(launch))
  }

  @VisibleForTesting(otherwise = VisibleForTesting.PROTECTED)
  fun postNextActivityLaunch(contract: PendingContract.Activity<*>) {
    postNextActivityLaunch(prepareNextActivityContract(contract))
  }

  /**
   * [LiveData] which will emit contracts which should be launched (without expecting a result) to
   * continue the orchestration.
   */
  val nextActivityLaunch: LiveData<ActivityLaunch> by lazy { mutableNextActivityLaunch }

  private val mutableNextActivityResultContract = SingleMutableLiveData<ActivityLaunch>()

  /**
   * [LiveData] which will emit contracts which should be launched (expecting a result) to continue
   * the orchestration. Once the result is received, [onActivityResult] should be invoked
   * propagating all the data.
   */
  val nextActivityResultContract: LiveData<ActivityLaunch> = mutableNextActivityResultContract

  private val mutableInvisibility = SingleMutableLiveData<Boolean>()

  /**
   * A [LiveData] which will emit when the UI visibility should be changed. When true is emitted the
   * UI should be hidden and when false is emitted the UI should be shown.
   */
  val invisibility: LiveData<Boolean>
    get() = mutableInvisibility

  /**
   * A proxy for [Activity.onActivityResult][android.app.Activity.onActivityResult] which clients
   * are expected to wire to the method override.
   */
  fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent? = null) {
    Log.d(TAG, "onActivityResult($requestCode,$resultCode,$data)")

    synchronized(hasLaunchedLock) { launchStatus = null }
    // Parse result to generate onboarding logs
    val result = ExternalOnboardingActivityContract.parseResult(resultCode, data)
    val parsedResultCode =
      if (requestCode == ARBITRARY_REQUEST_CODE_WHEN_WE_DO_NOT_ACTUALLY_CARE_ABOUT_THE_RESULT) {

        Log.e(
          TAG,
          "Got unexpected result with resultCode ${result.resultCode} (data=${result.data}). Pretending it returned RESULT_CANCELED",
        )
        RESULT_CANCELED
      } else {
        result.resultCode
      }

    if (handleCustomActivityResult(requestCode, resultCode, data)) {
      return
    }

    if (onboardingChanges.currentProcessSupportsChange(USE_ORCHESTRATOR_CHANGE_ID)) {
      return when (
        val status = orchestrator.onActivityResult(requestCode, parsedResultCode, data)
      ) {
        is OrchestratorWorker.ActivityResultStatus.Accepted ->
          scheduleInvisibility(null, status.currentTaskEstimatedDuration)
        is OrchestratorWorker.ActivityResultStatus.NeedsToGoBack -> goBack(isManual = false)
        is OrchestratorWorker.ActivityResultStatus.Rejected -> Unit
      }
    }

    if (
      parsedResultCode == RESULT_CANCELED &&
        !orchestratedNodeResolver.isRequestCodeRelevant(requestCode)
    ) {
      // We intercept RESULT_CANCELED as the indicator of the "back button"
      goBack(isManual = false)
      return
    }

    if (orchestratedNodeResolver.isRequestCodeRelevant(requestCode)) {
      try {
        orchestratedNodeResolver.onResult(requestCode, ActivityResult(parsedResultCode, data))
      } catch (e: Exception) {
        Log.e(
          TAG,
          "Failure during sub-orchestrated result resolution for requestCode=$requestCode",
          e,
        )
        handleFailure(null, OrchestrationError.OrchestratorError(e))
      }
    } else {
      Log.w(TAG, "Unrecognized sub-orchestrated result; requestCode=$requestCode")
      handleFailure(
        null,
        OrchestrationError.OrchestratorError(NonSensitiveString(ERROR_UNRECOGNIZED_REQUEST_CODE)),
      )
    }
    if (!onboardingChanges.currentProcessSupportsChange(ORCHESTRATED_VISIBILITY_CHANGE_ID)) {
      mutableInvisibility.postValue(false)
    }
  }

  /**
   * Allows subclasses to add custom handling for activity results. If this method returns true, no
   * further processing will be performed by the parent for this activity result.
   */
  protected open fun handleCustomActivityResult(
    requestCode: Int,
    resultCode: Int,
    data: Intent?,
  ): Boolean {
    return false
  }

  /**
   * Attaches this [ViewModel][androidx.lifecycle.ViewModel] to the [lifecycleOwner] and bootstraps
   * internal state observers.
   *
   * Expected to be called during `onCreate`.
   */
  fun attach(nodeRef: UniqueNodeRef, lifecycleOwner: LifecycleOwner) {
    val observer =
      object : LifecycleEventObserver {
        override fun onStateChanged(source: LifecycleOwner, event: Lifecycle.Event) {
          when (event) {
            Lifecycle.Event.ON_DESTROY -> {
              this@OrchestratorViewModel.nodeId = UNKNOWN_NODE_ID
              lifecycleOwner.lifecycle.removeObserver(this)
            }
            Lifecycle.Event.ON_PAUSE -> {
              activityIsPaused = true
            }
            Lifecycle.Event.ON_RESUME -> {
              activityIsPaused = false
            }
            else -> {
              // ignore
            }
          }
        }
      }
    lifecycleOwner.lifecycle.addObserver(observer)
    this.nodeId = nodeRef.nodeId
    if (!onboardingChanges.currentProcessSupportsChange(USE_ORCHESTRATOR_CHANGE_ID)) {
      orchestratedNodeResolver.registerUpdateListener(this)
    }
  }

  private var scheduledVisibilityHandler = Handler(Looper.getMainLooper())
  private var scheduledVisibilityRunnable: Runnable? = null

  private val mainHandler = Handler(Looper.getMainLooper())

  /**
   * Schedules an invisibility window if [estimatedRuntime] is sufficiently brief.
   *
   * This will instruct the UI to be made invisible for the [estimatedRuntime], after which time it
   * will be made visible again. If the [estimatedRuntime] is too long, then no invisibility will be
   * scheduled and the UI will be made visible immediately.
   */
  private fun scheduleInvisibility(ref: NodeRef?, estimatedRuntime: Duration?) {
    if (!onboardingChanges.currentProcessSupportsChange(ORCHESTRATED_VISIBILITY_CHANGE_ID)) return

    scheduledVisibilityRunnable?.let(scheduledVisibilityHandler::removeCallbacks)
    scheduledVisibilityRunnable = null
    if (
      estimatedRuntime != null &&
        estimatedRuntime > Duration.ZERO &&
        estimatedRuntime <= OrchestratedTask.CALLBACK_SHORT
    ) {
      Log.d(TAG, "Scheduling invisibility for ${ref?.identity()}:$estimatedRuntime")
      scheduledVisibilityRunnable =
        Runnable {
            Log.d(TAG, "Scheduled invisibility expired ${ref?.identity()}:$estimatedRuntime")
            mutableInvisibility.postValue(false)
          }
          .also { scheduledVisibilityHandler.postDelayed(it, estimatedRuntime.inWholeMilliseconds) }
      mutableInvisibility.postValue(true)
    } else {
      Log.d(TAG, "Not scheduling invisibility for ${ref?.identity()}:$estimatedRuntime")
      mutableInvisibility.postValue(false)
    }
  }

  override fun onStackState(
    orchestratedNodeResolver: OrchestratedNodeResolver<StackSession<ContextT>, ResultT>,
    state: OrchestratedNodeResolverState<StackSession<ContextT>, ResultT>,
  ) {
    if (Looper.myLooper() == Looper.getMainLooper()) {
      handleStackState(state)
    } else {
      mainHandler.post { handleStackState(state) }
    }
  }

  private fun handleStackState(
    state: OrchestratedNodeResolverState<StackSession<ContextT>, ResultT>
  ) {
    Log.d(TAG, "onStackState($state)")
    when (state) {
      is OrchestratedNodeResolverState.FinishedWithResult ->
        executeNext(state.session.context, state.result)
      is OrchestratedNodeResolverState.FinishedWithActivity -> postNextActivityLaunch(state.target)
      is OrchestratedNodeResolverState.WaitingForActivityResult -> {
        // This is needed to cancel previous scheduled timeouts and schedule new ones as needed.
        scheduleInvisibility(state.target, state.estimatedRuntime)
        mutableNextActivityResultContract.postValue(
          ActivityLaunch(
            requestCode = state.requestCode,
            contract = state.target,
            isForResult = true,
          )
        )
      }
      is OrchestratedNodeResolverState.WaitingForTaskResult -> {
        scheduleInvisibility(state.target, state.estimatedRuntime)
        onTaskRequest(
          context = state.session.context,
          requestCode = state.requestCode,
          task = state.target,
          onFailure = state.session.onFailure,
          propagateFailures = state.propagateFailures,
        )
      }
    }
  }

  /** Process task request and invoke [orchestratedNodeResolver] with the produced result. */
  private fun onTaskRequest(
    context: ContextT,
    requestCode: Int,
    task: PendingContract.ErasedTask,
    onFailure: PendingContract.ErasedActivity?,
    propagateFailures: Boolean = false,
  ) {
    Log.d(TAG, "onTaskRequest($requestCode,${task.identity()},${onFailure?.identity()})")
    viewModelScope.launch(dispatcher) {
      executeTaskForState(context, task, onFailure) { state ->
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
              Log.e(TAG, "Got task execution failure result task=${task.identity()} state=$state")
              handleFailure(
                context = context,
                OrchestrationError.TaskExecutionError(state.errorMessage, state.result),
              )
            }
          }
          is OnboardingTaskState.Success<PersistableBundle> -> {
            Log.v(TAG, "Task execution finished successfully task=${task.identity()} state=$state")

            val result =
              checkNotNull(state.result) { "Task ${task.identity()} produced null result" }
            orchestratedNodeResolver.onResult(requestCode, result, failure = false)
          }
        }
      }
    }
  }

  fun startCollectingFromOrchestratorFlows() {
    orchestrator.registerUpdateListener(this::onOrchestratorUpdate)
    viewModelScope.launch {
      orchestrator.metadataUpdates.collect { metadata ->
        Log.d(TAG, "Received metadataUpdate from orchestrator: $metadata")
        // For now we just pull each individual metadata from the object to keep compatibility
        // with the existing code. In future we should update this so it binds the UI directly
        // to AllMetadata object.
        for (worker in metadata.allWorkers()) {
          for (m in worker.individualMetadata.entries) {
            this@OrchestratorViewModel.postMetadata(
              AssociatedOnboardingMetadataStore(m.key, m.value)
            )
          }
        }
      }
    }
  }

  protected val mutableShouldGoBack: MutableLiveData<Boolean> by lazy { MutableLiveData() }

  /** When this emits true, the activity should finish. */
  val shouldGoBack: LiveData<Boolean> by lazy { mutableShouldGoBack }

  /** See [orchestratorState]. */
  private enum class OrchestratorState {
    WAITING_FOR_TASK,
    EXECUTING_TASK,
    GOING_BACK,
  }

  /**
   * A state machine for orchestration.
   *
   * The orchestrator will begin [OrchestratorState.WAITING_FOR_TASK] and when a task is executing
   * will be [OrchestratorState.EXECUTING_TASK].
   */
  private var orchestratorState = AtomicReference(OrchestratorState.WAITING_FOR_TASK)

  /**
   * Post an updated metadata and allow subclasses to interact with it.
   *
   * This should be used instead of the mutable live data directly as it guarantees every value can
   * be responded to.
   */
  @VisibleForTesting(otherwise = VisibleForTesting.PROTECTED)
  @Deprecated("Post via the orchestrator")
  fun postMetadata(metadata: AssociatedOnboardingMetadataStore) {
    onNewMetadata(metadata)
  }

  /** Must be true if at least one task has been executed by this orchestrator. */
  private var hasExecutedAtLeastOneTask = false

  /**
   * Execute an **orchestrated** task and then using the result, continue executing the Onboarding
   * flow.
   *
   * If the orchestrator is already executing a task, this call will fail in the same way as task
   * execution failure.
   *
   * @param onFailure An activity to be launched if the task failed. This allows us to fallback to
   *   old behavior during the rollout. Ultimately this will be removed once we are confident in the
   *   stability of our solution
   */
  fun executeOrchestratedTask(
    context: ContextT,
    task: PendingContract.Task<*>,
    onFailure: PendingContract.Activity<*>? = null,
  ) {
    if (onboardingChanges.currentProcessSupportsChange(USE_ORCHESTRATOR_CHANGE_ID)) {
      error("Direct launches from viewmodel no longer supported")
    }
    Log.d(TAG, "executeTask() is called for $task")
    Log.d(
      TAG,
      "Current process supports JOINED_UP_LOADING = ${onboardingChanges.currentProcessSupportsChange(JOINED_UP_LOADING)}",
    )
    if (onboardingChanges.currentProcessSupportsChange(UX_DVT_IMPROVEMENTS_AND_BUG_FIXES)) {
      // When we try to execute any task we clear any previous metadata emitted by that task and
      // tasks "in the future" of that task (according to the history). This means that on a
      // second run through the orchestrator we won't accidentally see stale data
      if (!hasExecutedAtLeastOneTask) {
        hasExecutedAtLeastOneTask = true
        // We only do this for the first task, as we can assume that as long as we haven't left
        // the orchestrator - nothing is stale.
        clearMetadataEqualToOrNewerThanTask(task.identity())
      }

      // We emit an empty metadata so that it can be recorded for the purposes of making
      // clearMetadataEqualToOrNewerThanTask work correctly
      onNewMetadata(AssociatedOnboardingMetadataStore(task.identity(), OnboardingMetadataStore()))
    }

    if (orchestratedNodeResolver.started) {
      Log.e(TAG, "Orchestrator is already executing a task and cannot execute new task $task.")
      handleFailure(
        context,
        OrchestrationError.OrchestratorError(
          NonSensitiveString("Attempted to execute a task when we are already executing one")
        ),
      )
    } else {
      orchestratedNodeResolver.start(StackSession(context, onFailure?.erase()), task.erase())
    }
  }

  /**
   * A queue of rollback information.
   *
   * When rolling back, start at the end and pop until this is empty or a UI must be shown.
   */
  private val rollbackQueue =
    mutableListOf<AssociatedRollbackMetadata>().apply {
      addAll(
        state
          .get<PersistableBundle>(KEY_ROLLBACK_QUEUE)
          ?.getPersistableList(KEY_ROLLBACK_QUEUE, AssociatedRollbackMetadata)
          ?.filterNotNull() ?: listOf()
      )
    }

  /**
   * Tracks the task token of the currently executing task.
   *
   * Do not set this directly, instead use [setCurrentlyExecutingTaskToken].
   */
  private val currentlyExecutingTaskToken =
    AtomicReference<OnboardingTaskToken<PersistableBundle>?>(null)

  private var timeoutNoProgressJob: AtomicReference<Job?> =
    AtomicReference(initialiseNoProgressJob())

  private fun initialiseNoProgressJob(): Job? {
    if (onboardingChanges.currentProcessSupportsChange(USE_ORCHESTRATOR_CHANGE_ID)) {
      return null
    }

    return viewModelScope.async(dispatcher) {
      delay(30.seconds)
      if (!isProgressBeingMade()) {
        Log.e(TAG, "Made no progress in 30 seconds, failing")
        handleFailure(
          context = null,
          OrchestrationError.OrchestratorError(NonSensitiveString("Made no progress in 30 seconds")),
        )
      }
    }
  }

  private fun refreshNoProgressJob() {
    if (isProgressBeingMade()) {
      timeoutNoProgressJob.getAndUpdate { job ->
        run {
          job?.cancel()
          null
        }
      }
    } else {
      timeoutNoProgressJob.getAndUpdate { job ->
        run {
          if (job == null || job.isCompleted || job.isCancelled) {
            initialiseNoProgressJob()
          } else {
            job
          }
        }
      }
    }
  }

  private fun setCurrentlyExecutingTaskToken(newValue: OnboardingTaskToken<PersistableBundle>?) {
    currentlyExecutingTaskToken.set(newValue)
    refreshNoProgressJob()
  }

  private fun beginExecutingTaskIfNotAlreadyExecuting(currentState: OrchestratorState) =
    if (currentState == OrchestratorState.WAITING_FOR_TASK) {
      OrchestratorState.EXECUTING_TASK
    } else currentState

  private fun startWaitingIfExecuting(currentState: OrchestratorState) =
    if (currentState == OrchestratorState.EXECUTING_TASK) {
      OrchestratorState.WAITING_FOR_TASK
    } else currentState

  /**
   * Execute a [task] and invoke [onState] if the task state is received successfully. Otherwise
   * invokes [handleFailure] with [onFailure].
   */
  private suspend fun executeTaskForState(
    context: ContextT,
    task: PendingContract.ErasedTask,
    onFailure: PendingContract.ErasedActivity?,
    onState: suspend (state: OnboardingTaskState.Completed<PersistableBundle>) -> Unit,
  ) {
    try {
      orchestratorStateLock.lock()
      Log.d(
        TAG,
        "beginExecutingTaskIfNotAlreadyExecuting orchestratorState.getAndUpdate ${orchestratorState.get()}",
      )

      if (
        orchestratorState.getAndUpdate(::beginExecutingTaskIfNotAlreadyExecuting) !=
          OrchestratorState.WAITING_FOR_TASK
      ) {
        Log.e(TAG, "Orchestrator is not waiting for task when executeTask is called for $task")
        handleFailure(
          context = context,
          OrchestrationError.OrchestratorError(
            NonSensitiveString("Attempted to execute a task when we are already executing one")
          ),
        )
        return
      }
    } finally {
      orchestratorStateLock.unlock()
    }

    Log.d(TAG, "About to execute loading task $task")
    val taskToken = onboardingTaskManager.runTask(task, Unit)

    setCurrentlyExecutingTaskToken(taskToken)
    viewModelScope.launch(dispatcher) {
      onboardingTaskManager.getTaskMetadataFlow(taskToken).collect { onboardingMetadataStore ->
        maybeStoreRollbackMetadata(taskToken, onboardingMetadataStore)
        if (onboardingChanges.currentProcessSupportsChange(UX_DVT_IMPROVEMENTS_AND_BUG_FIXES)) {
          postMetadata(
            AssociatedOnboardingMetadataStore(
              taskToken.taskDefinitionIdentity,
              onboardingMetadataStore,
            )
          )
        } else {
          postMetadata(
            AssociatedOnboardingMetadataStore(taskToken.identity(), onboardingMetadataStore)
          )
        }
      }
    }

    val state = onboardingTaskManager.waitForCompleted(taskToken)
    Log.d(TAG, "Got result from task $task: $state")
    // We assume here that nothing else is going to change the state while we are executing
    setCurrentlyExecutingTaskToken(null)
    Log.d(TAG, "startWaitingIfExecuting orchestratorState.updateAndGet ${orchestratorState.get()}")
    orchestratorState.updateAndGet(::startWaitingIfExecuting)

    onState(state)
  }

  private suspend fun maybeStoreRollbackMetadata(
    taskToken: OnboardingTaskToken<PersistableBundle>,
    onboardingMetadataStore: OnboardingMetadataStore,
  ) {
    try {
      orchestratorStateLock.lock()
      val rollbackMetadata = onboardingMetadataStore[TaskRollbackMetadata] ?: return
      if (orchestratorState.get() == OrchestratorState.GOING_BACK) {
        Log.d(
          TAG,
          "Not storing rollback metadata as already going back. Dropping ${rollbackMetadata.toString(application)}",
        )
        // It's okay for it to arrive when we're waiting for a task or executing
        // but if we're going back it can mess with the timing of the queues
        Log.w(TAG, "Attempting to store rollback metadata on a back action.")
        return
      }

      val previousRollbackMetadata = rollbackQueue.lastOrNull()

      if (previousRollbackMetadata?.taskIdentity == taskToken.identity()) {
        if (previousRollbackMetadata.rollbackMetadata == rollbackMetadata) {
          // No change - skip
          return
        }
        rollbackQueue.removeAt(rollbackQueue.lastIndex)
      }

      Log.d(TAG, "Recording rollbackMetadata for $taskToken - $rollbackMetadata")
      rollbackQueue.add(AssociatedRollbackMetadata(taskToken.identity(), rollbackMetadata))
      state[KEY_ROLLBACK_QUEUE] =
        PersistableBundle().apply { putPersistableList("rollbackQueue", rollbackQueue) }
    } finally {
      orchestratorStateLock.unlock()
    }
  }

  private fun handleFailure(context: ContextT?, error: OrchestrationError) {
    if (orchestratorState.get() == OrchestratorState.GOING_BACK) {
      Log.d(
        TAG,
        "handleFailure when going back. We don't quit the flow when going back as " +
          "things are being killed. We will fail again when going forwards if there is a problem.",
      )
      return
    }

    orchestrator.nextActionController.recordError(context, error)
    executeNext()
  }

  fun recordActionResult(
    context: ContextT,
    result: ResultT,
    metadata: Map<String, OnboardingMetadataStore>,
  ) {
    Log.d(TAG, "OrchestratorViewModel.recordActionResult1 $context=$result")
    orchestrator.recordActionResult(context, result, metadata)
  }

  private val updateListeners = CopyOnWriteArraySet<UpdateListener>()

  fun registerUpdateListener(updateListener: UpdateListener) {
    Log.d(TAG, "OrchestratorViewModel.registerUpdateListener $updateListener")
    updateListeners.add(updateListener)
  }

  fun removeUpdateListener(updateListener: UpdateListener) {
    Log.d(TAG, "OrchestratorViewModel.removeUpdateListener $updateListener")
    updateListeners.remove(updateListener)
  }

  private fun onOrchestratorUpdate() {
    Log.d(TAG, "OrchestratorViewModel.onOrchestratorUpdate")
    updateListeners.forEach { it.update() }
  }

  /**
   * True if this viewmodel has launched an activity.
   *
   * This will be set back to false when a result is received from the activity.
   */
  private var launchStatus: LaunchStatus?
    get() =
      state.get<PersistableBundle>(KEY_HAS_LAUNCHED)?.let { LaunchStatus.fromPersistableBundle(it) }
    set(value) {
      state[KEY_HAS_LAUNCHED] = value?.toPersistableBundle()
    }

  private val hasLaunchedLock = Object()

  /** True if this viewmodel has launched an activity and the result has not yet been received. */
  fun checkHasLaunched(): Boolean {
    val status = launchStatus ?: return false
    if (status.confirmed) {
      return true
    }
    val timeSinceLaunch = orchestrator.instantSource.instant().toEpochMilli() - status.time
    return timeSinceLaunch < 10_000
  }

  fun getPendingActivityLaunch(): ActivityLaunch? {
    if (checkHasLaunched()) {
      return null
    }
    synchronized(hasLaunchedLock) {
      if (checkHasLaunched()) {
        return null
      }

      val launch = orchestrator.getPendingActivityLaunch() ?: return null

      launchStatus =
        LaunchStatus(time = orchestrator.instantSource.instant().toEpochMilli(), confirmed = false)
      return prepareActivityLaunchByOrchestrator(ActivityLaunch(launch, shouldFinish = true))
    }
  }

  fun peekPendingActivityLaunch(): ActivityLaunch? {
    if (checkHasLaunched()) {
      return null
    }
    synchronized(hasLaunchedLock) {
      if (checkHasLaunched()) {
        return null
      }
      return orchestrator.peekPendingActivityLaunch()?.let {
        prepareActivityLaunchByOrchestrator(ActivityLaunch(it, shouldFinish = true))
      }
    }
  }

  /** See [Orchestrator.confirmActivityLaunch] */
  fun confirmActivityLaunch(requestCode: Int) {
    Log.d(TAG, "OrchestratorViewModel.confirmActivityLaunch $requestCode")
    orchestrator.confirmActivityLaunch(requestCode)
    synchronized(hasLaunchedLock) {
      val current = launchStatus
      if (current != null) {
        launchStatus = current.copy(confirmed = true)
      }
    }
  }

  /**
   * Triggers the calculation of the next action.
   *
   * If the orchestrator is already busy then this will do nothing.
   *
   * If there is a foreground next action, then it will be returned immediately. All results will
   * also be communicated via the relevant livedata so this return value should usually be ignored.
   */

  @CanIgnoreReturnValue
  @Deprecated("use recordActionResult and getNextActivityLaunch instead")
  open fun executeNext(context: ContextT, result: ResultT): ActivityLaunch? {
    if (onboardingChanges.currentProcessSupportsChange(USE_ORCHESTRATOR_CHANGE_ID)) {
      error("OrchestratorViewModel.executeNext cannot be called when using the Orchestrator")
    }

    Log.d(TAG, "Recording $context=$result in nextActionController")
    Log.d(
      TAG,
      "Current process supports JOINED_UP_LOADING = ${onboardingChanges.currentProcessSupportsChange(JOINED_UP_LOADING)}",
    )
    orchestrator.nextActionController.recordActionResult(context, result)

    return executeNext()?.let { ActivityLaunch(contract = it, isForResult = false) }
  }

  @CanIgnoreReturnValue
  private fun executeNext(): PendingContract.Activity<*>? {
    val preNextAction = orchestrator.nextActionController.nextAction(0)
    Log.d(TAG, "preNextAction is $preNextAction")
    val nextAction = onNextActionDetermined(preNextAction)
    Log.d(TAG, "nextAction is $nextAction")

    return if (nextAction == null) {
      onNoNextAction()
    } else {
      onNextAction(nextAction)
    }
  }

  open fun onNextActionDetermined(
    nextAction: NextAction.Local<ContextT>?
  ): NextAction.Local<ContextT>? {
    return nextAction
  }

  /**
   * Initiate going back.
   *
   * @param isManual True if the user pressed the back button on the orchestrator activity (rather
   *   than this being the result of another activity pushing back)
   */
  fun goBack(isManual: Boolean) {
    Log.d(TAG, "goBack called with isManual=$isManual")
    if (onboardingChanges.currentProcessSupportsChange(USE_ORCHESTRATOR_CHANGE_ID)) {
      orchestratorState.set(OrchestratorState.GOING_BACK)
      mutableShouldGoBack.postValue(true)
      return
    }

    if (isManual) {
      // We don't allow the user to keep tapping back - but if they go to another screen then back
      // again we can go again
      if (orchestratorState.get() == OrchestratorState.GOING_BACK) {
        Log.d(TAG, "goBack called but already going back - ignoring")
        return
      }
    }
    viewModelScope.launch(dispatcher) { executeGoBack() }
  }

  /**
   * Returns a reason why we cannot go back, if there is a reason.
   *
   * If null is returned then we can go back.
   */
  private fun getReasonWeCannotGoBack(): StringResource? {
    // We cannot use firstOrNull here because a DisallowedRollbackStrategy with an activity needs
    // to explicitly return null immediately
    for (item in rollbackQueue.asReversed()) {
      val topStrategy = item.rollbackMetadata.topStrategy
      if (topStrategy is TaskRollbackMetadata.RollbackStrategy.DisallowedRollbackStrategy) {
        // Either we've got a blocking message, or we have an activity (if reason is null) so
        // we have an answer to "can we go back?"
        return topStrategy.reason
      }
    }

    // There's nothing left in the queue
    return null
  }

  /**
   * If possible, rolls back changes made since the last UI was visible and relaunches that previous
   * UI.
   *
   * If it is not possible to go back because work has been performed that cannot be undone, then
   * nothing will happen.
   *
   * If there is no UI to launch in the history, then true will be posted to [shouldGoBack] which
   * should result in the activity finishing.
   *
   * This should be called both when a user lands on an orchestrator activity after pressing back
   * and when a user presses 'back' while looking at an orchestrator activity.
   */
  private suspend fun executeGoBack() {
    Log.d(TAG, "executeGoBack()")
    try {
      orchestratorStateLock.lock()
      // First, check if we're actually allowed to go back - this won't account for the currently
      // running task
      val reasonWeCannotGoBack = getReasonWeCannotGoBack()

      if (reasonWeCannotGoBack != null) {
        Log.d(TAG, "Cannot go back because ${reasonWeCannotGoBack.get(application)}")
        mutableNextToast.postValue(reasonWeCannotGoBack)
        return
      }
      Log.d(TAG, "orchestratorState.getAndSet GOING_BACK ${orchestratorState.get()}")
      orchestratorState.getAndSet(OrchestratorState.GOING_BACK)
    } finally {
      orchestratorStateLock.unlock()
    }
    // Then we instruct the current task to finish quickly if it is still running
    currentlyExecutingTaskToken.get()?.let {
      Log.d(TAG, "Interrupting $it with USER_CANCELLED")
      onboardingTaskManager.interrupt(it, InterruptReason.USER_CANCELLED)
    }
    // We don't wait for the interrupted task to complete - we assume it'll do it quickly.
    while (rollbackQueue.isNotEmpty()) {
      val nextRollback = rollbackQueue.removeAt(rollbackQueue.lastIndex)
      Log.d(TAG, "Parsing rollback $nextRollback")

      when (val topStrategy = nextRollback.rollbackMetadata.topStrategy) {
        is TaskRollbackMetadata.RollbackStrategy.DisallowedRollbackStrategy -> {
          val activity = topStrategy.activity
          if (activity != null) {
            Log.d(TAG, "Found back activity to show ${topStrategy.activity}")
            // If we're showing a UI - as long as that UI does not finish then it'll remain in the
            // stack and can continue to block going back


            // ErasedActivity
            //  works - we should replace this at some point with a proper API
            val nextLaunch = prepareNextActivityContract(checkNotNull(activity))
            val persistableIntent =
              PersistableIntent.fromPersistableBundle(nextLaunch.contract.toPersistableBundle())
            persistableIntent.extras.compatPutBoolean(EXTRA_IS_GOING_BACK, true)

            postNextActivityLaunch(
              nextLaunch.copy(
                activityLaunch =
                  nextLaunch.activityLaunch.copy(
                    PendingContract.ErasedActivity.fromPersistableBundle(
                      persistableIntent.toPersistableBundle()
                    )
                  ),
                direction = ActivityLaunch.TransitionDirection.BACKWARDS,
              )
            )
            if (
              !onboardingChanges.currentProcessSupportsChange(UX_DVT_IMPROVEMENTS_AND_BUG_FIXES)
            ) {
              clearMetadataEqualToOrNewerThanTask(nextRollback.taskIdentity)
            }
          } else {
            Log.wtf(
              TAG,
              "Error - we shouldn't be able to rollback with a DisallowedRollbackStrategy with a reason",
            )
            // This should have been blocked by the above check
            // In this case we'll just finish the activity and hope for the best...
            mutableShouldGoBack.postValue(true)
          }
          return
        }
        else -> {
          Log.d(TAG, "Skipping rollback strategy $topStrategy")
          // Nothing to do if we don't have a valid rollback strategy
        }
      }
    }

    // If there's nothing left to do - the activity should itself go back
    Log.d(TAG, "Nothing remaining in back stack - going back in activity")
    if (!onboardingChanges.currentProcessSupportsChange(UX_DVT_IMPROVEMENTS_AND_BUG_FIXES)) {
      // We need to clear all metadata before going back
      clearMetadataEqualToOrNewerThanTask(null)
    }
    mutableShouldGoBack.postValue(true)
  }

  /**
   * Is ViewModel waiting to go back.
   *
   * When true, no further launches should be initiated.
   */
  fun isStateGoingBack() =
    orchestratorState.get() == OrchestratorState.GOING_BACK || mutableShouldGoBack.value == true

  /**
   * Called when the nextActionController returns a [NextAction].
   *
   * It either launches a background task if a backgroundAction exists, otherwise launches the
   * activity from the foregroundAction.
   *
   * If there is a foreground next action, then it will be returned immediately. All results will
   * also be communicated via the relevant livedata so this return value should usually be ignored.
   */
  @CanIgnoreReturnValue

  protected open fun onNextAction(
    nextAction: NextAction.Local<ContextT>
  ): PendingContract.Activity<*>? {

    return if (nextAction.backgroundAction != null) {
      executeOrchestratedTask(
        nextAction.context,
        nextAction.backgroundAction,
        nextAction.foregroundAction,
      )
      null
    } else if (nextAction.foregroundAction != null) {
      Log.d(
        TAG,
        "No background action, posting next activity contract ${nextAction.foregroundAction}",
      )
      postNextActivityLaunch(checkNotNull(nextAction.foregroundAction))
      nextAction.foregroundAction
    } else {
      Log.wtf(TAG, "No background nor foreground nextAction")
      null
    }
  }

  /** Create a [ActivityLaunch] taking into account the current state of the back-stack. */
  private fun prepareNextActivityContract(contract: PendingContract.Activity<*>): ActivityLaunch {
    if (!onboardingChanges.currentProcessSupportsChange(UX_DVT_IMPROVEMENTS_AND_BUG_FIXES)) {
      return ActivityLaunch(contract = contract, isForResult = false, shouldFinish = false)
    }

    // Right now we only support Disallowed - unknown and donothing we can ignore
    // This code will need to be changed if we later support proper rollback
    val rollbackBehaviours =
      rollbackQueue
        .reversed()
        .map { it.rollbackMetadata }
        .filter {
          it.topStrategy is TaskRollbackMetadata.RollbackStrategy.DisallowedRollbackStrategy
        }

    if (rollbackBehaviours.isEmpty()) {
      // There is no rollback to deal with - we can just finish
      return ActivityLaunch(contract = contract, isForResult = false, shouldFinish = true)
    }

    return ActivityLaunch(contract = contract, isForResult = false, shouldFinish = false)
  }

  /** Modify the launch to add special extras/etc. which are needed for orchestration. */
  private fun prepareActivityLaunchByOrchestrator(launch: ActivityLaunch): ActivityLaunch {
    if (Build.VERSION.SDK_INT < 22) {
      return launch
    }

    if (!onboardingChanges.currentProcessSupportsChange(UX_DVT_IMPROVEMENTS_AND_BUG_FIXES)) {
      return launch
    }


    //  works - we should replace this at some point with a proper API
    val persistableIntent =
      PersistableIntent.fromPersistableBundle(launch.contract.toPersistableBundle())
    persistableIntent.extras.compatPutBoolean(EXTRA_LAUNCHED_BY_ORCHESTRATOR, true)
    val activity =
      PendingContract.ErasedActivity.fromPersistableBundle(persistableIntent.toPersistableBundle())

    return launch.copy(activityLaunch = launch.activityLaunch.copy(contract = activity))
  }

  open fun onNewMetadata(associatedOnboardingMetadataStore: AssociatedOnboardingMetadataStore) {}

  /**
   * Called when the nextActionController returns null for the nextAction.
   *
   * If a foreground action should occur, then it should be returned (as well as being posted to
   * relevant livedata, etc)
   */
  protected abstract fun onNoNextAction(): PendingContract.Activity<*>?

  /**
   * Clears stored metadata for the given task and for newer tasks. If no task identity is provided,
   * then all metadata will be cleared.
   */
  protected abstract fun clearMetadataEqualToOrNewerThanTask(taskIdentity: String?)

  /**
   * A container around the data needed to launch an activity from an orchestrator.
   *
   * [isForResult] determines if this launch expects a result.
   */
  data class ActivityLaunch(
    val activityLaunch: com.android.onboarding.control.ActivityLaunch,
    val shouldFinish: Boolean = false,
    val direction: TransitionDirection = TransitionDirection.FORWARDS,
  ) : Persistable, StableEquality {
    constructor(
      contract: PendingContract.Activity<*>,
      shouldFinish: Boolean = false,
      direction: TransitionDirection = TransitionDirection.FORWARDS,
      isForResult: Boolean,
      requestCode: Int = Random.nextInt(),
    ) : this(
      com.android.onboarding.control.ActivityLaunch(contract, isForResult, requestCode),
      shouldFinish,
      direction,
    )

    override fun toPersistableBundle() = PersistableBundle {
      putPersistable(KEY_ACTIVITY_LAUNCH, activityLaunch)
      compatPutBoolean(KEY_SHOULD_FINISH, shouldFinish)
      putPersistable(KEY_DIRECTION, direction)
    }

    /** The contract for the activity to be launched. */
    val contract
      get() = activityLaunch.contract

    /**
     * An int representing the request code for the activity to be launched.
     *
     * This is present whether or not the activity is being launched for result as it is used for
     * internal orchestration purposes.
     */
    val requestCode
      get() = activityLaunch.requestCode

    /** Whether the activity is being launched for result. */
    val isForResult
      get() = activityLaunch.isForResult

    companion object : PersistableDeserializer<ActivityLaunch> {
      private const val KEY_ACTIVITY_LAUNCH = "activity_launch"
      private const val KEY_SHOULD_FINISH = "shouldFinish"
      private const val KEY_DIRECTION = "direction"

      override fun fromPersistableBundle(persistableBundle: PersistableBundle): ActivityLaunch =
        ActivityLaunch(
          activityLaunch =
            requireNotNull(
              persistableBundle.getPersistable(
                KEY_ACTIVITY_LAUNCH,
                com.android.onboarding.control.ActivityLaunch,
              )
            ),
          shouldFinish = persistableBundle.compatGetBoolean(KEY_SHOULD_FINISH),
          direction =
            requireNotNull(persistableBundle.getPersistable(KEY_DIRECTION, TransitionDirection)),
        )
    }

    /** The direction of transition which should be used for an activity launch. */
    enum class TransitionDirection : Persistable, StableEquality {
      /** Equivalent to pressing the back button. */
      BACKWARDS,
      /** A standard transition from one activity to the next */
      FORWARDS;

      override fun toPersistableBundle() = PersistableBundle { putInt(KEY_ORDINAL, ordinal) }

      companion object : PersistableDeserializer<TransitionDirection> {

        private const val KEY_ORDINAL = "ordinal"

        override fun fromPersistableBundle(
          persistableBundle: PersistableBundle
        ): TransitionDirection = entries[persistableBundle.getInt(KEY_ORDINAL)]
      }
    }
  }

  /** A container around the data needed to track the status of an activity launch. */
  data class LaunchStatus(val time: Long, val confirmed: Boolean) : Persistable {
    override fun toPersistableBundle() =
      PersistableBundle().apply {
        putLong(KEY_TIME, time)
        compatPutBoolean(KEY_CONFIRMED, confirmed)
      }

    companion object : PersistableDeserializer<LaunchStatus> {
      private const val KEY_TIME = "time"
      private const val KEY_CONFIRMED = "confirmed"

      override fun fromPersistableBundle(persistableBundle: PersistableBundle): LaunchStatus =
        LaunchStatus(
          time = persistableBundle.getLong(KEY_TIME),
          confirmed = persistableBundle.compatGetBoolean(KEY_CONFIRMED),
        )
    }
  }

  companion object {
    private val CHECK_PROGRESS_INTERVAL = 10.seconds
    private val ORCHESTRATOR_STALL_TIMEOUT = 120.seconds

    private const val TAG = "OrchestratorViewModel"

    var nextId = 1

    /** Error message for results with unrecognized request codes. */
    protected const val ERROR_UNRECOGNIZED_REQUEST_CODE =
      "Unrecognized requestCode during onActivityResult"

    /**
     * A request code to be used for launching activities "not for result" via
     * [Activity.startActivityForResult][android.app.Activity.startActivityForResult] to make sure
     * we get [RESULT_CANCELED][android.app.Activity.startActivityForResult] responses.
     */
    @InternalOnboardingApi
    const val ARBITRARY_REQUEST_CODE_WHEN_WE_DO_NOT_ACTUALLY_CARE_ABOUT_THE_RESULT = 9999993
    private const val KEY_ROLLBACK_QUEUE = "rollbackQueue"
    private const val KEY_HAS_LAUNCHED = "has_launched"

    /**
     * Extra to be set to true when we want to launch a back transition the first time this activity
     * is launched.
     */
    // (-- LINT.IfChange --)

    @VisibleForTesting const val EXTRA_IS_GOING_BACK = "isGoingBack"


    /** Boolean key set as an intent extra when launching an intent from an orchestrator. */
    const val EXTRA_LAUNCHED_BY_ORCHESTRATOR = "com.android.onboarding.launched_by_orchestrator"
  }
}
