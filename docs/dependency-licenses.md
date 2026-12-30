# Dependency licences

Network Acceptance is released under the [MIT License](../LICENSE). Everything that goes into the APK was reviewed first.

`./gradlew checkLicenses` reads the licence of every library in the release APK from its Maven POM, writes the list to
`app/build/reports/licenses.txt`, and fails when a licence is not allowed (Apache, MIT, BSD, public domain) or when the
notice shown in the app (**Settings → Open-source licences**) does not list exactly those libraries.
`./gradlew updateLicenceNotice` writes the notice again. CI runs the check on every change, and OSV-Scanner checks the
same libraries for known vulnerabilities.

## Result for 0.1.0

| Licence | Libraries | Fits an MIT application |
| --- | --- | --- |
| Apache-2.0 | All 140: AndroidX with Jetpack Compose, Material 3, Navigation, Room and SQLite; the Kotlin standard library, coroutines and serialization; ListenableFuture (Guava) and JSpecify annotations | Yes. The licence text is in the app's notice. |

There are no copyleft or unknown licences, and no Google Play services, Firebase or other proprietary parts.

Not in the APK: JUnit, Robolectric, Roborazzi, OkHttp's MockWebServer and TLS test certificates, the Gradle plugins, KSP
and the Room compiler. They are used only to build and test.

The app icon was made for this project. The other icons are Material Symbols from
`androidx.compose.material:material-icons-core` and `-extended` (Apache-2.0).
