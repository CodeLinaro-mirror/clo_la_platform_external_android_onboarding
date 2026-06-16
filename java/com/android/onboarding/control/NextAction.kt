package com.android.onboarding.control

import com.android.onboarding.config.OnboardingConfig
import com.android.onboarding.pending.PendingContract
import com.android.onboarding.utils.StableEquality
import com.android.onboarding.utils.persistable.Persistable
import com.android.onboarding.utils.persistable.PersistableDeserializer

/**
 * The next action an [NextActionController] wishes to launch.
 *
 * This will include either a [foregroundAction], a [backgroundAction], or both.
 *
 * This comes in two flavours, [Local] which allows access to the orchestration context, and
 * [Erased] which does not but also does not rely on having access to the context type.
 *
 * It is expected that [Local] is used internally to orchestrators, and this is automatically
 * converted to [Erased] when passed outside of the orchestrator.
 */
sealed interface NextAction {
  val foregroundAction: PendingContract.Activity<*>?
  val backgroundAction: PendingContract.Task<*>?
  val config: OnboardingConfig?

  data class Local<ContextT : Persistable>
  @JvmOverloads
  constructor(
    val context: ContextT,
    override val foregroundAction: PendingContract.Activity<*>? = null,
    override val backgroundAction: PendingContract.Task<*>? = null,
    override val config: OnboardingConfig? = null,
  ) : NextAction {

    override fun equals(other: Any?): Boolean {
      if (other !is Local<ContextT>) {
        return false
      }

      return other.context == context &&
        other.foregroundAction == foregroundAction &&
        other.backgroundAction == backgroundAction &&
        other.config == config
    }

    override fun hashCode(): Int {
      var result = context.hashCode()
      result = 31 * result + (foregroundAction?.hashCode() ?: 0)
      result = 31 * result + (backgroundAction?.hashCode() ?: 0)
      result = 31 * result + (config?.hashCode() ?: 0)
      return result
    }

    init {
      if (foregroundAction == null && backgroundAction == null) {
        throw IllegalArgumentException(
          "At least one of foregroundAction and backgroundAction must be provided"
        )
      }
    }

    /** Returns a [Erased] representing the same data as this instance. */
    fun withoutType() =
      Erased(
        ActionContext(context.toPersistableBundle()),
        foregroundAction?.erase(),
        backgroundAction?.erase(),
      )
  }


  data class Erased
  internal constructor(
    val context: ActionContext,
    override val foregroundAction: PendingContract.ErasedActivity? = null,
    override val backgroundAction: PendingContract.ErasedTask? = null,
    override val config: OnboardingConfig? = null,
  ) : NextAction, StableEquality {

    init {
      if (foregroundAction == null && backgroundAction == null) {
        throw IllegalArgumentException(
          "At least one of foregroundAction and backgroundAction must be provided"
        )
      }
    }

    /** Returns a [Local] representing the same data as this instance. */
    fun <ContextT : Persistable> withType(
      type: PersistableDeserializer<ContextT>
    ): Local<ContextT> {
      return Local(
        type.fromPersistableBundle(context.data),
        foregroundAction,
        backgroundAction,
        config,
      )
    }
  }
}
