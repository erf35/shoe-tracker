---
name: build-and-test
description: Build the NFC Shoe Mileage Tracker Android app and run unit tests using Gradle.
---

# Build and Test Workflow

Use this skill when you need to compile, assemble, or test the Android application to verify code changes.

## Commands

### 1. Run Unit Tests
To run all JVM unit tests:
```cmd
.\gradlew.bat test
```

### 2. Assemble Debug Build
To verify that the project compiles cleanly and produces a debug APK:
```cmd
.\gradlew.bat assembleDebug
```

### 3. Clean Build
If experiencing cached build issues or Gradle sync issues:
```cmd
.\gradlew.bat clean assembleDebug
```

## Troubleshooting
- If build fails due to missing SDK or `local.properties`, check that `sdk.dir` points to a valid Android SDK path.
- Check build logs in `app/build/reports/` for detailed test output.
