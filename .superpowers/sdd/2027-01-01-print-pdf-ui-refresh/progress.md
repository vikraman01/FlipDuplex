# SDD ledger — plan: docs/superpowers/plans/2027-01-01-print-pdf-ui-refresh.md

Base commit: f49c1f08e4d775a7d74b64487efafd224ccd22b5
Workspace branch: ui/print-pdf-minimal-refresh

Ruling: Implement on an isolated GitHub branch because the available repository tools operate remotely; do not commit product changes to main — preserves main while keeping the user's requested implementation accessible.

Task 1: complete — inspected MainActivity screen structure, callbacks, current Gradle configuration, and latest home-screen CI run. No Compose UI test dependency exists; scope is presentation-only, so verification is build + unit tests + source callback audit.
Task 2: in progress — restyle Print tab.
Task 3: pending — restyle PDF tools tab.
Task 4: pending — CI and callback audit.