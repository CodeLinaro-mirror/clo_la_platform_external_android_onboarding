package com.android.onboarding.activity

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import com.android.onboarding.contracts.OnboardingActivityApiContract
import com.android.onboarding.control.emulation.ActivityLogic
import com.android.onboarding.utils.persistable.Persistable
import com.android.onboarding.versions.DefaultOnboardingChanges
import com.android.onboarding.versions.OnboardingChanges
import com.android.onboarding.versions.annotations.ChangeRadius
import com.android.onboarding.versions.annotations.ValidChangeId

/**
 * Replacement for [Activity] used during migration to using background tasks.
 *
 * This should be used alongside [ActivityLogic].
 *
 * See ___ for instructions.
 */
abstract class ActivityDuringBackgroundMigration<
  ActivityContractT : OnboardingActivityApiContract<Intent, *>,
  ResultT : Persistable,
  LogicT : ActivityLogic<ActivityContractT, ResultT>,
>
constructor(
  private val logic: LogicT,
  @ValidChangeId(allowedChangeRadii = [ChangeRadius.SINGLE_COMPONENT])
  private val useLogicClassChangeId: Long,
) : Activity() {

  private var onboardingChanges: OnboardingChanges? = null

  /** True if the [ActivityDuringBackgroundMigration] subclass should execute the logic itself. */
  private val shouldExecuteDirectlyInActivity: Boolean by lazy {
    !(onboardingChanges?.currentProcessSupportsChange(useLogicClassChangeId) ?: false)
  }

  /** True if the [ActivityDuringBackgroundMigration] subclass should execute the logic itself. */
  protected fun shouldExecuteDirectlyInActivity() = shouldExecuteDirectlyInActivity

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    logic.activity = this
    logic.context = this
    logic.intent = intent
    onboardingChanges = DefaultOnboardingChanges(this)
    if (shouldExecuteDirectlyInActivity) {
      return
    } else {
      logic.onCreate(savedInstanceState)
    }
  }
}
