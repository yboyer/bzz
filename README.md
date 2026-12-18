<p align="center">
  <img src="docs/images/icon.svg" width="88" alt="Bzz app icon">
</p>

<h1 align="center">Bzz</h1>

<p align="center">
  <strong>Tell notifications apart without taking your phone out of your pocket.</strong>
</p>

<p align="center">
  Android 9+ · English and French · Light and dark themes
</p>

Two short buzzes for messages. A short buzz followed by a long one for email. Bzz lets you assign a vibration pattern to each group of apps.

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/images/home-dark.png">
    <img src="docs/images/home.png" width="31%" alt="Bzz home screen with the Light pattern for most apps and Message for three messaging apps">
  </picture>
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/images/patterns-dark.png">
    <img src="docs/images/patterns.png" width="31%" alt="Pattern library showing Message and Light above the built-in patterns">
  </picture>
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/images/editor-dark.png">
    <img src="docs/images/editor.png" width="31%" alt="Message pattern with a 75 ms pulse, a 75 ms pause and a 150 ms pulse">
  </picture>
</p>

- **Group your apps.** Unassigned apps use the default pattern.
- **Tap out a rhythm.** Choose a preset or use **Capture rhythm** to record your own.
- **Soften vibrations** when your phone is unlocked, if your device supports intensity control.

## Get started

1. Install the [debug APK](#build-from-source) and tap **Test Double**. You should feel two short pulses.
2. Grant notification access and finish setup. Leave Android vibrations on.
3. Check that the home screen says **Bzz is active**. Lock your phone and ask someone to send you a message.

**Feeling two vibrations?** Leave vibration on for the app’s [notification category](#when-will-bzz-vibrate). In Bzz settings, tap **Open vibration settings**. Set the phone’s **Notification vibration** to zero and keep **Media vibration** above zero. Bzz uses media vibration for alerts and tests.

> [!IMPORTANT]
> This affects all apps. Restore the previous level if you disable Bzz or stop feeling alerts.

## When will Bzz vibrate?

Want to feel a message without hearing it? In Android, open the app’s notification category. Choose **Default**, set **Sound** to **None** and leave **Vibration** on.

| Notification category | Vibration on | Vibration off |
| :--- | :---: | :---: |
| Default · Sound on | <img src="docs/images/icon.svg" width="16" alt=""> **Bzz pattern** | No vibration |
| Default · Sound off | <img src="docs/images/icon.svg" width="16" alt=""> **Bzz pattern** | No vibration |
| Silent · Any sound | No vibration | No vibration |

This table shows what Bzz can request for a new notification. If Bzz can’t read the category, it skips the alert.

<details>
<summary><strong>Phone modes and lock screen</strong> · When does the pattern change?</summary>

| Phone setting | What Bzz does |
| --- | --- |
| Ring or Vibrate | Allows the pattern |
| Silent | Skips the alert |
| Do Not Disturb | Allows only notifications Android lets through. Silent mode still takes priority. |
| Locked or screen off | Uses the full pattern at its usual strength |
| Unlocked · Normal | Keeps the usual strength |
| Unlocked · Soft | Reduces strength if supported. Otherwise, keeps the usual strength. |
| Unlocked · Off | Skips the alert |

Each app group has its own unlocked setting. Bzz skips the alert if it can’t tell whether Android allows it.

</details>

<details>
<summary><strong>Groups and repeat alerts</strong> · What happens when messages arrive together?</summary>

| What happens | What Bzz does |
| --- | --- |
| An app updates an existing notification | Ignores the update |
| Android groups notifications | Follows the app’s alert rules for the summary and individual notifications |
| Bzz or the app’s group is off | Skips the alert |
| The same Bzz group is already vibrating | Lets the current pattern finish and skips the new alert |
| Another Bzz group sends an eligible alert | Replaces the current pattern with the new one |
| A fixed delay is active | Skips alerts from the same app until the delay ends |
| No fixed delay is set | Waits 50 ms after a pattern ends before allowing another from the same group |

Bzz ignores its own notifications except the setup test. The test bypasses the category’s vibration switch so you can feel the Bzz pattern on its own.

</details>

**No vibration?** Open **History** in Bzz. **Quiet notification** means the category or grouping rules prevented an alert. **Requested** means Bzz sent the request. Android can still block it.

## Privacy and backups

Bzz needs notification access but never stores notification titles or content. It requests no internet permission.

- **Local history** keeps up to 50 events with the time, app ID, result and optional pattern ID. Turning history off clears it.
- **JSON backups** include settings, app assignments and saved patterns. Drafts and history stay on your device.

## Build from source

Install Android SDK 37.1 and Build Tools 36.0.0. Robolectric tests require JDK 21+.

```sh
./gradlew assembleDebug
```

The signed debug APK is at `build/outputs/apk/debug/Bzz-debug.apk`.

<details>
<summary>Testing and release</summary>

```sh
./gradlew testDebugUnitTest lintDebug
./gradlew bundleRelease
```

Robolectric saves screenshots in `build/screens/`. Use a physical phone to check vibration patterns, silent mode, Do Not Disturb, rapid alerts and intensity when unlocked.

Before publishing, check that `app.bzz` is available and sign the release bundle with your upload key.

</details>

## License

[GNU GPL v3](LICENSE)
