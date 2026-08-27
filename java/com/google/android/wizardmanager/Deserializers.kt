package com.google.android.wizardmanager

import android.os.PersistableBundle
import com.android.onboarding.config.OnboardingConfig
import com.android.onboarding.utils.persistable.PersistableDeserializer
import com.android.onboarding.utils.persistable.getPersistable
import com.android.onboarding.utils.persistable.getPersistableList
import com.google.android.wizardmanager.WizardAction.BRANCHES_KEY
import com.google.android.wizardmanager.WizardAction.CONFIG_KEY
import com.google.android.wizardmanager.WizardAction.DEPENDENCY_TREE_KEY
import com.google.android.wizardmanager.WizardAction.FLOW_KEY
import com.google.android.wizardmanager.WizardAction.ID_KEY
import com.google.android.wizardmanager.WizardAction.IF_FLOW_KEY
import com.google.android.wizardmanager.WizardAction.IF_LIFECYCLE_KEY
import com.google.android.wizardmanager.WizardAction.INDEX_KEY
import com.google.android.wizardmanager.WizardAction.NODE_KEY
import com.google.android.wizardmanager.WizardAction.PRIMARY_KEY
import com.google.android.wizardmanager.WizardAction.SCRIPT_URI_KEY
import com.google.android.wizardmanager.WizardAction.UI_DEPENDENCY_TREE_KEY
import com.google.android.wizardmanager.WizardAction.URI_KEY
import com.google.android.wizardmanager.WizardBranchArray.DEFAULT_ACTION_ID_KEY
import com.google.android.wizardmanager.WizardBranchArray.DEFAULT_PRIMARY_ACTION_ID_KEY
import com.google.android.wizardmanager.WizardBranchArray.MAP_KEY
import com.google.android.wizardmanager.WizardBranchArray.PRIMARY_MAP_KEY
import com.google.android.wizardmanager.WizardScript.ACTION_LIST_KEY
import com.google.android.wizardmanager.WizardScript.CONFIG_KEY as WIZARD_SCRIPT_CONFIG_KEY
import com.google.android.wizardmanager.WizardScript.FIRST_ACTION_INDEX_KEY
import com.google.android.wizardmanager.WizardScript.SCRIPT_URI_KEY as WIZARD_SCRIPT_SCRIPT_URI_KEY
import com.google.android.wizardmanager.WizardScript.VERSION_KEY
import com.google.android.wizardmanager.WizardStack.SIZE_KEY

// Ideally the objects in this file should be companion objects to the classes themselves, but
// we can't do that until they are converted to Kotlin

object Deserializers {
  object WizardAction : PersistableDeserializer<com.google.android.wizardmanager.WizardAction> {
    override fun fromPersistableBundle(
      persistableBundle: PersistableBundle
    ): com.google.android.wizardmanager.WizardAction {
      val scriptUri = persistableBundle.getString(SCRIPT_URI_KEY) ?: error("Missing SCRIPT_URI")
      val index = persistableBundle.getInt(INDEX_KEY)
      val branches =
        persistableBundle.getPersistable(BRANCHES_KEY, WizardBranchArray)
          ?: error("Missing BRANCHES")
      return com.google.android.wizardmanager.WizardAction.Builder(scriptUri, index)
        .id(persistableBundle.getString(ID_KEY))
        .uri(persistableBundle.getString(URI_KEY))
        .node(persistableBundle.getString(NODE_KEY))
        .ifLifecycle(persistableBundle.getString(IF_LIFECYCLE_KEY))
        .flow(persistableBundle.getString(FLOW_KEY))
        .ifFlow(persistableBundle.getString(IF_FLOW_KEY))
        .branches(branches)
        .dependencies(persistableBundle.getPersistable(DEPENDENCY_TREE_KEY, WizardActionDependency))
        .uiDependencies(
          persistableBundle.getPersistable(UI_DEPENDENCY_TREE_KEY, WizardActionDependency)
        )
        .config(persistableBundle.getPersistable(CONFIG_KEY, OnboardingConfig))
        .primary(persistableBundle.getBoolean(PRIMARY_KEY, false))
        .build()
    }
  }

  object WizardActionDependency :
    PersistableDeserializer<com.google.android.wizardmanager.WizardActionDependency> {
    private const val DEPENDENCY_TYPE_KEY = "dependency_type"
    private const val GROUPING_TYPE_KEY = "grouping_type"
    private const val ACTION_ID_KEY = "action_id"
    private const val CHILDREN_KEY = "children"
    private const val REQUIREMENT_TYPE_KEY = "requirement_type"

    override fun fromPersistableBundle(
      persistableBundle: PersistableBundle
    ): com.google.android.wizardmanager.WizardActionDependency {
      val dependencyTypeValue = persistableBundle.getInt(DEPENDENCY_TYPE_KEY)
      val groupingTypeValue = persistableBundle.getInt(GROUPING_TYPE_KEY)
      val requirementTypeValue = persistableBundle.getInt(REQUIREMENT_TYPE_KEY, 0)
      val groupingType =
        com.google.android.wizardmanager.WizardActionDependency.GroupingType.fromValue(
          groupingTypeValue
        )
      val dependencyType =
        com.google.android.wizardmanager.WizardActionDependency.DependencyType.fromValue(
          dependencyTypeValue
        )
      val requirementType =
        com.google.android.wizardmanager.WizardActionDependency.RequirementType.fromValue(
          requirementTypeValue
        )
      val actionId = persistableBundle.getString(ACTION_ID_KEY)
      val children =
        persistableBundle.getPersistableList(CHILDREN_KEY, WizardActionDependency) ?: emptyList()

      return when (groupingType) {
        com.google.android.wizardmanager.WizardActionDependency.GroupingType.ACTION ->
          com.google.android.wizardmanager.WizardActionDependency.action(
            actionId!!,
            dependencyType,
            requirementType,
          )
        com.google.android.wizardmanager.WizardActionDependency.GroupingType.ALL_OF ->
          com.google.android.wizardmanager.WizardActionDependency.allOf(
            children.filterNotNull(),
            dependencyType,
          )
        com.google.android.wizardmanager.WizardActionDependency.GroupingType.ANY_OF ->
          com.google.android.wizardmanager.WizardActionDependency.anyOf(
            children.filterNotNull(),
            dependencyType,
          )
        com.google.android.wizardmanager.WizardActionDependency.GroupingType.NOT ->
          com.google.android.wizardmanager.WizardActionDependency.not(
            children.filterNotNull().single(),
            dependencyType,
          )
      }
    }
  }

  object WizardScript : PersistableDeserializer<com.google.android.wizardmanager.WizardScript> {
    override fun fromPersistableBundle(
      persistableBundle: PersistableBundle
    ): com.google.android.wizardmanager.WizardScript {
      val scriptUri =
        persistableBundle.getString(WIZARD_SCRIPT_SCRIPT_URI_KEY) ?: error("Missing SCRIPT_URI")
      val actionList =
        persistableBundle.getPersistableList(ACTION_LIST_KEY, WizardAction)
          ?: error("Missing ACTION_LIST")
      val firstActionIndex = persistableBundle.getInt(FIRST_ACTION_INDEX_KEY)
      val version = persistableBundle.getInt(VERSION_KEY)
      val config = persistableBundle.getPersistable(WIZARD_SCRIPT_CONFIG_KEY, OnboardingConfig)
      return WizardScript(scriptUri, actionList, firstActionIndex, version, config)
    }
  }

  object WizardBranchArray :
    PersistableDeserializer<com.google.android.wizardmanager.WizardBranchArray> {
    override fun fromPersistableBundle(
      persistableBundle: PersistableBundle
    ): com.google.android.wizardmanager.WizardBranchArray =
      WizardBranchArray().also {
        it.defaultActionId = persistableBundle.getString(DEFAULT_ACTION_ID_KEY)
        it.defaultPrimaryActionId = persistableBundle.getString(DEFAULT_PRIMARY_ACTION_ID_KEY)
        val map = persistableBundle.getPersistableBundle(MAP_KEY) ?: error("Missing map")
        for (k in map.keySet()) {
          it.put(Integer.valueOf(k), map.getString(k))
        }
        val primaryMap = persistableBundle.getPersistableBundle(PRIMARY_MAP_KEY)
        if (primaryMap != null) {
          for (k in primaryMap.keySet()) {
            it.putPrimaryActionId(Integer.valueOf(k), primaryMap.getString(k))
          }
        }
      }
  }

  object WizardStack : PersistableDeserializer<com.google.android.wizardmanager.WizardStack> {
    override fun fromPersistableBundle(
      persistableBundle: PersistableBundle
    ): com.google.android.wizardmanager.WizardStack =
      WizardStack().also {
        val size = persistableBundle.getInt(SIZE_KEY)

        for (i in 0..<size) {
          // Deserialize each entry defensively. A WizardStack is handed across process
          // boundaries between onboarding binaries that can be at different versions (e.g. an
          // updated, unbundled SetupWizard APK interacting with an older in-ROM OEM/Pixel
          // SetupWizard APK). When the WizardAction serialization layout differs between those
          // binaries, Parcel field skew can produce a malformed entry (e.g. missing SCRIPT_URI)
          // or a null entry. Skip the unusable entry and keep the salvageable ones rather than
          // aborting the whole onboarding session with a fatal crash.
          try {
            val action = persistableBundle.getPersistable(i.toString(), WizardAction)
            if (action == null) {
              WzmLog.w(
                "Skipping null WizardStack entry at index $i, this could cause some actions/flows to be skipped."
              )
            } else {
              it.push(action)
            }
          } catch (e: RuntimeException) {
            WzmLog.e(
              "Dropping malformed WizardStack entry at index $i, this could cause some actions/flows to be skipped.",
              e,
            )
          }
        }
      }
  }
}
