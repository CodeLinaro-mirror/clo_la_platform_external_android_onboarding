package com.android.onboarding.sample.onboarding

import android.content.Intent
import androidx.activity.result.ActivityResult
import com.android.onboarding.contracts.OnboardingActivityApiContract
import com.android.onboarding.control.OrchestratedTask
import com.android.onboarding.control.OrchestratedTaskContract
import com.android.onboarding.utils.persistable.PersistableIntent
import com.android.onboarding.wizardmanager.actions.PersistableWizardResult

abstract class WizardTaskContract :
  OrchestratedTaskContract<PersistableIntent, PersistableWizardResult>() {
  override val inputType = PersistableIntent
  override val outputType = PersistableWizardResult
}

typealias WizardTask =
  OrchestratedTask<PersistableIntent, PersistableWizardResult, WizardTaskContract>

abstract class WizardActivityContract : OnboardingActivityApiContract<Unit, Intent>() {
  override fun performExtractArgument(intent: Intent) = Unit

  override fun performParseResult(result: ActivityResult): Intent = result.data ?: Intent()
}
