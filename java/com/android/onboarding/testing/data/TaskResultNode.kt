package com.android.onboarding.testing.data

import android.os.PersistableBundle
import com.android.onboarding.compatibility.compatGetBoolean
import com.android.onboarding.compatibility.compatPutBoolean
import com.android.onboarding.contracts.annotations.BackgroundOnboardingNode
import com.android.onboarding.contracts.annotations.OnboardingNode
import com.android.onboarding.metadata.SensitiveString
import com.android.onboarding.tasks.ContextAwareOnboardingTask
import com.android.onboarding.tasks.OnboardingTaskContract
import com.android.onboarding.tasks.utils.TaskResult
import com.android.onboarding.utils.persistable.PersistableBundle
import com.android.onboarding.utils.persistable.PersistableString

@OnboardingNode(
  name = TaskResultTaskContract.NAME,
  component = TaskResultTaskContract.COMPONENT,
  background = BackgroundOnboardingNode(),
)
object TaskResultTaskContract : OnboardingTaskContract<String, TaskResult<String>>() {
  override fun performEncodeArgs(taskArgs: String) = PersistableString.toPersistableBundle(taskArgs)

  override fun performExtractArgs(bundle: PersistableBundle) =
    PersistableString.rawFromPersistableBundle(bundle)

  override fun performEncodeResult(taskResult: TaskResult<String>) = PersistableBundle {
    when (taskResult) {
      is TaskResult.Success -> {
        compatPutBoolean(D.KEY_BOOLEAN, true)
        putString(D.KEY, taskResult.result)
      }
      is TaskResult.Failure -> {
        compatPutBoolean(D.KEY_BOOLEAN, false)
        putString(D.KEY_STRING, taskResult.failureReason.value)
      }
    }
  }

  override fun performExtractResult(bundle: PersistableBundle): TaskResult<String> =
    if (bundle.compatGetBoolean(D.KEY_BOOLEAN)) {
      TaskResult.Success(requireNotNull(bundle.getString(D.KEY)))
    } else {
      TaskResult.Failure(
        failureReason = SensitiveString(requireNotNull(bundle.getString(D.KEY_STRING)))
      )
    }

  const val NAME = "TaskResult"
  const val COMPONENT = D.COMPONENT
}

class TaskResultTask(
  private val execute: suspend (String) -> TaskResult<String> = TaskResult<String>::Success
) : ContextAwareOnboardingTask<String, TaskResult<String>, TaskResultTaskContract>() {
  override val contract = TaskResultTaskContract

  override suspend fun runTask(input: String): TaskResult<String> = execute(input)
}
