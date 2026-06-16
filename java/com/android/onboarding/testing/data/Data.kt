package com.android.onboarding.testing.data

import android.net.Uri
import androidx.core.net.toUri
import com.android.onboarding.common.annotations.OnboardingComponent
import com.android.onboarding.contracts.annotations.InternalOnboardingApi
import com.android.onboarding.nodes.ComponentRef
import com.android.onboarding.nodes.NodeId
import com.android.onboarding.nodes.NodeRef
import com.android.onboarding.nodes.UniqueNodeRef
import com.android.onboarding.utils.persistable.PersistableInt
import com.android.onboarding.utils.persistable.PersistableString
import kotlin.random.Random

/** Various data values to be used for stub test data. */
@OptIn(InternalOnboardingApi::class)
data object Data {
  /** A sample android package value. */
  const val PACKAGE: String = "com.android.onboarding.testing.data"

  /** A sample namespaced [Intent][android.content.Intent] action. */
  const val ACTION: String = "$PACKAGE.ACTION"

  /** A sample namespaced key for generic values. */
  const val KEY: String = "$PACKAGE.KEY"

  /** A sample namespaced key for string values. */
  const val KEY_STRING: String = "$PACKAGE.KEY_STRING"

  /** A sample namespaced key for boolean values. */
  const val KEY_BOOLEAN: String = "$PACKAGE.KEY_BOOLEAN"

  /** A sample namespaced key for int values. */
  const val KEY_INT: String = "$PACKAGE.KEY_INT"

  /** A sample namespaced key for parcelable values. */
  const val KEY_PARCELABLE: String = "$PACKAGE.KEY_PARCELABLE"

  /** A sample UpperCamelCased name value. */
  const val NAME: String = "TestName"

  /** A sample [OnboardingComponent] annotated value. */
  @OnboardingComponent(name = "TestComponent", packageName = PACKAGE, subName = "data")
  const val COMPONENT: String = "$PACKAGE/data"

  /** A sample [NodeId] in a range of `-9001..-9999`. */
  const val NODE_ID: NodeId = -9001

  /** @see NODE_ID */
  const val NODE_ID2: NodeId = -9002
  /** @see NODE_ID */
  const val NODE_ID3: NodeId = -9003
  // ----- Primitive values -----
  /** A sample [String] value. */
  const val STRING: String = "TEST_STRING"

  /** @see STRING */
  const val STRING2: String = "TEST_STRING2"

  /**
   * A sample large [String] value.
   *
   * Size=400b
   */
  val STRING_LARGE: String by lazyString(length = 200)

  /**
   * A sample huge [String] value that's too large for transaction.
   *
   * Size=1.2Mb
   */
  val STRING_HUGE: String by lazyString(length = 600_000)

  /**
   * Generates a random string of digits with a specified [length].
   *
   * The returned string size will be `length * 2` bytes.
   */
  private fun lazyString(length: Int) = lazy {
    buildString { repeat(length) { append(Random.nextInt(10).digitToChar()) } }
  }

  /** A sample [Int] value. */
  const val INT: Int = 69

  /** @see [INT] */
  const val INT2: Int = 96

  /** A sample [Long] value. */
  const val LONG: Long = 420L

  /** A sample [Float] value. */
  const val FLOAT: Float = 6.9f

  /** @see [FLOAT] */
  const val FLOAT2: Float = 9.6f

  /** A sample [Uri] value. */
  val URI: Uri = "https://google.com".toUri()

  /** A sample [ComponentRef.Stable] value using [COMPONENT]. */
  val COMPONENT_REF = ComponentRef(D.COMPONENT)

  /** A sample [NodeRef.Stable] value using [COMPONENT] and [NAME]. */
  val NODE_REF = NodeRef(COMPONENT_REF, D.NAME)
  /** A sample [UniqueNodeRef.Stable] value using [COMPONENT], [NAME] and [NODE_ID]. */
  val UNIQUE_NODE_REF = UniqueNodeRef(NodeRef(ComponentRef(D.COMPONENT), D.NAME), D.NODE_ID)

  /**
   * Variation of [Data] with values mapped to their
   * [Persistable][com.android.onboarding.utils.persistable.Persistable] counterparts.
   */
  data object Persistable {
    /** @see Data.STRING */
    val STRING: PersistableString = PersistableString(D.STRING)

    /** @see Data.STRING2 */
    val STRING2: PersistableString = PersistableString(D.STRING2)

    /** @see Data.STRING_HUGE */
    val STRING_HUGE: PersistableString by lazy { PersistableString(D.STRING_HUGE) }

    /** @see Data.INT */
    val INT: PersistableInt = PersistableInt(D.INT)
  }
}

/** A shorthand for [Data]. */
typealias D = Data

/** A shorthand for [Data.Persistable]. */
typealias PD = Data.Persistable

/**
 * A sink to discard return values in tests that depend only on function side-effects.
 *
 * All values assigned to this property are discarded and this property will always return `null`.
 */
var unused: Any?
  get() = null
  set(_) {}
