# Commissioning demo

A small acceptance test at your own desk, with a phone and a computer in the same Wi-Fi. Everything it contacts is your
own. It takes about ten minutes and shows a pass, a failure and a blocked port.

## 1. Start two test servers on the computer

You need Python and OpenSSL, on Linux, macOS or Windows. In one terminal, an open port:

```bash
mkdir empty && cd empty
python3 -m http.server 8088
```

In another, a web server with a certificate that nobody trusts:

```bash
openssl req -x509 -newkey rsa:2048 -nodes -days 30 -subj "/CN=demo.example" -keyout demo-key.pem -out demo-cert.pem
openssl s_server -accept 8443 -key demo-key.pem -cert demo-cert.pem -www
```

Let the computer's firewall accept ports 8088 and 8443 from your own network. Find the computer's address with
`ip address`, `ifconfig` or `ipconfig`. The examples use `192.0.2.10`; use yours.

## 2. Make a session

Open the app, choose **New session**, and write:

- Name: `Demo`
- Permission for the tests: `Own computer`

Then add these tests:

| Kind | Address | What is expected | Name |
| --- | --- | --- | --- |
| TCP | `192.0.2.10`, port `8088` | Must work | Test server |
| TCP | `192.0.2.10`, port `8099` | Must be blocked | Closed port |
| HTTPS | `https://192.0.2.10:8443/` | Must work | Untrusted certificate |
| DNS | a name of your own, such as your website | Must work | Our name |

## 3. Start the tests

The app shows the four addresses and asks for your permission. The results should be:

| Test | Result |
| --- | --- |
| Test server | Passed, connected to `192.0.2.10` |
| Closed port | Passed: nothing answers there, as expected |
| Untrusted certificate | **Failed**: the phone does not trust the issuer of the certificate. This is right, and the app has no way around it. |
| Our name | Passed, with the addresses found |

If *Test server* fails too, the firewall of the computer blocks the phone, or the Wi-Fi keeps its devices apart (common
in guest networks).

## 4. See what changes

- Stop the Python server and test again: *Test server* now fails with "No connection".
- Turn on flight mode and test again: every result is **Unclear**, also *Closed port*. Without a network nothing can be
  accepted.
- Add a test and press **Stop** while the tests run: the rest are **Not run**, and the run is not accepted.

## 5. Make the report

Write a conclusion, choose **Share or save**, take out what does not belong in the report, and save the PDF.

At the end stop the servers with Ctrl+C, delete `demo-key.pem` and `demo-cert.pem`, and close the ports in the firewall.
