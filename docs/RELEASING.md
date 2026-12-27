# Releasing a new version

Keys needed in the project folder, never in Git: `miliamp.jks`, `miliamp.jks.pass`, `fdroid.jks`, `fdroid.jks.pass`.

1. In `AndroidManifest.xml`, raise `versionCode` by 1 and set `versionName`. Never change `package`.
2. Update `CHANGELOG.md` and add `fastlane/metadata/android/{en-US,ro}/changelogs/<versionCode>.txt`.
3. If the database changes, raise its version in `Db.java` and migrate in `onUpgrade`. Never rename `miliamp.db` or the `miliamp` preferences.
4. Run `./build.sh`. There must be no key warning at the end.
5. Install the APK over the previous version on a phone and check that the history is still there.
6. Commit, push, and create the `v<version>` release with `build/MiliAmp-<version>.apk` attached.
7. Run `./fdroid/update.sh build/MiliAmp-<version>.apk`, then `git -C build/pages push origin gh-pages`. Never edit `gh-pages` by hand.

Certificate fingerprints (SHA-256), public:

- App: `27fdb18958c6867a56d4e62305afe0eb3a2ecfbd5b1c931f6db65c868991a110`
- F-Droid repository: `5f6a3ce58e58ade86cfe64b79acd483a68356d321434f3fe3f0e2528a4b20238`
