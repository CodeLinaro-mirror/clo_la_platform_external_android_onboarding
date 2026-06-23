package com.android.onboarding.tasks.precalculation

import android.os.PersistableBundle
import com.android.onboarding.contracts.annotations.InterruptReason
import com.android.onboarding.nodes.NodeRef
import com.android.onboarding.nodes.OnboardingEvent
import com.android.onboarding.nodes.OnboardingGraphLog
import com.android.onboarding.nodes.UNKNOWN_NODE_ID
import com.android.onboarding.tasks.OnboardingTaskManager
import com.android.onboarding.tasks.OnboardingTaskState
import com.android.onboarding.tasks.OnboardingTaskToken
import com.android.onboarding.utils.logging.OnboardingLog as Log
import com.google.common.util.concurrent.ListenableFuture
import com.google.errorprone.annotations.CanIgnoreReturnValue
import java.time.Duration
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.guava.future
import kotlinx.coroutines.withTimeout

/**
 * Cache used to store the results of [PrecalculationTask]s.
 *
 * The expected behaviour is that a caller will run a task, and then use [set] to store the
 * [OnboardingTaskToken] indexed against the contract. They should then again call [set] with the
 * result of the task.
 *
 * The [coroutineScope] argument is only used when executing the *Async variants of methods.
 *
 * Note that this only allows caching a single execution of a contract, and does not care about the
 * arguments used to launch that contract.
 */
open class OnboardingTaskCache(
  private val taskManager: OnboardingTaskManager,
  private val coroutineScope: CoroutineScope,
) : AutoCloseable {

  /** A map of precalculated results keyed by the task contract identity. */
  private val cache = ConcurrentHashMap<NodeRef, PrecalculationResult>()

  /** Remove the cache from memory. */
  fun clear() {
    cache.clear()
  }

  /** See [clear]. */
  override fun close() {
    clear()
  }

  /**
   * Gets the result of the given task from the cache. Null will be returned if the task has not
   * completed yet, the task has failed/timed out, or if the task was not added to the cache.
   *
   * If the result for this task has been added to the cache with
   * [readOnlyOnce][PrecalculationResult.readOnlyOnce] set to true, the task will be removed from
   * the cache after this method returns.
   *
   * To wait for the result of the task use [waitForCompleted].
   */

  //   being started, not having finished and the task failing or timing out.
  operator fun get(contract: NodeRef): PrecalculatedData? {
    val data = cache[contract.asNodeRef()]
    val result = data?.resultBundle
    Log.d(TAG, "Getting cache result for $contract: $result")
    OnboardingGraphLog.log(
      OnboardingEvent.OnboardingTaskCacheReadEvent(
        nodeName = contract.nodeName,
        nodeComponent = contract.nodeComponent,
        nodeId = data?.token?.nodeId ?: UNKNOWN_NODE_ID,
        result = result,
        hit = result != null,
      )
    )
    if (result != null && data.readOnlyOnce) {
      remove(contract)
    }
    return result
  }

  /**
   * Gets the result of the given task from the cache without removing it, even if
   * [readOnlyOnce][PrecalculationResult.readOnlyOnce] is true.
   */
  fun peek(contract: NodeRef): PrecalculatedData? {
    val data = cache[contract.asNodeRef()]
    val result = data?.resultBundle
    Log.d(TAG, "Peeking cache result for $contract: $result")
    return result
  }

  /** Returns whether the given task has a result in the cache. */
  fun hasResult(contract: NodeRef): Boolean = cache[contract.asNodeRef()]?.resultBundle != null

  /**
   * Returns whether the given task will be removed from the cache once the result is read. Returns
   * false if the task is not in the cache.
   */
  fun willBeRemovedOnceRead(contract: NodeRef): Boolean =
    cache[contract.asNodeRef()]?.readOnlyOnce ?: false

  /**
   * Puts a precalculated result directly into the cache.
   *
   * @param contract The contract of the task to put the result for.
   * @param result The result of the task.
   * @param readOnlyOnce Whether the task should be removed from the cache after the result is read.
   */
  @JvmOverloads
  fun put(contract: NodeRef, result: PrecalculatedData, readOnlyOnce: Boolean = false) {
    cache[contract.asNodeRef()] =
      PrecalculationResult(token = null, resultBundle = result, readOnlyOnce = readOnlyOnce)
  }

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
  suspend fun start(
    contract: PrecalculationTaskContract,
    shouldReplaceExisting: Boolean = false,
    readOnlyOnce: Boolean = false,
    intentExtras: PersistableBundle = PersistableBundle(),
  ): OnboardingTaskToken<PrecalculatedData> {
    val cachedToken = cache[contract.asNodeRef()]?.token
    if (cachedToken != null) {
      if (shouldReplaceExisting) {
        Log.i(TAG, "Interrupting stale precalculation task: $contract")
        taskManager.interrupt(cachedToken, InterruptReason.RESULT_NO_LONGER_NEEDED)
      } else {
        return cachedToken
      }
    }
    // If there is already a cached token, remove it. It is now stale.
    this.remove(contract)
    val token = taskManager.runTask(contract, intentExtras)
    Log.d(TAG, "Token for $contract added to cache. ReadOnlyOnce: $readOnlyOnce.")
    cache[contract.asNodeRef()] = PrecalculationResult(token = token, readOnlyOnce = readOnlyOnce)
    return token
  }

  /** @see start */
  @JvmOverloads
  @CanIgnoreReturnValue
  fun startAsync(
    contract: PrecalculationTaskContract,
    shouldReplaceExisting: Boolean = false,
    readOnlyOnce: Boolean = false,
    intentExtras: PersistableBundle = PersistableBundle(),
  ): ListenableFuture<OnboardingTaskToken<PrecalculatedData>> = coroutineScope.future {
    start(contract, shouldReplaceExisting, readOnlyOnce, intentExtras)
  }

  /** Adds the result of the given task to the cache. */
  private operator fun set(contract: PrecalculationTaskContract, result: PrecalculatedData) {
    val precalculationResult = cache[contract.asNodeRef()]
    if (precalculationResult == null) {
      Log.w(TAG, "Task $contract was not started with OnboardingTaskCache.start.")
      return
    }
    Log.d(TAG, "Result of Task $contract was added to the cache.")
    OnboardingGraphLog.log(
      OnboardingEvent.OnboardingTaskCacheWriteEvent(
        nodeName = contract.nodeName,
        nodeComponent = contract.nodeComponent,
        nodeId = precalculationResult.token?.nodeId ?: UNKNOWN_NODE_ID,
        result = result,
      )
    )
    precalculationResult.resultBundle = result
  }

  /**
   * Gets the result of the given task from the cache or waits for it to complete.
   *
   * @param contract The contract of the task to get the result for.
   * @param timeout The time to wait for the task to complete.
   * @return The result of the task, or null if the task was not started or completed within the
   *   timeout.
   */
  @CanIgnoreReturnValue
  suspend fun waitForCompleted(
    contract: PrecalculationTaskContract,
    timeout: Duration = Duration.ofSeconds(5),
  ): PrecalculatedData? {
    val cachedResult = cache[contract.asNodeRef()]?.resultBundle
    if (cachedResult != null) {
      Log.d(TAG, "Returning cached result for $contract")
      return cachedResult
    }
    val cachedToken = cache[contract.asNodeRef()]?.token
    if (cachedToken == null) {
      Log.w(TAG, "Task $contract was not started with OnboardingTaskCache.start.")
      return null
    }
    val state =
      try {
        withTimeout(timeout.toMillis()) { taskManager.waitForCompleted(cachedToken) }
      } catch (e: TimeoutCancellationException) {
        Log.w(TAG, "Task $contract timed out: ${e.message}")
        return null
      } catch (e: Exception) {
        Log.w(TAG, "Task $contract failed with exception: ${e.message}")
        return null
      }
    when (state) {
      is OnboardingTaskState.Failure<*> -> Log.w(TAG, "Task $contract failed - $state")
      is OnboardingTaskState.Success<*> -> Log.i(TAG, "Task $contract succeeded")
    }

    val resultBundle = state.result
    if (resultBundle == null) {
      Log.w(TAG, "Task: $contract completed with null result.")
    } else {
      Log.i(TAG, "Task: $contract completed with result.")
      this[contract] = resultBundle
    }
    return resultBundle
  }

  /** See [waitForCompleted]. */
  @JvmOverloads
  fun waitForCompletedAsync(
    contract: PrecalculationTaskContract,
    timeout: Duration = Duration.ofSeconds(5),
  ): ListenableFuture<PrecalculatedData?> {
    return coroutineScope.future { waitForCompleted(contract, timeout) }
  }

  /** Removes the given task from the cache. */
  @CanIgnoreReturnValue
  fun remove(contract: NodeRef): PrecalculatedData? {
    val precalcResult = cache.remove(contract.asNodeRef())
    if (precalcResult != null) {
      Log.d(TAG, "Removed cache result for $contract - $precalcResult")
    }
    return precalcResult?.resultBundle
  }

  /**
   * Returns the list of tasks that have yet to return a result, whether they have not been started,
   * not yet finished or have failed.
   */

  // getInProgressTasks method.
  fun getCachedTasksWithoutResults() =
    this.cache.keys.filter { this[it] == null }.map { it.nodeName }

  /**
   * Container for a [PrecalculationTask]'s result and its token.
   *
   * @property resultBundle The result of the task, if it has completed.
   * @property token The token from starting the task.
   */
  private data class PrecalculationResult(
    val token: OnboardingTaskToken<PrecalculatedData>?,
    var resultBundle: PrecalculatedData? = null,
    val readOnlyOnce: Boolean = false,
  )

  companion object {
    private const val TAG = "OnboardingTaskCache"

    /** Create an [OnboardingTaskCache] using the default global dispatchers. */
    @Deprecated("Inject an appropriate scope. Using global dispatchers makes testing difficult")
    fun createWithGlobalScope(taskManager: OnboardingTaskManager) =
      OnboardingTaskCache(taskManager, CoroutineScope(Dispatchers.Default + SupervisorJob()))
  }
}
