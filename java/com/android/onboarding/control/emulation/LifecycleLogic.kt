package com.android.onboarding.control.emulation

import androidx.annotation.CallSuper
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicReference

/** Superclass of classes which implement an Android lifecycle. */
abstract class LifecycleLogic<ResultT> {
  private val result: AtomicReference<ResultT?> = AtomicReference(null)
  private val exception: AtomicReference<Throwable?> = AtomicReference(null)
  private val resultLatch = CountDownLatch(1)

  /** Blocks until a result has been set using [setResult]. */
  fun waitForResult(): ResultT {
    resultLatch.await()

    val ex = exception.get()
    if (ex != null) {
      throw ex
    }

    val res = result.get()
    if (res != null) {
      return res
    }

    error("No result found")
  }

  @CallSuper
  /** Set a result for the current execution. */
  open fun setResult(result: ResultT) {
    this.result.set(result)
    resultLatch.countDown()
  }

  /** Force stops the task by setting an [exception] to be thrown by the [run] method. */
  open suspend fun forceStop(reason: String) {
    this.exception.set(IllegalStateException("Forced to stop: $reason"))
    resultLatch.countDown()
  }
}
