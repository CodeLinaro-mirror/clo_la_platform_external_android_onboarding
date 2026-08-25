package com.android.onboarding.config.foregroundpriority

import android.os.Parcelable
import android.os.PersistableBundle
import androidx.annotation.Keep
import com.android.onboarding.nodes.NodeRef
import com.android.onboarding.utils.StableEquality
import com.android.onboarding.utils.persistable.Persistable
import com.android.onboarding.utils.persistable.PersistableDeserializer
import com.android.onboarding.utils.persistable.getPersistableList
import com.android.onboarding.utils.persistable.putPersistableList
import kotlinx.parcelize.Parcelize

/**
 * A config that controls the priority of foreground activity launches.
 *
 * @param priorities A list of [ForegroundPriority] objects in document order.
 */
@Parcelize
@Keep
data class ForegroundPriorityConfig
@JvmOverloads
constructor(val priorities: List<ForegroundPriority> = emptyList()) :
  Persistable, StableEquality, Parcelable {

  sealed interface PriorityResult {
    /**
     * The action is allowed to launch in the foreground with the given priority rank.
     *
     * @param priorityRank The priority rank of the action. Higher means higher priority.
     */
    data class Allowed(val priorityRank: Int) : PriorityResult

    /** The action is disabled from launching in the foreground. */
    data object Disabled : PriorityResult
  }

  /**
   * Resolves the foreground priority result for a given [nodeRef] and [actionId].
   *
   * Rules are evaluated in list order (top-to-bottom). The first matching rule determines the
   * outcome.
   *
   * @return [PriorityResult.Disabled] if the first matching rule is disabled or no rule matches, or
   *   [PriorityResult.Allowed] with an integer priority rank (higher means higher priority).
   */
  fun resolvePriority(nodeRef: NodeRef?, actionId: String?): PriorityResult {
    for ((index, rule) in priorities.withIndex()) {
      if (rule.matches(nodeRef, actionId)) {
        return if (rule.disabled) {
          PriorityResult.Disabled
        } else {
          PriorityResult.Allowed(priorities.size - index)
        }
      }
    }
    return PriorityResult.Disabled
  }

  override fun toPersistableBundle(): PersistableBundle =
    PersistableBundle().apply { putPersistableList(KEY_PRIORITIES, priorities) }

  companion object : PersistableDeserializer<ForegroundPriorityConfig> {
    internal const val KEY_PRIORITIES = "priorities"

    override fun fromPersistableBundle(
      persistableBundle: PersistableBundle
    ): ForegroundPriorityConfig =
      ForegroundPriorityConfig(
        priorities =
          persistableBundle.getPersistableList(KEY_PRIORITIES, ForegroundPriority)?.filterNotNull()
            ?: emptyList()
      )
  }
}
