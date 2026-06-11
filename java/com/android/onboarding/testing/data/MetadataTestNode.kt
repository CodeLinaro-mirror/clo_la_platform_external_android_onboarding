package com.android.onboarding.testing.data

import android.os.PersistableBundle
import com.android.onboarding.compatibility.compatGetBoolean
import com.android.onboarding.compatibility.compatPutBoolean
import com.android.onboarding.contracts.annotations.BackgroundOnboardingNode
import com.android.onboarding.contracts.annotations.OnboardingNode
import com.android.onboarding.tasks.DescriptiveTaskMetadata
import com.android.onboarding.utils.StableEquality
import com.android.onboarding.utils.persistable.Persistable
import com.android.onboarding.utils.persistable.PersistableBundle
import com.android.onboarding.utils.persistable.PersistableDeserializer
import com.android.onboarding.utils.persistable.PersistableString
import com.android.onboarding.utils.resources.StringResource
import kotlinx.coroutines.delay

sealed interface MetadataTestNode :
  StrictTestOnboardingNode<EmitMetadataTaskInputData, PersistableString>

/**
 * A simple contract which uses [EmitMetadataTaskInputData] for input. The [PersistableString]
 * output is meaningless and should be ignored.
 */
@OnboardingNode(
  name = MetadataTestTaskContract.NAME,
  component = MetadataTestTaskContract.COMPONENT,
  background = BackgroundOnboardingNode(),
)
open class MetadataTestTaskContract :
  TestOnboardingTaskContract<EmitMetadataTaskInputData, PersistableString>(
    EmitMetadataTaskInputData,
    PersistableString,
  ),
  TestOnboardingNodeContract<EmitMetadataTaskInputData, PersistableString> {
  @OnboardingNode(
    name = MetadataTestTaskContract.NAME,
    component = MetadataTestTaskContract.COMPONENT,
    background = BackgroundOnboardingNode(),
  )
  companion object : MetadataTestTaskContract() {
    /** [MetadataTestTaskContract.nodeName] */
    const val NAME = "MetadataTestTask"

    /** [MetadataTestTaskContract.nodeComponent] */
    const val COMPONENT = D.COMPONENT
  }
}

/** A simple implementation of [MetadataTestTaskContract] which emits metadata updates. */
open class MetadataTestTask :
  TestOnboardingTask<EmitMetadataTaskInputData, PersistableString>(MetadataTestTaskContract),
  MetadataTestNode {

  override suspend fun execute(input: EmitMetadataTaskInputData): PersistableString {
    val headerString = if (input.useHugeString) D.STRING_HUGE else "header"
    for (i in 1..input.numOfMetadataUpdates) {
      updateMetadata(
        DescriptiveTaskMetadata::class.java,
        DescriptiveTaskMetadata(
          header = StringResource("$headerString$i"),
          description = StringResource("description$i"),
        ),
      )

      if (i < input.numOfMetadataUpdates) {
        // Delay between metadata updates.
        delay(input.delayBetweenMetadataUpdatesInMs)
      }
    }
    // The returned value is meaningless and should be ignored.
    return PD.STRING
  }
}

data class EmitMetadataTaskInputData(
  /** The number of metadata updates. Defaults to 3. */
  val numOfMetadataUpdates: Int = 3,
  /** Delay between metadata updates in milliseconds. Defaults to 0. */
  val delayBetweenMetadataUpdatesInMs: Long = 0,
  /** Use huge string instead of "header" for input/output. Defaults to false. */
  val useHugeString: Boolean = false,
) : Persistable, StableEquality {
  override fun toPersistableBundle(): PersistableBundle = PersistableBundle {
    putInt(KEY_NUM_OF_METADATA_UPDATES, numOfMetadataUpdates)
    putLong(KEY_DELAY_BETWEEN_METADATA_UPDATES_IN_MS, delayBetweenMetadataUpdatesInMs)
    compatPutBoolean(KEY_USE_HUGE_STRING, useHugeString)
  }

  companion object : PersistableDeserializer<EmitMetadataTaskInputData> {
    const val KEY_NUM_OF_METADATA_UPDATES = "num_of_metadata_updates"
    const val KEY_DELAY_BETWEEN_METADATA_UPDATES_IN_MS = "delay_between_metadata_updates_in_ms"
    const val KEY_USE_HUGE_STRING = "use_huge_string"

    override fun fromPersistableBundle(persistableBundle: PersistableBundle) =
      EmitMetadataTaskInputData(
        requireNotNull(persistableBundle.getInt(KEY_NUM_OF_METADATA_UPDATES)) {
          "$KEY_NUM_OF_METADATA_UPDATES has no value"
        },
        requireNotNull(persistableBundle.getLong(KEY_DELAY_BETWEEN_METADATA_UPDATES_IN_MS)) {
          "$KEY_DELAY_BETWEEN_METADATA_UPDATES_IN_MS has no value"
        },
        requireNotNull(persistableBundle.compatGetBoolean(KEY_USE_HUGE_STRING)) {
          "$KEY_USE_HUGE_STRING has no value"
        },
      )
  }
}
