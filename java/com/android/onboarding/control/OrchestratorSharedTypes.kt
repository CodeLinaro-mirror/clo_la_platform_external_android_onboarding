package com.android.onboarding.control

import android.os.PersistableBundle
import com.android.onboarding.control.rollback.TaskRollbackMetadata
import com.android.onboarding.metadata.OnboardingMetadataStore
import com.android.onboarding.pending.PendingContract
import com.android.onboarding.utils.persistable.Persistable
import com.android.onboarding.utils.persistable.PersistableDeserializer
import com.android.onboarding.utils.persistable.getPersistable
import com.android.onboarding.utils.persistable.putPersistable

/** A pairing of a task identity with the [OnboardingMetadataStore] for that task. */
data class AssociatedOnboardingMetadataStore(
  val taskIdentity: String,
  val metadata: OnboardingMetadataStore,
)

/**
 * A pairing of a task identity with the [TaskRollbackMetadata] for that task. This class is
 * persistable.
 *
 * @property taskIdentity The identity of the task.
 * @property rollbackMetadata The rollback metadata for the task.
 */
data class AssociatedRollbackMetadata(
  val taskIdentity: String,
  val rollbackMetadata: TaskRollbackMetadata,
) : Persistable {
  override fun toPersistableBundle() =
    PersistableBundle().apply {
      putString(KEY_TASK_IDENTITY, taskIdentity)
      putPersistable(KEY_ROLLBACK_METADATA, rollbackMetadata)
    }

  companion object : PersistableDeserializer<AssociatedRollbackMetadata> {

    private const val KEY_TASK_IDENTITY = "taskIdentity"
    private const val KEY_ROLLBACK_METADATA = "rollbackMetadata"

    override fun fromPersistableBundle(persistableBundle: PersistableBundle) =
      AssociatedRollbackMetadata(
        persistableBundle.getString(KEY_TASK_IDENTITY) ?: error("Missing task identity"),
        persistableBundle.getPersistable(KEY_ROLLBACK_METADATA, TaskRollbackMetadata)
          ?: error("Missing rollbackMetadata"),
      )
  }
}

/**
 * A stack session is a context and a pending contract which should be launched if the session
 * fails.
 *
 * It is a wrapper for the contextual data needed to handle failures during [OrchestratedTask]
 * resolution.
 *
 * @property context stored orchestrator context.
 * @property onFailure stored pending contract which should be launched on any failure.
 */
data class StackSession<ContextT : Persistable>(
  val context: ContextT,
  val onFailure: PendingContract.ErasedActivity?,
) : Persistable {
  override fun toPersistableBundle() =
    PersistableBundle().apply {
      putPersistable(KEY_CONTEXT, context)
      putPersistable(KEY_ON_FAILURE, onFailure)
    }

  companion object {
    private const val KEY_CONTEXT = "ovm.ss.CONTEXT"
    private const val KEY_ON_FAILURE = "ovm.ss.ON_FAILURE"

    fun <ContextT : Persistable> deserializer(
      contextDeserializer: PersistableDeserializer<ContextT>
    ): PersistableDeserializer<StackSession<ContextT>> =
      PersistableDeserializer<StackSession<ContextT>> {
        StackSession<ContextT>(
          context = requireNotNull(it.getPersistable(KEY_CONTEXT, contextDeserializer)),
          onFailure = it.getPersistable(KEY_ON_FAILURE, PendingContract.Activity),
        )
      }
  }
}
