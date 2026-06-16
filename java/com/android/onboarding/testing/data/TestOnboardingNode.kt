package com.android.onboarding.testing.data

import com.android.onboarding.nodes.NodeRef
import com.android.onboarding.nodes.UniqueNodeRef
import com.android.onboarding.utils.persistable.Persistable
import com.android.onboarding.utils.persistable.PersistableDeserializer

/**
 * A common abstraction for implementations that can be applied to both, [TestOnboardingActivity]
 * and [TestOnboardingTask] allowing for common implementation of execution regardless of the
 * container.
 *
 * @see TestOnboardingNodeContract
 */
interface TestOnboardingNode<I : Persistable, O : Persistable> : UniqueNodeRef {
  /**
   * Execute the node and produce the result.
   *
   * Returning null result will skip finishing the node.
   */
  suspend fun execute(input: I): O?
}

/**
 * A stricter version of [TestOnboardingNode] which demands a result to be returned for all
 * executions.
 *
 * @see TestOnboardingNodeContract
 */
interface StrictTestOnboardingNode<I : Persistable, O : Persistable> : TestOnboardingNode<I, O> {
  /** Execute the node and produce the result. */
  override suspend fun execute(input: I): O
}

/**
 * A common base to standardise contract implementations between both, [TestOnboardingTaskContract]
 * and [TestOnboardingTaskContract].
 *
 * @see TestOnboardingNode
 * @see StrictTestOnboardingNode
 */
interface TestOnboardingNodeContract<I : Persistable, O : Persistable> : NodeRef {
  /** A handler for [I] serialization. */
  val inputDeserializer: PersistableDeserializer<I>

  /** A handler for [O] serialization. */
  val outputDeserializer: PersistableDeserializer<O>
}
