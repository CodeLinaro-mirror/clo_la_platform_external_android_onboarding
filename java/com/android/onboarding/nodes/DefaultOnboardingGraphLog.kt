package com.android.onboarding.nodes

import java.util.concurrent.CopyOnWriteArraySet

class DefaultOnboardingGraphLog : OnboardingGraphLog {

  private val observers = CopyOnWriteArraySet<OnboardingGraphLog.Observer>()

  override fun addObserver(observer: OnboardingGraphLog.Observer) {
    observers.add(observer)
  }

  override fun removeObserver(observer: OnboardingGraphLog.Observer) {
    observers.remove(observer)
  }

  override fun log(event: OnboardingEvent) {
    observers.forEach { it.onEvent(event) }
  }
}
