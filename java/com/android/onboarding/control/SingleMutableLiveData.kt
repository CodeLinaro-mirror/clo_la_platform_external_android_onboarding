package com.android.onboarding.control

import androidx.annotation.MainThread
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.Observer
import com.android.onboarding.utils.logging.OnboardingLog as Log
import java.util.concurrent.atomic.AtomicBoolean

/**
 * A [MutableLiveData] that only notifies a single observer of changes.
 *
 * This is useful for cases where each data change should only ever be observed once.
 */
class SingleMutableLiveData<T> : MutableLiveData<T> {
  constructor() : super()

  constructor(value: T) : super(value) {
    pending.set(true)
  }

  private val pending = AtomicBoolean()

  @MainThread
  override fun observe(owner: LifecycleOwner, observer: Observer<in T>) {
    if (hasActiveObservers()) {
      Log.wtf(TAG, "Multiple observers registered but only one will be notified of changes.")
    }
    super.observe(owner) { value ->
      if (pending.compareAndSet(true, false)) {
        observer.onChanged(value)
      }
    }
  }

  @MainThread
  override fun setValue(value: T?) {
    pending.set(true)
    @Suppress("UsePropertyAccessSyntax") // StackOverflowException otherwise
    super.setValue(value)
  }

  private companion object {
    const val TAG = "SingleMutableLiveData"
  }
}
