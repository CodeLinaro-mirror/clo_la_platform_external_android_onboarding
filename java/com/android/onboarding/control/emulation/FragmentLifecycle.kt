package com.android.onboarding.control.emulation

import android.app.Fragment
import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup

/** [LifecycleLogic] for the [Fragment] lifecycle. */
abstract class FragmentLifecycle<R> : LifecycleLogic<R>() {
  /** See [Fragment.onAttach]. */
  open fun onAttach(context: Context) {}

  /** See [Fragment.onCreate]. */
  open fun onCreate(savedInstanceState: Bundle?) {}

  /** See [Fragment.onCreateView]. */
  open fun onCreateView(
    inflater: LayoutInflater,
    container: ViewGroup?,
    savedInstanceState: Bundle?,
  ): View? = null

  /** See [Fragment.onViewCreated]. */
  open fun onViewCreated(view: View, savedInstanceState: Bundle?) {}

  /** See [Fragment.onViewStateRestored]. */
  open fun onViewStateRestored(savedInstanceState: Bundle?) {}

  /** See [Fragment.onStart]. */
  open fun onStart() {}

  /** See [Fragment.onResume]. */
  open fun onResume() {}

  /** See [Fragment.onPause]. */
  open fun onPause() {}

  /** See [Fragment.onStop]. */
  open fun onStop() {}

  /** See [Fragment.onSaveInstanceState]. */
  open fun onSaveInstanceState(outState: Bundle) {}

  /** See [Fragment.onDestroyView]. */
  open fun onDestroyView() {}

  /** See [Fragment.onDestroy]. */
  open fun onDestroy() {}
}
