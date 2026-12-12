# Printer calibration and duplex operation

## Calibration

Run **Set up printer** from the home screen. Calibration is specific to a printer and paper-feed configuration.

1. Select where paper exits and which tray is used for loading.
2. Print the front calibration sheets. In Android's print dialog, use one copy and all pages.
3. Identify whether the printed side is facing up or down in the output tray.
4. Follow the on-screen instructions. Keep the sheets in their original order and note the marked TOP edge.
5. Print the back calibration sheets (2 and 4). Inspect the reverse of the sheet with 1 on its front.
6. Record whether the back is upright or upside down and whether its number is 2 or 4.
7. Save the profile. If the back of page 1 shows 4, the app uses reverse back-pass sheet order; if it shows 2, it uses normal order. If the back is upside down, the app rotates the entire composed back-side sheet by 180°.

The front and back calibration sheets are labeled separately. Profiles and their calibration state are stored locally. Re-run calibration after changing the printer, tray, paper orientation or driver settings.

## Printing a document

1. Select a PDF and choose the pages to print.
2. Choose single-sided printing or enter the guided duplex workflow.
3. For ordinary duplex, at least one odd and one even page must be selected. Missing final back sides are padded with blank slots so the two passes keep the same physical sheet count.
4. Select 1-up, 2-up or 4-up, grayscale, or booklet mode as required.
5. Print the front pass and wait for the job to finish.
6. Follow the saved paper-handling instructions and reload the complete stack.
7. Confirm that front printing has finished and that the stack is reloaded before the back pass is enabled.

Changing the PDF page selection, N-up setting, booklet mode, grayscale option, back-page order or printer calibration invalidates the previous front pass. Reset the workflow and print the front sides again before printing backs.

## Booklet mode

Booklet mode pads the chosen page sequence to a multiple of four and imposes two page positions on each side of a landscape sheet. It supports multiple sheets and can reverse the order of complete back-side sheet pairs without reversing the left/right positions within a sheet. A very short booklet can have an entirely blank reverse side; that blank side is intentionally printed as a blank sheet.

## Important limitations

- Android's system Print Framework performs printer communication. FlipDuplex guides paper handling but does not directly control the printer or confirm physical completion.
- The calibration result is based on the user's observation. The app cannot sense paper orientation or detect whether a print job was cancelled.
- Keep copies at 1 in the Android print dialog and use the same printer, paper size and driver settings for both passes.
- Always test with a short document before printing a large or important file. Epson L3250 compatibility remains subject to physical testing.
