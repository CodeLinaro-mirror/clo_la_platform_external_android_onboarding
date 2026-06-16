package com.android.onboarding.testing.data

import android.content.Context
import com.android.onboarding.contracts.annotations.BackgroundOnboardingNode
import com.android.onboarding.contracts.annotations.OnboardingNode
import com.android.onboarding.tasks.precalculation.PrecalculationTask
import com.android.onboarding.tasks.precalculation.PrecalculationTaskContract
import com.android.onboarding.tasks.precalculation.PrecalculationTrigger
import com.android.onboarding.tasks.precalculation.TypedPrecalculationTaskContract
import com.android.onboarding.tasks.precalculation.annotations.Precalculation
import com.android.onboarding.utils.persistable.PersistableInt
import com.android.onboarding.utils.persistable.PersistableString

/** A [PrecalculationTaskContract] which returns [Data.Persistable.INT]. */
@OnboardingNode(
  name = IntPrecalculationContract.NAME,
  component = IntPrecalculationContract.COMPONENT,
  background = BackgroundOnboardingNode(),
)
@Precalculation(triggers = [PrecalculationTrigger.UNKNOWN])
object IntPrecalculationContract : PrecalculationTaskContract() {
  const val COMPONENT = D.COMPONENT
  const val NAME = "IntPrecalculation"
}

/** @see IntPrecalculationContract */
class IntPrecalculationTask :
  PrecalculationTask<
    PersistableInt,
    IntPrecalculationContract,
    TypedPrecalculationTaskContract<IntPrecalculationContract, PersistableInt>,
  >() {
  override val contract = IntPrecalculationContract

  override suspend fun runTask(context: Context) = PD.INT
}

/** A [PrecalculationTaskContract] which returns [Data.Persistable.STRING]. */
@OnboardingNode(
  name = StringPrecalculationContract.NAME,
  component = StringPrecalculationContract.COMPONENT,
  background = BackgroundOnboardingNode(),
)
@Precalculation(triggers = [PrecalculationTrigger.UNKNOWN])
object StringPrecalculationContract : PrecalculationTaskContract() {
  const val COMPONENT = D.COMPONENT
  const val NAME = "StringPrecalculation"
}

/** @see StringPrecalculationContract */
class StringPrecalculationTask :
  PrecalculationTask<
    PersistableString,
    StringPrecalculationContract,
    TypedPrecalculationTaskContract<StringPrecalculationContract, PersistableString>,
  >() {
  override val contract = StringPrecalculationContract

  override suspend fun runTask(context: Context) = PD.STRING
}
