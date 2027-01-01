# Network Acceptance

[![CI](https://github.com/JSP-IT/network-acceptance-mobile/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/JSP-IT/network-acceptance-mobile/actions/workflows/ci.yml)
[![Release](https://img.shields.io/github/v/release/JSP-IT/network-acceptance-mobile)](https://github.com/JSP-IT/network-acceptance-mobile/releases)
[![License: MIT](https://img.shields.io/badge/license-MIT-blue.svg)](LICENSE)
![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white)

An Android app for the last step of a network installation: **does it work as agreed?** You write down the names,
ports and web addresses that must work, and those that must be blocked. The phone tests them one by one from where you
stand, compares the results with what you expected, and makes a **PDF report** for the customer or a **JSON file** for
other programs. The app is in **English and Finnish**; in Finnish it is called *Verkon vastaanottotesti*.

Everything stays on the phone. There are no accounts, analytics or servers, and nothing is contacted before you press
the start button.

| Session | Results | Report |
| --- | --- | --- |
| ![A session with five tests and what is expected of each](docs/screenshots/02-session.png) | ![Results: four tests passed and one failed because a certificate has expired](docs/screenshots/05-results.png) | ![The PDF report of the same tests](docs/screenshots/08-report.png) |

> **Status: 0.1.0, the first release.** It has been tested with automated tests and on an emulator. Try it on your own
> phone with the [commissioning demo](docs/commissioning-demo.md) before you rely on it.

## Test only what you are allowed to test

The app is for networks and servers that are **your own, or whose owner has given permission** for the tests. Testing
other people's systems can be a crime even when nothing breaks.

- Every session has a field for the permission: who gave it, or an order number. Tests do not start without it, and it
  is printed in the report.
- Before each start the app lists every address it will contact, and you confirm that you may test all of them.
- You type each address yourself. The app cannot test address ranges, lists or wildcards, and does not look for
  devices. It is not a scanner, and it will not become one.

## What it tests

| Test | What the phone does | What you can expect |
| --- | --- | --- |
| **Name (DNS)** | Asks the phone's name servers for one name | The name is found, the answer has only the addresses you allow, the slowest allowed time; or the name is *not* found |
| **Port (TCP)** | Opens one connection and closes it at once. Nothing is sent. | The connection opens, the slowest allowed time; or it is *blocked*, to check a firewall rule |
| **Web (HTTPS)** | Makes one GET request. Redirects are shown, not followed. | The HTTP status, the slowest allowed time, how many days the certificate must still be valid; or that the address is *blocked* |

Each test ends as one of these:

- **Passed**: everything was as expected.
- **Failed**: something was not, and the report says what.
- **Unclear**: the test could not tell. For example, without a network every port looks blocked, so a "must be blocked"
  test is then unclear and never passed.
- **Not run**: the tests were stopped first.

The whole run says "All tests passed" only when every test was run and passed.

**Certificates are always checked by Android**, and there is no setting to turn that off. When a certificate is not
accepted, the app says why (expired, not valid yet, unknown issuer, another name), and no request is sent to that
server.

## Using it

1. **New session**: give it a name, the site, your name and who allowed the tests.
2. **Add a test** for each address, up to 50 in a session. **Copy as a new session** makes a base for the next site.
3. **Start the tests**. They run one at a time with a pause between them. Keep the app open: leaving it stops the
   tests, and **Stop** does too. What was finished is saved.
4. Read the results and write a **conclusion** in your own words.
5. **Share or save** the report. Choose first what goes in it: your name, details of the phone's connection, measured
   IP addresses, the Wi-Fi name.

You can try all of this at your own desk with [the commissioning demo](docs/commissioning-demo.md).

| Sessions | A test | Before the start | Dark theme | Sharing |
| --- | --- | --- | --- | --- |
| ![List of sessions with their latest results](docs/screenshots/01-sessions.png) | ![Editing an HTTPS test](docs/screenshots/03-test.png) | ![The list of addresses and the question about permission](docs/screenshots/04-start.png) | ![Results in the dark theme](docs/screenshots/06-results-dark.png) | ![Choosing what goes into the report](docs/screenshots/07-share.png) |

The same pictures in Finnish are in [docs/screenshots/fi](docs/screenshots/fi).

## Installation

Android 8.0 or later is needed. The app is not in Google Play.

Download the APK from [Releases](https://github.com/JSP-IT/network-acceptance-mobile/releases)
with the phone, open it, and allow the installation when Android asks. Compare the file with `SHA256SUMS` first.

You can also build it from the source. JDK 21 and the Android SDK are needed:

```bash
git clone https://github.com/JSP-IT/network-acceptance-mobile.git
cd network-acceptance-mobile
./gradlew installDebug    # to a phone connected by USB, with USB debugging on
```

## Permissions

| Permission | Why | When Android asks |
| --- | --- | --- |
| Internet | The tests you start | Does not ask |
| View network connections, view Wi-Fi connections | The kind of connection, the phone's addresses, name servers, signal and speed, for the report | Does not ask |
| Location | **Only for the Wi-Fi name.** Android gives it only to apps with this permission. The app never reads your location. | Only when you turn on *Save the Wi-Fi name with the results* in the settings |

Without the location permission everything else works, and the report has no Wi-Fi name. Details of what is stored and
shared: [Privacy](docs/privacy.md).

## What a phone cannot tell

- **One phone, one place, one moment.** The results tell what this phone reached, over the connection it had. A
  computer in another network segment can get a different result.
- **Which network was used.** Android may choose the mobile network when Wi-Fi has no internet. The report shows the
  connection in use at the start; turn mobile data off when you test a local network.
- **A VPN, private DNS or an ad blocker** on the phone changes the results. The report shows a VPN and private DNS.
- **Proxies are not used.** In a network where web pages open only through a proxy, HTTPS tests fail.
- **Private certificates.** The app trusts the certificate authorities of Android, not ones installed by the user or an
  organisation. A server with such a certificate fails with "the phone does not trust the issuer".
- **Times** include the phone and its radio. They suit a limit such as "under one second", not a measurement of
  milliseconds.
- **Only DNS, TCP and HTTPS.** There is no ping, UDP or speed test.
- **"Blocked" can have other causes.** A port also looks blocked when the server is off. Test the same port from a
  place where it must work.
- **The report is not signed** and is no proof of when or where the tests were made.

## Reports

- **PDF**: A4, for people and printing, in the language of the app.
- **JSON**: for programs, in one stable form described in [Report format](docs/report-format.md), with an
  [example](docs/example-report.json).

## Related JSP-IT applications

- [Field Reporting Mobile](https://github.com/JSP-IT/field-reporting-mobile) is for general work reports with photos
  and signatures. Network Acceptance makes only the network part, and the PDF can be attached to such a report.

They do not depend on each other, and no data moves between them on its own.

## For developers

[CONTRIBUTING.md](CONTRIBUTING.md) has the build and test commands, [docs/architecture.md](docs/architecture.md) the
structure, and [docs/dependency-licenses.md](docs/dependency-licenses.md) the licences of the libraries. Report security
problems as [SECURITY.md](SECURITY.md) tells.

## License

[MIT](LICENSE). By [JSP-IT Solutions](https://github.com/JSP-IT).
