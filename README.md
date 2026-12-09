# HearthList

**Know Your Home. Manage It Better.**

HearthList is an offline-first Android household inventory and home-management companion. Organise possessions by room, keep appliance and warranty details, track purchases, and plan household maintenance without an account, cloud service, or paid API.

## V1 feature scope

- Household dashboard with room, inventory, and maintenance summaries.
- Room-linked inventory with quantities, condition, purchase details, serial/model numbers, warranty provider and expiry, and notes.
- Maintenance tasks with one-time, daily, or weekly recurrence.
- Local Android notifications for scheduled maintenance, using inexact idle-safe alarms.
- Reminder rescheduling after device restart and app replacement.
- Local SQLite persistence and user-controlled JSON backup/restore.
- English (India) and Russian resource localisation across navigation, forms, dialogs, inventory labels, maintenance actions, and backup flows.
- Scrollable native layouts intended to accommodate different screen sizes; phone/tablet acceptance testing is deferred and has not been claimed as completed.

## RuStore publication materials

English and Russian store copy, privacy disclosures, and the V1 hand-off checklist are maintained in [`docs/RUSTORE_LISTING.md`](docs/RUSTORE_LISTING.md) and [`docs/RELEASE_CHECKLIST.md`](docs/RELEASE_CHECKLIST.md). Store screenshots and approved branding assets remain separate publication inputs.

## Privacy and operating model

- Household records remain in the app's local SQLite database unless the user explicitly exports a backup.
- No mandatory sign-in, analytics SDK, advertising SDK, paid API, or remote backend.
- Notifications are generated locally on the device. Android 13 and later require the user to grant notification permission.
- The app does not request exact-alarm access.

## Build

The project is a native Kotlin Android application using Android platform Views, SQLiteOpenHelper, and Gradle. Build and run unit tests in an Android SDK-equipped environment:

```sh
./gradlew testDebugUnitTest assembleDebug
```

## Release

The release designation remains **V1** until the owner confirms the app has been uploaded to RuStore. Release signing is performed in GitHub Actions using repository secrets. Never commit keystores or passwords.

## Licence

All rights reserved unless a licence is added by the repository owner.
