package com.android.onboarding.sample.onboarding

import android.app.Service
import android.content.Intent
import android.os.IBinder
import com.android.onboarding.process.NoOpKeepAliveManager
import com.android.onboarding.sample.onboarding.contracts.HelloWorldWizardTaskContract
import com.android.onboarding.sample.onboarding.impl.HelloWorldWizardTask
import com.android.onboarding.tasks.OnboardingTaskManagerServiceBinder
import com.android.onboarding.tasks.security.NoOpTaskPermissionManager
import com.android.onboarding.utils.LazyContextualBuilder
import java.util.function.Supplier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

class OnboardingTaskService : Service() {

  override fun onBind(intent: Intent): IBinder = binder(applicationContext)

  companion object {
    val binder = LazyContextualBuilder { context ->
      OnboardingTaskManagerServiceBinder(
        component = MY_COMPONENT_REF,
        contextProvider = Supplier(context::getApplicationContext),
        taskPermissionManager = NoOpTaskPermissionManager(),
        keepAliveManager = NoOpKeepAliveManager(Supplier(context::getApplicationContext)),
        coroutineScope = CoroutineScope(Dispatchers.Default),
        tasks = setOf(Supplier(::HelloWorldWizardTask)),
        providedTasks = setOf(HelloWorldWizardTaskContract),
      )
    }
    val otm = LazyContextualBuilder { context -> binder(context).otm }
  }
}
