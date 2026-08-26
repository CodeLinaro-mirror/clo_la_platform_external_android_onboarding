package com.google.android.wizardmanager;

import android.os.Parcel;
import android.os.Parcelable;
import android.os.PersistableBundle;
import android.text.TextUtils;
import android.util.SparseArray;
import androidx.annotation.Keep;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import com.android.onboarding.utils.StableEquality;
import com.android.onboarding.utils.persistable.Persistable;
import java.util.List;
import java.util.Objects;

/**
 * A data structure for the branches from a WizardAction, mapping result codes to next actions, with
 * the addition of a default action and an optional primary next action per branch.
 */
@Keep
public class WizardBranchArray extends SparseArray<String>
    implements Parcelable, Persistable, StableEquality {

  // These can be made private if converted to Kotlin and the Deserializer moved
  static final String DEFAULT_ACTION_ID_KEY = "default_action_id";
  static final String DEFAULT_PRIMARY_ACTION_ID_KEY = "default_primary_action_id";
  static final String MAP_KEY = "map";
  static final String PRIMARY_MAP_KEY = "primary_map";
  static final String SPLITTER = ",";

  /** A comma-separated string of action IDs to be used when no specific result code is matched. */
  private String defaultActionIds;

  @Nullable private String defaultPrimaryActionId;
  private SparseArray<String> primaryActionIds = new SparseArray<>();

  /**
   * Sets the default action id.
   *
   * @param action The default action id.
   */
  public void setDefaultActionId(String action) {
    defaultActionIds = action;
  }

  /**
   * Sets the default action ids.
   *
   * @param actionIds The default action ids.
   */
  public void setDefaultActionIds(List<String> actionIds) {
    setDefaultActionIds(actionIds, /* primaryActionId= */ null);
  }

  /**
   * Sets the default action ids and primary action id.
   *
   * @param actionIds The default action ids.
   * @param primaryActionId The primary action id among the default action ids.
   */
  public void setDefaultActionIds(List<String> actionIds, @Nullable String primaryActionId) {
    defaultActionIds = TextUtils.join(SPLITTER, actionIds);
    defaultPrimaryActionId = primaryActionId;
  }

  /**
   * Sets the default primary action id.
   *
   * @param primaryActionId The default primary action id.
   */
  public void setDefaultPrimaryActionId(@Nullable String primaryActionId) {
    defaultPrimaryActionId = primaryActionId;
  }

  /**
   * Returns the default primary action id.
   *
   * @return The default primary action id.
   */
  @Nullable
  public String getDefaultPrimaryActionId() {
    return defaultPrimaryActionId;
  }

  /**
   * Returns the default action id.
   *
   * @return The default action id.
   */
  @Nullable
  public String getDefaultActionId() {
    List<String> actionIds = getDefaultActionIds();
    if (actionIds == null || actionIds.isEmpty()) {
      return null;
    } else {
      return actionIds.get(0);
    }
  }

  /**
   * Returns the default action ids.
   *
   * @return The default action ids.
   */
  @Nullable
  public List<String> getDefaultActionIds() {
    if (defaultActionIds == null) {
      return null;
    } else {
      return List.of(defaultActionIds.split(SPLITTER));
    }
  }

  /**
   * Returns the action id for the given result code.
   *
   * @param resultCode The result code.
   * @return The action id.
   */
  @Nullable
  public String getActionId(int resultCode) {
    List<String> actionIds = getActionIds(resultCode);
    if (actionIds == null || actionIds.isEmpty()) {
      return null;
    } else {
      return actionIds.get(0);
    }
  }

  /**
   * Returns the action ids for the given result code.
   *
   * @param resultCode The result code.
   * @return The action ids.
   */
  @Nullable
  public List<String> getActionIds(int resultCode) {
    String actionIds = get(resultCode, defaultActionIds);
    if (actionIds == null) {
      return null;
    } else {
      return List.of(actionIds.split(SPLITTER));
    }
  }

  /**
   * Returns the primary action id for the given result code, or default primary action id if the
   * result code is not mapped.
   *
   * @param resultCode The result code.
   * @return The primary action id, or null if none marked.
   */
  @Nullable
  public String getPrimaryActionId(int resultCode) {
    if (indexOfKey(resultCode) >= 0) {
      return primaryActionIds.get(resultCode);
    } else {
      return defaultPrimaryActionId;
    }
  }

  /**
   * Sets the action ids for the given result code.
   *
   * @param resultCode The result code.
   * @param actionIds The action ids.
   */
  public void put(int resultCode, List<String> actionIds) {
    put(resultCode, actionIds, /* primaryActionId= */ null);
  }

  /**
   * Sets the action ids and primary action id for the given result code.
   *
   * @param resultCode The result code.
   * @param actionIds The action ids.
   * @param primaryActionId The primary action id.
   */
  public void put(int resultCode, List<String> actionIds, @Nullable String primaryActionId) {
    put(resultCode, TextUtils.join(SPLITTER, actionIds));
    putPrimaryActionId(resultCode, primaryActionId);
  }

  /**
   * Sets the primary action id for the given result code.
   *
   * @param resultCode The result code.
   * @param primaryActionId The primary action id.
   */
  public void putPrimaryActionId(int resultCode, @Nullable String primaryActionId) {
    if (primaryActionId != null) {
      primaryActionIds.put(resultCode, primaryActionId);
    } else {
      primaryActionIds.remove(resultCode);
    }
  }

  @Override
  public boolean equals(Object obj) {
    if (obj instanceof WizardBranchArray) {
      WizardBranchArray o = (WizardBranchArray) obj;
      boolean equalDefault =
          Objects.equals(defaultActionIds, o.defaultActionIds)
              && Objects.equals(defaultPrimaryActionId, o.defaultPrimaryActionId);
      if (!equalDefault) {
        return false;
      }

      // For some reason SparseArray does not implement equals
      if (size() != o.size()) {
        return false;
      }
      for (int i = 0; i < size(); i++) {
        int key = keyAt(i);
        String val1 = get(key);
        String val2 = o.get(key);
        boolean equals = Objects.equals(val1, val2);
        if (!equals) {
          return false;
        }
      }
      if (primaryActionIds.size() != o.primaryActionIds.size()) {
        return false;
      }
      for (int i = 0; i < primaryActionIds.size(); i++) {
        int key = primaryActionIds.keyAt(i);
        String val1 = primaryActionIds.get(key);
        String val2 = o.primaryActionIds.get(key);
        boolean equals = Objects.equals(val1, val2);
        if (!equals) {
          return false;
        }
      }
      return true;
    }
    return false;
  }

  @Override
  public int hashCode() {
    int hashCode = Objects.hash(defaultActionIds, defaultPrimaryActionId);
    // SparseArray doesn't have hashCode implemented so we have to roll our own
    for (int i = 0; i < size(); i++) {
      String val = get(keyAt(i));
      hashCode = 31 * hashCode + (val != null ? val.hashCode() : 0);
    }
    for (int i = 0; i < primaryActionIds.size(); i++) {
      String val = primaryActionIds.get(primaryActionIds.keyAt(i));
      hashCode = 31 * hashCode + (val != null ? val.hashCode() : 0);
    }
    return hashCode;
  }

  @Override
  public String toString() {
    return super.toString()
        + " default="
        + defaultActionIds
        + " defaultPrimary="
        + defaultPrimaryActionId
        + " primaryMap="
        + primaryActionIds;
  }

  @Override
  public int describeContents() {
    return 0;
  }

  @Override
  @SuppressWarnings({"rawtypes", "unchecked"})
  public void writeToParcel(Parcel dest, int flags) {
    dest.writeString(defaultActionIds);
    dest.writeString(defaultPrimaryActionId);
    dest.writeSparseArray((SparseArray) this);
    dest.writeSparseArray((SparseArray) primaryActionIds);
  }

  public static final Parcelable.Creator<WizardBranchArray> CREATOR =
      new Parcelable.Creator<WizardBranchArray>() {
        @Override
        @SuppressWarnings("unchecked")
        public WizardBranchArray createFromParcel(Parcel source) {
          WizardBranchArray transitions = new WizardBranchArray();
          transitions.defaultActionIds = source.readString();
          transitions.defaultPrimaryActionId = source.readString();
          SparseArray<String> actions = source.readSparseArray(null);
          if (actions != null) {
            for (int i = 0; i < actions.size(); i++) {
              transitions.put(actions.keyAt(i), actions.valueAt(i));
            }
          }
          SparseArray<String> primaryActions = source.readSparseArray(null);
          if (primaryActions != null) {
            for (int i = 0; i < primaryActions.size(); i++) {
              transitions.putPrimaryActionId(primaryActions.keyAt(i), primaryActions.valueAt(i));
            }
          }
          return transitions;
        }

        @Override
        public WizardBranchArray[] newArray(int size) {
          return new WizardBranchArray[size];
        }
      };

  @NonNull
  @Override
  public PersistableBundle toPersistableBundle() {
    PersistableBundle bundle = new PersistableBundle();
    bundle.putString(DEFAULT_ACTION_ID_KEY, defaultActionIds);
    bundle.putString(DEFAULT_PRIMARY_ACTION_ID_KEY, defaultPrimaryActionId);

    PersistableBundle map = new PersistableBundle();
    for (int i = 0; i < size(); i++) {
      map.putString(String.valueOf(keyAt(i)), valueAt(i));
    }
    bundle.putPersistableBundle(MAP_KEY, map);

    PersistableBundle primaryMap = new PersistableBundle();
    for (int i = 0; i < primaryActionIds.size(); i++) {
      primaryMap.putString(String.valueOf(primaryActionIds.keyAt(i)), primaryActionIds.valueAt(i));
    }
    bundle.putPersistableBundle(PRIMARY_MAP_KEY, primaryMap);

    return bundle;
  }
}
