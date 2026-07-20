package com.android.onboarding.contracts.setupwizard.orchestrator

import android.content.ComponentName
import com.android.onboarding.common.SETUP_WIZARD
import com.android.onboarding.contracts.annotations.ForegroundOnboardingNode
import com.android.onboarding.contracts.annotations.OnboardingNode

/**
 * Orchestrator for SetupWizard.
 *
 * This contract launches `ComposableSpinnerWaitingScreenActivity`.
 */
@OnboardingNode(
  component = SETUP_WIZARD,
  name = "ComposableSpinnerWaitingScreen",
  foreground = ForegroundOnboardingNode(uiType = ForegroundOnboardingNode.UiType.LOADING),
)
object ComposableSpinnerWaitingScreenContract : SetupWizardOrchestratorContract() {
  override val activityComponentName =
    ComponentName(
      "com.google.android.setupwizard",
      "com.google.android.setupwizard.waiting.ComposableSpinnerWaitingScreenActivity",
    )
  override val intentAction = null
}
