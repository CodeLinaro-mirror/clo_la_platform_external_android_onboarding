package com.android.onboarding.control

import com.android.onboarding.config.OnboardingConfig
import com.android.onboarding.utils.persistable.Persistable
import com.google.errorprone.annotations.CanIgnoreReturnValue

/**
 * Entity responsible for deciding the next contract to be launched.
 *
 * [ResultT] represents the type of object used for passing around results of actions triggered by
 * this next action controller.
 *
 * [ContextT] represents the type of object used for storing needed context for this next action
 * controller. This will be passed out with every action and then passed back in with future calls.
 *
 * A NextActionController supports the concept of "workers". Each worker is able to execute a single
 * action at a time - so this functions similarly to multithreaded execution. The controller
 * supports [supportedWorkers] workers, and each worker is identified by an index from 0 to
 * [supportedWorkers] - 1.
 *
 * Clients of this [NextActionController] must ensure that they are able to support executing
 * [supportedWorkers] workers or more. If [supportedWorkers] is higher than the number of workers
 * that the client supports, the client should refuse to interact with this [NextActionController],
 * otherwise it is likely that the flow will not complete successfully.
 *
 * In general, the [NextActionController] will put most foreground actions onto Worker 0, but this
 * is not a guarantee and it is up to the client to ensure that foreground actions are still
 * executed even if they come from a different worker.
 */
interface NextActionController<ResultT, ContextT : Persistable> {

  /**
   * Record the result of the action returned with the given context from a previous call to
   * [nextAction].
   *
   * @return A list of [ContextT] objects associated with actions that are now considered invalid
   *   and should be pruned from the execution flow. This return value is designed to be used by
   *   [Orchestrator] to clean up state associated with these invalidated contexts (e.g., cancelling
   *   workers or removing nodes from a graph). This mechanism is primarily used to handle cases
   *   like back-navigation, where a user might change an earlier decision, causing previously
   *   queued or planned downstream actions to become obsolete. If recording this result does not
   *   invalidate any future actions (e.g., standard forward progress), this method should return an
   *   empty list.
   */
  @CanIgnoreReturnValue
  fun recordActionResult(context: ContextT, result: ResultT): Set<ContextT> = emptySet()

  /**
   * Record that an error has occurred when executing an action.
   *
   * If this is called, then [nextAction] should respond with the next action given that the error
   * has occurred.
   *
   * In some circumstances, [recordActionResult] may still be called with the same context that
   * previously produced an error, for example if an error happens while executing an action but not
   * directly due to the action - and that action then completes. It is safest to ignore any results
   * for contexts which have already produced an error.
   *
   * [context] will be null if the failure cannot be associated with a specific action execution. In
   * such cases it is still recommended to ensure that [nextAction] responds in some way to make the
   * user aware of the issue.
   *
   * This will return a set of contexts which are no longer relevant - any metadata or pending
   * executions etc. related to these contexts should be discarded.
   */

  // failures defined

  // here - that would need some default state though which we can't have with an interface.
  @CanIgnoreReturnValue
  fun recordError(context: ContextT?, error: OrchestrationError): Set<ContextT> = emptySet()

  /**
   * Get the next action to launch.
   *
   * Repeated calls to this method without action on the results should in general return the same
   * result each time. That is, querying to find the next action should not change the state
   * - only acting upon the results of that query should do that.
   *
   * If there is nothing to execute then null will be returned.
   *
   * When an action is returned here, either the foreground or background action should be launched
   * and then [recordActionResult] called passing back in the attached context.
   *
   * @param worker The worker ID to get the nextAction for. This method must be called for all IDs
   *   from 0 to [supportedWorkers] - 1.
   */
  @Deprecated("Use nextAction with alreadyProcessedContexts instead.")
  fun nextAction(worker: Int): NextAction.Local<ContextT>?

  /**
   * Get the next action to launch.
   *
   * Repeated calls to this method without action on the results should in general return the same
   * result each time. That is, querying to find the next action should not change the state
   * - only acting upon the results of that query should do that.
   *
   * If there is nothing to execute then null will be returned.
   *
   * When an action is returned here, either the foreground or background action should be launched
   * and then [recordActionResult] called passing back in the attached context.
   *
   * @param alreadyProcessedContexts The set of contexts that have already been processed. This set
   *   will contain all contexts that have been returned by previous calls to [nextAction] and which
   *   have not yet been invalidated by a call to [recordActionResult]. These contexts will not be
   *   returned again by this method.
   */
  fun nextAction(alreadyProcessedContexts: Set<ContextT>): NextAction.Local<ContextT>?

  /**
   * The number of workers supported by this controller.
   *
   * See the class description for an explanation of workers.
   */
  @Deprecated("All controllers now support an infinite number of workers.")
  val supportedWorkers: Int

  /**
   * Get a number representing the priority of displaying screens from this worker in the
   * foreground.
   *
   * A value of null means that this work is not permitted to show things in the foreground.
   * Otherwise when two workers both wish to show UI, the worker with the higher number should be
   * chosen.
   *
   * Priority values may depend on the state of the [NextActionController] so these values should
   * not be cached and should be called again whenever a decision is being taken as to what to show
   * in the foreground.
   *
   * The default foreground priority for all workers unless customised by the [NextActionController]
   * is 1.
   */
  @Deprecated("Use getForegroundPriority with context and config instead.")
  fun getForegroundPriority(worker: Int): Int? = 1

  /**
   * Returns the foreground priority rank for displaying UI from this [context].
   *
   * A value of null indicates that this context is not permitted to show UI in the foreground. When
   * multiple workers are ready to show UI, the candidate with the highest rank is chosen.
   *
   * If this is not overridden, the default priority is 1 (which means that all actions are
   * permitted to show UI in the foreground).
   */
  fun getForegroundPriority(context: ContextT, config: OnboardingConfig? = null): Int? = 1

  /** Returns the active [OnboardingConfig], or null if not available. */
  fun getActiveConfig(): OnboardingConfig? = null
}
