# Contributing

Bug reports, translations, documentation and code are welcome.

## Reporting issues

Say what you did, what you expected and what happened, with the versions of the app and Android and the phone's model.
**Leave out details of real networks**: replace addresses with `192.0.2.10` and `server.example`. Security problems go
to the private channel in [SECURITY.md](SECURITY.md).

## Development

JDK 21 and the Android SDK with platform `android-37.2` and build tools 37 are needed. Gradle comes with the wrapper.

```bash
./gradlew installDebug             # to a connected phone or emulator
./gradlew testDebugUnitTest        # all tests that need no phone
./gradlew lint testDebugUnitTest checkLicenses assembleRelease   # before a pull request
./gradlew phoneDebugAndroidTest    # smoke tests; downloads an emulator, needs hardware virtualisation
```

If you change what the app looks like, draw the pictures again with
`./gradlew testDebugUnitTest -Pscreenshots --tests "*ScreenshotTest*"`. It writes `docs/screenshots` in English and
`docs/screenshots/fi` in Finnish with the same names, and `docs/example-report.json`. Look at every changed picture.

## Rules

The lasting rules are in [.github/copilot-instructions.md](.github/copilot-instructions.md). The most important:

- **No scanning.** Ranges, wildcards, imports of long address lists, port lists and device discovery are not accepted.
- **No setting that accepts a bad certificate**, and no network use that the user did not start.
- **Tests use only the same computer** (`127.0.0.1`) and invented data. Never a real server or customer.
- Every text is in both `values/strings.xml` and `values-fi/strings.xml`. No state is shown with colour alone.
- A new library needs an MIT-compatible licence: run `./gradlew updateLicenceNotice checkLicenses`, commit the notice
  and update [docs/dependency-licenses.md](docs/dependency-licenses.md).
- A change of the database needs a new version, a migration, a test and the exported schema in `app/schemas`.
- Add a line under *Unreleased* in [CHANGELOG.md](CHANGELOG.md).

By contributing you agree that your work is licensed under the [MIT License](LICENSE).
