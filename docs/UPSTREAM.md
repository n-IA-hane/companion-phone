# Maintaining Companion Phone

The public branch is `dev`. It shares Git history with [home-assistant/android](https://github.com/home-assistant/android). GitHub hosts this repository separately. A normal Git merge can tell which changes came from the official project.

[UPSTREAM_REVISION](UPSTREAM_REVISION) records the exact official commit used for the last tested build. For 2026.12.0-test.1 the application source ends at `38cdf7c2eb558efd3dee9d26abb46e1ee516c1c8`. Later documentation commits are separate. See [the source map](ANDROID_CHANGES.md) for what each file does.

## Update an existing checkout

Set up the two remotes once in a new checkout. The disabled push URL protects the official repository.

```sh
git clone --branch dev https://github.com/n-IA-hane/companion-phone.git
cd companion-phone
git remote add upstream https://github.com/home-assistant/android.git
git remote set-url --push upstream DISABLED
```

Start from a clean working tree. Review each new upstream commit, including changes to trust, notifications, WebSocket reconnects, WebRTC and app identity. Pick the exact revision to test. These commands use the fetched upstream tip.

```sh
git switch dev
git pull --ff-only origin dev
git fetch --no-tags upstream main
base=$(cat docs/UPSTREAM_REVISION)
next=$(git rev-parse upstream/main)
git merge-base --is-ancestor "$base" "$next"
git log --oneline "$base..$next"
git diff --stat "$base" "$next"
git merge-tree --write-tree HEAD "$next"
```

Stop and investigate a non-ancestor or merge conflict. After review, merge locally. Git preserves our existing commits. Applying the same patches again would duplicate the work.

```sh
git merge --no-ff --no-commit "$next"
git status --short
git diff --cached "$next" -- app common build-logic gradle testing-unit webrtc
```

If Git reports conflicts, resolve them file by file. Keep the upstream implementation wherever it now covers the same behavior. Review the phone package ID, device registration, protocol version, permission gates, call lifetime and media behavior again. Update dependency locks for actual dependency changes. Keep the release signing identity and increase the version code for the next installable build.

Run the checks below. If the candidate fails and the merge is still open, `git merge --abort` returns the clean checkout to its previous state. After a successful review and test, record the tested revision, update the source map and report, and commit the merge locally. Never rewrite a published tag.

```sh
printf '%s\n' "$next" > docs/UPSTREAM_REVISION
git add docs/UPSTREAM_REVISION
git diff --cached --check
git commit -m "Merge Android Companion at $next and verify incoming calls"
```

## Recreate the first Android change set

The [patch series](https://github.com/n-IA-hane/companion-phone/releases/download/v2026.12.0-test.1/companion-phone-v2026.12.0-test.1.patch) contains just the two app commits. To check it independently in a fresh clone, run the following from the repository root. This uses a detached worktree and leaves the public branch alone.

```sh
base=22316da24c50cfa4e51cdfe9d97fe52b8277fafc
source=38cdf7c2eb558efd3dee9d26abb46e1ee516c1c8
git format-patch --stdout --full-index --binary --no-signature "$base..$source" > ../phone.patch
git worktree add --detach ../phone-replay "$base"
git -C ../phone-replay am --3way --whitespace=nowarn < ../phone.patch
git diff --exit-code "$source" "$(git -C ../phone-replay rev-parse HEAD)"
git worktree remove ../phone-replay
```

A successful replay produces the same file tree, including the original license texts. Commit IDs can differ because Git records the person and time of application. This is a recovery and verification technique. Use the regular merge procedure above for future updates.

## Build and check

The first build used JDK 25, Android SDK 37.2, Build Tools 36.0.0, NDK 29.0.14206865 and the included Gradle wrapper. Set `ANDROID_HOME` and `JAVA_HOME` for your installation. Follow the [upstream Android build guide](https://github.com/home-assistant/android/blob/22316da24c50cfa4e51cdfe9d97fe52b8277fafc/README.md) for general prerequisites.

For a fresh checkout, use the repository's mock configuration as in the upstream build. Leave any existing configuration in place.

```sh
mkdir -p app/src/debug app/src/minimal
cp -n .github/mock-google-services.json app/src/debug/google-services.json
cp -n .github/mock-google-services.json app/src/minimal/google-services.json
./gradlew --no-configuration-cache --max-workers=3 -Pabis=x86_64 :app:assembleMinimalDebug
./gradlew :common:testDebugUnitTest --tests '*NativeCall*' :app:testMinimalDebugUnitTest --tests '*NativeCall*'
```

Use a private signing environment for a release build. The Gradle convention reads `KEYSTORE_PATH`, `KEYSTORE_PASSWORD`, `KEYSTORE_ALIAS` and `KEYSTORE_ALIAS_PASSWORD`. Keep signing material outside the checkout. A build signed with another key cannot update the distributed app in place.

```sh
./gradlew --no-configuration-cache --max-workers=3 -Pabis=arm64-v8a,x86_64 :app:assembleMinimalRelease
```

Run the upstream formatting, lint and unit checks appropriate to the changed modules. The inherited upstream Actions workflows are disabled on this repository. Before distributing an APK, verify its package, signing certificate, version code and ABIs. Install that exact APK and repeat the [call tests](Test-report.md). Check opt-in and withdrawal on two servers, reconnect after a lost WebSocket, and confirm the phone still rings with the display asleep. Test competing answers, cancellation, mute in both directions, hangup from each side and resource release. Keep emulator, physical handset and Bluetooth results separate.
