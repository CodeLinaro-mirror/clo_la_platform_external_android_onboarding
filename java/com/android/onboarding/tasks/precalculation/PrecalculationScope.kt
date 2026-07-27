package com.android.onboarding.tasks.precalculation

import javax.inject.Qualifier

/** Qualifier for injecting the [CoroutineScope] used for precalculation tasks. */
@Qualifier @Retention(AnnotationRetention.RUNTIME) annotation class PrecalculationScope
