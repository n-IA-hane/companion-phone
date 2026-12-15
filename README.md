# Companion Phone for Android

The doorbell rings while your phone is locked. **Answer** from the Android notification, talk to the visitor and hang up. Your Home Assistant dashboard can stay closed.

[**Download the signed APK**](https://github.com/n-IA-hane/companion-phone/releases/download/v2026.12.0-test.1/Companion-Phone-2026.12.0-test.1.apk) · [Watch the call](https://github.com/n-IA-hane/companion-phone/releases/download/v2026.12.0-test.1/Companion-Phone-demo.mp4) · [Release and checksums](https://github.com/n-IA-hane/companion-phone/releases/tag/v2026.12.0-test.1)

**Android preview 2026.12.0-test.1** requires a separate [VoIP Stack](https://github.com/n-IA-hane/esphome-intercom) build with **Companion phones** and WebRTC call support. At the time of this preview that receiver is experimental. Installing the APK alone will not add it to Home Assistant.

> [!IMPORTANT]
> **Seeing “App not installed”?** Google Play Protect blocked this preview on a OnePlus Nord 5 running Android 16, even when downloaded directly from GitHub in Chrome. The same signed APK installed on our Android 16 emulator with Play Protect enabled. Google hasn't identified the reason for the block. We submitted an appeal.
>
> Keep Play Protect enabled and leave the official Home Assistant app installed. If you see the same error, [report your phone model, Android version and the exact message](https://github.com/n-IA-hane/companion-phone/issues). You can check the [release checksums](https://github.com/n-IA-hane/companion-phone/releases/tag/v2026.12.0-test.1) and the [VirusTotal report for this APK](https://www.virustotal.com/gui/file/dabacb163e2828a1327896c2c97464ea19ec5fd3bb3fb7cd145295e89e8aedbd).

<img src="docs/screenshots/02-answer.png" width="285" alt="Reception calling on Android with Decline and Answer actions">

## Give your phone an extension

1. Install **Companion Phone** on Android 8 or later (arm64-v8a or x86_64). Sign in to Home Assistant and give the device a name you will recognize.
2. **Using the published test.1 APK? Turn on Incoming calls first.** Open **Settings > Companion app > your server > Security > Incoming calls**. Allow notifications and microphone access. Set **Persistent connection** to **Always**. In test.2, calls default to on for trusted servers unless you previously switched them off.
3. In Home Assistant, open **Settings > Devices & services > VoIP Stack**. Edit an existing SIP account or add one with its own extension. Select the device under **Companion phones** and save.

**Only see the Companion phones description?** Close the account editor, check the switch in [the Android server settings](docs/Android-user-guide.md#check-incoming-calls) and reopen the editor. The picker appears when at least one phone has registered call support.

<img src="docs/screenshots/05-account.png" width="540" alt="Kitchen phone selected as a receiver on a VoIP Stack account">

Now call that extension from another phone. The PBX handles SIP and routing. Companion Phone uses your existing Home Assistant login and two-way WebRTC audio. You never enter a SIP password on Android.

You can ring several clients together. Declining on one handset lets the others keep ringing. Once you answer, Android handles the call audio route. The notification offers mute, unmute and hangup.

[Installation and troubleshooting](docs/Android-user-guide.md) · [Published APK tests](docs/Test-report.md) · [Android 17 and TURN tests on dev](docs/TEST_2_LAB.md)

## Which app is this?

This is an independent fork of [Home Assistant Companion for Android](https://github.com/home-assistant/android). The Open Home Foundation and the upstream developers do not publish or support it. The new blue house and red phone icon, Android package, signing key and Home Assistant registration are separate. You can install it alongside the official app.

We use the **minimal** Android variant. Keep the official app if you depend on Firebase push, location tracking or Wear OS. Incoming calls need a live Local Push connection and a reachable WebRTC path. Try the first call on the same local network. For other networks see [Calls away from home](docs/Android-user-guide.md#calls-away-from-home). This preview handles one incoming audio call at a time. It has no native dial pad, video calls or iOS build.

## Follow the changes

- [Read the source map and calling protocol](docs/ANDROID_CHANGES.md)
- [Compare the two Android commits with the official base](https://github.com/n-IA-hane/companion-phone/compare/22316da24c50cfa4e51cdfe9d97fe52b8277fafc...38cdf7c2eb558efd3dee9d26abb46e1ee516c1c8)
- [Build the app, replay the patches and integrate upstream updates](docs/UPSTREAM.md)

Please report issues with this build [here](https://github.com/n-IA-hane/companion-phone/issues). Remove private addresses, caller details and credentials from any screenshots or logs.

[Apache 2.0](LICENSE.md) · [Attribution](NOTICE) · [Bundled notices](app/src/minimal/assets/third-party) · [KISS FFT notice](docs/KISS-FFT-NOTICE.txt)
