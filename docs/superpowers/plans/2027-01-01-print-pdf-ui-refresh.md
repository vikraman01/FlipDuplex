# Print and PDF Tools UI Refresh Plan

> Implementation checklist for the minimal Material 3 refresh. Keep this change presentation-only.

**Goal:** Restyle the Print and PDF tools tabs while preserving all existing behavior.

**Architecture:** Keep the existing FlipDuplexScreen state and callbacks. Reorganize composable sections inside the existing selectedTool branches. Add small presentation-only helper composables where useful; do not move print or PDF business logic.

**Files:** Primarily app/src/main/java/com/vikraman/flipduplex/MainActivity.kt. No dependency changes expected.

### Task 1: Baseline and guard the UI scope
- Confirm current branch SHA and latest Actions status.
- Inspect the FlipDuplexScreen function and its call site.
- Capture callback/control pairs for Print and PDF tools before moving blocks.
- Avoid changing page parsing, PDF operations, or print adapter invocation.

### Task 2: Refresh the Print tab
- Add a tab-specific heading and concise document summary.
- Split PDF and photo selection into separate cards.
- Keep paper size, orientation, photos-per-sheet, margin, and photo-print action inside the photo card.
- Present single-sided printing as a distinct card with useful disabled/empty state.
- Keep activity/history information concise and visible in an appropriate location.
- Verify original callbacks remain wired.

### Task 3: Refresh the PDF tools tab
- Add selected-document summary and useful no-document guidance.
- Group preview/reorder actions in a Page preview card.
- Group rotate/remove controls in an Edit pages card.
- Group page range, pages-per-sheet, booklet, grayscale, and booklet preview into logical cards without changing values or callback logic.
- Group original-quality export, extracted/reordered export, and merge actions into a PDF output card.
- Ensure PDF tools is a sibling of (not nested inside) Print content.
- Preserve long-document support and the first-20-page preview limitation.

### Task 4: Verification
- Inspect the final diff for accidental behavior changes.
- Run gradle assembleDebug.
- Run gradle testDebugUnitTest.
- Check GitHub Actions for both successful steps and APK upload.
- Verify Print and PDF tools render independently and all previous actions remain available.