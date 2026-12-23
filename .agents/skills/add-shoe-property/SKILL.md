---
name: add-shoe-property
description: Checklist and instructions for adding a new field or property to a shoe record across all layers.
---

# Adding a Shoe Property Workflow

Use this skill when adding a new field or attribute to `ShoeRecord` (e.g. brand, notes, shoe type, step goal, creation timestamp).

## Step-by-Step Checklist

### 1. Model Layer
Update `ShoeRecord.kt` ([ShoeRecord.kt](file:///C:/Users/efrem/Documents/antigravity/bold-turing/app/src/main/java/com/example/shoetracker/data/model/ShoeRecord.kt)):
- Add the new property to the constructor with sensible defaults.
- Ensure proper serialization support (GSON / JSON parsing).

### 2. Storage & Settings Layer
- Update `LocalDataManager.kt` ([LocalDataManager.kt](file:///C:/Users/efrem/Documents/antigravity/bold-turing/app/src/main/java/com/example/shoetracker/data/local/LocalDataManager.kt)) if any special migration logic or local serialization overrides are needed.
- If it's a global user setting default, update `SettingsManager.kt` ([SettingsManager.kt](file:///C:/Users/efrem/Documents/antigravity/bold-turing/app/src/main/java/com/example/shoetracker/data/local/SettingsManager.kt)).

### 3. ViewModel Layer
Update `ShoeViewModel.kt` ([ShoeViewModel.kt](file:///C:/Users/efrem/Documents/antigravity/bold-turing/app/src/main/java/com/example/shoetracker/ui/ShoeViewModel.kt)):
- Add ViewModel functions/mutators to update the new property on a shoe record.

### 4. UI Layer
- Update `AddShoeScreen.kt` ([AddShoeScreen.kt](file:///C:/Users/efrem/Documents/antigravity/bold-turing/app/src/main/java/com/example/shoetracker/ui/screens/AddShoeScreen.kt)) to allow users to specify the property when creating a shoe.
- Update `SyncScreen.kt` ([SyncScreen.kt](file:///C:/Users/efrem/Documents/antigravity/bold-turing/app/src/main/java/com/example/shoetracker/ui/screens/SyncScreen.kt)) to display the property on shoe cards or edit dialogs.

### 5. CSV Export & Drive Sync
- If the property should be included in exports, update CSV export logic in `SettingsScreen.kt` / `LocalDataManager.kt`.

### 6. Documentation & Memory
- Update `ARCHITECTURE.md` and `MEMORY.md` to document the new property.
