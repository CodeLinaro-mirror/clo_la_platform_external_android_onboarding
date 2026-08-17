package com.google.android.wizardmanager

import android.os.Parcel
import android.os.Parcelable
import android.os.PersistableBundle
import androidx.annotation.Keep
import com.android.onboarding.utils.StableEquality
import com.android.onboarding.utils.persistable.Persistable
import com.android.onboarding.utils.persistable.putPersistableList
import java.util.Objects

/**
 * Represents a tree of dependencies for a WizardAction.
 *
 * A dependency can be a single action ID, or a logical group (ALL_OF, ANY_OF) containing children.
 */
@Keep
class WizardActionDependency
private constructor(
  val type: DependencyType,
  val groupingType: GroupingType,
  val actionId: String?,
  children: List<WizardActionDependency>,
  val requirementType: RequirementType = RequirementType.COMPLETED,
) : Parcelable, Persistable, StableEquality {

  val children: List<WizardActionDependency> = children.toList()

  init {
    require(groupingType != GroupingType.NOT || this.children.size == 1) {
      "NOT dependency group must contain exactly one child, got ${this.children.size}"
    }
  }

  /** The type of dependency. */
  enum class DependencyType(val value: Int) {
    EXECUTION(0),
    UI(1);

    companion object {
      /** Returns the Type corresponding to the given value. */
      @JvmStatic
      fun fromValue(value: Int): DependencyType {
        return values().find { it.value == value }
          ?: throw IllegalArgumentException("Unknown DependencyType value: $value")
      }
    }
  }

  /** The requirement level for a dependency action. */
  enum class RequirementType(val value: Int) {
    /** The action must be completed. */
    COMPLETED(0),
    /** The action must be discovered in the graph. */
    DISCOVERED(1);

    companion object {
      /** Returns the RequirementType corresponding to the given value. */
      @JvmStatic
      fun fromValue(value: Int): RequirementType {
        return values().find { it.value == value }
          ?: throw IllegalArgumentException("Unknown RequirementType value: $value")
      }
    }
  }

  /** The way to group dependencies. */
  enum class GroupingType(val value: Int) {
    /** A single action that must be completed. */
    ACTION(0),
    /** A group of dependencies, all of which must be satisfied. */
    ALL_OF(1),
    /** A group of dependencies, at least one of which must be satisfied. */
    ANY_OF(2),
    /** A dependency whose satisfaction logic is inverted. */
    NOT(3);

    companion object {
      /** Returns the Type corresponding to the given value. */
      @JvmStatic
      fun fromValue(value: Int): GroupingType {
        return values().find { it.value == value }
          ?: throw IllegalArgumentException("Unknown GroupingType value: $value")
      }
    }
  }

  /** Interface to check if an action is completed. */
  interface CompletionChecker {
    /** Returns true if the action with the given ID is completed. */
    fun isActionCompleted(actionId: String): Boolean

    /** Returns true if the action with the given ID is discovered. */
    fun isActionDiscovered(actionId: String): Boolean
  }

  /** Returns true if this dependency is satisfied according to the given completion checker. */
  fun isSatisfied(checker: CompletionChecker): Boolean {
    return when (groupingType) {
      GroupingType.ACTION ->
        actionId != null &&
          when (requirementType) {
            RequirementType.COMPLETED -> checker.isActionCompleted(actionId)
            RequirementType.DISCOVERED -> checker.isActionDiscovered(actionId)
          }
      GroupingType.ALL_OF -> children.all { it.isSatisfied(checker) }
      GroupingType.ANY_OF -> children.any { it.isSatisfied(checker) }
      GroupingType.NOT -> !children.single().isSatisfied(checker)
    }
  }

  override fun describeContents(): Int = 0

  override fun writeToParcel(dest: Parcel, flags: Int) {
    dest.writeInt(type.value)
    dest.writeInt(groupingType.value)
    dest.writeString(actionId)
    dest.writeTypedList(children)
    dest.writeInt(requirementType.value)
  }

  override fun toPersistableBundle(): PersistableBundle {
    val bundle = PersistableBundle()
    bundle.putInt(GROUPING_TYPE_KEY, groupingType.value)
    bundle.putInt(DEPENDENCY_TYPE_KEY, type.value)
    if (actionId != null) {
      bundle.putString(ACTION_ID_KEY, actionId)
    }
    if (children.isNotEmpty()) {
      bundle.putPersistableList(CHILDREN_KEY, children)
    }
    bundle.putInt(REQUIREMENT_TYPE_KEY, requirementType.value)
    return bundle
  }

  override fun equals(other: Any?): Boolean {
    if (this === other) return true
    if (other == null || javaClass != other.javaClass) return false
    val that = other as WizardActionDependency
    return type == that.type &&
      groupingType == that.groupingType &&
      actionId == that.actionId &&
      children == that.children &&
      requirementType == that.requirementType
  }

  override fun hashCode(): Int {
    return Objects.hash(type, groupingType, actionId, children, requirementType)
  }

  override fun toString(): String {
    return "WizardActionDependency{type=$type, groupingType=$groupingType, actionId='$actionId', children=$children, requirementType=$requirementType}"
  }

  companion object {
    private const val DEPENDENCY_TYPE_KEY = "dependency_type"
    private const val GROUPING_TYPE_KEY = "grouping_type"
    private const val ACTION_ID_KEY = "action_id"
    private const val CHILDREN_KEY = "children"
    private const val REQUIREMENT_TYPE_KEY = "requirement_type"

    /** Creates a dependency on a single action. */
    @JvmStatic
    @JvmOverloads
    fun action(
      actionId: String,
      type: DependencyType = DependencyType.EXECUTION,
      requirementType: RequirementType = RequirementType.COMPLETED,
    ): WizardActionDependency {
      return WizardActionDependency(
        type,
        GroupingType.ACTION,
        actionId,
        emptyList(),
        requirementType,
      )
    }

    /** Creates an ALL_OF dependency group. */
    @JvmStatic
    @JvmOverloads
    fun allOf(
      children: List<WizardActionDependency>,
      type: DependencyType = DependencyType.EXECUTION,
    ): WizardActionDependency {
      return WizardActionDependency(type, GroupingType.ALL_OF, null, children)
    }

    /** Creates an ANY_OF dependency group. */
    @JvmStatic
    @JvmOverloads
    fun anyOf(
      children: List<WizardActionDependency>,
      type: DependencyType = DependencyType.EXECUTION,
    ): WizardActionDependency {
      return WizardActionDependency(type, GroupingType.ANY_OF, null, children)
    }

    /** Creates a NOT dependency group. */
    @JvmStatic
    @JvmOverloads
    fun not(
      child: WizardActionDependency,
      type: DependencyType = DependencyType.EXECUTION,
    ): WizardActionDependency {
      return WizardActionDependency(type, GroupingType.NOT, null, listOf(child))
    }

    @JvmField
    val CREATOR: Parcelable.Creator<WizardActionDependency> =
      object : Parcelable.Creator<WizardActionDependency> {
        override fun createFromParcel(inParcel: Parcel): WizardActionDependency {
          val dependencyType = DependencyType.fromValue(inParcel.readInt())
          val groupingType = GroupingType.fromValue(inParcel.readInt())
          val actionId = inParcel.readString()
          val children = mutableListOf<WizardActionDependency>()
          inParcel.readTypedList(children, CREATOR)
          val requirementType = RequirementType.fromValue(inParcel.readInt())

          return WizardActionDependency(
            dependencyType,
            groupingType,
            actionId,
            children,
            requirementType,
          )
        }

        override fun newArray(size: Int): Array<WizardActionDependency?> {
          return arrayOfNulls(size)
        }
      }
  }
}
