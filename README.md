# FlipDuplex

An open-source Android app for guided manual two-sided printing on printers without automatic duplex hardware.

## Features in the current development build

- Select a local PDF using Android's document picker.
- Split a document into odd/front and even/back print passes.
- Choose normal or reverse order for the back-side pass.
- Five-stage printer setup wizard with a numbered two-sheet calibration test.
- Guided paper removal, flipping and reloading instructions.
- Save and switch between multiple named printer profiles locally.
- Select and print a photo from the Android document picker (converted to a print-ready PDF).
- Keep a local list of the 12 most recent print jobs.
- Animated paper-turn guidance during calibration.
- Apply calibrated 180-degree rotation to back-side pages when required.
- Print through Android's system Print Framework.

## Build status

This is an early, testable development build. The project has not yet been verified on a physical Epson L3250. Android print-service behavior and paper handling must be tested with a short document before relying on the output.

## Build

1. Install Android Studio and Android SDK 36.
2. Open this repository in Android Studio and sync Gradle.
3. Run the `app` configuration on an Android device (API 26+).

GitHub Actions builds a debug APK and runs unit tests. The APK is uploaded as a workflow artifact when the build succeeds.

## Manual duplex workflow

1. Open **Set up printer** and complete the two-sheet calibration.
2. Choose a PDF.
3. Print the front-side pass (odd pages).
4. Follow the saved paper handling instructions and reinsert the stack.
5. Print the back-side pass (even pages, with calibrated order and orientation).

See [Printer calibration guide](docs/PRINTER-CALIBRATION.md).

## Printer compatibility

The Android system print service handles printer discovery and communication. Epson L3250 is a target for real-device testing; compatibility is not yet certified. The app does not implement Epson's proprietary protocol.

## Privacy

Documents are processed locally. The app does not upload files or require an account.

## Licence

GPL-3.0-only. See [LICENSE](LICENSE).
