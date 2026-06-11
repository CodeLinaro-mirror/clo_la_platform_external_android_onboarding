package com.android.onboarding.tasks.testing

import android.content.Context
import android.content.Intent
import android.os.PersistableBundle
import com.android.onboarding.contracts.annotations.InterruptReason
import com.android.onboarding.datastore.OnboardingDataStore
import com.android.onboarding.datastore.testing.FakeOnboardingDataStore
import com.android.onboarding.metadata.NonSensitiveString
import com.android.onboarding.metadata.OnboardingMetadataStore
import com.android.onboarding.nodes.NodeRef
import com.android.onboarding.process.KeepAliveManager
import com.android.onboarding.process.NoOpKeepAliveManager
import com.android.onboarding.tasks.CrossProcessTaskManager
import com.android.onboarding.tasks.ERROR_FAILED_BIND_TASK_SERVICE
import com.android.onboarding.tasks.OnboardingTask
import com.android.onboarding.tasks.OnboardingTaskContract
import com.android.onboarding.tasks.OnboardingTaskManager
import com.android.onboarding.tasks.OnboardingTaskManagerServiceBinder
import com.android.onboarding.tasks.OnboardingTaskState
import com.android.onboarding.tasks.OnboardingTaskToken
import com.android.onboarding.tasks.security.NoOpTaskPermissionManager
import com.android.onboarding.tasks.security.TaskPermissionManager
import com.android.onboarding.utils.logging.OnboardingLog as Log
import com.android.onboarding.versions.DefaultOnboardingChanges
import com.android.onboarding.versions.OnboardingChanges
import java.util.concurrent.ConcurrentHashMap
import java.util.function.Supplier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

private const val TAG = "FakeCrossProcessTaskManager"

/**
 * Fake implementation of [CrossProcessTaskManager] for use in tests to abstract away service
 * connection.
 *
 * This class performs actions with the [OnboardingTaskManagerServiceBinder] for the associated
 * token, configurable with [setServiceBinder].
 *
 * It records the service intents "bound" and the corresponding [OnboardingTaskManagerServiceBinder]
 * instances.
 */
class FakeCrossProcessTaskManager : CrossProcessTaskManager {
  /** A cached map mapping task [NodeRef] to the "bound" service [Intent]. */
  private val boundServiceIntentMap = ConcurrentHashMap<NodeRef.Stable, Intent>()
  private val localFailureTaskStates = ConcurrentHashMap<NodeRef.Stable, OnboardingTaskState<*>>()

  /**
   * A cached map mapping task [NodeRef.Stable] to the corresponding
   * [OnboardingTaskManagerServiceBinder] set via [setServiceBinder].
   */
  private val serviceBinderMap =
    ConcurrentHashMap<NodeRef.Stable, OnboardingTaskManagerServiceBinder>()

  private fun getServiceBinder(token: OnboardingTaskToken<*>): OnboardingTaskManagerServiceBinder? {
    val stableRef = token.asNodeRef()
    val serviceBinder = serviceBinderMap[stableRef]
    if (serviceBinder != null) {
      boundServiceIntentMap[stableRef] = token.taskServiceIntent
    } else {
      Log.w(
        TAG,
        "Fake OnboardingTaskManagerServiceBinder not registered for ${stableRef.identity()}! Registered service binders: $serviceBinderMap",
      )
    }
    return serviceBinder
  }

  override suspend fun startTask(token: OnboardingTaskToken<*>, input: PersistableBundle) {
    Log.i(TAG, "startTask: $token")
    val stableRef = token.asNodeRef()
    val binder = getServiceBinder(token)
    if (binder == null) {
      localFailureTaskStates[stableRef] =
        OnboardingTaskState.Failure(
          token,
          errorMessage = NonSensitiveString(ERROR_FAILED_BIND_TASK_SERVICE),
        )
      return
    }
    return binder.startTask(token, input)
  }

  override suspend fun <O> getTaskState(token: OnboardingTaskToken<O>): OnboardingTaskState<O> {
    Log.i(TAG, "getTaskState: $token")
    val stableRef = token.asNodeRef()

    localFailureTaskStates[stableRef]?.let {
      return it.resolve(token)
    }

    val binder =
      getServiceBinder(token)
        ?: return OnboardingTaskState.Failure(
          token,
          NonSensitiveString(ERROR_FAILED_BIND_TASK_SERVICE),
        )
    return binder.getTaskState(token)
  }

  override suspend fun getTaskMetadata(token: OnboardingTaskToken<*>): OnboardingMetadataStore {
    Log.i(TAG, "getTaskState: $token")
    val stableRef = token.asNodeRef()

    localFailureTaskStates[stableRef]?.let {
      return it.lastMetadata ?: OnboardingMetadataStore()
    }

    val binder = getServiceBinder(token) ?: return OnboardingMetadataStore()
    return binder.getTaskMetadata(token)
  }

  override fun <O> observeTaskState(token: OnboardingTaskToken<O>): Flow<OnboardingTaskState<O>> {
    Log.i(TAG, "observeTaskState: $token")
    val binder = getServiceBinder(token) ?: return emptyFlow()
    return binder.observeTaskState(token)
  }

  override suspend fun interruptTask(token: OnboardingTaskToken<*>, reason: InterruptReason) {
    Log.i(TAG, "interrupt: $token with $reason")
    val binder = getServiceBinder(token) ?: return
    binder.interruptTask(token, reason)
  }

  override suspend fun <O> awaitTaskCompletion(
    token: OnboardingTaskToken<O>
  ): OnboardingTaskState.Completed<O> {
    Log.i(TAG, "waitForCompleted: $token")
    val binder =
      getServiceBinder(token)
        ?: return OnboardingTaskState.Failure(
          token,
          errorMessage = NonSensitiveString(ERROR_FAILED_BIND_TASK_SERVICE),
        )
    return binder.awaitTaskCompletion(token)
  }

  override fun observeTaskMetadata(token: OnboardingTaskToken<*>): Flow<OnboardingMetadataStore> {
    Log.i(TAG, "getTaskMetadataFlow: $token")
    val binder = getServiceBinder(token) ?: return emptyFlow()
    return binder.observeTaskMetadata(token)
  }

  override fun close() {
    boundServiceIntentMap.clear()
    serviceBinderMap.clear()
    localFailureTaskStates.clear()
  }

  /** Clears the cached task states. */
  fun clearCachedTaskStates() {
    for (binder in serviceBinderMap.values) {
      binder.close()
    }
  }

  /** Reset the state of this manager. */
  fun reset() {
    boundServiceIntentMap.clear()
    serviceBinderMap.clear()
    localFailureTaskStates.clear()
  }

  /** Returns the processed service intent given a [token]. */
  fun getProcessedService(token: OnboardingTaskToken<*>): Intent? {
    val stableRef = token.asNodeRef()
    return boundServiceIntentMap[stableRef]
  }

  /**
   * Sets the [OnboardingTaskManagerServiceBinder] to be used for the given [nodeRef].
   *
   * This simulates a successful service binding for a given token. For example, to set up
   * cross-profile communication, this can be used to associate a token to a different app's service
   * binder.
   */
  fun setServiceBinder(nodeRef: NodeRef, serviceBinder: OnboardingTaskManagerServiceBinder) {
    val stableRef = nodeRef.asNodeRef()
    Log.i(TAG, "setServiceBinder for node: ${stableRef.identity()}")
    serviceBinderMap[stableRef] = serviceBinder
  }

  /**
   * Configures so that [tasks] will be registered and run on [taskManager].
   *
   * Tasks will be run by a newly constructed [OnboardingTaskManagerServiceBinder] under the hood,
   * which you can configure with optional [taskPermissionManager] and [keepAliveManager]
   * parameters.
   *
   * @param nonRegisteredContracts Contracts that have their node component configured correctly,
   *   but are not registered to the [taskManager]. These need to be specified explicitly because
   *   [FakeCrossProcessTaskManager] needs the contract for the [taskManager] to identify the
   *   non-registration.
   */
  fun configureTasksToBeHandledByOnboardingTaskManager(
    context: Context,
    taskManager: OnboardingTaskManager,
    tasks: Collection<Supplier<out OnboardingTask<*, *, *>>>,
    nonRegisteredContracts: Collection<OnboardingTaskContract<*, *>> = setOf(),
    taskPermissionManager: TaskPermissionManager = NoOpTaskPermissionManager(),
    keepAliveManager: KeepAliveManager = NoOpKeepAliveManager { context },
    coroutineScope: CoroutineScope,
    onboardingChanges: OnboardingChanges = DefaultOnboardingChanges(context),
    taskDataStore: OnboardingDataStore = FakeOnboardingDataStore(),
  ) {
    for (task in tasks) {
      val token = taskManager.generateToken(task.get().contract)
      setServiceBinder(
        token,
        OnboardingTaskManagerServiceBinder(
          component = token,
          { context },
          tasks,
          taskPermissionManager,
          keepAliveManager,
          coroutineScope,
          { onboardingChanges },
          taskDataStore,
        ),
      )
    }
    for (contract in nonRegisteredContracts) {
      val token = taskManager.generateToken(contract)
      setServiceBinder(
        token,
        OnboardingTaskManagerServiceBinder(
          component = token,
          { context },
          tasks,
          taskPermissionManager,
          keepAliveManager,
          coroutineScope,
          { onboardingChanges },
          taskDataStore,
        ),
      )
    }
  }
}
