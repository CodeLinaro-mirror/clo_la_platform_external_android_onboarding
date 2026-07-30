package com.android.onboarding.sample.onboarding.contracts

import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.activity.result.ActivityResult
import com.android.onboarding.contracts.annotations.ForegroundOnboardingNode
import com.android.onboarding.contracts.annotations.OnboardingNode
import com.android.onboarding.control.annotations.HasTaskAlternative
import com.android.onboarding.sample.onboarding.MY_COMPONENT
import com.android.onboarding.sample.onboarding.WizardActivityContract
import com.android.onboarding.sample.onboarding.impl.HelloWorldWizardActivity

@OnboardingNode(
  component = MY_COMPONENT,
  name = "HelloWorldTask",
  foreground = ForegroundOnboardingNode(ForegroundOnboardingNode.UiType.EDUCATION),
)
@HasTaskAlternative(HelloWorldWizardTaskContract::class)
object HelloWorldWizardActivityContract : WizardActivityContract() {
  override fun performCreateIntent(
    context: Context,
    arg: Unit,
  ): Intent = Intent(context, HelloWorldWizardActivity::class.java)

  override fun performSetResult(result: Intent): ActivityResult =
    ActivityResult(Activity.RESULT_OK, result)
}
