package com.android.onboarding.sample.onboarding.contracts

import com.android.onboarding.contracts.annotations.BackgroundOnboardingNode
import com.android.onboarding.contracts.annotations.OnboardingNode
import com.android.onboarding.sample.onboarding.MY_COMPONENT
import com.android.onboarding.sample.onboarding.WizardTaskContract

@OnboardingNode(
  component = MY_COMPONENT,
  name = "HelloWorldTask",
  background = BackgroundOnboardingNode(),
)
object HelloWorldWizardTaskContract : WizardTaskContract()
