package com.android.onboarding.control

import com.android.onboarding.contracts.OnboardingActivityApiContract
import com.android.onboarding.tasks.OnboardingTaskContract

/**
 * Marker interface used to mark a class which is intended to be executed either within a UI or from
 * a background task.
 *
 * Using this annotation will trigger compile-time checks that the contracts are compatible (for
 * example, that they return the same results).
 */
interface HybridLogic<
  ActivityContractT : OnboardingActivityApiContract<*, *>,
  TaskContractT : OnboardingTaskContract<*, *>,
>
