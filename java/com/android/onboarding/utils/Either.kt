package com.android.onboarding.utils

import com.android.onboarding.contracts.annotations.InternalOnboardingApi
import kotlin.Lazy as KLazy

/**
 * A wrapper over one of either [A] or [B] types guaranteeing **exactly** one being present.
 *
 * Underlying data can then be accessed safely via [process] method calls.
 *
 * @property a value for [A] type. It is guaranteed to always be null when [b] is non null.
 * @property b value for [B] type. It is guaranteed to always be null when [a] is non null.
 */
@OptIn(InternalOnboardingApi::class)
open class Either<out A, out B>
@InternalOnboardingApi
protected constructor(private val aIsSet: Boolean, val a: A?, val b: B?) {
  /** Access the underlying data depending on the type and process it. */
  @Suppress("UNCHECKED_CAST") // Safety enforced by builders.
  fun <R> process(onA: (data: A) -> R, onB: (data: B) -> R): R {
    return if (aIsSet) {
      onA(a as A)
    } else {
      onB(b as B)
    }
  }

  /**
   * Map this [Either] to another by applying supplied conversions for each of the possible values
   * as needed.
   */
  fun <RA, RB> map(onA: (data: A) -> RA, onB: (data: B) -> RB): Either<RA, RB> =
    process(onA = { a(onA(it)) }, onB = { b(onB(it)) })

  /** Convert this [Either] to [Either.Lazy] for further lazy processing. */
  fun toLazy(): Lazy<A, B> = Lazy { this }

  override fun toString() = process(onA = { "Either(a=$it)" }, onB = { "Either(b=$it)" })

  /** Strict version of [Either] which enforces non-null values. */
  open class Strict<A : Any, B : Any> protected constructor(a: A?, b: B?) :
    Either<A, B>(aIsSet = a != null, a, b) {
    init {
      require((a == null && b != null) || (a != null && b == null)) {
        "Either.Strict was constructed without a single non-null value: a=$a, b=$b"
      }
    }
  }

  /** Lazy version of [Either] which does not evaluate until [Lazy.value] is called. */
  open class Lazy<out A, out B>(private val delegate: KLazy<Either<A, B>>) :
    KLazy<Either<A, B>> by delegate {
    constructor(delegate: () -> Either<A, B>) : this(lazy(delegate))

    /** [Either.process] lazily. */
    fun <R> process(onA: (data: A) -> R, onB: (data: B) -> R): KLazy<R> = lazy {
      delegate.value.process(onA, onB)
    }

    /** [Either.map] lazily. */
    fun <RA, RB> map(onA: (data: A) -> RA, onB: (data: B) -> RB): Lazy<RA, RB> = Lazy {
      delegate.value.map(onA, onB)
    }

    /** [Either.map] lazily. */
    fun <RA, RB> flatMap(onA: (data: A) -> KLazy<RA>, onB: (data: B) -> KLazy<RB>): Lazy<RA, RB> =
      map(onA = { onA(it).value }, onB = { onB(it).value })
  }

  companion object {
    /** Construct [Either] with [a] value. */
    fun <A, B> a(a: A) = Either<A, B>(aIsSet = true, a = a, b = null)

    /** Construct [Either] with [b] value. */
    fun <A, B> b(b: B) = Either<A, B>(aIsSet = false, a = null, b = b)
  }
}
