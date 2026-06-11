package com.android.onboarding.tasks.testing

import android.content.Context
import android.os.PersistableBundle
import com.android.onboarding.common.TEST_APP
import com.android.onboarding.contracts.annotations.OnboardingNode
import com.android.onboarding.tasks.OnboardingTask
import com.android.onboarding.tasks.OnboardingTaskContract
import kotlinx.coroutines.CoroutineScope

/**
 * An [OnboardingTask] which can be used for testing without using an
 * [com.android.onboarding.tasks.OnboardingTaskManager].
 *
 * This is fully initiated in the same way that a task is when executed by a task manager.
 */
class FakeOnboardingTask(
  onboardingTaskManager: FakeOnboardingTaskManager,
  binder: FakeOnboardingTaskManagerServiceBinder,
) : OnboardingTask<String, String, FakeOnboardingTask.Contract>() {
  override val contract = Contract

  init {
    val token = onboardingTaskManager.generateToken(contract)
    binder.initialiseTask(this, token)
  }

  /** See [lifecycleScope]. */
  val proxyLifecycleScope: CoroutineScope
    get() = lifecycleScope

  @OnboardingNode(component = TEST_APP, name = "Contract")
  object Contract : OnboardingTaskContract<String, String>() {
    override fun performEncodeArgs(taskArgs: String) =
      PersistableBundle().apply { putString("arg", taskArgs) }

    override fun performExtractArgs(bundle: PersistableBundle) =
      bundle.getString("arg") ?: error("Missing arg")

    override fun performExtractResult(bundle: PersistableBundle) =
      bundle.getString("result") ?: error("Missing result")

    override fun performEncodeResult(taskResult: String) =
      PersistableBundle().apply { putString("result", taskResult) }
  }

  override suspend fun runTask(context: Context, input: String): String {
    return "A"
  }

  /** Simulates that the task is running. */
  fun startRunning() {
    isRunning = true
  }

  /** Simulates that the task has stopped running. */
  fun finish() {
    isRunning = false
  }
}
