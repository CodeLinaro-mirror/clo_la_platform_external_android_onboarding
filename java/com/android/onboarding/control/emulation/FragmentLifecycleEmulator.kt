package com.android.onboarding.control.emulation

/** [LifecycleEmulator] for the [FragmentLifecycle]. */
class FragmentLifecycleEmulator<R>(logic: FragmentLifecycle<R>) :
  LifecycleEmulator<R, FragmentLifecycle<R>>(logic) {
  override fun start() {
    logic.onCreate(null)
    // Skip view creation due to no UI
    logic.onStart()
    logic.onResume()
  }

  override fun stop() {
    logic.onPause()
    logic.onStop()
    // Skip instance state and destroying of view
    logic.onDestroy()
  }
}
