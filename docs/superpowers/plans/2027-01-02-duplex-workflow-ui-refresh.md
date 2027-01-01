# Duplex Workflow UI Refresh — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Restyle the manual duplex workflow into a clear, minimal guided flow without changing print behavior.

**Architecture:** Keep the existing `DuplexWorkflowScreen` state machine and callback contract. Reorganize its Compose UI into focused stage cards and reusable visual helpers; preserve all page planning and print job logic in existing functions.

**Tech Stack:** Kotlin, Jetpack Compose, Material 3, JUnit.

**Spec:** `docs/superpowers/specs/2027-01-02-duplex-workflow-ui-design.md`

## Global Constraints
- Preserve existing `DuplexWorkflowScreen` callback signatures and workflow step numbering (0–4).
- Preserve manual-duplex validation, job completion checks, paper reload confirmation, warning override, and restart-fronts behavior.
- Preserve copy range 1–20 and Android print-dialog Copies=1 guidance.
- No new dependency, permission, network service, or backend.
- Keep single-sided print action available.

## Review Focus
- Front job cancelled/failed: warning and override remain visible; never silently enable backs.
- Front job settings changed: explicit warning remains before printing backs.
- Odd-only/even-only page selection: manual duplex remains unavailable and single-sided alternative remains available.
- Booklet and N-up: page sequence previews retain existing order and blank-page behavior.
- Large copy counts and long page ranges: summary text remains readable and controls fit narrow screens.

---

### Task 1: Baseline and stage UI inventory

**Files:**
- Modify: `app/src/main/java/com/vikraman/flipduplex/MainActivity.kt`
- Test: existing `app/src/test/java/com/vikraman/flipduplex/duplex/DuplexPlanTest.kt` (regression suite)

- [ ] Read the full `DuplexWorkflowScreen` and adjacent helper composables.
- [ ] Capture current control-to-callback mapping and confirm no UI state is moved across lifecycle boundaries.
- [ ] Create a feature branch and verify its base is current `main`.

### Task 2: Restyle the Options stage

**Files:**
- Modify: `app/src/main/java/com/vikraman/flipduplex/MainActivity.kt`

- [ ] Keep page range and All/Choose controls, but present them in a compact page-selection card.
- [ ] Keep copy stepper and 1–20 limit; explain Android print-dialog Copies=1.
- [ ] Move N-up/booklet/grayscale controls into a clear settings card without changing callbacks.
- [ ] Keep the single-sided alternative visible.
- [ ] Verify each existing callback remains wired.

### Task 3: Restyle Fronts and Turn paper stages

**Files:**
- Modify: `app/src/main/java/com/vikraman/flipduplex/MainActivity.kt`

- [ ] Give the front pass a clear stage label, page sequence and print instruction card.
- [ ] Present paper handling as three numbered actions and keep output/feed guidance.
- [ ] Keep both front-finished and paper-reloaded confirmations mandatory.
- [ ] Preserve warning for unavailable, invalidated or changed front pass.

### Task 4: Restyle Backs and completion

**Files:**
- Modify: `app/src/main/java/com/vikraman/flipduplex/MainActivity.kt`

- [ ] Show back pass sequence, order and rotation in a summary card.
- [ ] Preserve existing warning dialog and Restart fronts / Review / Continue actions.
- [ ] Present completion summary and new-job action clearly.

### Task 5: Verification and review

- [ ] Run `gradle testDebugUnitTest` and confirm existing DuplexPlan tests pass.
- [ ] Run `gradle assembleDebug`.
- [ ] Audit all callbacks and warning/confirmation paths against the spec.
- [ ] Inspect diff for accidental behavior changes and check latest GitHub Actions run.
- [ ] Request review before merge; merge only after CI passes.