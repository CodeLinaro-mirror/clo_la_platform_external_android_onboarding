package com.android.onboarding.control

import android.annotation.SuppressLint
import android.content.Context
import android.os.PersistableBundle
import androidx.activity.result.ActivityResult
import androidx.annotation.VisibleForTesting
import com.android.onboarding.contracts.OnboardingActivityApiContract
import com.android.onboarding.contracts.annotations.InternalOnboardingApi
import com.android.onboarding.control.chained.ChainedContract
import com.android.onboarding.control.chained.ChainedInput
import com.android.onboarding.encoding.Encoder
import com.android.onboarding.metadata.SensitiveString
import com.android.onboarding.nodes.ComponentRef
import com.android.onboarding.nodes.NodeRef
import com.android.onboarding.nodes.UniqueNodeRef
import com.android.onboarding.pending.PendingContract
import com.android.onboarding.tasks.ContextAwareOnboardingTask
import com.android.onboarding.tasks.OnboardingTaskContract
import com.android.onboarding.tasks.OnboardingTaskState
import com.android.onboarding.utils.logging.OnboardingLog as Log
import com.android.onboarding.utils.persistable.Persistable
import com.android.onboarding.utils.persistable.PersistableDeserializer
import com.android.onboarding.utils.persistable.PersistableUnit
import java.lang.ref.WeakReference
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

/**
 * An [OnboardingTask][com.android.onboarding.tasks.OnboardingTask] for use with an Onboarding
 * Orchestrator.
 */
@OptIn(InternalOnboardingApi::class)
abstract class OrchestratedTask<
  I : Persistable,
  O : Persistable,
  C : OrchestratedTaskContract<I, O>,
> : ContextAwareOnboardingTask<I, OrchestratedResult<O>, C>() {
  private inline val tag
    get() = "OrchestratedTask(${identity()})"

  @SuppressLint("VisibleForTests")
  @VisibleForTesting(otherwise = VisibleForTesting.PROTECTED)
  public override suspend fun executeTask(
    context: Context,
    input: PersistableBundle,
    timeout: java.time.Duration?,
  ): OnboardingTaskState<OrchestratedResult<O>> {
    // Needed in case we execute a callback on a non-initialised task instance if that callback
    // needs to use the context (e.g. if it uses a launcher)
    contextRef = WeakReference(context)
    return when (val orchestratedInput = ChainedInput.fromPersistableBundle(input)) {
      is ChainedInput.RegularInput -> {
        val realInput = orchestratedInput.toPersistableBundle()
        Log.d(tag, "executeTask#RegularInput: $realInput")
        super.executeTask(context, realInput, timeout)
      }
      is ChainedInput.ActivityCallbackInput -> {
        Log.d(
          tag,
          "executeTask#ActivityCallbackInput: key=${orchestratedInput.callbackKey} source=${orchestratedInput.source.identity()}",
        )
        orchestratedInput.state?.let(::restoreState)
        orchestratedInput.metadataStore?.let(metadataStore::reset)
        runActivityCallback(orchestratedInput)
      }
      is ChainedInput.TaskCallbackInput -> {
        Log.d(
          tag,
          "executeTask#TaskCallbackInput: key=${orchestratedInput.callbackKey} source=${orchestratedInput.source.identity()}",
        )
        orchestratedInput.state?.let(::restoreState)
        orchestratedInput.metadataStore?.let(metadataStore::reset)
        runTaskCallback(orchestratedInput)
      }
      is ChainedInput.UnknownInput -> {
        Log.e(
          tag,
          "executeTask#UnknownInput(Unknown orchestrated input type ${orchestratedInput.type})",
        )
        failure(SensitiveString("Unknown orchestrated input type ${orchestratedInput.type}"))
      }
    }
  }

  private suspend fun runActivityCallback(
    input: ChainedInput.ActivityCallbackInput
  ): OnboardingTaskState<OrchestratedResult<O>> {
    val handler = activityResultLaunchers[input.callbackKey]
    return if (handler != null) {
      Log.d(tag, "Executing activity callback from ${input.source.identity()}")
      startExecution {
        handler.executeCallback(
          session = input.session,
          result = input.data,
          failure = input.failure,
        )
      }
    } else {
      val message =
        "No callback handler found for ${input.source.identity()} with callback key ${input.callbackKey}"
      Log.e(tag, message)
      failure(SensitiveString(message))
    }
  }

  private suspend fun runTaskCallback(
    input: ChainedInput.TaskCallbackInput
  ): OnboardingTaskState<OrchestratedResult<O>> {
    val handler = taskResultLaunchers[input.callbackKey]
    return if (handler != null) {
      Log.d(
        tag,
        "Executing task callback from ${input.source.identity()} with callback key ${input.callbackKey}",
      )
      startExecution {
        handler.executeCallback(
          session = input.session,
          result = input.data,
          failure = input.failure,
        )
      }
    } else {
      failure(SensitiveString("No callback handler found for ${input.source.identity()}"))
    }
  }

  /** Returns an [OrchestratedResult] to be used to start the given [contract]. */
  protected fun <II> startActivity(
    contract: OnboardingActivityApiContract<II, Unit>,
    input: II,
  ): OrchestratedResult.StartActivity =
    OrchestratedResult.StartActivity(contract.prepare(context, input))

  /** Returns an [OrchestratedResult] to be used to start the given [contract]. */
  @Deprecated("Use overload without context argument.")
  protected fun <II> startActivity(
    context: Context,
    contract: OnboardingActivityApiContract<II, Unit>,
    input: II,
  ): OrchestratedResult.StartActivity = startActivity(contract, input)

  /** Returns an [OrchestratedResult] for the given [output]. */
  protected fun result(output: O): OrchestratedResult.Result<O> = OrchestratedResult.Result(output)

  private val activityResultLaunchers =
    mutableMapOf<String, OrchestratedActivityHandler<*, *, *, O>>()

  private val taskResultLaunchers = mutableMapOf<String, OrchestratedTaskHandler<*, *, *, O>>()

  /**
   * Returns an [OrchestratedLauncher] to be used to launch the activities specified by the
   * [contract] for result. Once result is received, the task is expected to be started again and
   * rather than executing [runTask] it will instead execute the [callback]. Activity inputs and
   * outputs are persisted via
   * [PersistableIntent][com.android.onboarding.utils.persistable.PersistableIntent] and as such all
   * its limitations apply.
   *
   * Multiple registrations under the same [contract] are supported.
   *
   * **NOTE:** It is essential that this method is only invoked at the top level inside the class so
   * it is executed at the task instance initialisation time. Invoking this method anywhere else
   * will result in an error.
   *
   * @param estimatedCallbackRuntime The estimated amount of time it will take for the callback to
   *   execute. This is not used for timeouts but user experience will be optimised when an accurate
   *   value is provided.
   * @return a launcher which can be used to launch [contract] for result during the task execution.
   */
  @Deprecated("Use overloads without session and OnboardingTask.state() delegates instead.")
  protected fun <AS : Persistable, AI, AR> registerForContractResult(
    sessionDeserializer: PersistableDeserializer<AS>,
    contract: OnboardingActivityApiContract<AI, AR>,
    estimatedCallbackRuntime: Duration? = null,
    failureCallback: (suspend (session: AS) -> OrchestratedResult<O>)? = null,
    callback: suspend (session: AS, result: AR) -> OrchestratedResult<O>,
  ): OrchestratedLauncher<AS, AI, O> {
    check(!isCreated) {
      "Registering for activity result should only be done at task initialisation time."
    }
    val key = UniqueNodeRef(contract.asNodeRef(), activityResultLaunchers.size.toLong()).identity()
    check(key !in activityResultLaunchers) {
      "Activity result handler for $contract is already registered under key $key."
    }
    val handler =
      OrchestratedActivityHandler(
        sessionDeserializer = sessionDeserializer,
        contract = contract,
        estimatedCallbackRuntime = estimatedCallbackRuntime,
        callback = callback,
        failureCallback = failureCallback,
        callbackKey = key,
      )
    if (contract.identity() !in activityResultLaunchers) {
      // Add "global" handler for the first registration of the contract for backward compatibility.
      activityResultLaunchers[contract.identity()] = handler
    }
    activityResultLaunchers[key] = handler
    return handler
  }

  /**
   * An override for activity [registerForContractResult] which does not use a session.
   *
   * @param estimatedCallbackRuntime The estimated amount of time it will take for the callback to
   *   execute. This is not used for timeouts but user experience will be optimised when an accurate
   *   value is provided.
   */
  @Suppress("DEPRECATION")
  protected inline fun <AI, AR> registerForContractResult(
    contract: OnboardingActivityApiContract<AI, AR>,
    estimatedCallbackRuntime: Duration? = null,
    noinline failureCallback: (suspend () -> OrchestratedResult<O>)? = null,
    crossinline callback: suspend (result: AR) -> OrchestratedResult<O>,
  ): OrchestratedLauncher<PersistableUnit, AI, O> =
    registerForContractResult(
      PersistableUnit,
      contract,
      estimatedCallbackRuntime,
      failureCallback = failureCallback?.let { { failureCallback() } },
    ) { _, result ->
      callback(result)
    }

  /**
   * A specialised version of [registerForContractResult] which ensures that the launched
   * orchestrated [contract] fully resolves before unwrapping the result into the actual data type
   * for the [callback].
   *
   * All the requirements and limitations of regular [registerForContractResult] apply.
   *
   * @param estimatedCallbackRuntime The estimated amount of time it will take for the callback to
   *   execute. This is not used for timeouts but user experience will be optimised when an accurate
   *   value is provided.
   */
  @Suppress("DEPRECATION")
  @Deprecated("Use overloads without session and OnboardingTask.state() delegates instead.")
  protected fun <TS : Persistable, TI : Persistable, TR : Persistable> registerForContractResult(
    sessionDeserializer: PersistableDeserializer<TS>,
    contract: OrchestratedActivityContract<TI, TR>,
    estimatedCallbackRuntime: Duration? = null,
    failureCallback: (suspend (session: TS) -> OrchestratedResult<O>)? = null,
    callback: suspend (session: TS, result: TR) -> OrchestratedResult<O>,
  ): OrchestratedLauncher<TS, TI, O> =
    registerForContractResult(
      sessionDeserializer,
      contract,
      estimatedCallbackRuntime,
      failureCallback,
    ) { session: TS, orchestratedResult: OrchestratedResult<TR> ->
      require(orchestratedResult is OrchestratedResult.Result) {
        "Orchestrated subactivity did not return a result to the callback."
      }
      val result = orchestratedResult.result
      callback(session, result)
    }

  /**
   * An override for orchestrated task [registerForContractResult] which does not use a session.
   *
   * @param estimatedCallbackRuntime The estimated amount of time it will take for the callback to
   *   execute. This is not used for timeouts but user experience will be optimised when an accurate
   *   value is provided.
   * @see registerForContractResult
   */
  @Suppress("DEPRECATION")
  protected inline fun <TI : Persistable, TR : Persistable> registerForContractResult(
    contract: OrchestratedActivityContract<TI, TR>,
    estimatedCallbackRuntime: Duration? = null,
    noinline failureCallback: (suspend () -> OrchestratedResult<O>)? = null,
    crossinline callback: suspend (result: TR) -> OrchestratedResult<O>,
  ): OrchestratedLauncher<PersistableUnit, TI, O> =
    registerForContractResult(
      PersistableUnit,
      contract,
      estimatedCallbackRuntime,
      failureCallback = failureCallback?.let { { failureCallback() } },
    ) { _: PersistableUnit, result: TR ->
      callback(result)
    }

  /**
   * Returns an [OrchestratedLauncher] to be used to launch the tasks specified by the [contract]
   * for result. Once result is received, the task is expected to be started again and rather than
   * executing [runTask] it will instead execute the [callback].
   *
   * Multiple registrations under the same [contract] are supported.
   *
   * **NOTE:** It is essential that this method is only invoked at the top level inside the class so
   * it is executed at the task instance initialisation time. Invoking this method anywhere else
   * will result in an error.
   *
   * @param estimatedCallbackRuntime The estimated amount of time it will take for the callback to
   *   execute. This is not used for timeouts but user experience will be optimised when an accurate
   *   value is provided.
   * @return a launcher which can be used to launch [contract] for result during the task execution.
   */
  @Deprecated("Use overloads without session and OnboardingTask.state() delegates instead.")
  protected fun <TS : Persistable, TI, TR> registerForContractResult(
    sessionDeserializer: PersistableDeserializer<TS>,
    contract: OnboardingTaskContract<TI, TR>,
    estimatedCallbackRuntime: Duration? = null,
    failureCallback: (suspend (session: TS) -> OrchestratedResult<O>)? = null,
    callback: suspend (session: TS, result: TR) -> OrchestratedResult<O>,
  ): OrchestratedLauncher<TS, TI, O> {
    check(!isCreated) {
      "Registering for task result should only be done at task initialisation time."
    }
    val key = UniqueNodeRef(contract.asNodeRef(), taskResultLaunchers.size.toLong()).identity()
    check(key !in taskResultLaunchers) {
      "Task result handler for $contract is already registered under key $key"
    }
    val handler =
      OrchestratedTaskHandler(
        sessionDeserializer = sessionDeserializer,
        contract = contract,
        estimatedCallbackRuntime = estimatedCallbackRuntime,
        callback = callback,
        failureCallback = failureCallback,
        callbackKey = key,
      )

    if (contract.identity() !in taskResultLaunchers) {
      // Add "global" handler for the first registration of the contract for backward compatibility.
      taskResultLaunchers[contract.identity()] = handler
    }
    taskResultLaunchers[key] = handler
    return handler
  }

  /**
   * An override for orchestrated task [registerForPendingContractResult] which does not use a
   * session.
   *
   * @param estimatedCallbackRuntime The estimated amount of time it will take for the callback to
   *   execute. This is not used for timeouts but user experience will be optimised when an accurate
   *   value is provided.
   * @see registerForPendingContractResult
   */
  @Suppress("DEPRECATION")
  protected fun <TR> registerForPendingContractResult(
    resultDeserializer: Encoder<PersistableBundle, TR>,
    estimatedCallbackRuntime: Duration? = null,
    failureCallback: (suspend () -> OrchestratedResult<O>)? = null,
    callback: suspend (result: TR) -> OrchestratedResult<O>,
  ): OrchestratedLauncher<PersistableUnit, PendingContract.Task<TR>, O> =
    registerForPendingContractResult(
      sessionDeserializer = PersistableUnit,
      resultDeserializer = resultDeserializer,
      estimatedCallbackRuntime = estimatedCallbackRuntime,
      callback = { _, result -> callback(result) },
      failureCallback = failureCallback?.let { { failureCallback() } },
    )

  /**
   * A specialised version of [registerForContractResult] for launching non-orchestrated
   * [PendingContract.Task].
   *
   * @param estimatedCallbackRuntime The estimated amount of time it will take for the callback to
   *   execute. This is not used for timeouts but user experience will be optimised when an accurate
   *   value is provided.
   * @see registerForContractResult
   */
  @Suppress("DEPRECATION")
  @Deprecated("Use overloads without session and OnboardingTask.state() delegates instead.")
  protected fun <TS : Persistable, TR> registerForPendingContractResult(
    sessionDeserializer: PersistableDeserializer<TS>,
    resultDeserializer: Encoder<PersistableBundle, TR>,
    estimatedCallbackRuntime: Duration? = null,
    failureCallback: (suspend (session: TS) -> OrchestratedResult<O>)? = null,
    callback: suspend (session: TS, result: TR) -> OrchestratedResult<O>,
  ): OrchestratedLauncher<TS, PendingContract.Task<TR>, O> =
    registerForPendingContractResult(
      sessionDeserializer = sessionDeserializer,
      resultDeserializer = resultDeserializer,
      isOrchestrated = false,
      estimatedCallbackRuntime = estimatedCallbackRuntime,
      callback = callback,
      failureCallback = failureCallback,
    )

  /**
   * An override for orchestrated task [registerForPendingOrchestratedContractResult] which does not
   * use a session.
   *
   * @param estimatedCallbackRuntime The estimated amount of time it will take for the callback to
   *   execute. This is not used for timeouts but user experience will be optimised when an accurate
   *   value is provided.
   * @see registerForPendingOrchestratedContractResult
   */
  @Suppress("DEPRECATION")
  protected fun <TR : Persistable> registerForPendingOrchestratedContractResult(
    resultDeserializer: PersistableDeserializer<TR>,
    estimatedCallbackRuntime: Duration? = null,
    failureCallback: (suspend () -> OrchestratedResult<O>)? = null,
    callback: suspend (result: TR) -> OrchestratedResult<O>,
  ): OrchestratedLauncher<PersistableUnit, PendingContract.Task<OrchestratedResult<TR>>, O> =
    registerForPendingOrchestratedContractResult(
      sessionDeserializer = PersistableUnit,
      resultDeserializer = resultDeserializer,
      estimatedCallbackRuntime = estimatedCallbackRuntime,
      callback = { _, result -> callback(result) },
      failureCallback = failureCallback?.let { { failureCallback() } },
    )

  /**
   * A specialised version of [registerForContractResult] for launching orchestrated
   * [PendingContract.Task].
   *
   * @param estimatedCallbackRuntime The estimated amount of time it will take for the callback to
   *   execute. This is not used for timeouts but user experience will be optimised when an accurate
   *   value is provided.
   * @see registerForContractResult
   */
  @Suppress("DEPRECATION")
  @Deprecated("Use overloads without session and OnboardingTask.state() delegates instead.")
  protected fun <TS : Persistable, TR : Persistable> registerForPendingOrchestratedContractResult(
    sessionDeserializer: PersistableDeserializer<TS>,
    resultDeserializer: PersistableDeserializer<TR>,
    estimatedCallbackRuntime: Duration? = null,
    failureCallback: (suspend (session: TS) -> OrchestratedResult<O>)? = null,
    callback: suspend (session: TS, result: TR) -> OrchestratedResult<O>,
  ): OrchestratedLauncher<TS, PendingContract.Task<OrchestratedResult<TR>>, O> =
    registerForPendingContractResult(
      sessionDeserializer = sessionDeserializer,
      resultDeserializer = OrchestratedResult.deserializer(resultDeserializer),
      isOrchestrated = true,
      estimatedCallbackRuntime = estimatedCallbackRuntime,
      failureCallback = failureCallback,
      callback = { session: TS, orchestratedResult: OrchestratedResult<TR> ->
        require(orchestratedResult is OrchestratedResult.Result) {
          "Orchestrated subtask did not return a result to the callback."
        }
        val result = orchestratedResult.result
        callback(session, result)
      },
    )

  @Deprecated("Use overloads without session and OnboardingTask.state() delegates instead.")
  private fun <TS : Persistable, TR> registerForPendingContractResult(
    sessionDeserializer: PersistableDeserializer<TS>,
    resultDeserializer: Encoder<PersistableBundle, TR>,
    isOrchestrated: Boolean,
    estimatedCallbackRuntime: Duration? = null,
    callback: suspend (session: TS, result: TR) -> OrchestratedResult<O>,
    failureCallback: (suspend (session: TS) -> OrchestratedResult<O>)?,
  ): OrchestratedLauncher<TS, PendingContract.Task<TR>, O> {
    check(!isCreated) {
      "Registering for task result should only be done at task initialisation time."
    }
    val ref =
      if (isOrchestrated) {
        pendingOrchestratedContractLauncherRef
      } else {
        pendingContractLauncherRef
      }
    val key = UniqueNodeRef(ref.asNodeRef(), taskResultLaunchers.size.toLong()).identity()
    check(key !in taskResultLaunchers) {
      "Task result handler for ${ref.identity()} is already registered under key $key"
    }
    val handler: OrchestratedTaskHandler<TS, PendingContract.Task<TR>, TR, O> =
      OrchestratedTaskHandler(
        sessionDeserializer = sessionDeserializer,
        resultDecoder = resultDeserializer,
        isOrchestrated = { isOrchestrated },
        prepare = PendingContract.Task<TR>::erase,
        estimatedCallbackRuntime = estimatedCallbackRuntime,
        callbackSource = { ref },
        callback = callback,
        failureCallback = failureCallback,
        callbackKey = key,
      )
    taskResultLaunchers[key] = handler
    return handler
  }

  /**
   * An override for task [registerForContractResult] which does not use a session.
   *
   * @param estimatedCallbackRuntime The estimated amount of time it will take for the callback to
   *   execute. This is not used for timeouts but user experience will be optimised when an accurate
   *   value is provided.
   * @see registerForContractResult
   */
  @Suppress("DEPRECATION")
  protected inline fun <TI, TR> registerForContractResult(
    contract: OnboardingTaskContract<TI, TR>,
    estimatedCallbackRuntime: Duration? = null,
    noinline failureCallback: (suspend () -> OrchestratedResult<O>)? = null,
    crossinline callback: suspend (result: TR) -> OrchestratedResult<O>,
  ): OrchestratedLauncher<PersistableUnit, TI, O> =
    registerForContractResult(
      PersistableUnit,
      contract,
      estimatedCallbackRuntime,
      failureCallback?.let { { failureCallback() } },
    ) { _, result ->
      callback(result)
    }

  /**
   * A specialised version of [registerForContractResult] which ensures that the launched
   * orchestrated [contract] fully resolves before unwrapping the result into the actual data type
   * for the [callback].
   *
   * All the requirements and limitations of regular [registerForContractResult] apply.
   *
   * @param estimatedCallbackRuntime The estimated amount of time it will take for the callback to
   *   execute. This is not used for timeouts but user experience will be optimised when an accurate
   *   value is provided.
   */
  @Suppress("DEPRECATION")
  @Deprecated("Use overloads without session and OnboardingTask.state() delegates instead.")
  protected fun <TS : Persistable, TI : Persistable, TR : Persistable> registerForContractResult(
    sessionDeserializer: PersistableDeserializer<TS>,
    contract: OrchestratedTaskContract<TI, TR>,
    estimatedCallbackRuntime: Duration? = null,
    failureCallback: (suspend (session: TS) -> OrchestratedResult<O>)? = null,
    callback: suspend (session: TS, result: TR) -> OrchestratedResult<O>,
  ): OrchestratedLauncher<TS, TI, O> =
    registerForContractResult(
      sessionDeserializer,
      contract,
      estimatedCallbackRuntime,
      failureCallback,
    ) { session: TS, orchestratedResult: OrchestratedResult<TR> ->
      require(orchestratedResult is OrchestratedResult.Result) {
        "Orchestrated subtask did not return a result to the callback."
      }
      val result = orchestratedResult.result
      callback(session, result)
    }

  /**
   * An override for orchestrated task [registerForContractResult] which does not use a session.
   *
   * @param estimatedCallbackRuntime The estimated amount of time it will take for the callback to
   *   execute. This is not used for timeouts but user experience will be optimised when an accurate
   *   value is provided.
   * @see registerForContractResult
   */
  @Suppress("DEPRECATION")
  protected inline fun <TI : Persistable, TR : Persistable> registerForContractResult(
    contract: OrchestratedTaskContract<TI, TR>,
    estimatedCallbackRuntime: Duration? = null,
    noinline failureCallback: (suspend () -> OrchestratedResult<O>)? = null,
    crossinline callback: suspend (result: TR) -> OrchestratedResult<O>,
  ): OrchestratedLauncher<PersistableUnit, TI, O> =
    registerForContractResult(
      PersistableUnit,
      contract,
      estimatedCallbackRuntime,
      failureCallback?.let { { failureCallback() } },
    ) { _: PersistableUnit, result: TR ->
      callback(result)
    }

  /**
   * An override for [OrchestratedLauncher.launch] which does not use a session.
   *
   * @see OrchestratedLauncher.launch
   */
  protected fun <I> OrchestratedLauncher<PersistableUnit, I, O>.launch(input: I) =
    launch(PersistableUnit, input)

  /** A launcher used to launch onboarding nodes via orchestration. */
  sealed interface OrchestratedLauncher<S : Persistable, I, O : Persistable> {
    /** Launch a node represented by this launcher. */
    fun launch(session: S, input: I): OrchestratedResult<O>
  }

  /**
   * @param S session type.
   * @param I input type.
   * @param R intermediate result type.
   * @param O final output type.
   */
  private sealed interface OrchestratedHandler<S : Persistable, I, R, O : Persistable> :
    OrchestratedLauncher<S, I, O> {
    /** Execute the associated callback with the supplied [result]. */
    suspend fun executeCallback(
      session: PersistableBundle,
      result: R,
      failure: Boolean?,
    ): OrchestratedResult<O>
  }

  /**
   * A handler for orchestrated activity launches.
   *
   * @property contract a contract representing the requested activity launch.
   * @property callback a callback to invoke once the activity result is received. The callback must
   *   return an [OrchestratedResult], just like [runTask] which gives it all the same capabilities
   *   as regular [runTask] execution (e.g. launching further activities).
   */
  private inner class OrchestratedActivityHandler<S : Persistable, I, R, O : Persistable>(
    private val sessionDeserializer: PersistableDeserializer<S>,
    private val contract: OnboardingActivityApiContract<I, R>,
    private val estimatedCallbackRuntime: Duration?,
    private val callback: suspend (session: S, result: R) -> OrchestratedResult<O>,
    private val failureCallback: (suspend (session: S) -> OrchestratedResult<O>)?,
    private val callbackKey: String,
  ) : OrchestratedHandler<S, I, ActivityResult, O> {
    @SuppressLint("VisibleForTests")
    override fun launch(session: S, input: I): OrchestratedResult.StartActivityForResult =
      OrchestratedResult.StartActivityForResult(
        orchestrated = contract is OrchestratedActivityContract<*, *>,
        activity =
          ChainedContract.ActivityToTask(
            session = session.toPersistableBundle(),
            state = saveState(),
            target = contract.prepare(context, input).erase(),
            callbackRef = this@OrchestratedTask,
            callbackServiceIntent = this@OrchestratedTask.contract.taskServiceIntent,
            callbackMetadataStore = metadataStore,
            estimatedCallbackRuntime = estimatedCallbackRuntime,
            handlesFailure = failureCallback != null,
            callbackUserId = contract.getTargetUserId(input), // callback on the same user
            callbackKey = callbackKey,
          ),
      )

    /** Execute the associated callback with the supplied [result]. */
    override suspend fun executeCallback(
      session: PersistableBundle,
      result: ActivityResult,
      failure: Boolean?,
    ): OrchestratedResult<O> {
      val parsedSession = requireNotNull(sessionDeserializer.fromPersistableBundle(session))
      return if (failure == true) {
        failureCallback?.invoke(parsedSession) ?: error("No failure callback defined")
      } else {
        val parsedResult = contract.resultDecoder.encode(result)
        Log.d(tag, "Executing activity callback: key=$callbackKey result=$parsedResult")
        this.callback(parsedSession, parsedResult)
      }
    }
  }

  /**
   * A handler for orchestrated task launches.
   *
   * @property contract a contract representing the requested task launch.
   * @property callback a callback to invoke once the task result is received. The callback must
   *   return an [OrchestratedResult], just like [runTask] which gives it all the same capabilities
   *   as regular [runTask] execution (e.g. launching further tasks).
   */
  private inner class OrchestratedTaskHandler<S : Persistable, I, R, O : Persistable>(
    private val sessionDeserializer: PersistableDeserializer<S>,
    private val resultDecoder: Encoder<PersistableBundle, R>,
    private val isOrchestrated: (input: I) -> Boolean,
    private val prepare: (input: I) -> PendingContract.ErasedTask,
    private val estimatedCallbackRuntime: Duration?,
    private val callbackSource: (target: PendingContract.ErasedTask) -> NodeRef,
    private val callback: suspend (session: S, result: R) -> OrchestratedResult<O>,
    private val failureCallback: (suspend (session: S) -> OrchestratedResult<O>)?,
    private val callbackKey: String,
  ) : OrchestratedHandler<S, I, PersistableBundle, O> {
    constructor(
      sessionDeserializer: PersistableDeserializer<S>,
      contract: OnboardingTaskContract<I, R>,
      estimatedCallbackRuntime: Duration?,
      callback: suspend (session: S, result: R) -> OrchestratedResult<O>,
      failureCallback: (suspend (session: S) -> OrchestratedResult<O>)?,
      callbackKey: String,
    ) : this(
      sessionDeserializer = sessionDeserializer,
      resultDecoder = contract.resultDecoder,
      isOrchestrated = { contract is OrchestratedTaskContract<*, *> },
      prepare = { i -> contract.prepare(i).erase() },
      estimatedCallbackRuntime = estimatedCallbackRuntime,
      callbackSource = { it },
      callback = callback,
      failureCallback = failureCallback,
      callbackKey = callbackKey,
    )

    @SuppressLint("VisibleForTests")
    override fun launch(session: S, input: I): OrchestratedResult.StartTaskForResult {
      val target = prepare(input)
      return OrchestratedResult.StartTaskForResult(
        orchestrated = isOrchestrated(input),
        task =
          ChainedContract.TaskToTask(
            session = session.toPersistableBundle(),
            state = saveState(),
            target = target,
            callbackRef = this@OrchestratedTask,
            callbackServiceIntent = this@OrchestratedTask.contract.taskServiceIntent,
            callbackSource = callbackSource(target),
            callbackMetadataStore = metadataStore,
            estimatedCallbackRuntime = estimatedCallbackRuntime,
            handlesFailure = failureCallback != null,
            callbackUserId = target.targetUserId, // callback on the same user
            callbackKey = callbackKey,
          ),
      )
    }

    /** Execute the associated callback with the supplied [result]. */
    override suspend fun executeCallback(
      session: PersistableBundle,
      result: PersistableBundle,
      failure: Boolean?,
    ): OrchestratedResult<O> {
      val parsedSession = requireNotNull(sessionDeserializer.encode(session))
      return if (failure == true) {
        failureCallback?.invoke(parsedSession) ?: error("No failure callback defined")
      } else {
        val parsedResult = resultDecoder.encode(result)
        Log.d(tag, "Executing task callback: key=$callbackKey result=$parsedResult")
        this.callback(parsedSession, parsedResult)
      }
    }
  }

  companion object {
    /** A [NodeRef] used internally to index registered [PendingContract] launchers. */
    @OptIn(InternalOnboardingApi::class)
    private val pendingContractLauncherRef =
      NodeRef(ComponentRef("com.android.onboarding"), "OrchestratedTaskPendingCallback").asNodeRef()
    /**
     * A [NodeRef] used internally to index registered [PendingContract] launchers for orchestrated
     * subtasks.
     */
    @OptIn(InternalOnboardingApi::class)
    private val pendingOrchestratedContractLauncherRef =
      NodeRef(ComponentRef("com.android.onboarding"), "OrchestratedTaskPendingOrchestratedCallback")
        .asNodeRef()

    /** A constant for short callback runtimes. */
    val CALLBACK_SHORT = 500.milliseconds
  }
}
