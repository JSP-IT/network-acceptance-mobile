# Releasing

Only a maintainer releases, and only after the change is reviewed and merged. Nothing is published from branches or
pull requests, and nothing goes to an app store.

## Once: the signing key

Android installs an update only when it is signed with the same key, so the key must last as long as the app. A
maintainer makes it on their own computer:

```bash
keytool -genkeypair -keystore network-acceptance.jks -storetype PKCS12 -alias network-acceptance \
  -keyalg RSA -keysize 4096 -validity 10000
base64 -w0 network-acceptance.jks
```

Keep the file and its password in two safe places outside the repository. Then add these under **Settings → Secrets and
variables → Actions**:

| Secret | Value |
| --- | --- |
| `NETWORK_ACCEPTANCE_KEYSTORE_BASE64` | The output of `base64` |
| `NETWORK_ACCEPTANCE_KEYSTORE_PASSWORD` | The password of the file |
| `NETWORK_ACCEPTANCE_KEY_ALIAS` | `network-acceptance` |
| `NETWORK_ACCEPTANCE_KEY_PASSWORD` | The same password |

Without them the release workflow stops before it builds a release. There is no test key to fall back on.

## Each release

1. In a pull request: `versionName` and `versionCode` in `app/build.gradle.kts`, the date in `CHANGELOG.md`,
   `.github/release-notes-vX.Y.Z.md`, and the status in `README.md`. CI checks that they agree.
2. Try the debug APK of that pull request (workflow artifact `apks`) on a real phone with
   [the commissioning demo](docs/commissioning-demo.md), also in flight mode and with the location permission denied.
3. Merge, then push the tag from `main`:

   ```bash
   git switch main && git pull --ff-only
   git tag -a vX.Y.Z -m "Network Acceptance X.Y.Z" && git push origin vX.Y.Z
   ```

4. The Release workflow tests, signs and publishes `network-acceptance-X.Y.Z.apk` with `SHA256SUMS`. Compare the
   certificate's SHA-256 in the release notes with the earlier release: it must be the same.
5. Install the APK over the previous version on a phone.
