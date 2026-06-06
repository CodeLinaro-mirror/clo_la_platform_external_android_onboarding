package com.android.onboarding.control.annotations

/**
 * Annotates a Task contract to indicate that it sometimes calls into a foreign component to execute
 * some synchronous code there. This task can't execute synchronously due to the asynchronous IPC
 * involved.
 *
 * When annotated, this means we should prefer to launch the activity if we are blocking the UI as
 * it is likely to finish very quickly. To ignore this behaviour and launch the task anyway, the
 * intent used must have a boolean extra with the key RUN_IN_TASK set to true.
 *
 * We annotate this kind of tasks to avoid UI issues previously seen, e.g. b/445047938.
 */
annotation class CrossProcessSynchronous
