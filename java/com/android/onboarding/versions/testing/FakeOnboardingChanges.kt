package com.android.onboarding.versions.testing

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import com.android.onboarding.contracts.annotations.InternalOnboardingApi
import com.android.onboarding.nodes.ComponentRef
import com.android.onboarding.utils.logging.OnboardingLog as Log
import com.android.onboarding.versions.ComplianceDate
import com.android.onboarding.versions.MutableOnboardingChanges
import com.android.onboarding.versions.annotations.ChangeId
import com.android.onboarding.versions.annotations.ChangeRadius
import com.android.onboarding.versions.changes.ALL_CHANGE_IDS
import java.lang.IllegalArgumentException
import java.lang.IllegalStateException
import java.lang.UnsupportedOperationException

/**
 * Fake implementation of [OnboardingChanges][com.android.onboarding.versions.OnboardingChanges].
 *
 * The [component] argument passed into the constructor represents the executing component
 * (an @OnboardingComponent annotated constant)
 */
@OptIn(InternalOnboardingApi::class)
@SuppressLint("NewApi") // We don't use any system APIs from <24
class FakeOnboardingChanges(private val component: ComponentRef) : MutableOnboardingChanges {
  @Deprecated("Use ComponentRef variant.")
  constructor(component: String) : this(ComponentRef(component))

  /**
   * Initialize [FakeOnboardingChanges] with [complianceDate] extracted from the [application]
   * manifest.
   */
  @Deprecated("Use ComponentRef variant.")
  constructor(component: String, application: Context) : this(ComponentRef(component), application)

  constructor(component: ComponentRef, application: Context) : this(component) {
    val complianceDate =
      try {
        application.packageManager
          .getApplicationInfo(application.packageName, PackageManager.GET_META_DATA)
          .metaData
          ?.getString("onboarding-compliance-date")
      } catch (e: Exception) {
        Log.w("FakeOnboardingChanges", "Failed to extract complianceDate for $component", e)
        null
      }
    if (complianceDate != null) {
      this.complianceDate = ComplianceDate(complianceDate)
    }
  }

  private val supportedChanges = mutableMapOf<String, MutableMap<Long, Boolean>>()
  private val supportedTags = mutableMapOf<String, MutableMap<String, Boolean>>()
  private val packageComplianceDates = mutableMapOf<String, ComplianceDate>()

  /** Set the compliance date of a component. Defaults to [ComplianceDate.EARLIEST]. */
  override fun setComplianceDate(component: ComponentRef, complianceDate: ComplianceDate) {
    packageComplianceDates[component.nodePackage] = complianceDate
    loadSupportedChanges(component)
  }

  override fun getComplianceDate(component: ComponentRef) =
    packageComplianceDates.computeIfAbsent(component.nodePackage) { ComplianceDate.EARLIEST }

  /** The compliance date of the executing component. */
  var complianceDate: ComplianceDate
    get() = getComplianceDate(component)
    set(value) {
      setComplianceDate(component, value)
    }

  override fun enableTag(tag: String) {
    enableTag(component, tag)
  }

  override fun setTagEnabled(component: ComponentRef, tag: String, enabled: Boolean) {
    supportedTags.computeIfAbsent(component.nodePackage) { mutableMapOf() }[tag] = enabled
  }

  override fun enableChange(changeId: Long) {
    enableChange(component, changeId)
  }

  override fun disableChange(changeId: Long) {
    disableChange(component, changeId)
  }

  override fun disableTag(tag: String) {
    disableTag(component, tag)
  }

  override fun setChangeEnabled(changeId: Long, enabled: Boolean) =
    setChangeEnabled(component, changeId, enabled)

  override fun setChangeEnabled(component: ComponentRef, changeId: Long, enabled: Boolean) {
    supportedChanges.computeIfAbsent(component.nodePackage) { mutableMapOf() }[changeId] = enabled
  }

  override fun resetChange(changeId: Long) {
    resetChange(component, changeId)
  }

  override fun resetChange(component: ComponentRef, changeId: Long) {
    supportedChanges.computeIfAbsent(component.nodePackage) { mutableMapOf() }.remove(changeId)
  }

  override fun resetTag(tag: String) {
    resetTag(component, tag)
  }

  override fun resetTag(component: ComponentRef, tag: String) {
    supportedTags.computeIfAbsent(component.nodePackage) { mutableMapOf() }.remove(tag)
  }

  override fun currentProcessSupportsChange(changeId: Long): Boolean {
    return componentSupportsChange(component, changeId)
  }

  override fun requireCurrentProcessSupportsChange(changeId: Long) {
    if (currentProcessSupportsChange(changeId)) {
      return
    }

    // currentProcessSupportsChange will throw if this is null
    val changeData = ALL_CHANGE_IDS[changeId]!!

    if (changeData.available == ChangeId.NOT_AVAILABLE) {
      throw UnsupportedOperationException(
        "This API is not available. The change ($changeId) is set to not available. See OnboardingChanges for options for enabling this change during test and development."
      )
    }

    throw UnsupportedOperationException(
      "This API is not available. The change ($changeId) is available as of ${changeData.available} but the compliance date of this package is $complianceDate"
    )
  }

  /** This is non-functional on the fake. Set compliance dates directly. */
  override fun loadSupportedChanges(component: ComponentRef) {}

  override fun componentSupportsChange(component: ComponentRef, changeId: Long): Boolean {
    val packageName = component.nodePackage

    val changeData =
      ALL_CHANGE_IDS[changeId]
        ?: throw IllegalStateException(
          "Invalid change ID $changeId - this should have been blocked by the conformance checker"
        )

    if (
      changeData.changeRadius == ChangeRadius.SINGLE_COMPONENT &&
        packageName != this.component.nodePackage
    ) {
      // This should be blocked by conformance
      throw IllegalArgumentException(
        "You cannot query changes which are SINGLE_COMPONENT across process boundaries."
      )
    }

    val overrideSupport = supportedChanges[packageName]?.get(changeId)
    if (overrideSupport != null) {
      return overrideSupport
    }

    for (tag in changeData.tags) {
      val supportedTag = supportedTags[packageName]?.get(tag)
      if (supportedTag != null) {
        return supportedTag
      }
    }

    // (this call should be blocked by conformance)
    if (changeData.released != ChangeId.NOT_RELEASED) {
      return true
    }

    // The fake does not support the "if it cannot be found then we assume no support" functionality

    return getComplianceDate(component).isAvailable(changeData)
  }
}
