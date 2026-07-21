package com.google.android.wizardmanager

import android.os.Bundle
import android.os.PersistableBundle
import com.android.onboarding.utils.StableEquality
import com.android.onboarding.utils.getFromByteArray
import com.android.onboarding.utils.persistable.Persistable
import com.android.onboarding.utils.persistable.PersistableDeserializer
import com.android.onboarding.utils.persistable.getPersistable
import com.android.onboarding.utils.persistable.putPersistable
import com.android.onboarding.utils.putAsByteArray


/**
 * Contains contextual information used by Wizard Manager and by screens shown during Onboarding.
 *
 * This data is expected to be passed forward through the entire onboarding flow as part of
 * [WizardManagerExtras].
 *
 * Note that there is a [Bundle] representation and a [PersistableBundle] representation. These are
 * not identical and you should not convert between them without going via the [WizardBundle] class.
 * That is, `WizardBundle.fromPersistableBundle(persistableBundle).toBundle()` is a valid conversion
 * but `Bundle(persistableBundle)` is not.
 */
data class WizardBundle(val stack: WizardStack, val action: WizardAction) :
  Persistable, StableEquality {

  /** Writes the contents of this [WizardBundle] to the given [Bundle]. */
  fun writeToBundle(bundle: Bundle) {
    // Write key-value PersistableBundle representation (version-skew immune for updated binaries)
    bundle.putPersistable(KEY_PERSISTABLE_WIZARD_BUNDLE, this)

    // Write legacy byte arrays for backward compatibility with older in-ROM binaries that haven't
    // updated
    bundle.putAsByteArray(KEY_ACTION, action)
    bundle.putAsByteArray(KEY_STACK, stack)
  }

  /** Creates a new [Bundle] containing the contents of this [WizardBundle]. */
  fun toBundle(): Bundle = Bundle().also { writeToBundle(it) }

  override fun toPersistableBundle(): PersistableBundle =
    PersistableBundle().also {
      it.putPersistable(KEY_ACTION, action)
      it.putPersistable(KEY_STACK, stack)
    }

  companion object : PersistableDeserializer<WizardBundle> {
    /**
     * Reads the data from a [Bundle].
     *
     * Tries the key-value [PersistableBundle] representation first. If absent or malformed (from
     * version skew), falls back to legacy byte arrays for backward compatibility with older in-ROM
     * OEM/Pixel binaries.
     */
    fun fromBundle(bundle: Bundle): WizardBundle {
      // Try the key-value PersistableBundle representation first.
      val wizardBundle = bundle.getPersistable(KEY_PERSISTABLE_WIZARD_BUNDLE, WizardBundle)
      if (wizardBundle != null) {
        return wizardBundle
      }
      // If the PersistableBundle representation is absent or malformed (e.g., due to version skew),
      // fall back to legacy byte arrays for backward compatibility.
      return WizardBundle(
        stack =
          bundle.getFromByteArray(KEY_STACK, WizardStack::class.java)
            ?: error("Missing WizardStack"),
        action =
          bundle.getFromByteArray(KEY_ACTION, WizardAction::class.java)
            ?: error("Missing WizardAction"),
      )
    }

    /**
     * Reads the data from a [PersistableBundle].
     *
     * If any expected keys are missing, an error will be thrown.
     */
    override fun fromPersistableBundle(persistableBundle: PersistableBundle): WizardBundle =
      WizardBundle(
        stack =
          persistableBundle.getPersistable(KEY_STACK, Deserializers.WizardStack)
            ?: error("Missing WizardStack"),
        action =
          persistableBundle.getPersistable(KEY_ACTION, Deserializers.WizardAction)
            ?: error("Missing WizardAction"),
      )

    /** Key for the [PersistableBundle] representation of WizardBundle. */
    const val KEY_PERSISTABLE_WIZARD_BUNDLE = "persistable_wizard_bundle"

    /** Parcelable instance of the WizardAction associated with an intent. */
    @JvmField val KEY_ACTION = "action"

    /** Parcelable instance of the WizardStack associated with an intent. */
    @JvmField val KEY_STACK = "stack"
  }
}

