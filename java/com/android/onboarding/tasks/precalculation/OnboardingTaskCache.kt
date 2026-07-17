package com.android.onboarding.tasks.precalculation

import android.os.PersistableBundle
import com.android.onboarding.nodes.NodeRef
import com.android.onboarding.nodes.UNKNOWN_NODE_ID
import com.android.onboarding.tasks.OnboardingTaskToken
import com.google.common.util.concurrent.ListenableFuture
import com.google.errorprone.annotations.CanIgnoreReturnValue
import java.time.Duration

/**
 * Interface for caching the results of [PrecalculationTask]s.
 *
 * Note that this only allows caching a single execution of a contract, and does not care about the
 * arguments used to launch that contract.
 */
interface OnboardingTaskCache : AutoCloseable {

  /** Remove the cache from memory (and disk if applicable). */
  fun clear()

  /** See [clear]. */
  override fun close()

  /**
   * Gets the result of the given task from the cache. Null will be returned if the task has not
   * completed yet, the task has failed/timed out, or if the task was not added to the cache.
   *
   * If the result for this task has been added to the cache with `readOnlyOnce` set to true, the
   * task will be removed from the cache after this method returns.
   */
  operator fun get(contract: NodeRef): PrecalculatedData?

  /**
   * Gets the result of the given task from the cache without removing it, even if `readOnlyOnce` is
   * true.
   */
  fun peek(contract: NodeRef): PrecalculatedData?

  /** Returns whether the given task has a result in the cache. */
  fun hasResult(contract: NodeRef): Boolean

  /**
   * Returns whether the given task will be removed from the cache once the result is read. Returns
   * false if the task is not in the cache.
   */
  fun willBeRemovedOnceRead(contract: NodeRef): Boolean

  /**
   * Puts a precalculated result directly into the cache.
   *
   * @param contract The contract of the task to put the result for.
   * @param result The result of the task.
   * @param readOnlyOnce Whether the task should be removed from the cache after the result is read.
   */
  fun put(contract: NodeRef, result: PrecalculatedData) {
    put(contract, result, readOnlyOnce = false)
  }

  fun put(contract: NodeRef, result: PrecalculatedData, readOnlyOnce: Boolean) {
    put(contract, result, readOnlyOnce, nodeId = UNKNOWN_NODE_ID)
  }

  fun put(contract: NodeRef, result: PrecalculatedData, readOnlyOnce: Boolean, nodeId: Long)

  /** Removes the given task from the cache. */
  @CanIgnoreReturnValue fun remove(contract: NodeRef): PrecalculatedData?

  // Legacy methods (may not be supported by all implementations)

  /**
   * Starts the given task and adds it to the cache. Returns the token for the started task.
   *
   * If the task is already in the cache, the existing token will be returned unless
   * [shouldReplaceExisting] is true, in which case the task will be restarted, the new token
   * returned, and the existing result will be removed from the cache.
   *
   * @param shouldReplaceExisting Whether to replace an existing result and token for the task in
   *   the cache.
   * @param readOnlyOnce Whether the task should be removed from the cache after the result is read.
   */
  @CanIgnoreReturnValue
  @Deprecated(
    "Legacy method. Use put to populate the cache directly or get/peek to retrieve precalculated results."
  )
  suspend fun start(
    contract: PrecalculationTaskContract,
    shouldReplaceExisting: Boolean = false,
    readOnlyOnce: Boolean = false,
    intentExtras: PersistableBundle = PersistableBundle(),
  ): OnboardingTaskToken<PrecalculatedData>

  /** @see start */
  @CanIgnoreReturnValue
  @Deprecated(
    "Legacy method. Use put to populate the cache directly or get/peek to retrieve precalculated results."
  )
  fun startAsync(
    contract: PrecalculationTaskContract,
    shouldReplaceExisting: Boolean = false,
    readOnlyOnce: Boolean = false,
    intentExtras: PersistableBundle = PersistableBundle(),
  ): ListenableFuture<OnboardingTaskToken<PrecalculatedData>>

  /**
   * Gets the result of the given task from the cache or waits for it to complete.
   *
   * @param contract The contract of the task to get the result for.
   * @param timeout The time to wait for the task to complete.
   * @return The result of the task, or null if the task was not started or completed within the
   *   timeout.
   */
  @CanIgnoreReturnValue
  @Deprecated(
    "Legacy method. Use put to populate the cache directly or get/peek to retrieve precalculated results."
  )
  suspend fun waitForCompleted(
    contract: PrecalculationTaskContract,
    timeout: Duration = Duration.ofSeconds(5),
  ): PrecalculatedData?

  /** See [waitForCompleted]. */
  @CanIgnoreReturnValue
  @Deprecated(
    "Legacy method. Use put to populate the cache directly or get/peek to retrieve precalculated results."
  )
  fun waitForCompletedAsync(
    contract: PrecalculationTaskContract,
    timeout: Duration = Duration.ofSeconds(5),
  ): ListenableFuture<PrecalculatedData?>
}
