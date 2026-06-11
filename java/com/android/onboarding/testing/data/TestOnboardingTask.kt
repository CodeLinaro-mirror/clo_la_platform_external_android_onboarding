package com.android.onboarding.testing.data

import android.os.PersistableBundle
import com.android.onboarding.contracts.annotations.InterruptReason
import com.android.onboarding.tasks.ContextAwareOnboardingTask
import com.android.onboarding.tasks.OnboardingTaskContract
import com.android.onboarding.utils.logging.OnboardingLog as Log
import com.android.onboarding.utils.persistable.Persistable
import com.android.onboarding.utils.persistable.PersistableDeserializer
import com.android.onboarding.utils.persistable.toPersistableBundle
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope

/**
 * A base for all test tasks which removes basic boilerplate.
 *
 * Implementations should override [execute] method, which will be called at the end of [runTask] to
 * obtain result and finish a task with it.
 */
abstract class TestOnboardingTask<I : Persistable, O : Persistable>(
  override val contract: OnboardingTaskContract<I, O>
) :
  ContextAwareOnboardingTask<I, O, OnboardingTaskContract<I, O>>(), StrictTestOnboardingNode<I, O> {
  /** Current execution of the task. */
  protected var execution: Job? = null
    private set

  override suspend fun runTask(input: I): O = coroutineScope {
    val execution = async { execute(input) }
    this@TestOnboardingTask.execution = execution
    val result = execution.await()
    this@TestOnboardingTask.execution = null
    return@coroutineScope result
  }
}

abstract class TestOnboardingTaskContract<I : Persistable, O : Persistable>(
  override val inputDeserializer: PersistableDeserializer<I>,
  override val outputDeserializer: PersistableDeserializer<O>,
) : OnboardingTaskContract<I, O>(), TestOnboardingNodeContract<I, O> {

  override fun performEncodeArgs(taskArgs: I) = inputDeserializer.toPersistableBundle(taskArgs)

  override fun performExtractArgs(bundle: PersistableBundle) =
    inputDeserializer.fromPersistableBundle(bundle)

  override fun performExtractResult(bundle: PersistableBundle) =
    outputDeserializer.fromPersistableBundle(bundle)

  override fun performEncodeResult(taskResult: O) =
    outputDeserializer.toPersistableBundle(taskResult)

  /**
   * Builds an ad-hoc task referencing this contract. Supports interruptions as specified in
   * [BackgroundOnboardingNode.acceptsInterrupts][com.android.onboarding.contracts.annotations.BackgroundOnboardingNode.acceptsInterrupts]
   * by the contract.
   */
  fun asTask(execution: suspend TestOnboardingTask<I, O>.(I) -> O) =
    object : TestOnboardingTask<I, O>(this) {
      private inline val tag
        get() = "TestOnboardingTask(${identity()})"

      override suspend fun execute(input: I): O = execution(input)

      override suspend fun onInterrupt(reason: InterruptReason) {
        if (!contract.canAcceptInterrupt(reason)) {
          Log.w(tag, "Interrupt reason $reason not accepted ($this)")
          return
        }
        if (this.execution == null) {
          Log.i(tag, "Task not executing, nothing to interrupt with reason $reason ($this)")
        }
        this.execution?.cancel("Interrupted with reason $reason")
      }
    }
}

abstract class MatchingTestOnboardingTaskContract<T : Persistable>(
  deserializer: PersistableDeserializer<T>
) : TestOnboardingTaskContract<T, T>(deserializer, deserializer)
