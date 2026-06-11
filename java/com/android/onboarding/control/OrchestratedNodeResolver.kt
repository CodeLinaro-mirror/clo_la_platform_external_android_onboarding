package com.android.onboarding.control

import android.os.PersistableBundle
import androidx.activity.result.ActivityResult
import androidx.lifecycle.SavedStateHandle
import com.android.onboarding.control.chained.ChainedContract
import com.android.onboarding.nodes.NodeRef
import com.android.onboarding.nodes.PersistableNodeRef
import com.android.onboarding.pending.PendingContract
import com.android.onboarding.utils.Either
import com.android.onboarding.utils.logging.OnboardingLog as Log
import com.android.onboarding.utils.persistable.Persistable
import com.android.onboarding.utils.persistable.PersistableBundle
import com.android.onboarding.utils.persistable.PersistableDeserializer
import com.android.onboarding.utils.persistable.getPersistable
import com.android.onboarding.utils.persistable.getPersistableList
import com.android.onboarding.utils.persistable.putPersistable
import com.android.onboarding.utils.persistable.putPersistableList
import com.android.onboarding.versions.OnboardingChanges
import com.android.onboarding.versions.changes.SUW_TASK_FAILURE_CALLBACK_FOR_AUTH_HACK_CHANGE_ID
import java.util.concurrent.atomic.AtomicInteger
import kotlin.time.Duration

/**
 * Manages the execution and resolution of the [OrchestratedTask] and
 * [OrchestratedActivity][com.android.onboarding.control.activity.OrchestratedActivity] to process
 * and action intermediate [OrchestratedResults][OrchestratedResult] until the final result is
 * reached.
 *
 * The resolution is started by invoking [start]. The resolver will then publish actions via [state]
 * [androidx.lifecycle.LiveData] that need to be completed by the client in order to continue the
 * execution. All results spawned by the requested actions should be returned via [onResult]
 * methods.
 *
 * @param ContextT the type of the session object that is used to identify the current session.
 * @param ResultT the type of the result object that is returned when the stack is finished.
 */
interface OrchestratedNodeResolver<ContextT : Persistable, ResultT : Persistable> {
  /** Has the resolver already been started. */
  val started: Boolean

  /**
   * The current state of the stack manager.
   *
   * The state is updated when a new node is started or a result is received. Clients are expected
   * to observe this state and fulfil the pending launch requests and propagate the results back via
   * [onResult].
   */
  val currentState: OrchestratedNodeResolverState<ContextT, ResultT>?

  fun registerUpdateListener(listener: UpdateListener<ContextT, ResultT>)

  fun unregisterUpdateListener(listener: UpdateListener<ContextT, ResultT>)

  interface UpdateListener<ContextT : Persistable, ResultT : Persistable> {
    fun onStackState(
      orchestratedNodeResolver: OrchestratedNodeResolver<ContextT, ResultT>,
      state: OrchestratedNodeResolverState<ContextT, ResultT>,
    )
  }

  /**
   * Start the resolution of the orchestrated task of this resolver.
   *
   * This method is expected to be invoked exactly once during the entire resolution cycle.
   *
   * @param session the current session to be passed around to stack nodes and events.
   * @param contract the contract of the node to be started. It is expected that the contract is
   *   prepared from an [OrchestratedTaskContract] or [OrchestratedActivityContract].
   */
  fun start(session: ContextT, contract: PendingContract.Erased<*>)

  /**
   * Handles the result of an activity.
   *
   * @param requestCode the request code of the activity result. It is expected to match the request
   *   code specified in the earlier [OrchestratedNodeResolverState.WaitingForActivityResult] event.
   * @param result the result of the activity.
   */
  fun onResult(
    requestCode: Int,
    result: ActivityResult,

    //   break some nodes relying on failures being passed in success callbacks (behaviour we never
    //   supported, but some node used by using ActivityResult as callback result type).
    failure: Boolean = false,
  )

  /**
   * Handles the result of a task.
   *
   * @param requestCode the request code of the task result. It is expected to match the request
   *   code specified in the earlier [OrchestratedNodeResolverState.WaitingForTaskResult] event.
   * @param result the result of the task.
   */
  fun onResult(requestCode: Int, result: PersistableBundle, failure: Boolean)

  /** Check if [requestCode] is relevant to this [OrchestratedNodeResolver]. */
  fun isRequestCodeRelevant(requestCode: Int): Boolean

  companion object {
    /**
     * Creates a new [OrchestratedNodeResolver] with the given [SavedStateHandle] and deserializers.
     *
     * @param savedStateHandle the [SavedStateHandle] to use for the stack resilience against
     *   process death.
     * @param sessionDeserializer the [PersistableDeserializer] to use for the session.
     * @param resultDeserializer the [PersistableDeserializer] to use for the result.
     * @param key the key to use for the stack persistence via [SavedStateHandle].
     */
    @JvmStatic
    fun <Session : Persistable, R : Persistable> create(
      savedStateHandle: SavedStateHandle,
      sessionDeserializer: PersistableDeserializer<Session>,
      resultDeserializer: PersistableDeserializer<OrchestratedResult<R>>,
      onboardingChanges: OnboardingChanges,
      key: String = "DefaultOrchestratedTaskResolver",
    ): OrchestratedNodeResolver<Session, R> =
      DefaultOrchestratedNodeResolver(
        stack = SavedStateStack(key, savedStateHandle, StackNode.deserializer(sessionDeserializer)),
        sessionDeserializer,
        resultDeserializer,
        key,
        onboardingChanges,
        savedStateHandle,
      )

    /**
     * Creates a new [OrchestratedNodeResolver] that uses an in-memory stack with the given
     * deserializers.
     *
     * @param sessionDeserializer the [PersistableDeserializer] to use for the session.
     * @param resultDeserializer the [PersistableDeserializer] to use for the result.
     * @param onboardingChanges the [OnboardingChanges] to use for the stack resilience against
     *   process death.
     */
    fun <Session : Persistable, R : Persistable> createInMemory(
      sessionDeserializer: PersistableDeserializer<Session>,
      resultDeserializer: PersistableDeserializer<OrchestratedResult<R>>,
      onboardingChanges: OnboardingChanges,
    ): OrchestratedNodeResolver<Session, R> =
      DefaultOrchestratedNodeResolver(
        stack = InMemoryStack(),
        sessionDeserializer,
        resultDeserializer,
        key = "DefaultOrchestratedTaskResolver", // Unused in the in-memory stack.
        onboardingChanges,
      )

    /** @see create */
    @Suppress("NOTHING_TO_INLINE")
    inline operator fun <Session : Persistable, R : Persistable> invoke(
      savedStateHandle: SavedStateHandle,
      sessionDeserializer: PersistableDeserializer<Session>,
      resultDeserializer: PersistableDeserializer<OrchestratedResult<R>>,
      onboardingChanges: OnboardingChanges,
      key: String = "DefaultOrchestratedTaskResolver",
    ): OrchestratedNodeResolver<Session, R> =
      create(savedStateHandle, sessionDeserializer, resultDeserializer, onboardingChanges, key)
  }
}

/**
 * The state of the orchestrated node resolver.
 *
 * @param Session the type of the session object that is used to pass around contextual data for the
 *   current session.
 * @param R the type of the result object that is returned when the stack is finished.
 */
sealed interface OrchestratedNodeResolverState<out Session : Persistable, out R : Persistable> {
  /**
   * The current session's contextual data. This is arbitrary data clients can attach to the session
   * when starting an orchestrated task resolution to be able to access it later on stack events.
   */
  val session: Session

  /**
   * The state of the orchestrated node resolver when it is finished with a result.
   *
   * @property result the result of the stack.
   */
  data class FinishedWithResult<Session : Persistable, R : Persistable>(
    override val session: Session,
    val result: R,
  ) : OrchestratedNodeResolverState<Session, R>

  /**
   * The state of the orchestrated node resolver when it is finished with an activity.
   *
   * @param target the target activity that should be started to continue execution.
   */
  data class FinishedWithActivity<Session : Persistable>(
    override val session: Session,
    val target: PendingContract.Activity<*>,
  ) : OrchestratedNodeResolverState<Session, Nothing>

  /** The state of the orchestrated node resolver when it is waiting for a result. */
  sealed interface Waiting<Session : Persistable> :
    OrchestratedNodeResolverState<Session, Nothing> {
    /** The request code of the result. */
    val requestCode: Int
    /** The target which when launched produces the required result. */
    val target: PendingContract.Erased<*>

    /** How long the [target] is expected to take before producing the result. */
    val estimatedRuntime: Duration?

    /** Should task failures be propagated back to the stack resolver. */
    val propagateFailures: Boolean
  }

  /** The state of the orchestrated node resolver when it is waiting for an activity result. */
  data class WaitingForActivityResult<Session : Persistable>(
    override val session: Session,
    override val requestCode: Int,
    override val target: PendingContract.ErasedActivity,
    override val estimatedRuntime: Duration?,
    override val propagateFailures: Boolean,
  ) : Waiting<Session>

  /** The state of the orchestrated node resolver when it is waiting for a task result. */
  data class WaitingForTaskResult<Session : Persistable>(
    override val session: Session,
    override val requestCode: Int,
    override val target: PendingContract.ErasedTask,
    override val estimatedRuntime: Duration?,
    override val propagateFailures: Boolean,
  ) : Waiting<Session>
}

private class DefaultOrchestratedNodeResolver<Session : Persistable, R : Persistable>(
  /** The stack of nodes that are waiting for result. */
  private val stack: Stack<StackNode<Session>>,
  sessionDeserializer: PersistableDeserializer<Session>,
  private val resultDeserializer: PersistableDeserializer<OrchestratedResult<R>>,
  key: String,
  private val onboardingChanges: OnboardingChanges,
  private val savedStateHandle: SavedStateHandle? = null,
) : OrchestratedNodeResolver<Session, R> {

  private val id = nextId++

  override fun toString() = "OrchestratedNodeResolver$id"

  private val rootRequestCode =
    savedStateHandle?.get<Int>("${key}_rootRequestCode")
      ?: nextRequestCode.getAndIncrement().also {
        savedStateHandle?.set("${key}_rootRequestCode", it)
      }

  override val started: Boolean
    get() = !stack.isEmpty()

  override var currentState: OrchestratedNodeResolverState<Session, R>? = null
    private set

  private fun updateState(state: OrchestratedNodeResolverState<Session, R>) {
    currentState = state
    for (listener in updateListeners) {
      listener.onStackState(this, state)
    }
  }

  private val updateListeners = mutableSetOf<OrchestratedNodeResolver.UpdateListener<Session, R>>()

  override fun registerUpdateListener(
    listener: OrchestratedNodeResolver.UpdateListener<Session, R>
  ) {
    updateListeners.add(listener)
  }

  override fun unregisterUpdateListener(
    listener: OrchestratedNodeResolver.UpdateListener<Session, R>
  ) {
    updateListeners.remove(listener)
  }

  override fun isRequestCodeRelevant(requestCode: Int): Boolean = requestCode == rootRequestCode

  override fun start(session: Session, contract: PendingContract.Erased<*>) {
    Log.v(TAG, "Starting sub-orchestration for $contract")
    val top = stack.peek()
    if (top != null) {
      error(
        "OnboardingStackManager is already started. Tried to start with $contract node. The stack is already processing node $top."
      )
    }
    val requestCode = rootRequestCode
    stack.push(
      StackNode.StartingOrchestration(
        requestCode = requestCode,
        session = session,
        contract = contract,
      )
    )
    requestLaunch(
      session = session,
      requestCode = requestCode,
      contract = contract,
      estimatedRuntime = null,
      propagateFailures = false,
    )
    Log.d(TAG, "Sub-orchestration for $contract started")
  }

  override fun onResult(requestCode: Int, result: PersistableBundle, failure: Boolean) {
    Log.v(TAG, "Received TaskResult for requestCode=$requestCode")
    onResult(requestCode, Result(result, failure))
  }

  override fun onResult(requestCode: Int, result: ActivityResult, failure: Boolean) {
    Log.d(
      TAG,
      "Received ActivityResult(resultCode=${result.resultCode}) for requestCode=$requestCode failure=$failure",
    )
    onResult(requestCode, Result(result, failure))
  }

  private fun onResult(requestCode: Int, result: Result) {
    val node = stack.pop()
    checkNotNull(node) {
      "Onboarding stack is empty on ${result.toShortString()}. Result for request code $requestCode could not be processed."
    }
    check(requestCode == node.requestCode) {
      "Result(requestCode=${requestCode}) does not link to the current stack node $node"
    }
    Log.d(TAG, "onResult(requestCode=$requestCode): Popped $node from stack. result=$result")
    when (node) {
      is StackNode.StartingOrchestration<*>,
      is StackNode.Orchestrated<*> -> {
        /**
         * This is the first result of the orchestrated node so we pop the
         * [StackNode.StartingOrchestration] marker and process the result just like any other
         * orchestrated result as it might need further orchestration.
         */
        onOrchestratedResult(node.session, node.requestCode, result)
      }
      is StackNode.Direct<*> -> {
        resumeParentNode(node.session, node.requestCode, result)
      }
    }
  }

  /**
   * Handles the result of an orchestrated node specifically.
   *
   * The outputs of this invocation are propagated via new [state] events.
   *
   * @param session the current session to be passed around to stack nodes and events.
   * @param requestCode the request code of the task result. It is expected to match the request
   *   code specified in the earlier [OrchestratedNodeResolverState.WaitingForTaskResult] event.
   * @param result the result of the orchestrated task.
   */
  private fun onOrchestratedResult(session: Session, requestCode: Int, result: Result) {
    Log.v(TAG, "Processing orchestrated result for requestCode=$requestCode")
    if (result.failure) {
      Log.w(TAG, "Received failure result for requestCode=$requestCode. Resuming parent node.")
      return resumeParentNode(session, requestCode, result)
    }
    when (val orchestratedResult = result.toOrchestratedResult()) {
      is OrchestratedResult.Result<*> -> {
        /**
         * Got a final result so we can mark this stack node as resolved and pop the stack up to the
         * parent node. If there is no parent node, we finalise the stack.
         */
        if (stack.isEmpty()) {
          val finalResult =
            resultDeserializer.fromPersistableBundle(orchestratedResult.toPersistableBundle())
          Log.v(TAG, "Finalizing the stack with result ${finalResult::class.simpleName}")
          check(finalResult is OrchestratedResult.Result<R>) {
            "Final orchestration result was not an OrchestratedResult.Result."
          }
          updateState(
            OrchestratedNodeResolverState.FinishedWithResult(
              session = session,
              result = finalResult.result,
            )
          )
          Log.d(TAG, "Finalized the stack with result ${finalResult::class.simpleName}")
        } else {
          resumeParentNode(session, requestCode, result)
        }
      }
      is OrchestratedResult.StartActivity -> {
        Log.d(
          TAG,
          "Got StartActivity for requestCode=$requestCode result - clearing the stack and launching next activity.",
        )
        /**
         * To be restarted by another node, so we clean up here and post the next activity to
         * launch.
         */
        stack.clear()
        updateState(
          OrchestratedNodeResolverState.FinishedWithActivity(
            session = session,
            target = orchestratedResult.activity,
          )
        )
      }
      is OrchestratedResult.StartActivityForResult -> {
        /**
         * Requested an activity result.
         * - Push self back to the stack since we're not done resolving.
         * - Push the activity to be launched to the stack.
         * - Request an activity launch.
         */
        stack.push(StackNode.Orchestrated(requestCode, session, orchestratedResult.activity))
        if (orchestratedResult.orchestrated) {
          Log.v(
            TAG,
            "Starting sub-orchestration of ${orchestratedResult.activity} with requestCode=$requestCode.",
          )
          stack.push(
            StackNode.StartingOrchestration(
              requestCode,
              session,
              orchestratedResult.activity.target,
            )
          )
        } else {
          Log.v(TAG, "Starting ${orchestratedResult.activity} with requestCode=$requestCode.")
          stack.push(StackNode.Direct(requestCode, session, orchestratedResult.activity.target))
        }
        requestLaunch(
          session = session,
          requestCode = requestCode,
          contract = orchestratedResult.activity.target,
          estimatedRuntime = null,
          propagateFailures = orchestratedResult.activity.guessHandlesFailures(),
        )
        Log.d(TAG, "Launched ${orchestratedResult.activity} with requestCode=$requestCode.")
      }
      is OrchestratedResult.StartTaskForResult -> {
        /**
         * Requested a task result.
         * - Push self back to the stack since we're not done resolving.
         * - Push the task to be launched to the stack.
         * - Request a task launch.
         */
        stack.push(StackNode.Orchestrated(requestCode, session, orchestratedResult.task))
        if (orchestratedResult.orchestrated) {
          Log.v(
            TAG,
            "Starting sub-orchestration of ${orchestratedResult.task} with requestCode=$requestCode.",
          )
          stack.push(
            StackNode.StartingOrchestration(requestCode, session, orchestratedResult.task.target)
          )
        } else {
          Log.v(TAG, "Starting ${orchestratedResult.task} with requestCode=$requestCode.")
          stack.push(StackNode.Direct(requestCode, session, orchestratedResult.task.target))
        }
        requestLaunch(
          session,
          requestCode,
          orchestratedResult.task.target,
          estimatedRuntime = null,
          propagateFailures = orchestratedResult.task.guessHandlesFailures(),
        )
        Log.d(
          TAG,
          "Launched ${orchestratedResult.task.target.identity()} with requestCode=$requestCode.",
        )
      }
    }
    Log.d(TAG, "Processed orchestrated result for requestCode=$requestCode")
  }

  /** Attempts to guess callback runtime estimate if none is provided by the [ChainedContract]. */
  private fun ChainedContract<*>.guessEstimatedCallbackRuntime(): Duration? {
    if (estimatedCallbackRuntime != null) {
      Log.v(TAG, "Using provided callback runtime of $estimatedCallbackRuntime for $id.")
      return estimatedCallbackRuntime
    }
    val guess =

      when (id) {
        "com.google.android.apps.restore/restore:StartRestore<-com.google.android.apps.restore/restore:QsStartRestore",
        "com.google.android.setupwizard/setupwizard:AccountSetup<-com.google.android.gms/auth:AddAccount",
        "com.google.android.gms/auth:AddAccount<-com.google.android.gms/auth:PhenotypeContract",
        "com.google.android.gms/auth:AddAccount<-com.google.android.gms/auth:AccountTransferContract",
        "com.google.android.gms/auth:AddAccount<-com.google.android.gms/auth:AccountIntroActivityContract",
        "com.google.android.gms/auth:AccountTransferContract<-com.google.android.gms/auth_managed:EmmActivity" ->
          OrchestratedTask.CALLBACK_SHORT
        else -> null
      }
    if (guess != null) {
      Log.d(TAG, "Guessed estimated callback runtime of $guess for $id.")
    } else {
      Log.v(TAG, "Unable to guess estimated callback runtime for $id.")
    }
    return guess
  }

  /** Checks if the given [StackNode.Orchestrated] contract handles failures. */
  private fun ChainedContract<*>.guessHandlesFailures(): Boolean =
    when (id) {

      "com.google.android.gms/auth:AddAccount<-com.google.android.gms/auth:PhenotypeContract" ->
        onboardingChanges.currentProcessSupportsChange(
          SUW_TASK_FAILURE_CALLBACK_FOR_AUTH_HACK_CHANGE_ID
        )
      else -> handlesFailure
    }

  /**
   * Resumes the parent node of the current (implied) stack node.
   *
   * @param session the current session to be passed around to stack nodes and events.
   * @param requestCode the request code of the task result. It is expected to match the request
   *   code specified in the earlier [OrchestratedNodeResolverState.WaitingForTaskResult] or
   *   [OrchestratedNodeResolverState.WaitingForActivityResult] event.
   * @param result the result of the orchestrated node.
   */
  private fun resumeParentNode(session: Session, requestCode: Int, result: Result) {
    Log.v(TAG, "Resuming parent node for requestCode=$requestCode with result=$result")
    val parent = checkNotNull(stack.pop()) { "Stack has no parent to resume." }
    Log.v(TAG, "Found parent node $parent for requestCode=$requestCode")
    check(parent is StackNode.Orchestrated) {
      "Unexpected result for non-orchestrated parent node."
    }
    val handlesFailure = parent.contract.guessHandlesFailures()
    if (result.failure) {
      check(handlesFailure) {
        "Got failure result even though parent node does not handle failures."
      }
    }
    val estimatedRuntime =
      // Only estimate runtimes for callbacks from activity launches
      if (result.a != null) parent.contract.guessEstimatedCallbackRuntime() else null
    result.process(
      onA = {
        when (val contract = parent.contract) {
          is ChainedContract.Activity -> {
            val callback = contract.onResult(it, result.failure)
            stack.push(
              StackNode.StartingOrchestration(
                session = session,
                requestCode = requestCode,
                contract = callback,
              )
            )
            Log.d(TAG, "Launching $contract")
            requestLaunch(
              session = session,
              requestCode = requestCode,
              contract = callback,
              estimatedRuntime = estimatedRuntime,
              propagateFailures = handlesFailure,
            )
          }
          is ChainedContract.Task ->
            error("Unable to resume parent expecting Task result because we got Activity result.")
        }
      },
      onB = {
        when (val contract = parent.contract) {
          is ChainedContract.Activity ->
            error("Unable to resume parent expecting Activity result because we got Task result.")
          is ChainedContract.Task -> {
            val callback = contract.onResult(it, result.failure)
            stack.push(
              StackNode.StartingOrchestration(
                session = session,
                requestCode = requestCode,
                contract = callback,
              )
            )
            Log.d(TAG, "Launching $contract")
            requestLaunch(
              session = session,
              requestCode = requestCode,
              contract = callback,
              estimatedRuntime = estimatedRuntime,
              propagateFailures = handlesFailure,
            )
          }
        }
      },
    )
    Log.d(TAG, "Resumed parent node $parent for requestCode=$requestCode")
  }

  /**
   * Requests the launch of the given target.
   *
   * @param session the current session to be passed around to stack nodes and events.
   * @param requestCode the request code of launch and future result.
   * @param contract the contract of the task to be started.
   * @param propagateFailures see
   *   [OrchestratedNodeResolverState.WaitingForTaskResult.propagateFailures]
   */
  private fun requestLaunch(
    session: Session,
    requestCode: Int,
    contract: PendingContract.Erased<*>,
    estimatedRuntime: Duration?,
    propagateFailures: Boolean,
  ) {
    Log.d(
      TAG,
      "Requesting launch of $contract with requestCode=$requestCode and estimatedRuntime=$estimatedRuntime",
    )
    val nextState =
      when (contract) {
        is PendingContract.ErasedActivity ->
          OrchestratedNodeResolverState.WaitingForActivityResult(
            session = session,
            requestCode = requestCode,
            target = contract,
            estimatedRuntime = estimatedRuntime,
            propagateFailures = propagateFailures,
          )
        is PendingContract.ErasedTask ->
          OrchestratedNodeResolverState.WaitingForTaskResult(
            session = session,
            requestCode = requestCode,
            target = contract,
            estimatedRuntime = estimatedRuntime,
            propagateFailures = propagateFailures,
          )
      }
    updateState(nextState)
  }

  /**
   * A wrapper over one of either [ActivityResult] or [PersistableBundle] to represent either an
   * activity result or task result respectively.
   *
   * Underlying result data can then be accessed safely via [process] method calls.
   */
  private class Result
  private constructor(
    activityResult: ActivityResult?,
    taskResult: PersistableBundle?,
    val failure: Boolean,
  ) : Either.Strict<ActivityResult, PersistableBundle>(activityResult, taskResult) {
    constructor(
      result: ActivityResult,
      failure: Boolean,
    ) : this(activityResult = result, taskResult = null, failure = failure)

    constructor(
      result: PersistableBundle,
      failure: Boolean,
    ) : this(taskResult = result, activityResult = null, failure = failure)

    override fun toString() = process(onA = { "ActivityResult($it)" }, onB = { "TaskResult($it)" })

    /** Prints either "ActivityResult" or "TaskResult". */
    fun toShortString() = process(onA = { "ActivityResult" }, onB = { "TaskResult" })

    /**
     * Converts this [Result] to the [OrchestratedResult] assuming underlying data is sourced from
     * serialised [OrchestratedResult].
     */
    fun toOrchestratedResult(): OrchestratedResult<*> =
      process(
        onA = OrchestratedResult.Companion::fromActivityResult,
        onB = OrchestratedResult.Companion::fromPersistableBundle,
      )
  }

  private companion object {

    var nextId = 1
    private val nextRequestCode = AtomicInteger(69_000)

    private const val TAG = "OrchestratedNodeResolver"
  }
}

/** An onboarding stack node waiting for result. */
private sealed interface StackNode<Session : Persistable> : Persistable, NodeRef {
  /** The request code of the result. */
  val requestCode: Int
  /** The current session's contextual data. */
  val session: Session

  /** A node that is waiting for the first result of an orchestrated node. */
  data class StartingOrchestration<Session : Persistable>(
    override val requestCode: Int,
    override val session: Session,
    private val contract: NodeRef,
  ) : StackNode<Session>, NodeRef by contract {
    override fun toPersistableBundle() = PersistableBundle {
      putString(KEY_TYPE, TYPE_STARTING_ORCHESTRATION)
      putInt(KEY_REQUEST_CODE, requestCode)
      putPersistable(KEY_SESSION, session)
      putPersistable(KEY_CONTRACT, contract, PersistableNodeRef)
    }

    override fun toString() =
      "StackNode.StartingOrchestration(requestCode=${requestCode},contract=${contract.identity()})"
  }

  /**
   * A node that is waiting for a result from a direct node.
   *
   * @property contract the contract of the direct node.
   */
  data class Direct<Session : Persistable>(
    override val requestCode: Int,
    override val session: Session,
    private val contract: NodeRef,
  ) : StackNode<Session>, NodeRef by contract {
    override fun toPersistableBundle() = PersistableBundle {
      putString(KEY_TYPE, TYPE_DIRECT)
      putInt(KEY_REQUEST_CODE, requestCode)
      putPersistable(KEY_SESSION, session)
      putPersistable(KEY_CONTRACT, contract, PersistableNodeRef)
    }

    override fun toString() =
      "StackNode.Direct(requestCode=${requestCode},contract=${contract.identity()})"
  }

  /**
   * A node that is waiting for a result from an orchestrated node.
   *
   * @property contract the contract of the orchestrated node.
   */
  data class Orchestrated<Session : Persistable>(
    override val requestCode: Int,
    override val session: Session,
    val contract: ChainedContract<*>,
  ) : StackNode<Session>, NodeRef by contract {
    override fun toPersistableBundle() = PersistableBundle {
      putString(KEY_TYPE, TYPE_ORCHESTRATED)
      putInt(KEY_REQUEST_CODE, requestCode)
      putPersistable(KEY_SESSION, session)
      putPersistable(KEY_CONTRACT, contract)
    }

    override fun toString() =
      "StackNode.Orchestrated(requestCode=${requestCode},contract=$contract)"
  }

  companion object {
    private const val KEY_TYPE = "dosm.se.TYPE"
    private const val TYPE_STARTING_ORCHESTRATION = "STARTING_ORCHESTRATION"
    private const val TYPE_DIRECT = "DIRECT"
    private const val TYPE_ORCHESTRATED = "ORCHESTRATED"
    private const val KEY_REQUEST_CODE = "dosm.se.REQUEST_CODE"
    private const val KEY_SESSION = "dosm.se.SESSION"
    private const val KEY_CONTRACT = "dosm.se.CONTRACT"

    /**
     * Creates a new [PersistableDeserializer] for [StackNode].
     *
     * @param sessionDeserializer the [PersistableDeserializer] to use for the session.
     */
    fun <Session : Persistable> deserializer(
      sessionDeserializer: PersistableDeserializer<Session>
    ): PersistableDeserializer<StackNode<Session>> = PersistableDeserializer { bundle ->
      val type = requireNotNull(bundle.getString(KEY_TYPE)) { "Type is missing" }
      val requestCode =
        requireNotNull(bundle.getInt(KEY_REQUEST_CODE)) { "Request code is missing" }
      val session =
        requireNotNull(bundle.getPersistable(KEY_SESSION, sessionDeserializer)) {
          "Session is missing"
        }
      when (type) {
        TYPE_STARTING_ORCHESTRATION ->
          StartingOrchestration(
            requestCode = requestCode,
            session = session,
            contract =
              requireNotNull(bundle.getPersistable(KEY_CONTRACT, PersistableNodeRef)) {
                "Contract is missing"
              },
          )
        TYPE_DIRECT ->
          Direct(
            requestCode = requestCode,
            session = session,
            contract =
              requireNotNull(bundle.getPersistable(KEY_CONTRACT, PersistableNodeRef)) {
                "Contract is missing"
              },
          )
        TYPE_ORCHESTRATED ->
          Orchestrated(
            requestCode = requestCode,
            session = session,
            contract =
              requireNotNull(bundle.getPersistable(KEY_CONTRACT, ChainedContract)) {
                "Contract is missing"
              },
          )
        else -> error("Unknown stack element type: $type")
      }
    }
  }
}

/** A stack of [Persistable] objects that is persisted across process death. */
private abstract class Stack<T : Persistable>() {
  protected abstract var stack: List<T>

  /** The size of the stack. */
  val size: Int
    get() = stack.size

  /** Whether the stack is empty. */
  fun isEmpty(): Boolean = size == 0

  /** Clears the stack. */
  fun clear() {
    stack = emptyList()
  }

  /** Pushes the given value to the stack. */
  fun push(value: T) {
    stack += value
  }

  /**
   * Pops the last value from the stack.
   *
   * @return the popped value or null if the stack is empty.
   */
  fun pop(): T? {
    val oldStack = stack
    val last = oldStack.lastOrNull()
    val nextStack = oldStack.dropLast(1)
    stack = nextStack
    return last
  }

  /** Peek at the top value in the stack without popping it. */
  fun peek(): T? = stack.lastOrNull()
}

/**
 * A stack of [Persistable] objects that is persisted across process death via [SavedStateHandle].
 *
 * @param key the key to use for the stack persistence via [SavedStateHandle].
 * @param savedStateHandle the [SavedStateHandle] to use for the stack persistence.
 * @param deserializer the [PersistableDeserializer] to use for the stack elements.
 */
private class SavedStateStack<T : Persistable>(
  private val key: String,
  private val savedStateHandle: SavedStateHandle,
  private val deserializer: PersistableDeserializer<T>,
) : Stack<T>() {
  override var stack: List<T>
    get() =
      savedStateHandle.get<PersistableBundle>(key)?.let {
        checkNotNull(it.getPersistableList(key, deserializer)?.map(::checkNotNull))
      } ?: listOf()
    set(value) {
      savedStateHandle.set(key, PersistableBundle { putPersistableList(key, value) })
    }
}

private class InMemoryStack<T : Persistable>() : Stack<T>() {
  override var stack: List<T> = listOf()
}
