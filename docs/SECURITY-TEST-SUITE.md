# IDRIS FIND Security Test Suite v1.0

**Purpose:** verify that private recovery cases, device credentials, location reports and reviewer actions stay restricted.

**Safety boundary:** run live API tests only in a dedicated Supabase staging project with fictional accounts and dummy devices. Do not use a real lost phone, real location, real IMEI, personal documents, or production customer records. Never paste access tokens or service-role keys into GitHub, browser code, chat, or test reports.

## Current implementation baseline

The `phone-finder` Edge Function manually validates user bearer tokens with Supabase Auth. Device reports and pause requests use a separate random device credential whose SHA-256 hash is stored server-side. Case listing is owner-filtered. Reviewer routes require trusted `app_metadata.phone_recovery_reviewer`; founder overview requires trusted `app_metadata.idris_founder_console`. Carrier referral is hard-disabled.

## Test matrix

| ID | Scenario | Test identity | Expected result |
|---|---|---|---|
| AUTH-01 | Call a signed-in action without an Authorization header | Anonymous | HTTP 401; no data returned |
| AUTH-02 | Call with an invalid/expired user token | Account A | HTTP 401 |
| CASE-01 | Account A creates a fictional case | Account A | HTTP 201; private case reference returned |
| CASE-02 | Account A lists cases | Account A | Only A-owned cases appear |
| CASE-03 | Account B lists cases after A creates one | Account B | A's case is absent |
| CASE-04 | Account B attempts to retrieve A's device location using A's device ID | Account B | HTTP 404; no location returned |
| CASE-05 | Submit malformed or future last-seen timestamp | Account A | HTTP 400; no case created |
| CASE-06 | Submit more than three cases within 24 hours, including simultaneous requests | Account A | First three requests succeed; later requests receive HTTP 429; never more than three rows are created |
| REVIEW-01 | Ordinary account calls `review_list_cases` | Account A, no reviewer role | HTTP 403 |
| REVIEW-02 | Ordinary account calls `review_case` | Account A, no reviewer role | HTTP 403 |
| REVIEW-03 | Reviewer attempts ownership verification without approved evidence confirmation | Reviewer test account | HTTP 400; no decision applied |
| REVIEW-04 | Reviewer attempts `mark_referral_ready` while referral is disabled | Reviewer test account | HTTP 409; no referral created |
| FOUNDER-01 | Ordinary account requests founder overview | Account A, no founder role | HTTP 403 |
| FOUNDER-02 | Founder overview response inspected for case references, owner IDs, locations or emails | Founder test account | Aggregate counts only; no case-level/private fields |
| DEVICE-01 | Enrol a fictional test device owned by Account A | Account A | One-time random credential returned |
| DEVICE-02 | Send a valid dummy location report with the test credential | Test device | HTTP 200; location belongs to the enrolled device owner |
| DEVICE-03 | Send an invalid/unknown device credential | Test device | HTTP 401 |
| DEVICE-04 | Revoke the test device, then attempt another report using its old credential | Test device | HTTP 401; no new location stored |
| DEVICE-05 | Account B attempts to enrol or read Account A's device | Account B | HTTP 404; no credential issued and no private location returned |
| INPUT-01 | Send out-of-range latitude/longitude or invalid accuracy | Test device | HTTP 400; no location stored |
| CORS-01 | Send a browser request from an unapproved Origin | Test client | HTTP 403; browser origin is not allowed |
| CARRIER-01 | Attempt a carrier referral action while the feature flag is false | Reviewer test account | HTTP 409; no carrier request or referral is sent |

## Execution rules

1. Use two separate fictional user accounts (A and B), one separate reviewer test account, and one founder test account in staging only.
2. Create a fictional device record in staging. Use a reserved test label such as `TEST-DEVICE-001`; do not copy a real device identifier.
3. Keep all credentials in the local test runner's environment variables. Do not commit a `.env` file.
4. Run the tests against the staging Edge Function URL only.
5. For every test, record the HTTP status, whether private data was returned, and whether the database changed as expected.
6. Clean up all dummy cases, test devices, credentials and location rows after the run.
7. Repeat the suite after any change to authentication, RLS, device credential handling, case intake, reviewer permissions or founder access.

## Important review notes from source inspection

- **Rate-limit concurrency fix deployed:** case intake now calls `create_phone_recovery_case_limited`, which takes a transaction-scoped advisory lock per account, counts the previous 24 hours, and inserts within the same database transaction. The function uses a fixed empty search path and is executable only by `service_role`; `anon` and `authenticated` cannot call it. The migration source is recorded at `supabase/migrations/20261129000000_atomic_phone_recovery_case_limit.sql`.
- **Live integration coverage:** the deployed function and its grants were inspected successfully. An attempted rollback-only database test using a random UUID was blocked by the required owner foreign key (a real Auth-backed user is needed). No test case was created. The full concurrency test still requires a dedicated staging project and fictional Auth accounts; the matrix is a test specification, not evidence that the live endpoint has passed.
- **Carrier boundary:** keep `CARRIER_REFERRAL_ENABLED = false` until a written operator agreement, legal/privacy review, and an approved tested integration exist.
- **Other app modules:** do not change ChatDun SECURITY DEFINER functions as part of this suite; they require a separate review of their own authorization rules.

## Release gate

Do not describe IDRIS FIND as security-tested until the staging suite has been executed and results recorded. A passing suite does not establish carrier access, locate an unregistered phone, or guarantee phone recovery.
