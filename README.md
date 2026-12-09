# HearthList

**Know Your Home. Manage It Better.**

HearthList is an offline-first Android household inventory and home-management companion. Organise possessions by room, keep appliance and warranty details, track purchases, and schedule household maintenance without requiring an account, cloud service, or paid API.

## V1 scope

- Household dashboard with inventory totals and upcoming maintenance.
- Rooms and item inventory with quantities, condition, purchase details, and notes.
- Appliance records with serial/model information and warranty dates.
- Maintenance tasks with one-time, daily, or weekly reminders.
- Local-first persistence and user-controlled JSON backup/restore.
- English (India) and Russian localisation.
- Phone and tablet responsive layouts.

## Privacy and operating model

- Data remains on the device unless the user explicitly exports a backup.
- No mandatory sign-in, analytics SDK, advertising SDK, paid API, or remote backend.
- Notifications are local Android notifications.

## Build

The Android project uses Kotlin, Jetpack Compose, Material 3, Room, and Gradle. Open the repository in Android Studio or run `./gradlew testDebugUnitTest assembleDebug` in an Android SDK-equipped environment.

## Release

The release designation remains **V1** until the owner confirms the app has been uploaded to RuStore. Release signing is performed in GitHub Actions using repository secrets; never commit keystores or passwords.

## Licence

All rights reserved unless a licence is added by the repository owner.
