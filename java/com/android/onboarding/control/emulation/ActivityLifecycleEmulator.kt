package com.android.onboarding.control.emulation

/** [LifecycleEmulator] for the [ActivityLifecycle]. */
open class ActivityLifecycleEmulator<R>(logic: ActivityLifecycle<R>) :
  LifecycleEmulator<R, ActivityLifecycle<R>>(logic) {
  override fun start() {
    logic.onCreate(null)
    logic.onStart()
    logic.onResume()
  }

  override fun stop() {
    logic.onPause()
    logic.onStop()
    logic.onDestroy()
  }
}
