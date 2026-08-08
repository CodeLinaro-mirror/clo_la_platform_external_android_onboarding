package com.android.onboarding.sample.onboarding.impl

import android.app.Activity
import android.util.Log
import com.android.onboarding.control.OrchestratedResult
import com.android.onboarding.sample.TAG
import com.android.onboarding.sample.onboarding.WizardTask
import com.android.onboarding.sample.onboarding.contracts.HelloWorldWizardTaskContract
import com.android.onboarding.utils.persistable.PersistableIntent
import com.android.onboarding.wizardmanager.actions.PersistableWizardResult

class HelloWorldWizardTask : WizardTask() {
  override val contract = HelloWorldWizardTaskContract

  override suspend fun runTask(
    input: PersistableIntent
  ): OrchestratedResult<PersistableWizardResult> {
    Log.i(TAG, "HelloWorldWizardTask: Hello World!")
    return result(PersistableWizardResult(resultCode = Activity.RESULT_OK, intent = null))
  }
}
