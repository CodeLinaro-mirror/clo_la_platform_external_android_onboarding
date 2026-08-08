/*
 * System API shims for gradle.
 */

package com.android.onboarding.contracts

import android.content.Context
import android.content.Intent
import android.os.UserHandle

fun Context.startActivityAsUser(intent: Intent, userHandle: UserHandle) {
  val method =
    Context::class.java.getMethod("startActivityAsUser", Intent::class.java, UserHandle::class.java)
  method.invoke(this, intent, userHandle)
}
