# Companion Phone · Android test report

14 December 2026 | Local test only

Android 14 emulator (x86_64), signed dual-ABI APK, Home Assistant 2026.11.1. The emulator used an isolated virtual microphone and speaker. The caller was a separate SIP extension registered to the PBX. No Android SIP credentials, server-side Core patch or phone dashboard was required.

## Final build

Android source 38cdf7c based on home-assistant/android 22316da. The server used a separate development build of VoIP Stack with the WebRTC receiver enabled. The installed APK matched the signed file by SHA-256. The Android package includes WebRTC libraries for arm64-v8a and x86_64.

20 focused Android tests and 23 focused Home Assistant tests passed. The HA tests include authenticated Local Push, two receivers, access revocation, stale invitations, SIP/RTC audio in both directions and competing answers.

## Calls on the installed APK

An incoming call triggered Android ringtone mode while the display was asleep and the swipe lock was active. Waking the display and expanding the notification exposed Answer and Decline. The device stayed locked through the call. Android returned to normal audio mode after hangup.

| Test | Answer to PBX connection | Speaker 440 Hz | SIP return 997 Hz |
| --- | ---: | ---: | ---: |
| Screen off, answer and hang up on Android | 1.03 s | 5.75 s | 7.00 s |
| Mute and unmute | 0.41 s | 14.75 s | 11.75 s |
| HA callback to Reception | 0.87 s | 5.75 s | 6.75 s |
| Caller hangs up | 0.65 s | 5.75 s | 6.25 s |
| Repeated call with resource sampling | 0.45 s | 14.75 s | 12.00 s |

Times are measured from the test driver returning from its Answer tap until the PBX reports the connected state. They do not measure conversational latency. Tone durations count matching 250 ms windows during the probe. The microphone feed continued through mute and unmute in both mute tests. The SIP capture went quiet during mute and resumed afterwards.

Caller cancellation and a local decline were also tested. A decline dismissed only that handset while the other receiver was still ringing. All seven trials ended with the PBX reporting no call resources in use.

## Resource sample

Over one 10-second active window the app used 4.1% of one virtual CPU. Android PSS was 158.3 MiB idle, 162.5 MiB during the call and 163.0 MiB five seconds after it. This short run cannot establish battery cost or long-term stability.

## Limits

No physical ARM phone, Bluetooth headset, secure PIN unlock, Google push delivery, cellular handover, iOS, video or TURN relay was qualified. This is an audio-only test over a reachable local network. The app uses a persistent connection for Local Push. It cannot receive a call after an Android force stop until it is reopened.

The earlier debug build showed a service retention issue after hangup. After separating the Telecom callback lifetime, the same service leak was no longer reported in repeated debug calls. LeakCanary did separately report a retained launch activity through an Android WebView after closing the UI. That observation remains open.
