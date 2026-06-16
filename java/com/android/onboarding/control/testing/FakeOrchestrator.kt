package com.android.onboarding.control.testing

import com.android.onboarding.compatibility.InstantSource
import com.android.onboarding.control.NextActionController
import com.android.onboarding.control.Orchestrator
import com.android.onboarding.control.selftriggering.SelfTriggeringManager
import com.android.onboarding.tasks.OnboardingTaskManager
import com.android.onboarding.utils.StableEquality
import com.android.onboarding.utils.persistable.Persistable
import com.android.onboarding.utils.persistable.PersistableDeserializer
import com.android.onboarding.versions.OnboardingChanges
import kotlin.coroutines.CoroutineContext

/** Implementation of [Orchestrator] for use in tests. */
class FakeOrchestrator<ResultT : Persistable, ContextT>(
  override val nextActionController: NextActionController<ResultT, ContextT>,
  selfTriggeringManager: SelfTriggeringManager,
  onboardingTaskManager: OnboardingTaskManager,
  onboardingChanges: OnboardingChanges,
  dispatcher: CoroutineContext,
  resultDeserializer: PersistableDeserializer<ResultT>,
  contextDeserializer: PersistableDeserializer<ContextT>,
  instantSource: InstantSource,
) :
  Orchestrator<ResultT, ContextT>(
    selfTriggeringManager,
    onboardingTaskManager,
    onboardingChanges,
    dispatcher,
    resultDeserializer,
    contextDeserializer,
    instantSource,
  ) where ContextT : Persistable, ContextT : StableEquality
