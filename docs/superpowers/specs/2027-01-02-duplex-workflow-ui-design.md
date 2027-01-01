# Duplex Workflow UI Refresh — Design

## User goal
Make the manual duplex workflow easier to understand and safer to follow while matching the minimal Material 3 Print and PDF screens.

## Current behavior
The four-stage workflow is implemented in `DuplexWorkflowScreen` in `MainActivity.kt`: Options, Fronts, Turn paper, and Backs. It already handles page ranges, copies (1–20), booklet mode, N-up, grayscale, front-job completion/confirmation, paper reload confirmation, back order, and warnings for changed/failed front passes.

## Chosen approach
Keep the existing four-stage state machine and callbacks. Restyle the screen as a guided task flow with a compact progress header, one prominent task card per stage, a clear physical-action checklist for paper handling, and a compact print summary. Reuse the existing Compose/Material 3 components and the app's current theme. This avoids introducing navigation/state migration risk.

## Visual and interaction design
- Options: show selected PDF/page count, page-range presets/input, copy stepper, and a collapsed-by-default settings card for N-up/booklet/grayscale. Keep the single-sided alternative visible.
- Fronts: show a prominent FRONT PASS label, short instructions, front page sequence, copy count, and a clearly separated print action.
- Turn paper: use a numbered three-step checklist with the existing printer feed/output guidance; require both explicit confirmations (front pass finished and paper reloaded) before continuing.
- Backs: show BACK PASS, back page sequence, back order and rotation summary; retain the existing warning/override dialog for changed or cancelled/failed front jobs.
- Completion: show a concise summary and a clear reset/new job action.
- Use accessible text labels and full-width primary actions; avoid horizontal overflow on narrow phones.

## Behavior invariants
- Do not weaken the front-pass completion checks, physical reload confirmation, or warnings/override flow.
- Do not change page selection, copies (1–20), booklet imposition, N-up ordering, grayscale, back-side order or rotation algorithms.
- Preserve single-sided printing as a separate action.
- Keep Android print dialog copies at 1 guidance because FlipDuplex manages the repeated sequences.
- Do not add permissions, dependencies, network calls or server requirements.

## Acceptance criteria
- Each workflow stage has a distinct visual hierarchy and clear next action.
- All existing settings and safeguards remain available.
- The paper-reload step makes the physical action and both confirmations obvious.
- Existing DuplexPlan unit tests pass; Android debug build and unit tests pass.
- Change is confined to the duplex workflow UI unless a small presentation helper is necessary.