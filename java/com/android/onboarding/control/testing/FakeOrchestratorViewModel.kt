package com.android.onboarding.control.testing

import android.app.Application
import android.content.Intent
import androidx.lifecycle.SavedStateHandle
import com.android.onboarding.control.AssociatedOnboardingMetadataStore
import com.android.onboarding.control.Orchestrator
import com.android.onboarding.control.OrchestratorViewModel
import com.android.onboarding.pending.PendingContract
import com.android.onboarding.tasks.OnboardingTaskManager
import com.android.onboarding.utils.StableEquality
import com.android.onboarding.utils.persistable.Persistable
import com.android.onboarding.versions.MutableOnboardingChanges
import kotlin.coroutines.CoroutineContext

/** An [OrchestratorViewModel] for use in tests. */
class FakeOrchestratorViewModel<ResultT : Persistable, ContextT>(
  application: Application,
  taskManager: OnboardingTaskManager,
  onboardingChanges: MutableOnboardingChanges,
  override val orchestrator: Orchestrator<ResultT, ContextT>,
  dispatcher: CoroutineContext,
  state: SavedStateHandle = SavedStateHandle(),
) :
  OrchestratorViewModel<ResultT, ContextT>(
    application,
    taskManager,
    onboardingChanges,
    state,
    dispatcher,
  ) where ContextT : Persistable, ContextT : StableEquality {

  /** The action to be returned when [onNoNextAction] is called. */
  var onNoNextActionForegroundAction: PendingContract.Activity<*>? = null
  /** Set to true when [onNoNextAction] is called. */
  var hasFoundNoNextAction = false
  /** Set to the taskIdentity that was passed to [clearMetadataCalledForTaskIdentity] last. */
  var clearMetadataCalledForTaskIdentity: String? = null
  /** Set to the result code that was passed to [handleCustomActivityResult] last. */
  var customActivityResultCode: Int? = null

  /** The value for [isWaitingForBackgroundWork]. */
  var isWaitingForExemptedBackgroundWorkValue = false

  override val isWaitingForExemptedBackgroundWork
    get() = isWaitingForExemptedBackgroundWorkValue

  override fun onNoNextAction(): PendingContract.Activity<*>? {
    hasFoundNoNextAction = true

    return onNoNextActionForegroundAction
  }

  val proxyMutableNextToast = super.mutableNextToast

  public override fun clearMetadataEqualToOrNewerThanTask(taskIdentity: String?) {
    // Save value for testing purposes
    clearMetadataCalledForTaskIdentity = taskIdentity
  }

  // Expose isProgressBeingMade for testing purposes
  val proxyIsProgressBeingMade
    @SuppressWarnings("VisibleForTests") // This is for tests
    get() = isProgressBeingMade()

  var onNewMetadataAssociatedOnboardingMetadataStore: AssociatedOnboardingMetadataStore? = null

  override fun onNewMetadata(associatedOnboardingMetadataStore: AssociatedOnboardingMetadataStore) {
    onNewMetadataAssociatedOnboardingMetadataStore = associatedOnboardingMetadataStore
  }

  override fun handleCustomActivityResult(
    requestCode: Int,
    resultCode: Int,
    data: Intent?,
  ): Boolean =
    if (requestCode == CUSTOM_ACTIVITY_REQUEST_CODE) {
      customActivityResultCode = resultCode
      true
    } else {
      false
    }

  companion object {
    const val CUSTOM_ACTIVITY_REQUEST_CODE = 10000
  }
}
