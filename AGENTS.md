# Joynix Phone

Android phone app: Kotlin, Compose, Material 3. No Google services, no account.

## Commands

    ./gradlew :app:testDebugUnitTest      # plain JVM tests, no device
    ./gradlew :app:assembleRelease        # APK in app/build/outputs/apk/release
    ./gradlew :app:lintDebug

JDK 21, compileSdk 37, minSdk 29.

## Map

- `core/` pure helpers and settings, `data/` providers and SQLite, `spam/` call filter,
  `telecom/` calls, `recording/` recorder front, `system/` Android integration, `ui/` Compose.
- `dev/lyo/callrec`, `:userservice`, `:aidl`: engine from Joynix Androcord. The package name stays.
- `Graph` is the whole dependency injection. No Hilt, Room, DataStore or navigation library.

## Rules

- `spam/SpamEngine`, `core/PhoneNumbers`, `core/T9`, `core/KeypadSearch`, `core/Palette` and
  `data/CallGrouping` have no Android import. Keep it so, and test every change.
- `CallManager` runs on the main thread only. A failure in filtering must let the call through.
- Telecom rings and vibrates. Do not play a ringtone here: Android 17 mutes it in the background.
- Change `userServiceVersion` with every change in `:userservice` or its AIDL file.
- `applicationId` and `appPackageId` in `:userservice` must be the same.
- Every text goes in the seven `values*/strings.xml`, with the same placeholders.
- Person colours come from `ui/theme/Person.kt`. No new colour on the call screen.
- Nothing about a call, a contact or a number may leave the phone.
- Never copy assets, names or layouts from Xiaomi or another vendor.
