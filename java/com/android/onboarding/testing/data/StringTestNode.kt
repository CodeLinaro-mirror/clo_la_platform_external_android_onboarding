package com.android.onboarding.testing.data

import com.android.onboarding.contracts.annotations.BackgroundOnboardingNode
import com.android.onboarding.contracts.annotations.ForegroundOnboardingNode
import com.android.onboarding.contracts.annotations.OnboardingNode
import com.android.onboarding.utils.persistable.PersistableString
import kotlin.reflect.KClass

/**
 * A common base for both [StringTestActivityContract] and [StringTestTaskContract].
 *
 * @see StringTestNode
 */
interface StringTestNodeContract : TestOnboardingNodeContract<PersistableString, PersistableString>

/**
 * A common base for both [StringTestActivity] and [StringTestTask].
 *
 * @see StringTestNodeContract
 */
interface StringTestNode : StrictTestOnboardingNode<PersistableString, PersistableString> {
  override suspend fun execute(input: PersistableString): PersistableString = input
}

/**
 * A simple contract which uses [PersistableString] for both inputs and outputs.
 *
 * @param activity the activity class to launch with this contract. By default it will launch
 *   [StringTestActivity].
 */
@OnboardingNode(
  name = StringTestActivityContract.NAME,
  component = StringTestActivityContract.COMPONENT,
  foreground = ForegroundOnboardingNode(uiType = ForegroundOnboardingNode.UiType.HOST),
)
open class StringTestActivityContract(
  activity: KClass<out TestOnboardingActivity<PersistableString, PersistableString>> =
    StringTestActivity::class
) :
  MatchingTestOnboardingActivityContract<PersistableString>(activity, PersistableString),
  StringTestNodeContract {
  @OnboardingNode(
    name = StringTestActivityContract.NAME,
    component = StringTestActivityContract.COMPONENT,
    foreground = ForegroundOnboardingNode(uiType = ForegroundOnboardingNode.UiType.HOST),
  )
  companion object : StringTestActivityContract() {
    /** [StringTestActivityContract.nodeName] */
    const val NAME = "StringTestActivity"

    /** [StringTestActivityContract.nodeComponent] */
    const val COMPONENT = D.COMPONENT

    /** Build an instance of [StringTestActivityContract] routing to [A]. */
    inline operator fun <
      reified A : TestOnboardingActivity<PersistableString, PersistableString>
    > invoke() = StringTestActivityContract(A::class)
  }
}

/**
 * A simple implementation of [StringTestActivityContract] which sets the result to the [argument]
 * and finishes.
 */
class StringTestActivity :
  TestOnboardingActivity<PersistableString, PersistableString>(StringTestActivityContract),
  StringTestNode

/** A simple contract which uses [PersistableString] for both inputs and outputs. */
@OnboardingNode(
  name = StringTestTaskContract.NAME,
  component = StringTestTaskContract.COMPONENT,
  background = BackgroundOnboardingNode(),
)
open class StringTestTaskContract :
  MatchingTestOnboardingTaskContract<PersistableString>(PersistableString), StringTestNodeContract {
  @OnboardingNode(
    name = StringTestTaskContract.NAME,
    component = StringTestTaskContract.COMPONENT,
    background = BackgroundOnboardingNode(),
  )
  companion object : StringTestTaskContract() {
    /** [StringTestTaskContract.nodeName] */
    const val NAME = "StringTestTask"

    /** [StringTestTaskContract.nodeComponent] */
    const val COMPONENT = D.COMPONENT
  }
}

/**
 * A simple implementation of [StringTestTaskContract] which sets the result to the input and
 * finishes.
 */
open class StringTestTask :
  TestOnboardingTask<PersistableString, PersistableString>(StringTestTaskContract), StringTestNode
