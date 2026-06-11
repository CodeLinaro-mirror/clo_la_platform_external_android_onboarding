package com.android.onboarding.control.emulation

import android.content.Context
import android.content.Intent
import androidx.annotation.CallSuper
import com.android.onboarding.tasks.OnboardingTask
import kotlinx.coroutines.CoroutineScope

/** Emulator of an Android lifecycle. */
abstract class LifecycleEmulator<ResultT, LogicT : LifecycleLogic<ResultT>>(
  protected val logic: LogicT
) {

  /** Application context for use during emulation. */
  protected lateinit var context: Context
  /** Intent used to initialise the activity under emulation. */
  protected lateinit var intent: Intent
  /** Task used to update metadata. */
  protected lateinit var task: OnboardingTask<*, *, *>
  /** Scope used to execute logic. */
  protected lateinit var scope: CoroutineScope

  /**
   * Execute the steps of the Android lifecycle and block until a result has been set.
   *
   * This will execute the mandatory steps so that, from the point of view of the logic, things
   * execute in the order that would be expected when actually running as part of an Android
   * Activity/Fragment/etc.
   */
  fun run(
    context: Context,
    task: OnboardingTask<*, *, *>,
    scope: CoroutineScope,
    intent: Intent,
  ): ResultT {
    this.context = context.applicationContext
    this.intent = intent
    this.task = task
    this.scope = scope

    val result =
      try {
        start()

        logic.waitForResult()
      } catch (e: Throwable) {
        // We want to ignore any exceptions thrown in the teardown so they don't hide the main one
        try {
          stop()
        } catch (ignored: Throwable) {}
        throw e
      }

    stop()
    return result
  }

  /** Run the end-of-lifecycle events and terminate the task. */
  @CallSuper
  suspend fun forceStop(reason: String) {
    logic.forceStop(reason)
  }

  /** Executes the lifecycle events needed at the start of the lifecycle. */
  protected abstract fun start()

  /** Executes the lifecycle events needed at the end of the lifecycle. */
  protected abstract fun stop()
}
