package com.android.onboarding.contracts.provisioning

/** Container for various intent flags used by provisioning */
object FLAGS {
  inline val FLAG_SUPPORTED_MODES_ORGANIZATION_OWNED: Int
    get() = 1 // DevicePolicyManager.FLAG_SUPPORTED_MODES_ORGANIZATION_OWNED

  inline val FLAG_SUPPORTED_MODES_DEVICE_OWNER: Int
    get() = 2 // DevicePolicyManager.FLAG_SUPPORTED_MODES_DEVICE_OWNER
}
