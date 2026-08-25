package com.android.onboarding.control.testing

import android.util.Log
import com.android.onboarding.config.OnboardingConfig
import com.android.onboarding.control.NextAction
import com.android.onboarding.control.NextActionController
import com.android.onboarding.control.OrchestrationError
import com.android.onboarding.utils.StableEquality
import com.android.onboarding.utils.persistable.Persistable
import com.google.errorprone.annotations.CanIgnoreReturnValue

/** [NextActionController] used during tests. */
class FakeNextActionController<ResultT, ContextT>(override val supportedWorkers: Int) :
  NextActionController<ResultT, ContextT> where ContextT : Persistable, ContextT : StableEquality {

  /** The value to be returned by the next call to [nextAction] with the given worker id. */
  val nextAction = mutableMapOf<Int, NextAction.Local<ContextT>?>()

  /** Total number of times [nextAction] has been called. */
  var nextActionCallCount = 0

  /**
   * The value to be returned by the next call to [nextAction] with the given worker id if an error
   * has been recorded.
   */
  val nextActionOnError = mutableMapOf<Int, NextAction.Local<ContextT>?>()

  /**
   * The value to be returned by [getForegroundPriority] for the given worker id.
   *
   * This defaults to 1 for any worker not overridden.
   */
  val foregroundPriority = mutableMapOf<Int, Int?>()

  /** All results received via [recordActionResult]. */
  val resultMap: Map<ContextT, ResultT>
    get() = _resultMap

  /** All errors received via [recordError]. */
  val errorMap: Map<ContextT?, OrchestrationError>
    get() = _errorMap

  private val _resultMap = mutableMapOf<ContextT, ResultT>()
  private val _errorMap = mutableMapOf<ContextT?, OrchestrationError>()

  /**
   * The contexts which are determined to be no longer relevant after a call to [recordActionResult]
   *
   * The expectation is that the caller will clean up any pending work with these contexts.
   *
   * This will be returned as the result of any call to [recordActionResult].
   */
  var contextsToClearOnActionResult: Set<ContextT> = emptySet()

  /**
   * The contexts which are determined to be no longer relevant after a call to [recordError]
   *
   * The expectation is that the caller will clean up any pending work with these contexts.
   *
   * This will be returned as the result of any call to [recordError].
   */
  var contextsToClearOnError: Set<ContextT> = emptySet()

  @CanIgnoreReturnValue
  override fun recordActionResult(context: ContextT, result: ResultT): Set<ContextT> {
    Log.d(TAG, "Recording action result $result for context $context")
    _resultMap[context] = result
    return contextsToClearOnActionResult
  }

  @CanIgnoreReturnValue
  override fun recordError(context: ContextT?, error: OrchestrationError): Set<ContextT> {
    Log.d(TAG, "Recording error $error for context $context")
    _errorMap[context] = error
    return contextsToClearOnError
  }

  override fun getForegroundPriority(worker: Int) =
    if (foregroundPriority.containsKey(worker)) {
      foregroundPriority[worker]
    } else {
      1
    }

  /**
   * The value to be returned by [getForegroundPriority] for the given context.
   *
   * This defaults to 1 for any context not overridden.
   */
  val foregroundPriorityForContext: MutableMap<ContextT, Int?> = mutableMapOf()

  override fun getForegroundPriority(context: ContextT, config: OnboardingConfig?): Int? =
    if (foregroundPriorityForContext.containsKey(context)) {
      foregroundPriorityForContext[context]
    } else {
      1
    }

  /** The value to be returned by [getActiveConfig]. */
  var activeConfigToReturn: OnboardingConfig? = null

  override fun getActiveConfig(): OnboardingConfig? = activeConfigToReturn

  override fun nextAction(worker: Int): NextAction.Local<ContextT>? {
    nextActionCallCount++
    if (worker >= supportedWorkers) return null

    return if (_errorMap.isEmpty()) {
      nextAction[worker]
    } else {
      nextActionOnError[worker]
    }
  }

  override fun nextAction(alreadyProcessedContexts: Set<ContextT>): NextAction.Local<ContextT>? {
    nextActionCallCount++
    val actions = if (_errorMap.isEmpty()) nextAction else nextActionOnError
    for (key in actions.keys.sorted()) {
      val action = actions[key]
      if (
        action != null &&
          action.context !in alreadyProcessedContexts &&
          action.context !in _resultMap.keys
      ) {
        return action
      }
    }
    return null
  }

  companion object {
    private const val TAG = "FakeNAController"
  }
}
