package com.android.onboarding.control.emulation

import android.app.Activity
import android.os.Bundle

/** [LifecycleLogic] for the [Activity] lifecycle. */
abstract class ActivityLifecycle<R> : LifecycleLogic<R>() {
  /** See [Activity.onCreate]. */
  open fun onCreate(savedInstanceState: Bundle?) {}

  /** See [Activity.onRestoreInstanceState]. */
  open fun onRestoreInstanceState(savedInstanceState: Bundle?) {}

  /** See [Activity.onSaveInstanceState]. */
  open fun onSaveInstanceState(outState: Bundle) {}

  /** See [Activity.onStart]. */
  open fun onStart() {}

  /** See [Activity.onResume]. */
  open fun onResume() {}

  /** See [Activity.onPause]. */
  open fun onPause() {}

  /** See [Activity.onStop]. */
  open fun onStop() {}

  /** See [Activity.onDestroy]. */
  open fun onDestroy() {}

  companion object {
    // used in onboarding components to check if they are being orchestrated
    // useful during migration
    const val IS_ORCHESTRATED_KEY = "is_orchestrated"
  }
}
