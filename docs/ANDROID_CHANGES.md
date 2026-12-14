# What changed in Android

## 2026.12.0-test.2

The welcome and connection error screens now load the app logo with Compose `painterResource`. This supports both the original vector artwork and the PNG used by Companion Phone. The former vector-only loader crashed on first launch before a new user could add a server. Screen readers announce the loading state while the connection opens.

Incoming calls default to on for trusted servers on supported Companion Phone installations. Android still controls notification and microphone permissions. An explicit off choice remains off per server. The first registration and the existing launch registration worker both advertise protocol version 2. The frontend queues the microphone request after notification permission. It remembers the prompt across launches. A call still requires manual acceptance before audio starts.

### Remote audio

For each answered call, the phone requests `web_rtc/ice_servers` on the existing authenticated WebSocket for the inviting server. The lookup is bounded to two seconds and uses the existing WebRTC model for single or multiple URLs. The app forwards STUN and TURN URLs and temporary credentials to the WebRTC session. It does not store them or include them in notifications. If discovery is unavailable, the app still attempts a direct connection.

The matching VoIP Stack receiver reads `web_rtc.async_get_ice_servers(hass)` for each offer. Its aiortc version uses one STUN and one TURN server, so place a compatible entry first. Calls still use two-way WebRTC audio. The Local Push connection carries invitations and cancellation, while the call API handles SDP and ICE candidates.

## 2026.12.0-test.1

This section describes **2026.12.0-test.1**. The official base is [home-assistant/android at 22316da](https://github.com/home-assistant/android/tree/22316da24c50cfa4e51cdfe9d97fe52b8277fafc). The signed app was built from [38cdf7c](https://github.com/n-IA-hane/companion-phone/tree/38cdf7c2eb558efd3dee9d26abb46e1ee516c1c8). The release tag also includes the public documentation and screenshots.

| Commit | Purpose |
| --- | --- |
| [f3dd19b](https://github.com/n-IA-hane/companion-phone/commit/f3dd19b0c01d59e516fe4cb767143672c447efc0) | Adds the independent app identity, server opt-in, incoming calls, Android Telecom, audio, tests and attribution. |
| [38cdf7c](https://github.com/n-IA-hane/companion-phone/commit/38cdf7c2eb558efd3dee9d26abb46e1ee516c1c8) | Advertises WebRTC protocol version 2. A receiver advertising version 1 cannot answer these calls and must stay out of the selector. |

[Inspect the 55 changed files](https://github.com/n-IA-hane/companion-phone/compare/22316da24c50cfa4e51cdfe9d97fe52b8277fafc...38cdf7c2eb558efd3dee9d26abb46e1ee516c1c8). The large files under `app/src/minimal/assets/third-party` contain dependency notices.

## Who owns the call?

A SIP account stays on VoIP Stack. The user chooses which registered mobile devices ring for that account. A handset can share the number with other clients. The server resolves the destination, authorizes the Home Assistant user, arbitrates simultaneous answers and bridges SIP media. The handset never registers with a SIP server.

```text
Caller -> VoIP Stack -> Home Assistant Local Push -> Companion Phone
                                                         |
                                               Android Telecom rings
                                                         |
                                               User taps Answer
                                                         |
VoIP Stack <------ authenticated call control ----------> Phone
VoIP Stack <---------- WebRTC audio, Opus --------------> Phone
```

Local Push and the WebRTC engine come from Companion. The capability flag, invitation format and call endpoint below are experimental extensions shared with the separate VoIP Stack integration. They require no Home Assistant Core changes or new phone entity. No call audio travels over the push WebSocket.

## Source map

### Independent identity and settings

- [app/build.gradle.kts](../app/build.gradle.kts) gives the minimal app its own package, version and build code. Minimal Google Services processing is disabled. [ContextExt.kt](../common/src/main/kotlin/io/homeassistant/companion/android/common/util/ContextExt.kt) recognizes the release and debug package names.
- [Minimal manifest](../app/src/minimal/AndroidManifest.xml) adds permission to manage the app's calls, the phone call foreground service permission and a non-exported phone call and microphone service. [Resources](../app/src/minimal/res) and [LoadingScreen.kt](../app/src/main/kotlin/io/homeassistant/companion/android/loading/LoadingScreen.kt) give the fork a distinct launcher, splash screen, notification icons and welcome text. [Onboarding](../app/src/main/kotlin/io/homeassistant/companion/android/onboarding/nameyourdevice/NameYourDeviceViewModel.kt) suggests a distinct device name.
- [Server settings](../app/src/main/kotlin/io/homeassistant/companion/android/settings/server), [preferences](../app/src/main/res/xml/preferences_server.xml) and [strings](../common/src/main/res/values/strings.xml) add **Incoming calls** per server. The fragment requests microphone and notification permissions. The presenter reads and writes the preference through the integration repository.
- [IntegrationRepository](../common/src/main/kotlin/io/homeassistant/companion/android/common/data/integration/IntegrationRepository.kt) and [its implementation](../common/src/main/kotlin/io/homeassistant/companion/android/common/data/integration/impl/IntegrationRepositoryImpl.kt) use a separate app ID, name and prefixed device ID to avoid replacing an official installation. The local preference starts off and is cleared on server removal. Enabling it on a trusted server updates Mobile App registration with the integer `app_data.native_calls = 2`. Disabling it withdraws the flag. Keep the server reachable while changing it.
- [Dependency catalog](../gradle/libs.versions.toml), [application conventions](../build-logic/convention/src/main/kotlin/AndroidApplicationDependenciesConventionPlugin.kt) and the [app](../app/gradle.lockfile) and [test](../testing-unit/gradle.lockfile) locks add AndroidX Core-Telecom 1.1.0. Shared code also participates in other build variants. Only the minimal Android phone APK is distributed and tested here.

### Handset runtime

Files in [app/calls](../app/src/main/kotlin/io/homeassistant/companion/android/calls) divide ownership as follows.

| File | Responsibility |
| --- | --- |
| `NativeCallsSupport.kt` | Check package, Android 8+, microphone, Telecom and permissions. Exclude Automotive and Quest. |
| `NativeCallDispatcher.kt` | Resolve the originating server from its webhook, verify opt-in, fetch the caller, reject invalid invitations and serialize duplicate ring or cancel events. |
| `NativeCallState.kt` | Reserve a single call per installation, track a monotonic ring deadline and bind controls to the matching server and call ID. Combine local mute with system mute. |
| `NativeCallService.kt` | Run the foreground service, manage ringing, answer, active call, endpoint changes, status checks and cleanup. |
| `NativeCallNotifications.kt` | Show Android call notifications with answer, decline, mute, audio route and hangup actions as appropriate. |
| `NativeCallTelecom.kt` | Register the incoming call with AndroidX CallsManager. Detach callback state after disconnect so retained platform callbacks cannot hold the service. |
| `NativeCallSignalingClient.kt` | Implement the upstream signaling interface for one SDP offer and local ICE candidates. |
| `NativeCallAudio.kt` | Create one audio-only session through the existing [WebRTC module](../webrtc), control the microphone track, wait for connection, acknowledge readiness and release media on exit. |

[MessagingManager](../app/src/main/kotlin/io/homeassistant/companion/android/notifications/MessagingManager.kt) consumes call commands before ordinary notification storage. Replaying notification history cannot restart a call. The WebRTC module and Companion's WebSocket implementation remain unchanged.

### Provider API

[NativeCall.kt](../common/src/main/kotlin/io/homeassistant/companion/android/common/data/call/NativeCall.kt) validates the invitation and models responses. [NativeCallModule.kt](../common/src/main/kotlin/io/homeassistant/companion/android/common/data/call/NativeCallModule.kt) supplies the I/O dispatcher. [NativeCallRepository.kt](../common/src/main/kotlin/io/homeassistant/companion/android/common/data/call/NativeCallRepository.kt) sends authenticated requests. [HomeAssistantApis.kt](../common/src/main/kotlin/io/homeassistant/companion/android/common/data/HomeAssistantApis.kt) disables HTTP body logging for this fork even in debug builds.

1. The provider sends `command_call` through the registered Local Push channel. Its data contains `call_action` (`ring` or `cancel`), `call_id` and `call_path`. The app uses the webhook attached by the local WebSocket handler. It never falls back to the currently selected dashboard server.
2. The path must equal `/api/companion_phone/call/{call_id}`. The identifier accepts 1 to 128 letters, digits, underscores or hyphens. The client reconstructs the URL from the registered server, checks whether it can send credentials there and uses that server's Home Assistant bearer token. No redirects or automatic HTTP retries. Responses are limited to 64 KiB with an eight-second request timeout.
3. An authenticated GET supplies `call_id`, `state`, `caller` and `remaining_ms`. Only a matching, unexpired ringing call with a caller name may ring. The phone checks permissions again before connecting. A registered handset can appear in the selector while offline.
4. Control uses JSON POST requests to the same URL. A manual answer sends `action=answer`. Only a `connecting` response starts audio negotiation. The handset sends `action=offer` with `sdp` and receives `type=answer` with remote SDP and ICE candidates. Local candidates use `action=candidate` with `candidate`, optional `sdpMid` and `sdpMLineIndex`.
5. Once WebRTC connects, `action=ready` must return `active`. Negotiation including readiness has a 15-second deadline. While the call exists the service checks permission and server status every five seconds. A failed connection ends the session.
6. A local rejection sends `decline` for that handset. After answering, a local disconnect sends `hangup`. Cleanup allows three seconds for the provider request. A remote cancellation stops only the matching invitation. The service stops ringing, releases audio, disconnects Telecom and clears call state.

There is no auto-answer, call waiting, video, native outbound dialer or relay configuration in this preview. A PBX callback still requires a manual answer on the handset.

## Tests and distribution

[Android tests](../app/src/test/kotlin/io/homeassistant/companion/android/calls) exercise dispatch, Telecom callback lifetime, state, signaling and audio. [Common tests](../common/src/test/kotlin/io/homeassistant/companion/android/common/data/call) cover path validation and authenticated requests. The [registration test](../common/src/test/kotlin/io/homeassistant/companion/android/common/data/integration/impl/IntegrationRepositoryImplTest.kt) covers trusted opt-in. See the [signed APK call report](Test-report.md) for measured results and limits.

The [minimal assets](../app/src/minimal/assets) include the installation guide, attribution and third-party notices. The [online guide](Android-user-guide.md) also explains the empty selector and registration retry. The [KISS FFT notice](KISS-FFT-NOTICE.txt) accompanies the release as a separate file.
