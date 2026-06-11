package com.android.onboarding.activity

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.annotation.ContentView
import androidx.annotation.LayoutRes
import com.android.onboarding.contracts.AttachedResult
import com.android.onboarding.contracts.OnboardingActivityApiContract
import com.android.onboarding.contracts.annotations.DiscouragedOnboardingApi
import com.android.onboarding.contracts.annotations.InternalOnboardingApi
import com.android.onboarding.contracts.annotations.OnboardingNode
import com.android.onboarding.nodes.NodeId
import com.android.onboarding.nodes.UniqueNodeRef
import com.android.onboarding.nodes.nodeId
import com.android.onboarding.utils.forceToString
import com.android.onboarding.utils.logging.OnboardingLog as Log
import java.util.concurrent.Executor
import kotlin.properties.Delegates

/** An activity base for onboarding components linking them directly to a given [contract]. */
abstract class OnboardingActivity<I : Any, O : Any, C : OnboardingActivityApiContract<I, O>> :
  AppCompatActivity, UniqueNodeRef {
  constructor() : super()

  @ContentView constructor(@LayoutRes contentLayoutId: Int) : super(contentLayoutId)

  private inline val tag
    get() = "OnboardingActivity(${identity()})"

  /**
   * [OnboardingActivityApiContract] bound to this activity.
   *
   * If injected lazily, implementations must ensure that it is available before any calls to
   * [onCreate].
   */
  protected abstract val contract: C

  override val nodeComponent: String
    get() = contract.nodeComponent

  override val nodeName: String
    get() = contract.nodeName

  override val nodeId: NodeId
    get() = rawIntent.nodeId

  /**
   * Argument extracted for this activity instance via the provided [contract].
   *
   * Accessing it before [onCreate] will result in an exception.
   */
  protected var argument: I by Delegates.notNull()
    private set

  protected var attachResult: AttachedResult by Delegates.notNull()
    private set

  /**
   * Checks [OnboardingNode.specificationType] to determine if internal errors should be eager or
   * lazy.
   */
  private val strict by lazy {
    @OptIn(InternalOnboardingApi::class)
    contract.metadata.specificationType > OnboardingNode.SpecificationType.BASELINE
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    attachResult = contract.attach(this, rawIntent)
    runCatching { contract.extractArgument(rawIntent) }
      .onSuccess { argument = it }
      .onFailure {
        if (strict) {
          throw it
        } else {
          Log.w(tag, "Argument extraction failed; EXTRAS=${rawIntent.extras?.forceToString()}", it)
        }
      }
  }

  /**
   * Object returned by [prepareResult] which contains data required to return a result.
   *
   * Multiple [PreparedResultReturner] can be stored at a time but only one which includes the
   * intended result should have [commit] called.
   */
  class PreparedResultReturner<O : Any>(
    contract: OnboardingActivityApiContract<*, O>,
    private val activity: OnboardingActivity<*, O, *>,
    result: O,
  ) {

    private val prepared = contract.prepareResult(result)

    /**
     * Commit the prepared result.
     *
     * By default this will finish the activity.
     */
    suspend fun commit() = prepared.commit(activity)

    /** See [commit]. */
    fun commitSync() = prepared.commitSync(activity)

    /**
     * Commit the prepared result synchronously.
     *
     * Executing this synchronously significantly limits the amount of optimisations which can be
     * performed. [commit] or [commitAsync] should be preferred where the UX allows for it.
     */
    fun commitAsync(executor: Executor) = prepared.commitAsync(executor, activity)
  }

  /**
   * Stores [result] ready for returning as the result of this activity.
   *
   * This returns a [PreparedResultReturner] which must then have the
   * [PreparedResultReturner.commit], [PreparedResultReturner.commitSync], or
   * [PreparedResultReturner.commitAsync] methods called to pass the result and end the contract
   * execution.
   *
   * It is recommended that callers prepare results as early as possible - even if the result is not
   * yet confirmed. This allows for optimisations
   */
  protected fun prepareResult(result: O) = PreparedResultReturner(contract, this, result)

  /**
   * Direct access to the [Activity.getIntent][android.app.Activity.getIntent] bypassing all the
   * checks.
   */
  internal inline val rawIntent
    get() = super.getIntent()

  private inline fun <R> callStrictApi(method: String, call: () -> R): R =
    if (strict) {
      error(
        "Calls to ::$method are forbidden for OnboardingNode.specificationType > OnboardingNode.SpecificationType.BASELINE"
      )
    } else {
      Log.v(tag, "COMPLIANCE: Calling ::$method on OnboardingNode.SpecificationType.BASELINE")
      call()
    }

  /** Prefer [argument] instead. */
  @DiscouragedOnboardingApi("Prefer accessing intent data via extracted argument")
  override fun getIntent(): Intent = callStrictApi("getIntent") { rawIntent }

  /**
   * Prefer [registerForActivityLaunch][com.android.onboarding.contracts.registerForActivityLaunch]
   * instead.
   */
  @DiscouragedOnboardingApi("Prefer launching activities via their contracts")
  override fun startActivity(intent: Intent) =
    callStrictApi("startActivity") { super.startActivity(intent) }

  /**
   * Prefer [registerForActivityLaunch][com.android.onboarding.contracts.registerForActivityLaunch]
   * instead.
   */
  @DiscouragedOnboardingApi("Prefer launching activities via their contracts")
  override fun startActivity(intent: Intent, options: Bundle?) =
    callStrictApi("startActivity") { super.startActivity(intent, options) }
}

/**
 * A specialised [OnboardingActivity] tailored for the (discouraged) cases where a single activity
 * is fulfilling multiple contracts.
 *
 * An actual contract is selected during [onCreate] and cached for the entire lifecycle of the
 * [Activity][android.app.Activity]. The expectation is that most of the consumers would be able to
 * determine the contract by the [Intent] data.
 */
@DiscouragedOnboardingApi("Migrate to OnboardingActivity")
abstract class CompositeOnboardingActivity<
  I : Any,
  O : Any,
  C : OnboardingActivityApiContract<I, O>,
> : OnboardingActivity<I, O, C>() {
  /** Selector for a contract [C]. Resolved once per activity lifecycle. */
  protected abstract fun selectContract(intent: Intent): C

  final override val contract: C by lazy { selectContract(rawIntent) }
}
