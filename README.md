# FlipDuplex

An open-source Android app for guided manual two-sided printing on printers without automatic duplex hardware.

## Current status
Early development scaffold. This first milestone includes local PDF selection, odd/even page planning, Android Print Framework integration, and a basic two-pass workflow. Printer calibration profiles and the full illustrated five-step wizard are the next milestone.

Printer compatibility depends on the Android print service installed on the device. Epson L3250 is a target for real-device testing; compatibility is not yet certified.

## Build
1. Install Android Studio and Android SDK 36.
2. Open this repository in Android Studio and sync Gradle.
3. Run the `app` configuration on an Android device (API 26+).

GitHub Actions builds a debug APK and runs unit tests.

## Privacy
PDFs are processed locally. The app does not upload documents or require an account.

## Licence
GPL-3.0-only. See [LICENSE](LICENSE).
