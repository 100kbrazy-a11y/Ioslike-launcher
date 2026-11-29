# iOS-like Launcher for Android

A home-screen launcher that imitates the iOS 27 home screen: Today page, paged home screens with a dock,
folders, jiggle-mode editing with drag and drop, widgets, App Library, Spotlight search, notification badges,
context menus and spring animations. There is no control centre and no lock screen.

All floating controls (dock, page dots, folder, menus, sheets, search) are real **Liquid Glass**, the same
library Strata Music Next uses ([QWEA0/Liquid-Glass-Android](https://github.com/QWEA0/Liquid-Glass-Android)).

## Install

Open the latest build on your phone and install it:

`https://github.com/<you>/ioslike-launcher/releases/latest/download/ioslike-launcher.apk`

(For a private repo, download `ioslike-launcher-apk` from the newest run under **Actions** instead.)
Then press Home and choose **Home** (this launcher) as the default.

## Wallpaper and glass

Liquid Glass can only bend what it can see, and the system wallpaper lives in another window. So on first start
the launcher asks for photo access and keeps its **own copy of your wallpaper**, which it draws behind everything.
If you deny access you can pick a photo instead. Customize (long-press an empty spot) lets you re-copy the wallpaper
and tune the glass (thickness, bend, colour split, frost, opacity, shine).

## Build

CI builds it on every push (`.github/workflows/build.yml`). Locally: `./gradlew assembleRelease` (Android SDK 34, JDK 17).
The APK is signed with `signing/release.jks` so updates install over each other.

## Notes

- Java only, minSdk 24. `targetSdk` is 32 on purpose, so a normal photo permission can read the system wallpaper.
- Notification badges need notification access (Customize has the button).
- Not included: app shortcuts in the long-press menu, hiding whole pages, Siri/Dynamic Island.
