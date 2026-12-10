# Wi-Fi Usage QS

A small Vector/LSPosed module that adds a usage pill to the Android Quick Settings
panel, showing today's traffic for whichever network is currently up.

The pill sits in the empty slot left of the page dots, above the brightness
slider, and fades in/out with the Quick Settings expansion animation.

## Requirements

- Android 16 (SystemUI of this ROM; adjust the geometry constants if needed)
- Root with [Vector](https://github.com/JingMatrix/Vector) (LSPosed fork) and Zygisk
- Module scope: `com.android.systemui`

## Compatibility

This module is tuned for the Halcyon Android 16 ROM (1080x2460). It is not a
universal drop-in: the SystemUI hook (`QuickSettingsControllerImpl` /
`setExpansionHeight`) and the panel geometry constants are specific to this
build. Other ROMs, resolutions or Quick Settings layouts may need changes in
`WifiUsageModule.java` (hook) and `QsCardInstaller.java` (position). It is meant
for ROMs that do not already show network usage in Quick Settings.

## Install

1. Download `WifiUsageQs.apk` from the [Releases](../../releases) page.
2. Install it, open Vector, enable **Wi-Fi Usage QS**, and set its scope to
   **System UI** (`com.android.systemui`).
3. Reboot (or restart SystemUI).

No runtime permissions are needed: the module runs inside SystemUI and reads
`NetworkStatsManager` directly.

## Build

Requirements:

- JDK 17+ and Android build-tools (`aapt2`, `d8`, `apksigner`)
- `zip` and `keytool`
- Android SDK `android.jar` (API 36) placed at `libs/android.jar`

```sh
./build.sh
```

`build.sh` creates `keystore.jks` automatically if it is missing, so any
released APK can be rebuilt from source (with a new signature).

## How it works

- Hooks `QuickSettingsControllerImpl.setExpansionHeight` to follow the Quick
  Settings expansion fraction.
- Park a small view in the real `qs_frame` `FrameLayout`, sibling of the Compose
  content, and position it in the free row above the brightness slider.
- Query `NetworkStatsManager` for the current calendar day (Wi-Fi
  `TYPE_WIFI` or mobile `TYPE_MOBILE`, whichever network is active), refreshing
  once per second.

The usage total resets automatically at midnight and survives reboots because
it is read from the system network statistics.

## Disclaimer

Tested on a specific Android 16 MediaTek device. Panel geometry is derived from
that ROM's layout; other builds may require adjusting the constants in
`QsCardInstaller.java`. Not affiliated with Google or the Vector project.
