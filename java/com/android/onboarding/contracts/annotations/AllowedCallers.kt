package com.android.onboarding.contracts.annotations

import com.android.onboarding.utils.persistable.annotations.PersistableAnnotation

/**
 * Annotation to customize allowable callers on a task contract.
 *
 * All allowed scopes plus all allowed components will be allowed (union).
 */
@Retention(AnnotationRetention.RUNTIME)
@Target()
@PersistableAnnotation
annotation class AllowedCallers(
  /**
   * Allowed scopes.
   *
   * A caller is allowed if they match ANY of the allowed scopes or components.
   */
  val scopes: Array<String> = [],

  /**
   * Allowed specific components (package name plus sub-component name, e.g.
   * "com.package.name/sub").
   *
   * A caller is allowed if they match ANY of the allowed scopes or components.
   */
  val components: Array<String> = [],
)

/**
 * Allow the default callers as decided by the task permission manager used by the process
 * implementing the task. This is expected to be conservative and restricted to trusted packages.
 *
 * This should be included for all contracts unless there is a specific reason to be more
 * restrictive.
 */
const val SCOPE_DEFAULT = "allow_default"

/**
 * Allow all callers.
 *
 * This should be used for tasks that are not sensitive and where restrictions are not required.
 */
const val SCOPE_ALL = "allow_all"
