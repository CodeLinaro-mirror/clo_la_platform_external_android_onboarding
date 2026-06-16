package com.android.onboarding.control

import android.os.PersistableBundle
import android.util.Log
import com.android.onboarding.metadata.IString
import com.android.onboarding.metadata.SensitiveString
import com.android.onboarding.utils.persistable.Persistable
import com.android.onboarding.utils.persistable.PersistableDeserializer

/** Represents an error which occurs during orchestration. */
sealed interface OrchestrationError {

  /** The human-readable message associated with the error. */
  val errorMessage: IString

  /** An [OrchestrationError] caused by a task execution failure. */
  data class TaskExecutionError
  constructor(override val errorMessage: IString, private val resultBundle: PersistableBundle?) :
    OrchestrationError {

    constructor(
      errorMessage: IString,
      result: Persistable?,
    ) : this(errorMessage, result?.toPersistableBundle())

    /**
     * Extract the result (if any) associated with this failure.
     *
     * If there is no result then null will be returned. If an incorrect result type is provided and
     * the [resultType] throws an exception, then null will also be returned.
     */
    fun <ResultT : Persistable> extractResult(
      resultType: PersistableDeserializer<ResultT>
    ): ResultT? {
      return try {
        resultBundle?.let { resultType.fromPersistableBundle(it) }
      } catch (e: Exception) {
        Log.w(TAG, "Error extracting result", e)
        null
      }
    }

    companion object {
      private const val TAG = "OrchestrationError"
    }
  }

  /**
   * An [OrchestrationError] caused by the overall state of the Orchestrator rather than a specific
   * task execution.
   */
  data class OrchestratorError(override val errorMessage: IString) : OrchestrationError {
    constructor(exception: Exception) : this(SensitiveString(exception.message ?: "ERROR"))
  }
}
