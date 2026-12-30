# Instructions for developers and AI agents

Network Acceptance is an Android app (Kotlin, Jetpack Compose, Room) that tests names, ports and web addresses chosen by
the user and compares them with what was expected.

## Build and test

```bash
./gradlew testDebugUnitTest                                      # no phone needed
./gradlew lint testDebugUnitTest checkLicenses assembleRelease   # what CI runs, besides the emulator
```

JDK 21 and the Android SDK are needed. Structure and reasons: [docs/architecture.md](../docs/architecture.md).

## Lasting rules

- **Not a scanner.** One host typed by the user in each check. No ranges, wildcards, port lists, address imports,
  discovery, credential tests or exploits.
- **Permission first.** No start without a written permission and a confirmation of the listed addresses.
- **One door to the network**: `NetworkProber`, called by `RunController.start`, called by the confirmed start button.
  No background work. Leaving the app stops the tests.
- **Never loosen TLS.** No own trust manager or host name verifier in `src/main`, no cleartext, no retry without checks.
- **Keep the limits**: 50 checks, one at a time, 250 ms between them, one attempt, 1–30 seconds.
- **Doubt is never a pass.** Without a network or after an unknown error the verdict is `INCONCLUSIVE`.
- **Results are copies** and do not change when the session is edited.
- **Privacy**: no analytics, crash reporting, accounts, Google Play services or backups. Never read the location or the
  access point's hardware address. A new value about the network needs a place in the sharing window.
- **Permissions**: the list in `ci.yml` is complete. Do not add one without a decision by the maintainers.
- **Tests and examples** use `127.0.0.1`, `192.0.2.0/24`, `2001:db8::/32` and `.example`, never real networks.
- **Texts** in English and Finnish, always both. Large touch targets, and never colour alone.
- **The JSON format** is a promise: see [docs/report-format.md](../docs/report-format.md).
- **Released database schemas** are never edited.

## In the same change

Tests, a line in [CHANGELOG.md](../CHANGELOG.md), and the pictures if the screens change. Commit messages are plain
English sentences without `Co-authored-by` or AI attribution lines. Do not merge, tag or release.
