package com.android.onboarding.contracts.provisioning

enum class ProvisioningTrigger(val id: Int) {
  Unspecified(0), // DevicePolicyManager.PROVISIONING_TRIGGER_UNSPECIFIED
  CloudEnrollment(1), // DevicePolicyManager.PROVISIONING_TRIGGER_CLOUD_ENROLLMENT
  QR(2), // DevicePolicyManager.PROVISIONING_TRIGGER_QR_CODE
  @Deprecated("Deprecated in DevicePolicyManager")
  PersistentDeviceOwner(3), // DevicePolicyManager.PROVISIONING_TRIGGER_PERSISTENT_DEVICE_OWNER
  ManagedAccount(4), // DevicePolicyManager.PROVISIONING_TRIGGER_MANAGED_ACCOUNT
  NFC(5); // DevicePolicyManager.PROVISIONING_TRIGGER_NFC

  companion object {
    operator fun invoke(id: Int): ProvisioningTrigger =
      when (id) {
        Unspecified.id -> Unspecified
        CloudEnrollment.id -> CloudEnrollment
        QR.id -> QR
        PersistentDeviceOwner.id -> PersistentDeviceOwner
        ManagedAccount.id -> ManagedAccount
        NFC.id -> NFC
        else -> error("Unknown ProvisioningTrigger(id=$id)")
      }
  }
}
