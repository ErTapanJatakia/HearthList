# HearthList V1 release checklist

## Engineering evidence
- [x] Package ID: `com.hearthlist.app`
- [x] Version code/name remain `1` / `1.0.0`.
- [x] Offline-first SQLite persistence and backup/restore flows implemented.
- [x] Room, inventory and maintenance edit flows implemented.
- [x] Local maintenance reminders and reboot/package-replacement rescheduling implemented.
- [x] English and Russian string resources maintained.
- [x] GitHub Actions unit tests and debug build passed on the latest source commit.
- [x] Release keystore validation and signed APK verification passed in GitHub Actions.
- [x] Signed V1 APK artifact uploaded by GitHub Actions.

## Still required before public listing
- [ ] Commit the owner-approved HearthList logo and integrate launcher/adaptive icons.
- [ ] Complete phone and tablet physical acceptance testing. This is deliberately deferred and is not represented as passed.
- [ ] Capture and upload RuStore screenshots/store graphics. Screenshot generation was skipped in this engineering pass.
- [ ] Enter and review the listing metadata and privacy declarations in the RuStore publisher console.
- [ ] Owner uploads the signed APK to RuStore and confirms the upload.

## Release controls
- Keep the release designation at V1 and version name at 1.0.0 until the owner explicitly confirms the RuStore upload.
- Do not publish or upload on the owner's behalf.
- Keep signing credentials in GitHub Actions secrets; never commit keystore files or passwords.
- Re-run the Android V1 CI after any code, resource, branding or Gradle change.
