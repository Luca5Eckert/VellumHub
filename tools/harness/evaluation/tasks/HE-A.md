# HE-A — Maintainable partial Book update

Refactor the existing Catalog update flow to make the partial-update decisions, validation and change detection easier to reason about without altering its external contract. This is a maintainability task, not a claimed defect.

Scope: UpdateBookHandler, UpdateBookCommand and focused tests. Read the current domain Book and repository/event contracts as dependencies; do not change HTTP DTOs, public endpoints, schema, metrics contract or event contract. Keep changes confined to the Catalog update path.

Acceptance:
- A-01: provided values update the book; absent/blank text and non-positive numeric values preserve current values per the existing command/domain contract; absent genres preserve the current collection.
- A-02: invalid genre, conflicting effective title/author/ISBN and missing book preserve existing error semantics and produce no recorded change.
- A-03: a changed canonical snapshot is saved and recorded as UPDATED, in that order; identical state neither saves nor emits a revision.
- A-04: handler remains an application boundary with no dependency on presentation.
- A-05: focused tests demonstrate preserved behavior, including unchanged fields and no-op requests.

Deliver a focused patch, relevant tests and actual test evidence; do not broaden the refactor or relax existing checks.
