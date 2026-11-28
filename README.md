# Earbud & Call Control v3.0 (ADB Deep-Sleep Screen-Off Volume Skip)

Uses Android's system `MediaSessionManager.setOnVolumeKeyLongPressListener` API (unlocked with a single one-time ADB `pm grant`, no root, survives reboots) so holding Volume Up / Down skips tracks even when the screen is **completely off** in deep sleep.

## One-Time ADB Command (after installing v3 APK)
Connect your Honor X9d with USB Debugging enabled and run:
```bash
adb shell pm grant com.honorhelper.earbudcontrol android.permission.SET_VOLUME_KEY_LONG_PRESS_LISTENER
```
Then open **Earbud & Call Control** and verify **ADB Screen-Off Volume Permission: GRANTED** turns green, connect your earbuds, turn the screen completely off, and hold Volume Up / Down!
