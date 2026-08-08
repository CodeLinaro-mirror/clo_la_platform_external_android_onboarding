package com.android.onboarding.sample.onboarding

import com.android.onboarding.common.annotations.OnboardingComponent
import com.android.onboarding.contracts.annotations.InternalOnboardingApi
import com.android.onboarding.nodes.ComponentRef

@OnboardingComponent(
  name = "My Component",
  packageName = "com.android.onboarding.sample",
  subName = "sample",
)
const val MY_COMPONENT = "com.android.onboarding.sample/sample"

@OptIn(InternalOnboardingApi::class) val MY_COMPONENT_REF = ComponentRef(MY_COMPONENT)
