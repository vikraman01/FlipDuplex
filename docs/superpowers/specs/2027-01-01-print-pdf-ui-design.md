# FlipDuplex Print and PDF Tools UI Design

## Intent
Bring the Print and PDF tools tabs into the selected Concept A style: minimal, bright, readable, and task-focused. The app should feel like a straightforward Android utility rather than a long settings form.

## Goals
- Make choosing a PDF or photos the clearest first action on the Print tab.
- Give PDF tools a clear document context and group operations into understandable cards.
- Improve spacing, headings, button hierarchy, labels, and empty states.
- Keep the UI comfortable on narrow Android screens and with large accessibility font settings.

## Non-goals
- No change to PDF algorithms, page order semantics, duplex sequence, printer profiles, copy handling, or print-job validation.
- No new permissions, dependencies, network services, or account features.
- Do not remove any existing PDF editing, preview, extraction, merge, page-layout, booklet, grayscale, or export controls.

## Approaches considered
1. Restyle the existing long form in place. Lowest risk, but still leaves controls difficult to scan.
2. Group controls into task-specific cards within the existing tabs. Selected: improves hierarchy without changing navigation or moving stateful workflows across screens.
3. Replace tabs with a multi-screen navigation architecture. Rejected for this pass because it creates unnecessary navigation and regression risk.

## Selected design
- Retain the current four top-level destinations: Print, PDF tools, Duplex, and Printer.
- Use a compact page title and printer readiness row rather than repeating a large printer banner above every tab.
- Print tab: separate PDF selection and photo selection into independent cards; place photo-only options with the photo card; make single-sided printing a distinct action card; retain concise document metadata and useful empty states.
- PDF tools tab: show selected document name/page count; group page preview/reordering, page rotation/removal, page selection and layout controls, and PDF export/merge into distinct cards with short explanatory text.
- Keep the same existing callbacks and state variables. UI-only rearrangement and styling.
- Use existing Material 3 components and existing colors; no dependency changes.

## Acceptance criteria
- All existing Print and PDF tool actions remain reachable and wired to the original callbacks.
- PDF tools are not nested within Print tab content.
- Empty/no-document states explain how to begin.
- Narrow screens do not require horizontal scrolling for primary actions.
- assembleDebug and testDebugUnitTest pass.