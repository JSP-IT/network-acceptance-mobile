# Architecture

One Gradle module, `app`, in Kotlin with Jetpack Compose. Package `fi.jspit.networkacceptance`:

| Package | What it does | Android needed |
| --- | --- | --- |
| `core` | Checks and their validation, one measurement, comparing it with the expectation, running checks in order, the JSON report | No |
| `data` | Room database, settings, and `RunController`, which runs a session and saves the results | Yes |
| `device` | Reading the phone's connection, drawing the PDF, saving and sharing files | Yes |
| `ui` | Screens and texts | Yes |

## Decisions

- **One door to the network.** Only `NetworkProber` opens connections, only `RunController.start` calls it, and only the
  confirmed start button calls that. `MainActivity` cancels the run when the app leaves the screen.
- **One host in one check.** `cleanHost` refuses ranges, lists, wildcards, multicast and short forms such as
  `192.168.1`. Looking for devices is not possible even by accident.
- **Small load.** Checks run one at a time, 250 ms apart, at most 50 in a session, with one attempt each and a time limit
  of 1–30 seconds.
- **The certificate checks belong to Android.** The app has no trust manager or host name verifier of its own. The reason
  of a refusal is read from the exception; the connection is never tried again in a looser way. Tests give a socket
  factory that trusts their own certificate authority.
- **Doubt is never a pass.** No network, an unknown error, or a missing name in a "must be blocked" test is
  `INCONCLUSIVE`. A run is accepted only when all its checks passed.
- **A run is a copy.** It keeps the session's details and the checks as they were, so editing the session later does not
  change old results.
- **No HTTPS query strings.** Addresses with a user name, `?` or `#` are refused, because they often hold passwords or
  tokens that would end up in a report.
- **PDF without a library.** Android's own `PdfDocument` is enough. `PdfReport.pages` draws on any canvas, which is how
  the tests and the README pictures see the pages.

## Tests

- `core`: validation, comparisons and reports as plain unit tests; `ProberTest` uses real sockets and a TLS server on
  the same computer, with expired, future, unknown and wrong-name certificates.
- `data` and `ui`: Robolectric with a database in memory and a prober that records what is contacted. They check that
  nothing is contacted before the start or without a permission.
- `androidTest/SmokeTest`: the installed app on an emulated phone in CI, with the certificate cases again, because
  Android's TLS words its errors differently from Java's.
