@file:OptIn(InternalOnboardingApi::class)

package com.android.onboarding.tasks.precalculation

import android.content.Intent
import android.util.Log
import androidx.annotation.RequiresApi
import com.android.onboarding.contracts.OnboardingActivityApiContract
import com.android.onboarding.contracts.annotations.InternalOnboardingApi
import com.android.onboarding.contracts.annotations.POnboardingNode
import com.android.onboarding.nodes.ComponentRef
import com.android.onboarding.nodes.NodeRef
import com.android.onboarding.tasks.precalculation.annotations.PUsesPrecalculatedResult
import com.android.onboarding.tasks.precalculation.annotations.UsesPrecalculatedResult
import com.android.onboarding.utils.persistable.putPersistableExtra
import java.util.function.BiConsumer

/**
 * Given the intent is going to be used to launch an [OnboardingActivityApiContract], adds
 * [PrecalculatedData] that is present in the [cache] that the contract indicates it expects.
 *
 * If the cache does not contain the result then nothing will be added.
 *
 * @param onResult an optional callback for each precalculation data check.
 */
@JvmOverloads
fun Intent.addPrecalculationData(
  contract: PUsesPrecalculatedResult?,
  cache: OnboardingTaskCache,
  onResult: BiConsumer<NodeRef, PrecalculatedData?>? = null,
) {
  if (contract == null) return
  for (precalculatedResult in contract.results) {
    val nodeRef =
      runCatching {
          val on = precalculatedResult.task[POnboardingNode].single()
          NodeRef(ComponentRef(on.component), on.name)
        }
        .onFailure {
          Log.w("PrecalculationUtils", "Error getting node ref from $precalculatedResult.", it)
        }
        .getOrNull() ?: continue
    val result = cache[nodeRef]
    onResult?.accept(nodeRef, result)
    if (result == null) {
      continue
    } else {
      putPersistableExtra(precalculatedResult.extraKey, result)
    }
  }
}

@JvmOverloads
@Deprecated("Prefer an overload without contract argument.")
fun Intent.addPrecalculationData(
  contract: OnboardingActivityApiContract<*, *>?,
  cache: OnboardingTaskCache,
  onResult: BiConsumer<NodeRef, PrecalculatedData?>? = null,
) {
  if (contract == null) return
  val usesPrecalculatedResult =
    contract.javaClass.declaredAnnotations
      .filterIsInstance<UsesPrecalculatedResult>()
      .singleOrNull()
  if (usesPrecalculatedResult == null) {
    Log.w(
      "PrecalculationUtils",
      "Contract ${contract.identity()} does not use precalculated results, nothing to add.",
    )
    return
  }
  addPrecalculationData(PUsesPrecalculatedResult(usesPrecalculatedResult), cache, onResult)
}

/**
 * Copies [PrecalculatedData] from this intent to [targetIntent] for the [contract] that it is going
 * to be used for.
 *
 * If this intent does not have any [PrecalculatedData] for the [contract] then nothing will be
 * copied to the [targetIntent].
 */
fun Intent.copyPrecalculationDataTo(targetIntent: Intent, contract: PUsesPrecalculatedResult) {
  for (precalculatedResult in contract.results) {
    val extraKey = precalculatedResult.extraKey
    val hasPrecalculatedResult = hasExtra(extraKey)
    if (!hasPrecalculatedResult) continue

    targetIntent.putExtra(extraKey, getBundleExtra(extraKey))
  }
}

@RequiresApi(24)
@Deprecated("Prefer an overload without contract argument.")
fun Intent.copyPrecalculationDataTo(
  targetIntent: Intent,
  contract: OnboardingActivityApiContract<*, *>,
) {
  val usesPrecalculatedResult =
    contract.javaClass.declaredAnnotations
      .filterIsInstance<UsesPrecalculatedResult>()
      .singleOrNull()
  if (usesPrecalculatedResult == null) {
    Log.w(
      "PrecalculationUtils",
      "Contract ${contract.identity()} does not use precalculated results, nothing to copy.",
    )
    return
  }
  copyPrecalculationDataTo(targetIntent, PUsesPrecalculatedResult(usesPrecalculatedResult))
}

/**
 * Copies [PrecalculatedData] from this intent to [targetIntent] for the [contract] that it is going
 * to be used for, and removes it from this intent so it is not used again.
 */
fun Intent.movePrecalculationDataTo(targetIntent: Intent, contract: PUsesPrecalculatedResult) {
  for (precalculatedResult in contract.results) {
    val extraKey = precalculatedResult.extraKey
    val hasPrecalculatedResult = hasExtra(extraKey)
    if (!hasPrecalculatedResult) continue

    targetIntent.putExtra(extraKey, getBundleExtra(extraKey))
    removeExtra(extraKey)
  }
}

@RequiresApi(24)
@Deprecated("Prefer an overload without contract argument.")
fun Intent.movePrecalculationDataTo(
  targetIntent: Intent,
  contract: OnboardingActivityApiContract<*, *>,
) {
  val usesPrecalculatedResult =
    contract.javaClass.declaredAnnotations
      .filterIsInstance<UsesPrecalculatedResult>()
      .singleOrNull()
  if (usesPrecalculatedResult == null) {
    Log.w(
      "PrecalculationUtils",
      "Contract ${contract.identity()} does not use precalculated results, nothing to move.",
    )
    return
  }
  movePrecalculationDataTo(targetIntent, PUsesPrecalculatedResult(usesPrecalculatedResult))
}
