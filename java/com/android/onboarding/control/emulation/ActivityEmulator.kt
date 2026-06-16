package com.android.onboarding.control.emulation

import android.content.Intent
import com.android.onboarding.contracts.OnboardingActivityApiContract
import com.android.onboarding.control.OrchestratedResult
import com.android.onboarding.utils.persistable.Persistable

/** [LifecycleEmulator] for [Activity] classes. */
open class ActivityEmulator<
  ContractT : OnboardingActivityApiContract<Intent, *>,
  ResultT : Persistable,
  LogicT : ActivityLogic<ContractT, ResultT>,
>(logic: LogicT) : LifecycleEmulator<OrchestratedResult<ResultT>, LogicT>(logic) {

  override fun start() {
    logic.context = context.applicationContext
    logic.intent = intent
    logic.task = task

    logic.onCreate(null)
    logic.onStart()
    logic.onResume()
  }

  override fun stop() {
    logic.onPause()
    logic.onStop()
    // Skip instance state and destroying of view
    logic.onDestroy()
  }
}
