package com.android.onboarding.sample.ui

import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.launch
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.onboarding.control.OrchestratedResult
import com.android.onboarding.sample.TAG
import com.android.onboarding.sample.onboarding.OnboardingTaskService
import com.android.onboarding.sample.onboarding.contracts.HelloWorldWizardActivityContract
import com.android.onboarding.sample.onboarding.contracts.HelloWorldWizardTaskContract
import com.android.onboarding.tasks.OnboardingTaskState
import com.android.onboarding.utils.persistable.PersistableIntent
import com.android.onboarding.wizardmanager.actions.PersistableWizardResult
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun MainScreen() {
  Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
    Box(
      modifier = Modifier.fillMaxSize().padding(innerPadding),
      contentAlignment = Alignment.Center,
    ) {
      Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Text(
          text = "Onboarding Preview",
          style = MaterialTheme.typography.headlineLarge,
        )
        val coroutineScope = rememberCoroutineScope()
        val context = LocalContext.current
        var activityResult by remember { mutableStateOf<String?>(null) }
        val activityLauncher =
          rememberLauncherForActivityResult(HelloWorldWizardActivityContract) {
            val result = it.getStringExtra("result")
            Log.i(TAG, "MainActivity: Got result from activity '${result}'")
            activityResult = result
          }

        TextButton(
          onClick = {
            activityLauncher.launch()
          }
        ) {
          Text("Launch Activity via contract")
        }
        var taskRunning by remember { mutableStateOf(false) }
        var taskResult by remember {
          mutableStateOf<
            OnboardingTaskState.Completed<OrchestratedResult<PersistableWizardResult>>?
          >(
            null
          )
        }
        TextButton(
          enabled = !taskRunning,
          onClick = {
            taskRunning = true
            taskResult = null
            coroutineScope
              .launch {
                Log.i(TAG, "MainActivity: Starting $HelloWorldWizardTaskContract")
                taskResult =
                  OnboardingTaskService.otm(context)
                    .runTaskAndGetResult(
                      HelloWorldWizardTaskContract,
                      PersistableIntent(),
                    )
                delay(1.seconds)
                Log.i(TAG, "MainActivity: Finished $HelloWorldWizardTaskContract with $taskResult")
              }
              .invokeOnCompletion { taskRunning = false }
          },
        ) {
          Text("Launch Task via contract")
          if (taskRunning) CircularProgressIndicator(modifier = Modifier.padding(start = 12.dp))
        }
        if (activityResult != null) {
          LargeTextCard(
            "Activity Result",
            "$activityResult",
            onDismiss = { activityResult = null },
          )
        }
        if (!taskRunning && taskResult != null) {
          LargeTextCard("Task Result", "$taskResult", onDismiss = { taskResult = null })
        }
      }
    }
  }
}

@Composable
fun LargeTextCard(
  title: String,
  largeContentText: String,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var isExpanded by remember { mutableStateOf(false) }

  Card(
    modifier = modifier.fillMaxWidth().padding(16.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .padding(16.dp)
          .animateContentSize(
            animationSpec =
              spring(
                dampingRatio = Spring.DampingRatioLowBouncy,
                stiffness = Spring.StiffnessLow,
              )
          )
    ) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      Spacer(modifier = Modifier.height(8.dp))

      Text(
        text = largeContentText,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurface,
        lineHeight = 20.sp,
        maxLines = if (isExpanded) Int.MAX_VALUE else 4,
        overflow = TextOverflow.Ellipsis,
      )

      Spacer(modifier = Modifier.height(4.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = if (isExpanded) "Show Less" else "Show More",
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.primary,
          modifier =
            Modifier.clickable { isExpanded = !isExpanded }
              .padding(vertical = 6.dp, horizontal = 12.dp),
        )
        Text(
          text = "Close",
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.error,
          modifier =
            Modifier.clickable { onDismiss() }.padding(vertical = 6.dp, horizontal = 12.dp),
        )
      }
    }
  }
}

@Preview(showBackground = true)
@Composable
private fun GreetingPreview() {
  MainScreen()
}
