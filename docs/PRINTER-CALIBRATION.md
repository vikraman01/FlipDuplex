# Printer calibration and duplex operation

## Calibration

Run **Set up printer** from the home screen. The calibration flow is intended to be performed once for each printer/paper-feed configuration.

1. Select whether paper exits at the top or front-bottom and whether paper is loaded from the rear or front.
2. Print the two-sheet test. In the Android print dialog, use one copy and all pages.
3. Identify whether the printed side is facing up or down in the output tray.
4. Follow the five on-screen handling prompts. Keep the sheets in their original order and note the TOP edge.
5. Print the back test pages (2 and 4), inspect the reverse of the sheet with 1 on its front, then record whether the back is upright or upside down and whether its number is 2 or 4.
6. Save the profile. If the number on the back of sheet 1 is 4, the app reverses the even-page sequence; if it is 2, it uses normal even-page sequence. If the back is upside down, the back-pass PDF pages are rotated 180 degrees.

The current profile is stored locally in Android SharedPreferences. Re-run calibration if you change printer, paper tray, paper orientation, or driver settings.

## Printing a document

1. Select a PDF.
2. Start the front-side pass. The app sends odd-numbered PDF pages in ascending order.
3. Wait for the print job to finish. Collect the whole stack and follow the saved feed/flip directions.
4. Start the back-side pass. The app uses the calibrated even-page order and optional 180-degree rotation.

## Important limitations

- The Android system print service performs the actual printer communication. The app does not implement Epson's proprietary network protocol.
- Paper-feed behavior can vary with paper size, tray, driver settings, and print-service UI. Always test with a short document before printing a large or important file.
- The calibration choices are user-observed; the app cannot physically sense the paper orientation.
- Epson L3250 support remains a target for hands-on testing, not a verified compatibility claim.
