package com.android.onboarding.control

import android.os.PersistableBundle
import com.android.onboarding.utils.StableEquality
import com.android.onboarding.utils.contentDeepEquals
import com.android.onboarding.utils.generateHash
import com.android.onboarding.utils.persistable.Persistable
import com.android.onboarding.utils.persistable.PersistableDeserializer

/**
 * Result data to be passed between an [NextActionController] and the actions it is orchestrating.
 *
 * This contains a [PersistableBundle] but the contents of this are implementation details and
 * should not be read or relied upon other than by the [NextActionController].
 */
class ActionResult(val data: PersistableBundle) : Persistable, StableEquality {
  override fun toPersistableBundle(): PersistableBundle = data

  override fun equals(other: Any?) = other is ActionResult && data contentDeepEquals other.data

  override fun hashCode() = data.generateHash()

  companion object : PersistableDeserializer<ActionResult> {
    override fun fromPersistableBundle(persistableBundle: PersistableBundle): ActionResult =
      ActionResult(persistableBundle)
  }
}
