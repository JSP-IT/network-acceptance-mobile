First release of Network Acceptance: an Android app that tests whether a new network works as agreed, and makes a report of it.

## What it does

- **Write down what must work and what must be blocked**: names (DNS), ports (TCP) and web addresses (HTTPS).
- **Test from where you stand**: one address at a time, only those you typed, and only after you confirm that you have permission.
- **See why something failed**: no connection, wrong address or status, too slow, or a certificate that has expired, ends soon or is not trusted.
- **Give a report**: PDF for the customer, JSON for programs. You choose what goes in it.
- **English and Finnish, light and dark.** Everything stays on the phone.

## Installation

Android 8.0 or later. Download the APK with the phone, compare it with `SHA256SUMS`, open it and allow the installation. The app is not in Google Play.

## Good to know

- Test only networks and servers that are yours or whose owner has given permission.
- The app does not scan networks, and it has no way to accept a bad certificate.
- The location permission is asked only if you want the Wi-Fi name in the results.
