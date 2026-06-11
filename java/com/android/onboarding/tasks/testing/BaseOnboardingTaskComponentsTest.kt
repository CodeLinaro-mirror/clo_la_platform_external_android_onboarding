package com.android.onboarding.tasks.testing

import android.app.Service
import android.content.Intent
import com.android.onboarding.contracts.annotations.OnboardingNode
import com.android.onboarding.tasks.OnboardingTaskContract
import com.android.onboarding.tasks.OnboardingTaskManager
import com.android.onboarding.tasks.OnboardingTaskManagerServiceBinder
import com.google.common.truth.Truth.assertThat
import java.util.function.Supplier
import kotlin.reflect.KClass
import org.junit.Test

/** A base test class to verify onboarding task components. */

abstract class BaseOnboardingTaskComponentsTest {

  /** The [OnboardingTaskManager] to verify. */
  protected abstract val taskManager: OnboardingTaskManager

  /** The node component to help verify [taskManager]. */
  protected abstract val nodeComponent: String

  /** The [OnboardingTaskManagerServiceBinder] to verify. */
  protected abstract val binder: OnboardingTaskManagerServiceBinder

  /** The supported contract classes to help verify [binder]. */
  protected abstract val supportedContractClasses:
    Collection<KClass<out OnboardingTaskContract<*, *>>>

  /** The onboarding task [Service] to verify. */
  protected abstract val service: Supplier<Service>

  @Test
  fun taskManager_configuredCorrectly() {
    // Assert nodeComponent is configured correctly.
    assertThat(taskManager.nodeComponent).isEqualTo(nodeComponent)
  }

  @Test
  fun binder_configuredCorrectly() {
    // Assert supported local contract classes
    assertThat(binder.supportedLocalContractClasses)
      .containsExactlyElementsIn(supportedContractClasses)
    for (contractClass in supportedContractClasses) {
      val onboardingNode = OnboardingNode.extractNodeMetadata(contractClass.java)
      assertThat(onboardingNode.component).isEqualTo(nodeComponent)
    }
  }


  @Test
  fun service_configuredCorrectly() {
    // Assert a [OnboardingTaskManagerServiceBinder] is returned onBind.
    assertThat(service.get().onBind(Intent()))
      .isInstanceOf(OnboardingTaskManagerServiceBinder::class.java)
  }
}
