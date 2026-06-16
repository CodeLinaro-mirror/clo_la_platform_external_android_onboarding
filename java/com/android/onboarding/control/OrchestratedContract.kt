package com.android.onboarding.control

import android.content.Context
import android.content.Intent
import android.os.PersistableBundle
import androidx.activity.result.ActivityResult
import com.android.onboarding.contracts.OnboardingActivityApiContract
import com.android.onboarding.contracts.annotations.InternalOnboardingApi
import com.android.onboarding.tasks.OnboardingTaskContract
import com.android.onboarding.utils.persistable.Persistable
import com.android.onboarding.utils.persistable.PersistableDeserializer
import com.android.onboarding.utils.persistable.toBundle
import com.android.onboarding.utils.persistable.toPersistableBundle
import com.google.errorprone.annotations.RestrictedApi

/**
 * Contract for
 * [OrchestratedActivity][com.android.onboarding.control.activity.OrchestratedActivity].
 *
 * Main benefit of [OrchestratedActivityContract] over [OnboardingActivityApiContract] is that it
 * integrates with the wider onboarding orchestration framework and as such maintains
 * orchestrator-provided capabilities such as resolving results of other tasks and activities. The
 * capabilities are provided for the implementing activity itself as well as all the child nodes it
 * might launch via orchestrator delegation.
 *
 * All implementations expect to only be called by the callers that are able to properly handle and
 * resolve [OrchestratedResult].
 */
abstract class OrchestratedActivityContract<I : Persistable, O : Persistable> :
  OnboardingActivityApiContract<I, OrchestratedResult<O>>() {

  /** The deserializer for the input. */
  protected abstract val inputType: PersistableDeserializer<I>
  /** The deserializer for the output. */
  protected abstract val outputType: PersistableDeserializer<O>

  /**
   * Prepare an [Intent] to write the argument data to.
   *
   * This should not put any extras and instead configure only intent metadata such as
   * [flags][Intent.getFlags] and [action][Intent.getAction].
   *
   * @param arg a nullable input argument to only be used for intent configuration and not its
   *   extras.
   */
  protected abstract fun prepareIntent(context: Context, arg: I?): Intent

  /** Supply an intent with no inputs to launch an activity represented by this contract. */
  @InternalOnboardingApi
  @RestrictedApi(
    explanation = "Internal Onboarding API",
    allowedOnPath = ".*/external/android_onboarding/.*",
  )
  fun provideIntent(context: Context): Intent = prepareIntent(context, null)

  final override fun performCreateIntent(context: Context, arg: I): Intent =
    prepareIntent(context, arg).apply { putExtras(arg.toBundle()) }

  final override fun performExtractArgument(intent: Intent): I =
    inputType.fromPersistableBundle(intent.extras?.toPersistableBundle() ?: PersistableBundle())

  final override fun performParseResult(result: ActivityResult): OrchestratedResult<O> =
    OrchestratedResult.deserializer(outputType).fromActivityResult(result)

  final override fun performSetResult(result: OrchestratedResult<O>): ActivityResult =
    result.toActivityResult()
}

/** Contract for [OrchestratedTask]. */
abstract class OrchestratedTaskContract<I : Persistable, O : Persistable> :
  OnboardingTaskContract<I, OrchestratedResult<O>>() {

  /** The deserializer for the input. */
  abstract val inputType: PersistableDeserializer<I>
  /** The deserializer for the output. */
  abstract val outputType: PersistableDeserializer<O>

  final override fun performEncodeArgs(taskArgs: I): PersistableBundle =
    taskArgs.toPersistableBundle()

  final override fun performExtractArgs(bundle: PersistableBundle): I =
    inputType.fromPersistableBundle(bundle)

  final override fun performEncodeResult(taskResult: OrchestratedResult<O>): PersistableBundle =
    taskResult.toPersistableBundle()

  final override fun performExtractResult(bundle: PersistableBundle): OrchestratedResult<O> =
    OrchestratedResult.deserializer(outputType).fromPersistableBundle(bundle)
}
