# SDD ledger — plan: docs/superpowers/plans/2027-01-01-print-pdf-ui-refresh.md

Base commit: f49c1f08e4d775a7d74b64487efafd224ccd22b5
Workspace branch: ui/print-pdf-minimal-refresh

Ruling: Implement on an isolated GitHub branch because the available repository tools operate remotely; do not commit product changes to main — preserves main while keeping the user's requested implementation accessible.

Task 1: complete — inspected MainActivity screen structure, callbacks, current Gradle configuration, and latest home-screen CI run. No Compose UI test dependency exists; scope is presentation-only, so verification is build + unit tests + source callback audit.
Task 2: complete — split PDF and photo printing into focused cards; retained photo layout and single-sided actions.
Task 3: complete — grouped preview, page editing, layout, selection, export and merge; added selected-document summary and empty states.
Task 4: in progress — callback audit completed. First CI exposed a missing function-closing brace; root cause traced and corrected in commit 6511a985. Re-running CI for the corrected head.