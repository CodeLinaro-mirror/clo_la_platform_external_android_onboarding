package com.android.onboarding.tasks.precalculation

import com.android.onboarding.utils.persistable.Persistable

/**
 * Interface used to add type information to a [PrecalculationTaskContract] to be used with a
 * [PrecalculationTask].
 *
 * See the docs for [PrecalculationTaskContract] for information on how to use this.
 */
interface TypedPrecalculationTaskContract<T : PrecalculationTaskContract, O : Persistable>
