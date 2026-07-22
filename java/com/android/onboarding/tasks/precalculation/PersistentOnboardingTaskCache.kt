package com.android.onboarding.tasks.precalculation

import android.os.PersistableBundle
import com.android.onboarding.datastore.OnboardingDataStore
import com.android.onboarding.nodes.NodeRef
import com.android.onboarding.nodes.OnboardingEvent
import com.android.onboarding.nodes.OnboardingGraphLog
import com.android.onboarding.nodes.UNKNOWN_NODE_ID
import com.android.onboarding.tasks.OnboardingTaskToken
import com.android.onboarding.utils.logging.OnboardingLog
import com.android.onboarding.utils.persistable.Persistable
import com.android.onboarding.utils.persistable.PersistableDeserializer
import com.android.onboarding.utils.persistable.PersistableMapDeserializer
import com.android.onboarding.utils.persistable.PersistableMapSerializer
import com.android.onboarding.utils.persistable.getPersistable
import com.android.onboarding.utils.persistable.putPersistable
import com.google.common.util.concurrent.ListenableFuture
import com.google.errorprone.annotations.CanIgnoreReturnValue
import java.time.Duration
import java.util.HashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Persistent implementation of [OnboardingTaskCache] that only stores results.
 *
 * Reads are served from memory (warming up eagerly in the background, with a safety timeout if a
 * read happens before warmup completes). Writes are applied to memory immediately and persisted to
 * disk asynchronously using the provided [CoroutineScope] via a conflated channel.
 */
class PersistentOnboardingTaskCache(
  private val dataStore: OnboardingDataStore,
  private val coroutineScope: CoroutineScope,
) : OnboardingTaskCache {

  private val lock = ReentrantLock()
  private val readyCondition = lock.newCondition()
  private val cache = HashMap<NodeRef.Stable, CacheEntry>()
  @Volatile private var isReady = false
  private var isDiskRestoreComplete = false
  private var wasCleared = false
  private val modifiedKeys = HashSet<NodeRef.Stable>()
  private var closed = false
  private val log = OnboardingLog.logger(TAG)

  private val saveChannel = Channel<Unit>(Channel.CONFLATED)

  private fun ensureReady() {
    lock.withLock {
      if (isReady) return
      while (!isReady) {
        try {
          log.i("Waiting for cache warmup...")
          // Wait at most 500ms to avoid ANR if disk is extremely slow
          val acquired = readyCondition.await(500, TimeUnit.MILLISECONDS)
          if (!acquired && !isReady) {
            log.w("Warmup timed out, proceeding with partial state to avoid ANR")
            break
          }
        } catch (e: InterruptedException) {
          Thread.currentThread().interrupt()
          return
        }
      }
    }
  }

  init {
    // Eagerly start warmup in the background
    coroutineScope.launch {
      val restored =
        try {
          dataStore.read(KEY_CACHE_MAP, mapDeserializer)
        } catch (e: Exception) {
          if (e is CancellationException) throw e
          log.e("Failed to restore cache state", e)
          null
        }
      lock.withLock {
        if (restored != null) {
          log.i("Restored cache state: ${restored.size} entries")
          if (wasCleared) {
            log.i("Cache was cleared during warmup, ignoring restored state")
          } else {
            val toRestore = restored.filter { (key, entry) ->
              key !in modifiedKeys && entry.result != null
            }
            log.i(
              "Restoring ${toRestore.size} entries (excluding ${modifiedKeys.size} modified during warmup)"
            )
            cache.putAll(toRestore)
          }
        } else {
          log.i("No cache state to restore")
        }
        isDiskRestoreComplete = true
        isReady = true
        modifiedKeys.clear()
        readyCondition.signalAll() // Wake up any waiting reads
      }
    }

    // Start save loop
    coroutineScope.launch {
      for (event in saveChannel) {
        save()
      }
    }
  }

  private suspend fun save() {
    val copy = lock.withLock {
      if (closed) return
      HashMap(cache)
    }
    var success = false
    var attempt = 0
    var delayMs = 1000L
    while (!success && attempt < 3 && !closed) {
      try {
        dataStore.write(KEY_CACHE_MAP, copy, mapSerializer)
        log.d("Saved cache state: ${copy.size} entries")
        success = true
      } catch (e: Exception) {
        if (e is CancellationException) throw e
        attempt++
        log.e("Failed to save cache state (attempt $attempt)", e)
        if (attempt < 3 && !closed) {
          delay(delayMs)
          delayMs *= 2
        }
      }
    }
  }

  private fun triggerSave() {
    val result = saveChannel.trySend(Unit)
    if (result.isFailure) {
      val cause = result.exceptionOrNull()
      if (cause != null) {
        log.w("Failed to trigger save, channel may be closed or full", cause)
      } else {
        log.w("Failed to trigger save, channel may be closed or full")
      }
    }
  }

  override fun clear() {
    lock.withLock {
      ensureReady()
      if (!isDiskRestoreComplete) {
        wasCleared = true
        modifiedKeys.clear()
      }
      cache.clear()
      triggerSave()
    }
  }

  override fun close() {
    lock.withLock {
      closed = true
      cache.clear()
    }
    saveChannel.close()
  }

  override fun get(contract: NodeRef): PrecalculatedData? {
    val nodeRef = contract.asNodeRef()
    val (result, nodeId) =
      lock.withLock {
        ensureReady()
        val data = cache[nodeRef]
        val result = data?.result
        val nodeId = data?.nodeId ?: UNKNOWN_NODE_ID
        if (result != null && data.readOnlyOnce) {
          if (!isDiskRestoreComplete) {
            modifiedKeys.add(nodeRef)
          }
          cache.remove(nodeRef)
          triggerSave()
        }
        result to nodeId
      }

    log.d("Getting cache result for $contract, hit=${result != null}")
    OnboardingGraphLog.log(
      OnboardingEvent.OnboardingTaskCacheReadEvent(
        nodeName = contract.nodeName,
        nodeComponent = contract.nodeComponent,
        nodeId = nodeId,
        result = result,
        hit = result != null,
      )
    )
    return result
  }

  override fun peek(contract: NodeRef): PrecalculatedData? {
    val nodeRef = contract.asNodeRef()
    val result = lock.withLock {
      ensureReady()
      cache[nodeRef]?.result
    }
    log.d("Peeking cache result for $contract, hit=${result != null}")
    return result
  }

  override fun hasResult(contract: NodeRef): Boolean {
    val nodeRef = contract.asNodeRef()
    return lock.withLock {
      ensureReady()
      cache[nodeRef]?.result != null
    }
  }

  override fun willBeRemovedOnceRead(contract: NodeRef): Boolean {
    val nodeRef = contract.asNodeRef()
    return lock.withLock {
      ensureReady()
      cache[nodeRef]?.readOnlyOnce ?: false
    }
  }

  override fun put(
    contract: NodeRef,
    result: PrecalculatedData,
    readOnlyOnce: Boolean,
    nodeId: Long,
  ) {
    lock.withLock {
      ensureReady()
      val key = contract.asNodeRef()
      if (!isDiskRestoreComplete) {
        modifiedKeys.add(key)
      }
      cache[key] = CacheEntry(result = result, nodeId = nodeId, readOnlyOnce = readOnlyOnce)
      triggerSave()
    }
    OnboardingGraphLog.log(
      OnboardingEvent.OnboardingTaskCacheWriteEvent(
        nodeName = contract.nodeName,
        nodeComponent = contract.nodeComponent,
        nodeId = nodeId,
        result = result,
      )
    )
  }

  @CanIgnoreReturnValue
  override fun remove(contract: NodeRef): PrecalculatedData? {
    val entry = lock.withLock {
      ensureReady()
      val key = contract.asNodeRef()
      if (!isDiskRestoreComplete) {
        modifiedKeys.add(key)
      }
      val ev = cache.remove(key)
      if (ev != null) {
        triggerSave()
      }
      ev
    }
    if (entry != null) {
      log.d("Removed cache result for $contract (nodeId=${entry.nodeId})")
    }
    return entry?.result
  }

  // Legacy methods are not supported
  @Deprecated(
    "Legacy method. Use put to populate the cache directly or get/peek to retrieve precalculated results."
  )
  override suspend fun start(
    contract: PrecalculationTaskContract,
    shouldReplaceExisting: Boolean,
    readOnlyOnce: Boolean,
    intentExtras: PersistableBundle,
  ): OnboardingTaskToken<PrecalculatedData> {
    throw UnsupportedOperationException("PersistentOnboardingTaskCache does not support start")
  }

  @Deprecated(
    "Legacy method. Use put to populate the cache directly or get/peek to retrieve precalculated results."
  )
  override fun startAsync(
    contract: PrecalculationTaskContract,
    shouldReplaceExisting: Boolean,
    readOnlyOnce: Boolean,
    intentExtras: PersistableBundle,
  ): ListenableFuture<OnboardingTaskToken<PrecalculatedData>> {
    throw UnsupportedOperationException("PersistentOnboardingTaskCache does not support startAsync")
  }

  @Deprecated(
    "Legacy method. Use put to populate the cache directly or get/peek to retrieve precalculated results."
  )
  override suspend fun waitForCompleted(
    contract: PrecalculationTaskContract,
    timeout: Duration,
  ): PrecalculatedData? {
    throw UnsupportedOperationException(
      "PersistentOnboardingTaskCache does not support waitForCompleted"
    )
  }

  @Deprecated(
    "Legacy method. Use put to populate the cache directly or get/peek to retrieve precalculated results."
  )
  override fun waitForCompletedAsync(
    contract: PrecalculationTaskContract,
    timeout: Duration,
  ): ListenableFuture<PrecalculatedData?> {
    throw UnsupportedOperationException(
      "PersistentOnboardingTaskCache does not support waitForCompletedAsync"
    )
  }

  private data class CacheEntry(
    val result: PrecalculatedData? = null,
    val nodeId: Long = UNKNOWN_NODE_ID,
    val readOnlyOnce: Boolean = false,
  ) : Persistable {
    override fun toPersistableBundle() =
      PersistableBundle().apply {
        result?.let { putPersistable(KEY_RESULT, it) }
        putLong(KEY_NODE_ID, nodeId)
        putBoolean(KEY_READ_ONLY_ONCE, readOnlyOnce)
      }

    companion object : PersistableDeserializer<CacheEntry> {
      private const val KEY_RESULT = "result"
      private const val KEY_NODE_ID = "node_id"
      private const val KEY_READ_ONLY_ONCE = "read_only_once"

      override fun fromPersistableBundle(persistableBundle: PersistableBundle): CacheEntry {
        val result = persistableBundle.getPersistable(KEY_RESULT, PrecalculatedData)
        val nodeId = persistableBundle.getLong(KEY_NODE_ID, UNKNOWN_NODE_ID)
        val readOnlyOnce = persistableBundle.getBoolean(KEY_READ_ONLY_ONCE, false)
        return CacheEntry(result = result, nodeId = nodeId, readOnlyOnce = readOnlyOnce)
      }
    }
  }

  companion object {
    private const val TAG = "PersistentOnboardingTaskCache"
    private const val KEY_CACHE_MAP = "cache_map"

    private val mapSerializer = PersistableMapSerializer(NodeRef, Persistable)

    private val mapDeserializer = PersistableMapDeserializer(NodeRef, CacheEntry)
  }
}
