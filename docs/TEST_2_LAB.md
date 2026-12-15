# Incoming audio on Android 17

The test.2 development build uses the WebRTC servers configured in Home Assistant. With the direct path blocked, the Android app and SIP peer could still hear each other. The public [test.1 build](Test-report.md) predates this change.

## Calls through TURN

On December 15, 2026, the signed 2026.12.0-test.2 app completed calls through two allocations on one TURN server in an isolated Android 17 Google Play emulator lab. The installed APK matched the signed test file by SHA-256. The emulator used API 37.2, 16 KiB pages, x86_64, KVM and virtual audio. Home Assistant 2026.11.1 ran the [VoIP Stack receiver](https://github.com/n-IA-hane/esphome-intercom/commit/290b2e15) with aiortc 1.17.2. The app ran in the background. Android notification controls handled calls.

The isolated network had no external route. It blocked direct ICE traffic while allowing connections to a private coturn instance. Each answered call showed two authenticated allocations, a successful ICE nomination between the allocated addresses, DTLS and bidirectional SRTP traffic on that pair. Both endpoints connected to TURN over the transport shown below. The relay sockets used UDP in both cases.

| Scenario | Android playback, 440 Hz, UDP / TCP | Android microphone received by SIP peer, 997 Hz, UDP / TCP |
| --- | ---: | ---: |
| Inbound, Android hangs up | 29.75 / 29.75 s | 31.00 / 31.00 s |
| Inbound, SIP peer hangs up | 5.75 / 5.75 s | 6.50 / 6.50 s |
| Callback from the HA call action | 5.75 / 5.75 s | 6.75 / 6.75 s |
| Inbound, mute and unmute | 14.50 / 14.75 s | 12.00 / 12.00 s |

Times count matching quarter-second windows. The first three rows were continuous. During mute, the microphone tone ran for 4.75 s, stopped for 4.00 s over UDP or 3.75 s over TCP, then resumed for 7.25 s. One UDP playback window fell below the level threshold. No gaps in the captured SRTP sequence numbers appeared in either direction.

All eight answered calls completed SIP BYE and 200 OK. Both TURN allocations acknowledged a zero lifetime and their relay sockets closed after each call. On both transports a caller cancellation returned 200 and 487, and rejection on Android returned 603. Neither case allocated a relay. Across all twelve scenarios the PBX returned to idle, all 21 call resource counts returned to zero, the directory retained its account identities and Android released its call service and call notification.

An initial network setup rejected outgoing packets locally and caused an allocation mismatch before media started. The lab moved the packet drop to the receiving side and repeated the same call successfully. The APK and HA code stayed unchanged.

The measurements cover the signed APK and a SIP peer in the emulator lab. They do not establish physical microphone or speaker quality, cellular or carrier NAT behavior, public TURN service performance, TURN over TLS, Bluetooth, iOS or a new installation.

The signed test.2 APK used in this run has SHA-256 `702606828cfa06ebe353d52f1dc3f165cbfb19b3af55cd78339a20ec11aedad5`.

## Calls on the local network

Companion Phone 2026.12.0-test.2, [source revision 471c9813b](https://github.com/n-IA-hane/companion-phone/tree/471c9813b028a5ab8f23da75175e37afd0d02e74). Signed minimal app for ARM64 and x86_64. Installed by ADB on an Android 17 Google Play emulator (API 37.2, 16 KiB pages).

A clean installation of the earlier development APK crashed on opening the welcome screen. Two screens expected the new PNG logo to be vector XML. With the new image loader, onboarding completed, the phone registered and incoming calls were on by default. The release build also retained its registration through an update and a cold boot.

The test used Home Assistant on the lab network, a SIP peer, Android Telecom and WebRTC. The phone received 440 Hz and sent 997 Hz through its virtual microphone. Durations are the longest continuous runs of matching quarter-second analysis windows. They measure the test tones rather than total call time.

| Case | Android playback (s) | Android microphone received by SIP peer (s) | PBX returned to idle |
| --- | ---: | ---: | --- |
| long | 29.75 | 31.0 | yes |
| remote | 5.75 | 6.5 | yes |
| cold | 5.75 | 6.5 | yes |
| callback | 5.75 | 6.75 | yes |
| mute | 14.75 | 7.0 | yes |
| decline | n/a | n/a | yes |
| cancel | n/a | n/a | yes |

Long and remote refer to which side hangs up (Android and SIP peer respectively). Cold repeats the inbound call after restarting the emulator without a snapshot. Callback starts from the HA call action. The mute case has two separate microphone runs with a deliberate silent gap. The tests used the standard notification controls with the app in the background.

These checks do not cover a physical microphone, mobile data, Bluetooth, iOS or installation through the Android package installer.

<details>
<summary>Earlier Android 16 development checks</summary>

- The signed APK preserves the Android package and signing certificate. On the Android 16 Google Play emulator an upgrade from test.1 retained the login and advertised native calls version 2 without a manual toggle. The microphone permission prompt appeared. Turning calls off withdrew the capability, and it stayed off across a restart. Turning it on restored the capability.
- The focused Android run passed 152 unit tests. The Home Assistant 2026.12.2 run passed 146 focused tests, including Companion registration, call control and audio handling.
- An isolated loopback test restricted both peers to TURN candidates. The selected ICE pair used a relay on both sides, over UDP and then TCP to the TURN server. Both runs decoded 650 Hz and 950 Hz in opposite directions and released both connections. This test used the production Python peer and a test peer.
- The signed Android build rang, answered and hung up in the SIP lab. The virtual microphone was unreliable on Android 16. The same driver produced silence in a standalone AudioRecord meter outside Companion. With the original test.1 sources rebuilt at the new internal version code, 0.25 seconds of the return signal were detected. With test.2, 1.5 seconds were detected in the comparison run. Neither passed a continuous duplex check. The PBX returned to idle.
- Physical cellular calling without a VPN, Bluetooth, iOS and battery use were not tested. No diagnosis of the OnePlus installer block follows from these audio tests.

</details>
