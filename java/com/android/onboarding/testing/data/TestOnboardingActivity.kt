package com.android.onboarding.testing.data

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.appcompat.R as RCompat
import androidx.activity.result.ActivityResult
import androidx.lifecycle.lifecycleScope
import com.android.onboarding.activity.OnboardingActivity
import com.android.onboarding.contracts.OnboardingActivityApiContract
import com.android.onboarding.utils.persistable.Persistable
import com.android.onboarding.utils.persistable.PersistableDeserializer
import com.android.onboarding.utils.persistable.fromActivityResult
import com.android.onboarding.utils.persistable.fromIntent
import com.android.onboarding.utils.persistable.toActivityResult
import com.android.onboarding.utils.persistable.toIntent
import kotlin.reflect.KClass
import kotlinx.coroutines.launch

/**
 * An implementation of [TestOnboardingNodeContract] for [OnboardingActivityApiContract].
 *
 * @property activity the activity class to use when creating intents for launches.
 */
abstract class TestOnboardingActivityContract<I : Persistable, O : Persistable>(
  private val activity: KClass<out TestOnboardingActivity<I, O>>,
  override val inputDeserializer: PersistableDeserializer<I>,
  override val outputDeserializer: PersistableDeserializer<O>,
) : OnboardingActivityApiContract<I, O>(), TestOnboardingNodeContract<I, O> {

  override fun performCreateIntent(context: Context, arg: I) =
    inputDeserializer.toIntent(arg, Intent(context, activity.java))

  override fun performExtractArgument(intent: Intent) = inputDeserializer.fromIntent(intent)

  override fun performParseResult(result: ActivityResult): O =
    this.outputDeserializer.fromActivityResult(result)

  override fun performSetResult(result: O) = this.outputDeserializer.toActivityResult(result)
}

/**
 * Even more streamlined version of [TestOnboardingActivityContract] which uses the same type for
 * both its inputs and outputs.
 */
abstract class MatchingTestOnboardingActivityContract<T : Persistable>(
  activity: KClass<out TestOnboardingActivity<T, T>>,
  deserializer: PersistableDeserializer<T>,
) : TestOnboardingActivityContract<T, T>(activity, deserializer, deserializer)

/**
 * A base for all test activities which removes basic boilerplate to make it compatible with
 * robolectric.
 *
 * Implementations should override [execute] method, which will be called at the end of [onCreate]
 * to obtain result and finish an activity with it.
 */
abstract class TestOnboardingActivity<I : Persistable, O : Persistable>(
  override val contract: OnboardingActivityApiContract<I, O>
) : OnboardingActivity<I, O, OnboardingActivityApiContract<I, O>>(), TestOnboardingNode<I, O> {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    // Needed to be able to launch via robolectric without AndroidManifest.xml
    setTheme(RCompat.style.Base_Theme_AppCompat)
    lifecycleScope.launch {
      val result = execute(argument)
      if (result != null) {
        prepareResult(result).commit()
      }
    }
  }
}
