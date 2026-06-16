package com.android.onboarding.tasks.testing

import com.android.onboarding.tasks.OnboardingTaskContract
import com.android.onboarding.testing.recursiveReflectionEquals
import com.google.common.truth.Truth.assertThat

/** Assert that a contract's arguments encode correctly. */
fun <I> assertArgumentEncodesCorrectly(contract: OnboardingTaskContract<I, *>, argument: I) {
  val encoded = contract.encodeArgs(argument)
  val out = contract.extractArgs(encoded)

  assertThat(recursiveReflectionEquals(out, argument)).isTrue()
}

/** Assert that a contract's result encodes correctly. */
fun <O> assertReturnValueEncodesCorrectly(contract: OnboardingTaskContract<*, O>, value: O) {
  val encoded = contract.encodeResult(value)
  val out = contract.resultDecoder.encode(encoded)

  assertThat(recursiveReflectionEquals(out, value)).isTrue()
}
