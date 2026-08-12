package com.android.onboarding.tasks.precalculation

import android.os.PersistableBundle
import com.android.onboarding.utils.persistable.Persistable
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.guava.await

/**
 * Async flavour for [PrecalculationTask] which does not use coroutines in its APIs meant to be used
 * by Java consumers only.
 */
@Deprecated(
  "This is only provided for legacy components," +
    " which cannot immediately implement onboarding tasks in kotlin.",
  ReplaceWith(
    expression = "PrecalculationTask",
    imports = ["com.android.onboarding.tasks.precalculation.PrecalculationTask"],
  ),
)
abstract class AsyncPrecalculationTask<
  O : Persistable,
  C : PrecalculationTaskContract,
  T : TypedPrecalculationTaskContract<C, O>,
> : PrecalculationTask<O, C, T>() {
  final override suspend fun runTaskWithExtras(intentExtras: PersistableBundle): O =
    runTaskAsync(intentExtras).await()

  final override suspend fun runTask(): O = runTaskAsync().await()

  /**
   * Async flavour for [OnboardingTask.runTask][com.android.onboarding.tasks.OnboardingTask.runTask]
   * which does not use coroutines in its APIs meant to be used by java consumers only.
   */
  protected open fun runTaskAsync(intentExtras: PersistableBundle): ListenableFuture<O> =
    runTaskAsync()

  /**
   * Async flavour for [OnboardingTask.runTask][com.android.onboarding.tasks.OnboardingTask.runTask]
   * which does not use coroutines in its APIs meant to be used by java consumers only.
   */
  protected abstract fun runTaskAsync(): ListenableFuture<O>
}
