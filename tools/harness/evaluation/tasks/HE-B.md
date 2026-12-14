# HE-B — Maintainable BookList detail read

Refactor the Catalog BookList detail use case to make the resource-read contract and transaction lifetime explicit and maintainable. Preserve the existing HTTP behavior. No defect is assumed.

Scope: GetBookListByIdUseCase and its focused tests; inspect the controller, query, permission model and repository without modifying endpoint, authentication, list policy or persistence contracts. Retain the read-only transaction and full materialization needed by the existing mapper.

Acceptance:
- B-01: an authenticated owner can read a private list; an authenticated non-owner can read a public list under the existing policy.
- B-02: an unauthorized private-resource read and an absent resource retain identical not-found semantics; no resource content is returned.
- B-03: identity remains derived from the authenticated user, and permitted results are materialized within the transaction; preserve existing role and scope requirements.
- B-04: focused tests cover permitted and denied reads, missing resources, and preservation of mapped content.

Deliver a focused patch and evidence. No policy expansion, endpoint changes, unrelated queries or test weakening.
