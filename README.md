# FlipDuplex

FlipDuplex is an Android app for single-sided printing and guided manual two-sided printing on printers without automatic duplex hardware.

## Features

### PDF printing
- Select a PDF and print all pages or a validated page range.
- Print single-sided independently of the duplex workflow.
- Manual duplex with odd/even passes, calibrated back-side order, optional 180° back-side rotation, and sheet-level reverse ordering for 1-up, 2-up and 4-up layouts.
- Booklet imposition with blank-page padding, multi-sheet ordering and a visual front/back page-pair preview.
- Grayscale conversion and saved print presets.

### PDF tools
- Merge multiple PDFs.
- Extract pages or create a reordered PDF using sequences such as `3, 1, 2, 5-8`; repeated page numbers are allowed.
- Rotate or remove individual pages and save an edited copy.
- Reorder the first 20 pages visually. Pages after the first 20 remain in their original order.

### Photos and printer setup
- Select multiple images and place 1, 2 or 4 photos per sheet.
- A4, A5 and 4×6 layouts, portrait/landscape, adjustable margins and EXIF orientation correction.
- Per-printer paper-feed profiles and a five-stage calibration wizard.
- Recent print-submission history stored locally.
- Read-only IPP capability probe for a printer on a private/local network.

## Build and install

1. Open the repository in Android Studio with Android SDK 36.
2. Build and run the `app` configuration on Android 8.0 (API 26) or later.
3. GitHub Actions also builds a debug APK and runs unit tests on every push to `main`. Download the `FlipDuplex-debug` artifact from a successful workflow run.

CI APK version codes advance with the GitHub Actions run number. Debug APK signing keys can differ between build environments; Android may require uninstalling an APK signed with a different key before installing a new one.

## Manual duplex workflow

1. Calibrate each printer and paper-feed configuration.
2. Choose a PDF and select the pages to print.
3. Print the front pass and wait for the job to finish.
4. Follow the on-screen instructions, turn and reload the complete stack, and confirm both completion and reloading.
5. Print the back pass. If the document or print settings change after the front pass, the app invalidates that pass and asks you to restart.

See [Printer calibration guide](docs/PRINTER-CALIBRATION.md).

## Important limitations

- Android's system Print Framework performs actual printer discovery and communication. FlipDuplex does not implement Epson's proprietary protocol or submit print jobs directly over IPP.
- The IPP feature sends only a read-only Get-Printer-Attributes request. It uses HTTP and is restricted to private/local-network addresses; use it only on a trusted Wi-Fi network.
- Physical paper-feed behavior depends on printer, driver, paper size, tray and reload direction. The Epson L3250 is a target for hands-on testing, not certified compatibility.
- Print history records jobs submitted to Android's print service; it cannot confirm that the printer physically completed them.
- PDF print-pass generation currently renders source pages through Android's PDF renderer before composing the pass. The PDF merge/extract/reorder/edit tools preserve PDF page content, but rasterized print passes may not match native-vector output quality. Test a page with small text before printing a long or important document.
- The app has automated build and unit-test coverage, but the latest changes still need physical validation on an Epson L3250.

## Privacy

Documents and printer profiles are processed or stored locally. The app does not upload documents or require an account.

## Licence

GPL-3.0-only. See [LICENSE](LICENSE).
