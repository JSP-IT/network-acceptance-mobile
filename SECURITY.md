# Security policy

## Reporting a vulnerability

Please **do not open a public issue** for security problems. Report them privately through GitHub's
[private vulnerability reporting](https://github.com/JSP-IT/network-acceptance-mobile/security/advisories/new) for this
repository. Tell the version of the app, the Android version and device, and how to see the problem. Do not include
details of a customer's network: use addresses such as `192.0.2.10` and `server.example`.

We aim to answer within 5 business days and will agree on a fix and disclosure timeline with you.

## Supported versions

The latest release gets fixes. 0.1.0 is not released yet.

## Of particular interest

- Any way to contact an address that the user did not type and confirm, or to test a range of addresses
- Any network use before the start button or after leaving the app
- A certificate that is accepted although Android would refuse it
- Data that other apps can read, or that gets into a report although the user left it out
- A server's answer that crashes the app or hides or changes a result

## How the app is limited on purpose

- **Permission first**: tests need a written permission in the session and a confirmation of the listed addresses.
- **No scanning**: one host in each check, at most 50 checks, one at a time with a pause, one attempt each, a time limit
  of 1–30 seconds, and **Stop**.
- **TLS**: only the system's certificate authorities and host name check, without any setting to loosen them.
  Unencrypted HTTP is off. Redirects are not followed, and only the status and the certificate of the answer are read.
- **No secrets in addresses**: user names, query strings and fragments are refused in web addresses. The app never asks
  for passwords and has no way to send them.
- **Android permissions**: internet, network state and Wi-Fi state; location only for the Wi-Fi name and only when the
  user turns it on. CI fails if the APK asks for anything else. (`DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` in the
  manifest is from AndroidX, protects the app's own messages and grants nothing.)
- **Storage**: the app's private database, left out of backups and transfers. A report is given only to the app chosen
  in the share sheet, or saved to the place the user picks.

## Known limitations

- The app has no password of its own. Use a screen lock.
- The app cannot know whether the user really has permission to test an address.
- Reports are not signed and can be edited.
