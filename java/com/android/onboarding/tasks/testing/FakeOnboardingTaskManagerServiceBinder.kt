package com.android.onboarding.tasks.testing

import android.content.Context
import android.os.DeadObjectException
import android.os.PersistableBundle
import android.os.TransactionTooLargeException
import com.android.onboarding.contracts.annotations.InternalOnboardingApi
import com.android.onboarding.nodes.ComponentRef
import com.android.onboarding.process.KeepAliveManager
import com.android.onboarding.process.NoOpKeepAliveManager
import com.android.onboarding.tasks.ErasedOnboardingTaskState
import com.android.onboarding.tasks.ErasedOnboardingTaskToken
import com.android.onboarding.tasks.IGetTaskStateListener
import com.android.onboarding.tasks.IOnboardingTaskManagerServiceListener
import com.android.onboarding.tasks.OnboardingTask
import com.android.onboarding.tasks.OnboardingTaskManager
import com.android.onboarding.tasks.OnboardingTaskManagerServiceBinder
import com.android.onboarding.tasks.security.NoOpTaskPermissionManager
import com.android.onboarding.tasks.security.TaskPermissionManager
import com.android.onboarding.tasks.service.IObserver
import com.android.onboarding.tasks.service.IObserverHandle
import com.android.onboarding.tasks.service.IPersistableBundleStream
import com.android.onboarding.tasks.service.IResultCallback
import com.android.onboarding.tasks.service.IUnitCallback
import com.android.onboarding.testing.data.D
import com.android.onboarding.utils.datasplitter.isTooLargeForTransaction
import com.android.onboarding.versions.DefaultOnboardingChanges
import com.android.onboarding.versions.OnboardingChanges
import java.util.function.Supplier
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.plus

/**
 * Fake implementation of [OnboardingTaskManagerServiceBinder].
 *
 * The constructor has no-op or default initial values for convenience.
 *
 * @param throwDeadObjectExceptionInCalls Throws a [DeadObjectException] for all API.
 */
@OptIn(InternalOnboardingApi::class)
class FakeOnboardingTaskManagerServiceBinder(
  contextProvider: Supplier<Context>,
  tasks: Collection<Supplier<out OnboardingTask<*, *, *>>> = setOf(),
  taskPermissionManager: TaskPermissionManager = NoOpTaskPermissionManager(),
  keepAliveManager: KeepAliveManager = NoOpKeepAliveManager(contextProvider),
  coroutineScope: CoroutineScope,
  onboardingChangesSupplier: Supplier<OnboardingChanges> = Supplier {
    DefaultOnboardingChanges(contextProvider.get())
  },
  private var throwDeadObjectExceptionInCalls: Boolean = false,
  component: ComponentRef = D.COMPONENT_REF,
  otm: OnboardingTaskManager =
    FakeOnboardingTaskManager(
      onboardingChanges = onboardingChangesSupplier.get(),
      component = component.nodeComponent,
      coroutineScope = coroutineScope,
    ),
) :
  OnboardingTaskManagerServiceBinder(
    component,
    contextProvider,
    tasks,
    taskPermissionManager,
    keepAliveManager,
    coroutineScope + CoroutineName("FakeOnboardingTaskManagerServiceBinder"),
    onboardingChangesSupplier,
    otm =
      object : ReadWriteProperty<Any?, OnboardingTaskManager> {
        override fun getValue(thisRef: Any?, property: KProperty<*>): OnboardingTaskManager = otm

        override fun setValue(thisRef: Any?, property: KProperty<*>, value: OnboardingTaskManager) =
          Unit
      },
  ) {
  @JvmOverloads
  constructor(
    context: Context,
    coroutineScope: CoroutineScope,
    onboardingChanges: OnboardingChanges = DefaultOnboardingChanges(context),
    otm: OnboardingTaskManager =
      FakeOnboardingTaskManager(
        onboardingChanges = onboardingChanges,
        coroutineScope = coroutineScope,
      ),
  ) : this(
    contextProvider = { context },
    onboardingChangesSupplier = { onboardingChanges },
    coroutineScope = coroutineScope,
    otm = otm,
  )

  override fun startTaskAsync(
    token: IPersistableBundleStream,
    input: IPersistableBundleStream,
    callback: IUnitCallback,
  ) {
    if (throwDeadObjectExceptionInCalls) throw DeadObjectException()
    return super.startTaskAsync(token, input, callback)
  }

  override fun getTaskStateAsync(token: IPersistableBundleStream, callback: IResultCallback) {
    if (throwDeadObjectExceptionInCalls) throw DeadObjectException()
    return super.getTaskStateAsync(token, callback)
  }

  override fun getTaskMetadataAsync(token: IPersistableBundleStream, callback: IResultCallback) {
    if (throwDeadObjectExceptionInCalls) throw DeadObjectException()
    return super.getTaskMetadataAsync(token, callback)
  }

  override fun observeTaskMetadata(
    token: IPersistableBundleStream,
    observer: IObserver,
  ): IObserverHandle {
    if (throwDeadObjectExceptionInCalls) throw DeadObjectException()
    return super.observeTaskMetadata(token, observer)
  }

  override fun interruptTaskAsync(
    token: IPersistableBundleStream,
    reason: IPersistableBundleStream,
    callback: IUnitCallback,
  ) {
    if (throwDeadObjectExceptionInCalls) throw DeadObjectException()
    return super.interruptTaskAsync(token, reason, callback)
  }

  override fun awaitTaskCompletionAsync(
    token: IPersistableBundleStream,
    callback: IResultCallback,
  ) {
    if (throwDeadObjectExceptionInCalls) throw DeadObjectException()
    return super.awaitTaskCompletionAsync(token, callback)
  }

  override fun observeTaskState(
    token: IPersistableBundleStream,
    observer: IObserver,
  ): IObserverHandle {
    if (throwDeadObjectExceptionInCalls) throw DeadObjectException()
    return super.observeTaskState(token, observer)
  }

  @Deprecated("Use startTaskAsync", replaceWith = ReplaceWith("startTaskAsync"))
  override fun startTask(token: ErasedOnboardingTaskToken, bundle: PersistableBundle): Boolean {
    if (throwDeadObjectExceptionInCalls) {
      throw DeadObjectException()
    }
    if (bundle.isTooLargeForTransaction()) {
      throw TransactionTooLargeException()
    }
    @Suppress("DEPRECATION") // Compat API
    return super.startTask(token, bundle)
  }

  @Deprecated("Use getTaskStateWithCallback which supports restoring task states from disk.")
  override fun getTaskState(token: ErasedOnboardingTaskToken): ErasedOnboardingTaskState {
    if (throwDeadObjectExceptionInCalls) {
      throw DeadObjectException()
    }
    @Suppress("DEPRECATION") // Compat API
    return super.getTaskState(token)
  }

  @Deprecated("Use getTaskStateAsync", replaceWith = ReplaceWith("getTaskStateAsync"))
  override fun getTaskStateWithCallback(
    token: ErasedOnboardingTaskToken,
    listener: IGetTaskStateListener,
  ) {
    if (throwDeadObjectExceptionInCalls) {
      throw DeadObjectException()
    }
    @Suppress("DEPRECATION") // Compat API
    super.getTaskStateWithCallback(token, listener)
  }

  @Deprecated("Use getTaskMetadataAsync", replaceWith = ReplaceWith("getTaskMetadataAsync"))
  override fun getTaskMetadata(token: ErasedOnboardingTaskToken): PersistableBundle {
    if (throwDeadObjectExceptionInCalls) throw DeadObjectException()
    @Suppress("DEPRECATION") // Compat API
    return super.getTaskMetadata(token)
  }

  @Deprecated("Use interruptTaskAsync", replaceWith = ReplaceWith("interruptTaskAsync"))
  override fun interrupt(token: ErasedOnboardingTaskToken, reason: PersistableBundle) {
    if (throwDeadObjectExceptionInCalls) {
      throw DeadObjectException()
    }
    if (reason.isTooLargeForTransaction()) {
      throw TransactionTooLargeException()
    }
    @Suppress("DEPRECATION") // Compat API
    super.interrupt(token, reason)
  }

  @Deprecated("Use awaitTaskCompletionAsync", replaceWith = ReplaceWith("awaitTaskCompletionAsync"))
  override fun waitForCompleted(
    token: ErasedOnboardingTaskToken,
    listener: IOnboardingTaskManagerServiceListener,
  ) {
    if (throwDeadObjectExceptionInCalls) {
      throw DeadObjectException()
    }

    @Suppress("DEPRECATION") // Compat API
    super.waitForCompleted(token, listener)
  }

  @Deprecated("Use observeTaskMetadata", replaceWith = ReplaceWith("observeTaskMetadata"))
  override fun listenForTaskMetadataChanges(
    token: ErasedOnboardingTaskToken,
    listener: IOnboardingTaskManagerServiceListener,
  ) {
    if (throwDeadObjectExceptionInCalls) {
      throw DeadObjectException()
    }
    @Suppress("DEPRECATION") // Compat API
    super.listenForTaskMetadataChanges(token, listener)
  }
}
