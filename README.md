# Edge Volume

**English** · [Українська](README.uk.md) · [Русский](README.ru.md)

Swipe up or down along the edge of your Android screen to change the volume. Double-tap the edge to open the mixer.

<p align="center">
  <img src="docs/demos/gesture-and-mixer.gif" alt="Swipe to change the volume, then double-tap to open the mixer" width="220">
  <img src="docs/screenshots/mixer.webp" alt="Expanded volume mixer" width="220">
  <img src="docs/screenshots/indicator.webp" alt="Volume indicator styles and preview" width="220">
</p>

## Use

On Android 10 or later, allow **Display over other apps** and turn on **Edge gestures**. Choose a screen edge, adjust the touch zone, and pick an indicator style.

For lock screen gestures and app exceptions, enable **Zuwwiks Volume Control** in Android's accessibility settings. Tap the gear and open **Gesture exceptions** to pause gestures in specific apps. You can export and import your settings as JSON.

Root is optional. On compatible ROMs it adds media volume per output, volume for apps that are currently playing, and silent mode without turning on Do Not Disturb.

<details>
<summary>More demos</summary>

<p align="center">
  <img src="docs/screenshots/gestures.webp" alt="Edge gesture settings" width="200">
  <img src="docs/demos/indicator-styles.gif" alt="Switch between volume indicator styles" width="200">
</p>
<p align="center">
  <img src="docs/demos/gesture-exceptions.gif" alt="Select apps where edge gestures are paused" width="200">
  <img src="docs/demos/device-volume.gif" alt="Open the device volume panel and adjust the phone speaker" width="200">
</p>

</details>

## Build

Install JDK 17 or 21 and Android SDK 36.

```sh
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

MIT License. See [LICENSE](LICENSE).
