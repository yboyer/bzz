# Bzz

Bzz lets you assign a distinct vibration pattern to each group of Android apps. It requires Android 9 or later and follows your phone’s light or dark theme. The interface uses French if your phone’s language is French and English otherwise.

## Install and test Bzz

1. Install the debug APK on an Android phone.
2. Open Bzz and try the **Double** pattern. Android may restrict manual vibration tests.
3. Grant Bzz notification access and finish the setup guide.
4. Leave Android notification vibrations on. Check that the home screen says **Bzz is active**. Lock your phone and ask someone to send you a message.
5. If you feel both the Bzz pattern and the original Android vibration, go to Bzz settings and tap **Open vibration settings**. Set **Notification vibration** to zero and keep **Media vibration** above zero. This change affects all apps. Restore the previous level if you disable Bzz or stop feeling alerts.
6. Check the history in Bzz. **Requested** means Bzz asked Android to vibrate. Android can still block the request.

Bzz uses media vibration for both manual tests and automatic alerts. Some phones restrict media vibration in the background.

## Patterns and groups

Bzz keeps pattern drafts on your phone. To resume a draft, reopen the pattern or tap **New pattern** if you were creating one. JSON backups include only saved patterns.

To change which apps belong to a group, tap **Use selection**, then save the group. Leaving the group form without saving discards your changes.

The app picker lists apps from your launcher and apps Bzz knows about from settings, detected notifications, or history. All other apps use the **Default** group.

## Test on a phone

- Compare **Double**, **Short–long**, and **Short–extra long**. Then test a notification in both ring and vibrate modes.
- Turn on silent mode. Bzz should make no automatic vibration requests.
- Turn on Do Not Disturb. Compare an allowed notification with a blocked one. Bzz checks the Android interruption filter and skips the vibration if silent mode is on or the filter result is unknown. Android may still block Bzz even when the sending app has an exception.
- Compare vibrations with your phone locked and unlocked. **Soft** mode reduces the requested amplitude. The effect depends on the vibration motor. If a pulse uses the system default, Bzz uses the maximum amplitude as its reference because the system value is unknown.
- Send two alerts from the same app less than a second apart. During a long pattern, compare an alert from another app in the same group with one from a different group.
- Check silent notifications. Bzz uses Android’s notification importance, grouping rules, and update flags. Some apps send silent notifications without a distinct signal.
- Export your settings, change a group, then import the file. Check that the group has its original pattern again.

## Privacy and data

Android grants broad access to notifications. Bzz does not store notification titles or message content. It does not request internet access.

Local history stores up to 50 events. Each event includes the time, app ID, result, and pattern ID when applicable. Turning off history clears all events.

JSON backups include app assignments and settings. They exclude history. Choose a local folder to keep the file on your phone.

## Build

Use JDK 17, Android SDK 36, and Android SDK Build Tools 36.0.0. Configure the SDK in Android Studio, then run these commands from the project root.

```sh
./gradlew testDebugUnitTest lintDebug
./gradlew assembleDebug bundleRelease
```

Robolectric tests save screenshots in `build/screens`. They cannot measure physical vibrations.

The debug APK is signed for testing. Before publishing, sign the release Android App Bundle (AAB) with an upload key. Check that the application ID `app.bzz` is available before the first release. The project includes no release keys.

## License

Bzz is licensed under the [GNU General Public License, version 3](LICENSE).
