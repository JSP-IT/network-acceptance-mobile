# JSON report format

`format` is `network-acceptance-report/1`. The number grows only when a field is removed or changes its meaning; new
fields can appear without it, so ignore the ones you do not know. A field without a value is left out. The words in
capitals are the same in every language. [Example](example-report.json).

| Field | Meaning |
| --- | --- |
| `format`, `application` | The format, and the app with its version |
| `session` | `name`, `authorization` (who allowed the tests), and when given `site` and `tester` |
| `startedAt`, `finishedAt` | ISO 8601 with the phone's UTC offset |
| `network.transport` | `WIFI`, `CELLULAR`, `ETHERNET`, `OTHER` or `NONE` |
| `network` other fields | `vpn`, `privateDns`, `proxy`; `addresses`, `gateways`, `dnsServers`; for Wi-Fi `wifiFrequencyMhz`, `wifiSignalDbm`, `wifiSpeedMbps`, and `wifiName` when included |
| `totals` | `passed`, `failed`, `open`. All tests passed when `failed` and `open` are 0. |
| `results[]` | One for each test, in order |
| `conclusion` | The tester's own words |
| `notice` | What the report does not prove |

Each result:

| Field | Meaning |
| --- | --- |
| `name`, `kind`, `target` | `kind` is `DNS`, `TCP` or `HTTPS` |
| `expected` | `reachable` (false: must be blocked), and when set `addresses`, `status`, `maxMillis`, `minCertificateDays` |
| `verdict` | `PASS`, `FAIL`, `INCONCLUSIVE` (could not tell) or `NOT_RUN` |
| `reasons[]` | Why it did not pass: `NOT_REACHED`, `SHOULD_BE_BLOCKED`, `WRONG_ADDRESS`, `WRONG_STATUS`, `TOO_SLOW`, `CERTIFICATE_ENDS_SOON`, `CERTIFICATE_INVALID`, `NAME_NOT_FOUND`, `NO_NETWORK`, `ERROR`, `CANCELLED` |
| `measured.outcome` | `OK`, `NAME_NOT_FOUND`, `REFUSED`, `UNREACHABLE`, `TIMEOUT`, `TLS_FAILED`, `NO_NETWORK`, `ERROR` or `CANCELLED` |
| `measured` other fields | `at`, `millis`, `addresses`, `status`, `cipherSuite` |
| `measured.certificate` | `subject`, `issuer`, `validFrom`, `validTo`, `daysLeft` at the time of the test |
| `measured.certificateProblem` | `EXPIRED`, `NOT_YET_VALID`, `UNTRUSTED`, `WRONG_NAME` or `OTHER` |

`measured` is missing when the test was not run. The report has no signature: anyone who has the file can change it.
