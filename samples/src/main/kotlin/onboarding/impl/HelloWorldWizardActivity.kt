package com.android.onboarding.sample.onboarding.impl

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import com.android.onboarding.contracts.OnboardingActivity
import com.android.onboarding.sample.TAG
import com.android.onboarding.sample.onboarding.contracts.HelloWorldWizardActivityContract
import com.android.onboarding.sample.ui.HelloWorldScreen
import com.android.onboarding.utils.persistable.Intent

@OnboardingActivity(HelloWorldWizardActivityContract::class)
class HelloWorldWizardActivity : ComponentActivity() {
  private val contract = HelloWorldWizardActivityContract

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    contract.attach(this)
    enableEdgeToEdge()
    setContent {
      MaterialTheme(darkColorScheme()) {
        HelloWorldScreen(
          onSubmit = { result ->
            Log.i(TAG, "HelloWorldWizardActivity: Finishing with '${result}'")
            val activityResult = contract.performSetResult(Intent { putExtra("result", result) })
            setResult(activityResult.resultCode, activityResult.data)
            finish()
          }
        )
      }
    }
  }
}
