# Privacy

Network Acceptance has no server. JSP-IT Solutions receives nothing from the app.

## What is stored on the phone

- Sessions: name, site, tester, the permission for the tests, and the addresses to test.
- Results: what was expected and measured, times, server certificates' names and dates.
- The phone's connection at the start of the tests: its kind, the phone's own addresses, gateway, name servers, signal,
  speed, and whether a VPN, private DNS or a proxy was in use.
- The Wi-Fi name, only when you have turned it on and given the location permission. The Wi-Fi access point's hardware
  address and the phone's location are never read.

It is in the app's private storage, which other apps cannot read. It is left out of cloud backups and transfers to a new
phone, so **a lost phone means lost results**: save the reports you need.

## What leaves the phone

- **When you start the tests**, the tested servers and the name servers of your network see a connection from the phone,
  as they would from any device. An HTTPS request says `NetworkAcceptance/<version>` as its browser and has no cookies
  or identifiers.
- **When you share or save a report**, it goes to the application or place you choose. The app does not send it.

Nothing else, and never in the background: leaving the app stops the tests.

## Before you share a report

A report describes somebody's network. In the sharing window you can leave out the tester's name, the details of the
phone's connection and the measured IP addresses; the Wi-Fi name is left out unless you add it. The tested addresses,
the site and the permission are always there. Change the session's details before the tests if they should not be.

## Deleting

You can delete one run, one session with its results, or everything (**Settings → Delete all data**). Uninstalling the
app also deletes everything. A shared report is an ordinary file and stays where you sent it.
