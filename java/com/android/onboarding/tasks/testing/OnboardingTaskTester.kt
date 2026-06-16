package com.android.onboarding.tasks.testing

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.android.onboarding.contracts.annotations.InternalOnboardingApi
import com.android.onboarding.tasks.OnboardingTask
import com.android.onboarding.tasks.OnboardingTaskManagerServiceBinder
import com.android.onboarding.tasks.OnboardingTaskState
import kotlin.coroutines.CoroutineContext
import kotlin.test.assertIs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking

/**
 * Helper class used for testing [OnboardingTask] instances.
 *
 * @see OnboardingTaskRunner
 */
@OptIn(InternalOnboardingApi::class)
class OnboardingTaskTester(private val binder: OnboardingTaskManagerServiceBinder) {
  constructor(
    context: Context = ApplicationProvider.getApplicationContext(),
    coroutineContext: CoroutineContext,
  ) : this(
    FakeOnboardingTaskManagerServiceBinder(
      context,
      CoroutineScope(coroutineContext + SupervisorJob()),
    )
  )

  @Deprecated("Use CoroutineContext variant.")
  constructor(
    context: Context = ApplicationProvider.getApplicationContext(),
    scope: CoroutineScope = CoroutineScope(Dispatchers.Default),
  ) : this(context, scope.coroutineContext)

  /**
   * Run a blocking [action] with this binder using the same [CoroutineScope] as the one used by the
   * tasks executed by this tester.
   */
  fun <O> blocking(action: suspend OnboardingTaskTester.() -> O) =
    runBlocking(binder.coroutineScope.coroutineContext) { action() }

  /**
   * Run a task and return the [OnboardingTaskState].
   *
   * In general, you should prefer [runTaskAndSucceed] or [runTaskAndFail], as you rarely have a
   * test where you don't know if you expect a success or a failure.
   */
  suspend fun <I, O> runTaskRaw(task: OnboardingTask<I, O, *>, input: I): OnboardingTaskState<O> {
    binder.initialiseTask(task)
    return task.execute(binder.applicationContext, task.contract.inputEncoder.encode(input))
  }

  /**
   * Run a task expecting success and return the output.
   *
   * This will fail the test if the task fails.
   */
  suspend fun <I, O> runTaskAndSucceed(task: OnboardingTask<I, O, *>, input: I): O {
    val output = runTaskRaw(task, input)
    assertIs<OnboardingTaskState.Success<O>>(output)
    return output.result
  }

  suspend fun <O> runTaskAndSucceed(task: OnboardingTask<Unit, O, *>) =
    runTaskAndSucceed(task, Unit)

  /**
   * Run a task expecting failure and return the failure state.
   *
   * This will fail the test if the task does not fail.
   */
  suspend fun <I, O> runTaskAndFail(
    task: OnboardingTask<I, O, *>,
    input: I,
  ): OnboardingTaskState.Failure<O> {
    val output = runTaskRaw(task, input)
    assertIs<OnboardingTaskState.Failure<O>>(output)
    return output
  }

  suspend fun <O> runTaskAndFail(task: OnboardingTask<Unit, O, *>) = runTaskAndFail(task, Unit)
}
