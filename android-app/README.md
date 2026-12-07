# Kapeng Barako for Android

This is a native Android application that opens the existing Kapeng Barako website inside Android WebView. It is a normal APK installed from the Android package installer and shown in the app drawer. It does not install a browser shortcut or PWA.

The app opens `https://kapeng-barako.onrender.com/`. Ordering, the cart, checkout, customer account pages, and owner dashboard use the same live website and database. An internet connection is required for website functions.

## Build

The **Build Kapeng Barako Android APK** GitHub Actions workflow builds and aligns an unsigned release APK, then installs and launches a debug build on an Android 15 emulator. It packages the release APK and Android's `apksigner` command-line tool. The release keystore remains local and the final APK is signed locally; no private signing material is sent to GitHub.

Keep a secure backup of the local signing keystore and passwords: Android requires the same signing key to install future app updates over this version.

For a local build, install Android SDK 35, Java 17, and Gradle 8.13, then place a `signing.properties` file and its referenced keystore in this directory and run:

```powershell
gradle -p android-app assembleRelease
```

For the CI artifact, extract `kapeng-barako-unsigned-aligned.apk` and `apksigner.jar`. Create `android-app/signing-pass.txt` with the keystore password (no newline), then sign and verify locally:

```powershell
java -jar android-app/dist/apksigner.jar sign --ks android-app/release.keystore --ks-key-alias kapengbarako --ks-pass file:android-app/signing-pass.txt --out android-app/dist/kapeng-barako.apk android-app/dist/kapeng-barako-unsigned-aligned.apk
java -jar android-app/dist/apksigner.jar verify --verbose android-app/dist/kapeng-barako.apk
```

The signed APK is `android-app/dist/kapeng-barako.apk`.

## Install on Android

Download `app-release.apk` onto the phone, open it, and follow Android's package installer. If prompted, allow the browser or file manager that opened the APK to install apps, then confirm **Install**. The Kapeng Barako cup emblem appears in the app drawer after installation.

## Native behavior

- Android system Back navigates the website history and exits from the homepage.
- The wrapper shows a coffee-themed loading screen and a retry screen if the site cannot be reached.
- The website's owner profile and product image pickers open the Android image picker.
- Website PDF downloads use Android Downloads and show a system notification.
- Website print actions open Android's print interface.
- The website's PWA install button is hidden inside the installed app; the website itself is unchanged.
- Only HTTPS traffic to the Kapeng Barako site stays inside the app. External links open their matching Android app or browser.
