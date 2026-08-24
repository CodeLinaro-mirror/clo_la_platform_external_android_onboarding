package com.android.onboarding.config.foregroundpriority

import android.os.Parcelable
import android.os.PersistableBundle
import androidx.annotation.Keep
import com.android.onboarding.compatibility.compatGetBoolean
import com.android.onboarding.nodes.NodeRef
import com.android.onboarding.utils.StableEquality
import com.android.onboarding.utils.persistable.Persistable
import com.android.onboarding.utils.persistable.PersistableDeserializer
import java.util.concurrent.ConcurrentHashMap
import kotlinx.parcelize.Parcelize

/**
 * Represents a foreground priority matching rule.
 *
 * Any of the properties can be null, and if all are null then this will match all nodes.
 *
 * @param node The node identity to match against [NodeRef.identity]. This can include '*' as a
 *   wildcard.
 * @param action The action ID from the wizard script to match against [actionId].
 * @param disabled If true, matching actions are blocked from launching UI in the foreground.
 */
@Parcelize
@Keep
data class ForegroundPriority
@JvmOverloads
constructor(val node: String? = null, val action: String? = null, val disabled: Boolean = false) :
  Persistable, StableEquality, Parcelable {

  /** Returns true if this rule matches the given [nodeRef] and [actionId]. */
  fun matches(nodeRef: NodeRef?, actionId: String?): Boolean {
    if (node != null) {
      if (nodeRef == null || !matchesWildcard(node, nodeRef.identity())) {
        return false
      }
    }
    if (action != null) {
      if (actionId == null || !matchesWildcard(action, actionId)) {
        return false
      }
    }
    return true
  }

  /** Returns true if this rule is a catch-all default fallback with no matching constraints. */
  val isDefault: Boolean
    get() = node == null && action == null

  override fun toPersistableBundle(): PersistableBundle =
    PersistableBundle().apply {
      node?.let { putString(KEY_NODE, it) }
      action?.let { putString(KEY_ACTION, it) }
      putBoolean(KEY_DISABLED, disabled)
    }

  companion object : PersistableDeserializer<ForegroundPriority> {
    internal const val KEY_NODE = "node"
    internal const val KEY_ACTION = "action"
    internal const val KEY_DISABLED = "disabled"

    private val regexCache = ConcurrentHashMap<String, Regex>()

    override fun fromPersistableBundle(persistableBundle: PersistableBundle): ForegroundPriority =
      ForegroundPriority(
        node = persistableBundle.getString(KEY_NODE),
        action = persistableBundle.getString(KEY_ACTION),
        disabled = persistableBundle.compatGetBoolean(KEY_DISABLED, false),
      )

    private fun matchesWildcard(pattern: String, value: String): Boolean {
      if (!pattern.contains('*')) {
        return pattern == value
      }
      val regex =
        regexCache.computeIfAbsent(pattern) { p ->
          Regex("^" + p.split('*').joinToString(".*") { Regex.escape(it) } + "$")
        }
      return regex.matches(value)
    }
  }
}
