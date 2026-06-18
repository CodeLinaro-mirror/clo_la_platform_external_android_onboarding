package com.android.onboarding.tasks.precalculation

import com.android.onboarding.utils.persistable.PersistableDeserializer
import com.android.onboarding.utils.persistable.PersistableEnum

/**
 * The trigger options for a [PrecalculationTask]. For use with the
 * [Precalculation][com.android.onboarding.tasks.precalculation.annotations.Precalculation]
 * annotation.
 */
enum class PrecalculationTrigger : PersistableEnum {
  UNKNOWN,
  PHENOTYPE_SYNC_COMPLETE,
  PLAY_EARLY_UPDATE_COMPLETE,
  AUTH_EARLY_UPDATE_COMPLETE,
  /** An account has been added to the device. Will only trigger after an account has been added. */
  FIRST_ACCOUNT_ADDED,
  /**
   * Represents specifically the step in setup where an account may or may not have been added has
   * completed. Will trigger regardless of whether an account was added.
   */
  ACCOUNT_SETUP_COMPLETE,
  /**
   * The point in setup where the user has chosen what data they want to be restored. This may be
   * immediately after choosing "Express" restore, or after they have chosen what to copy in
   * "Customize" restore.
   */
  RESTORE_READY,
  PERSONALIZATION_FLOW_STARTED,
  /**
   * The point when the users consent choices have been transferred from their previous device and
   * the user has agreed to the consent transfer.
   */
  CONSENT_READY,
  /** Triggered at the very beginning of deferred setup. */
  DEFERRED_SETUP_STARTED,
  /** Triggered when the initial checkin is completed. */
  INITIAL_CHECKIN_COMPLETE,
  /** Triggered when the account checkin is completed. */
  ACCOUNT_CHECKIN_COMPLETE,
  /** Triggered when the account phenotype sync is completed. */
  ACCOUNT_PHENOTYPE_SYNC_COMPLETE;

  override val id = name

  companion object :
    PersistableDeserializer<PrecalculationTrigger> by PersistableEnum.deserializer(entries, UNKNOWN)
}
