package com.android.onboarding.control.selftriggering

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Context.RECEIVER_EXPORTED
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.PersistableBundle
import android.util.Log
import com.android.onboarding.control.selftriggering.BroadcastTriggeringOnboardingTaskContract.Trigger

/**
 * A [SelfTriggeringOnboardingTaskContract] which is triggered by a broadcast, is not configurable
 * and does not fetch any data from the broadcast.
 *
 * If a task requires more complex triggering behaviour than this then this simple helper class will
 * not be sufficient.
 */
abstract class BroadcastTriggeringOnboardingTaskContract<O> :
  SelfTriggeringOnboardingTaskContract<Unit, O, Unit, Trigger>() {

  /**
   * The actions which will trigger the task.
   *
   * For more complex broadcast receivers, also override [filter] (in which case this value will be
   * ignored)
   */
  abstract val actions: Set<String>

  /**
   * The intent filter which when a broadcast is received will trigger the task.
   *
   * By default this simply checks for any action in [actions].
   */
  open val filter: IntentFilter by lazy { IntentFilter().apply { actions.forEach(::addAction) } }

  override val taskTriggerConstructor = { Trigger(filter) }

  override fun performEncodeArgs(taskArgs: Unit) = PersistableBundle()

  override fun performExtractArgs(bundle: PersistableBundle) = Unit

  class Trigger(private val filter: IntentFilter) : TaskTrigger<Unit, Unit> {
    val receiver =
      object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
          Log.d(TAG, "Received broadcast $intent")
          triggerCallback.invoke(Unit)
        }
      }
    private lateinit var context: Context
    private lateinit var triggerCallback: (Unit) -> Unit

    override fun open(context: Context, input: Unit, trigger: (Unit) -> Unit) {
      Log.d(TAG, "Opening $this for $receiver")
      this.triggerCallback = trigger
      this.context = context.applicationContext
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        context.registerReceiver(receiver, filter, RECEIVER_EXPORTED)
      } else {
        context.registerReceiver(receiver, filter)
      }
    }

    override fun close() {
      context.unregisterReceiver(receiver)
    }

    companion object {
      private const val TAG = "BTOnboardingTaskContract"
    }
  }
}
