# Companion Phone for Android

**Companion Phone 2026.12.0 previews**

This preview requires a separate development build of [VoIP Stack](https://github.com/n-IA-hane/esphome-intercom) with the Companion phones selector and WebRTC call support. The APK alone cannot enable phone calls on an older server.

A visitor presses your intercom. Your phone rings. Answer from the Android notification without opening a dashboard or entering a SIP password on your phone.

Companion Phone is an independent fork of [Home Assistant Companion for Android](https://github.com/home-assistant/android). The Open Home Foundation and the upstream maintainers do not publish or support this build. You can keep the official app installed.

## What you need

- An Android 8 or newer phone with a microphone, Android Telecom and an arm64-v8a or x86_64 processor.
- A Home Assistant server with the Mobile App integration and a VoIP Stack build that includes **Companion phones**. Your Home Assistant user needs permission to view and control the account.
- For the first call, put the phone and Home Assistant on the same local network.

Keep the official app if you use Google push notifications, location tracking for presence detection or Wear OS. Companion Phone uses the [minimal Android variant](https://contributors.home-assistant.io/companion/android/flavors-and-targets/), which omits these features.

## Install and connect

1. Download the [signed test APK](https://github.com/n-IA-hane/companion-phone/releases/download/v2026.12.0-test.1/Companion-Phone-2026.12.0-test.1.apk). Check its SHA-256 checksum against the one supplied for that build. Review [Android's guidance for apps installed outside Google Play](https://support.google.com/android/answer/9457058?hl=en) before opening it.
2. Install **Companion Phone** and open the blue house and red phone icon. The release package is `io.github.niahane.companionphone`.
3. Connect to your server and sign in with your usual Home Assistant account. Give this installation a distinctive name, such as **Alex's call phone**. It has its own login session and mobile device registration.

## Check incoming calls

1. In Companion Phone, open **Settings > Companion app** and tap the server running VoIP Stack.
2. Under **Security**, check **Incoming calls**. Only allow **Remotely control app & device** for a server you trust.
   - **test.1** starts with calls off. Turn on the switch to appear in VoIP Stack.
   - **test.2** starts with calls on for trusted servers on supported phones. An explicit off setting survives updates. Open the app after updating so it can refresh the server registration.
3. Allow microphone access and notifications. Allow local network access if Android requests it. The call microphone starts after you answer and the server accepts your request.
4. On that server page, set **Persistent connection** to **Always**. [Local Push](https://companion.home-assistant.io/docs/notifications/notification-local/) needs a live connection. Android may display a persistent notification and battery use may increase.

<img src="screenshots/incoming-calls.png" width="270" alt="Incoming calls under Security in the Android server settings">

## Choose which number rings

In Home Assistant, open **Settings > Devices & services > VoIP Stack**.

- For an independent number, choose **Add SIP account**, enter a name and a unique **Extension**, and keep the generated SIP password on the server.
- To ring alongside an existing phone, edit its SIP account.

Under **Companion phones**, select the device name you chose and save. If you see only instructions, close the editor. Check Incoming calls on the correct server, then reopen the editor to refresh the list. A saved registration can remain listed while the phone is offline. You can receive calls without a dashboard card or notification automation.

If the app shows **Could not update this server**, check the connection, then turn the switch off and on to retry registration.

## Try a call

From a different extension, call the chosen number. Expand the notification and select **Answer** or **Decline**. After answering, check that both people hear each other.

Use **Mute** and **Unmute** in the ongoing notification. A system microphone mute takes precedence. If Android reports multiple audio outputs, tap the named output to switch. End the call from the notification, then try another call with the screen locked.

This test build handles one incoming audio call at a time. Native outgoing calls, a dial pad and video calling are outside this test.

## Calls away from home

Opening a dashboard or receiving a ring proves that the phone can reach Home Assistant. The conversation needs its own WebRTC audio path.

With **test.2** and the matching VoIP Stack update, both ends use the [Home Assistant WebRTC settings](https://www.home-assistant.io/integrations/web_rtc/). STUN helps peers find a direct route. Some mobile networks require a TURN relay. If Home Assistant supplies one, the app requests its current credentials when you answer. A working VPN can also provide a direct route. No phone-side SIP settings are required. The earlier test.1 app does not fetch ICE servers. See the [Android 17 relay tests](TEST_2_LAB.md) for what we verified with test.2.

## Troubleshooting

| Symptom | What to check |
| --- | --- |
| **Incoming calls** is missing | Check that you opened Companion Phone on a supported device. |
| **Companion phones** shows only text | [Check Incoming calls](#check-incoming-calls) in Companion Phone. Close the SIP account editor and open it again. |
| **Companion phones** is missing | Check the VoIP Stack version, confirm you selected the same server and reopen the SIP account editor after enabling calls. |
| The phone stays silent | Check the selected device, permissions, Do Not Disturb, forwarding and the Android **Incoming calls** notification channel. |
| Calls arrive only with the app open | Check **Persistent connection > Always** and Android background restrictions. Reopen the app after a force stop. This build has no Firebase fallback to wake a stopped app. |
| The phone rings but audio fails | Check microphone permission, mute and the selected output. Retry on the local network. Remote dashboard access alone does not establish a WebRTC audio path. See [Calls away from home](#calls-away-from-home). |
| Both apps show alerts | Check whether a separate automation sends a dashboard notification to the official app. |

## Disable or update

Turn off **Incoming calls** on the server page to withdraw that phone. If you enable it again, check the selection under **Companion phones** on the SIP account.

Install updates over the existing app using the same package and signing identity. If Android reports a signature mismatch, stop and check the download with the maintainer. Uninstalling first can erase the local session.

When reporting a problem to the fork maintainer, include the app version, Android version, network type and the step that failed. Remove call details, server addresses and credentials from screenshots or logs.
