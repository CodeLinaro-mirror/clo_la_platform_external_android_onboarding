package com.android.onboarding.testing.data

import com.android.onboarding.contracts.annotations.BackgroundOnboardingNode
import com.android.onboarding.contracts.annotations.InterruptReason
import com.android.onboarding.contracts.annotations.OnboardingNode
import com.android.onboarding.utils.persistable.PersistableString
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay

sealed interface InterruptTestNode : StrictTestOnboardingNode<PersistableString, InterruptReason>

/**
 * A simple contract which accepts [InterruptReason.USER_CANCELLED] and outputs it if interrupted.
 * The [PersistableString] input is ignored.
 */
@OnboardingNode(
  name = InterruptTestTaskContract.NAME,
  component = InterruptTestTaskContract.COMPONENT,
  background = BackgroundOnboardingNode(acceptsInterrupts = [InterruptReason.USER_CANCELLED]),
)
open class InterruptTestTaskContract :
  TestOnboardingTaskContract<PersistableString, InterruptReason>(
    PersistableString,
    InterruptReason,
  ),
  TestOnboardingNodeContract<PersistableString, InterruptReason> {
  @OnboardingNode(
    name = InterruptTestTaskContract.NAME,
    component = InterruptTestTaskContract.COMPONENT,
    background = BackgroundOnboardingNode(acceptsInterrupts = [InterruptReason.USER_CANCELLED]),
  )
  companion object : InterruptTestTaskContract() {
    /** [InterruptTestTaskContract.nodeName] */
    const val NAME = "InterruptTestTask"

    /** [InterruptTestTaskContract.nodeComponent] */
    const val COMPONENT = D.COMPONENT
  }
}

/** A simple implementation of [InterruptTestTaskContract] which returns the interrupt reason. */
open class InterruptTestTask :
  TestOnboardingTask<PersistableString, InterruptReason>(InterruptTestTaskContract),
  InterruptTestNode {
  private var interruptReason: InterruptReason = InterruptReason.UNKNOWN

  override suspend fun onInterrupt(reason: InterruptReason) {
    interruptReason = reason
  }

  override suspend fun execute(input: PersistableString): InterruptReason {
    delay(500.milliseconds) // Give some time for interrupts
    return interruptReason
  }
}
