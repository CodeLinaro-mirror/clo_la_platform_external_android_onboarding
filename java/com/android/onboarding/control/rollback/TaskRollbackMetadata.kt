package com.android.onboarding.control.rollback

import android.os.PersistableBundle
import androidx.annotation.VisibleForTesting
import com.android.onboarding.common.annotations.UniqueKey
import com.android.onboarding.metadata.OnboardingMetadata
import com.android.onboarding.pending.PendingContract
import com.android.onboarding.utils.StableEquality
import com.android.onboarding.utils.persistable.Persistable
import com.android.onboarding.utils.persistable.PersistableDeserializer
import com.android.onboarding.utils.persistable.getPersistable
import com.android.onboarding.utils.persistable.getPersistableList
import com.android.onboarding.utils.persistable.putPersistable
import com.android.onboarding.utils.persistable.putPersistableList
import com.android.onboarding.utils.resources.StringResource

/**
 * [OnboardingMetadata] which indicates a strategy if the executing task needs to be rolled back.
 */
@UniqueKey("com.android.onboarding.control.rollback.TaskRollbackMetadata")
data class TaskRollbackMetadata(
  /**
   * An ordered list of rollback strategies.
   *
   * Callers are permitted to execute any strategies in the list, and will generally filter out any
   * unusable strategies (e.g. starting an activity when that would be inappropriate for the UX) and
   * then use the first strategy.
   *
   * If this is empty after filtering, then [RollbackStrategy.DoNothingRollbackStrategy] will be
   * used.
   */
  @get:VisibleForTesting
  internal val strategies: List<RollbackStrategy> =
    listOf(RollbackStrategy.DoNothingRollbackStrategy)
) : OnboardingMetadata, StableEquality {

  constructor(vararg strategies: RollbackStrategy) : this(strategies.asList())

  /** Get the first appropriate rollback strategy. */
  val topStrategy
    get() =
      strategies.firstOrNull { it != RollbackStrategy.UnknownRollbackStrategy }
        ?: RollbackStrategy.DoNothingRollbackStrategy

  override fun toPersistableBundle() =
    PersistableBundle().apply { putPersistableList(KEY_STRATEGIES, strategies) }

  sealed class RollbackStrategy(private val type: Int) : Persistable, StableEquality {
    override fun toPersistableBundle() = PersistableBundle().apply { putInt(KEY_TYPE, type) }

    /** A [RollbackStrategy] that is unrecognised. */
    data object UnknownRollbackStrategy : RollbackStrategy(type = 0)

    /**
     * A [RollbackStrategy] that stops any sequence of rollbacks.
     *
     * If [activity] is provided, then the activity should be shown when a rollback would otherwise
     * be triggered. Otherwise a [reason] will be given which should be communicated to the user to
     * explain why they cannot roll back.
     */
    data class DisallowedRollbackStrategy
    internal constructor(val activity: PendingContract.Activity<*>?, val reason: StringResource?) :
      RollbackStrategy(type = 1) {
      constructor(activity: PendingContract.Activity<*>) : this(activity = activity, reason = null)

      constructor(reason: StringResource) : this(activity = null, reason = reason)

      override fun toPersistableBundle() =
        super.toPersistableBundle().apply {
          reason?.let { putPersistable(KEY_REASON, it) }
          activity?.let { putPersistable(KEY_ACTIVITY, it) }
        }

      override fun toString(): String {
        return "DisallowedRollbackStrategy(activity=$activity, reason=$reason)"
      }

      companion object : PersistableDeserializer<DisallowedRollbackStrategy> {
        private const val KEY_ACTIVITY = "activity"
        private const val KEY_REASON = "reason"

        override fun fromPersistableBundle(persistableBundle: PersistableBundle) =
          if (persistableBundle.containsKey(KEY_ACTIVITY)) {
            DisallowedRollbackStrategy(
              persistableBundle.getPersistable(KEY_ACTIVITY, PendingContract.ErasedActivity)
                ?: error("Missing activity from DisallowedRollbackStrategy")
            )
          } else {
            DisallowedRollbackStrategy(
              persistableBundle.getPersistable(KEY_REASON, StringResource)
                ?: error("Missing reason from DisallowedRollbackStrategy")
            )
          }
      }
    }

    /**
     * A [RollbackStrategy] which does nothing.
     *
     * This will be skipped in any sequence of rollbacks.
     */
    data object DoNothingRollbackStrategy : RollbackStrategy(type = 2)

    companion object : PersistableDeserializer<RollbackStrategy> {
      override fun fromPersistableBundle(persistableBundle: PersistableBundle) =
        when (persistableBundle.getInt(KEY_TYPE)) {
          1 -> DisallowedRollbackStrategy.fromPersistableBundle(persistableBundle)
          2 -> DoNothingRollbackStrategy
          else -> UnknownRollbackStrategy
        }
    }
  }

  companion object : PersistableDeserializer<TaskRollbackMetadata> {

    @VisibleForTesting internal const val KEY_TYPE = "type"
    @VisibleForTesting internal const val KEY_STRATEGIES = "strategies"

    override fun fromPersistableBundle(persistableBundle: PersistableBundle) =
      TaskRollbackMetadata(
        persistableBundle.getPersistableList(KEY_STRATEGIES, RollbackStrategy)?.filterNotNull()
          ?: error("Missing strategy list in TaskRollbackMetadata")
      )
  }
}
