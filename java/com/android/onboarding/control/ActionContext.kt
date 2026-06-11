package com.android.onboarding.control

import android.os.PersistableBundle
import com.android.onboarding.utils.StableEquality
import com.android.onboarding.utils.contentDeepEquals
import com.android.onboarding.utils.generateHash
import com.android.onboarding.utils.persistable.Persistable
import com.android.onboarding.utils.persistable.PersistableDeserializer

/**
 * Context to be passed from Orchestrators with each [NextActionController.nextAction] call, and
 * then passed back in when setting results.
 *
 * These can be used to link results to specific invocations, or to pass "global" context which is
 * needed to set up the orchestrator each time.
 *
 * This contains a [PersistableBundle] but the contents of this are implementation details and
 * should not be read or relied upon other than by the [NextActionController].
 */
data class ActionContext(internal val data: PersistableBundle) : Persistable, StableEquality {

  constructor(persistable: Persistable) : this(persistable.toPersistableBundle())

  override fun equals(other: Any?) = other is ActionContext && data contentDeepEquals other.data

  override fun hashCode() = data.generateHash()

  override fun toPersistableBundle(): PersistableBundle = data

  companion object : PersistableDeserializer<ActionContext> {
    override fun fromPersistableBundle(persistableBundle: PersistableBundle): ActionContext =
      ActionContext(persistableBundle)
  }
}
