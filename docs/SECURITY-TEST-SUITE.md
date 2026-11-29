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

## Security advisor triage — 2026-11-29

The latest Supabase security advisor reports five authenticated-executable SECURITY DEFINER functions in the separate ChatDun module and one Auth configuration warning. These were reviewed by source inspection; they are not IDRIS FIND case-handling functions.

### ChatDun RPC review (static inspection only)

The five public RPCs are intended signed-in user actions, so authenticated execution is part of their current app contract. Each function obtains the actor from `auth.uid()`; none accepts an actor/user ID as the caller identity.

- `chatdun_add_group_member`: checks that the caller is a group admin, confirms the group and target profile exist, rejects duplicate membership and either-direction blocks, then creates an invitation.
- `chatdun_create_group`: requires a signed-in actor, validates the title and member count, filters the actor from the requested member list, checks selected profiles and block relationships, then creates the group with the caller as owner and invitations for others.
- `chatdun_request_account_deletion`: writes or refreshes a deletion request only for the caller's own `auth.uid()`.
- `chatdun_respond_group_invite`: locks a pending invitation addressed to the caller, checks block relationships before acceptance, and updates only that invitation.
- `chatdun_set_group_admin`: checks the caller is a group admin, confirms the target is a member, and prevents changing the owner role.

All five functions pin `search_path` to `pg_catalog` and use schema-qualified application table/function references. The private group-admin helper also derives the actor from `auth.uid()` and checks owner/admin membership.

**Triage decision:** do not blindly revoke authenticated execution or switch these functions to SECURITY INVOKER; that could break the intended RPC flows or remove their required table privileges. Keep the advisor warning visible as a reviewed design exception for now. Before calling this fully cleared, verify the private schema is not exposed through the Data API, review the ChatDun client call sites and table grants/RLS, and run staging tests proving non-members/non-admins cannot perform the protected actions. This source review is not a substitute for those runtime tests.

### Auth configuration warning

- Supabase Auth leaked-password protection remains disabled. It is a project-level Auth setting, not a code change. Enable it through the Auth security settings after the project owner reviews the effect on sign-up/password changes. Do not claim this warning is fixed until the setting is enabled and rechecked.

### Remaining release gates

- IDRIS FIND's complete staging integration and concurrency suite is still pending.
- The three RLS-enabled/no-policy notices on backend-only IDRIS FIND tables remain intentional only while direct client access is not granted and all access continues through the trusted Edge Function. Recheck grants and access paths if the architecture changes.
- The ChatDun advisor warnings remain documented exceptions pending the additional checks above.

## Staging runner implementation — 2026-11-29

- Added `tests/staging-phone-finder.mjs`, a dependency-free Node.js 18+ runner for anonymous/invalid authentication, private case listing, three-case rate limiting, and six-way concurrent submission checks.
- Added `tests/README-STAGING.md` with environment setup, explicit disposable-staging confirmation, production-ref guard, expected outcomes and cleanup instructions.
- The runner requires a separate staging project, two fictional Auth accounts and local environment variables. It refuses the known production project ref and does not accept credentials as command-line arguments.
- **Not executed:** only the production Supabase project is currently connected. No staging project or fictional test accounts are available in the connected project list. The runner is committed but has not passed runtime tests.
## Edge Function browser preflight correction — 2026-11-29

- Deployed `phone-finder` Edge Function version 11.
- Added `apikey` and `x-client-info` to `Access-Control-Allow-Headers` alongside `Authorization` and `Content-Type`, so browser preflight can authorize the headers used by the Supabase client.
- Verified the active function reports version 11 and the deployed source contains the updated CORS header.
- This is a deployment verification, not a full browser end-to-end test. Confirm actual browser calls from the published Studio origin as part of staging acceptance.
- The staging runner now includes a browser CORS preflight check for the Studio origin and the `authorization`, `apikey`, `content-type`, and `x-client-info` request headers. This check is written but remains unexecuted until a disposable staging project is available.


## Phone-friendly staging test page — 2026-11-29

- Added `tests/staging-phone-finder.html` for running the authentication, owner-isolation, three-case rate-limit and concurrent-submission checks from a single phone browser.
- It signs into the staging Auth endpoint using two disposable test accounts, keeps tokens in page memory only, and does not use a service-role key.
- The page is committed and source-verified. **Not yet executed:** browser runtime checks still require the account owner/guardian to enter the two test-account credentials locally and start the run.
- The page creates up to six dummy staging cases. It does not create live carrier requests or real phone-location records. Cleanup remains a separate staging maintenance step.


## Device access and revocation test page — 2026-11-29

- Added `tests/staging-device-access.html`, a phone-friendly browser test for owner-only device access, enrollment, invalid device credentials, and revocation.
- A single fictional staging device was created for the first of the two disposable test accounts. No real device identifiers or personal location data were used.
- The browser test does not request GPS or send location reports. It tests that another account cannot read/enroll the device, that an unknown device credential cannot pause it, and that a revoked credential is rejected.
- **Not executed yet:** the test page is committed; the owner/guardian must run it with the two disposable staging accounts. The final revoke step intentionally leaves the dummy device revoked.


## Guest case review additions — 2026-11-29

| ID | Scenario | Test identity | Expected result |
|---|---|---|---|
| GUEST-REVIEW-01 | Anonymous caller requests the guest reviewer queue | Anonymous | HTTP 401; no case data returned |
| GUEST-REVIEW-02 | Signed-in account without trusted reviewer app metadata requests the queue | Ordinary staging account | HTTP 403 |
| GUEST-REVIEW-03 | Authorised adult staging reviewer requests the queue | Reviewer account | Limited test fields only; no contact details, IMEI, recovery secret or map |
| GUEST-REVIEW-04 | Reviewer attempts to verify or reject without evidence category and explicit confirmation | Reviewer account | HTTP 400/409; case state and audit trail unchanged |
| GUEST-REVIEW-05 | Reviewer starts a synthetic guest case review | Reviewer account | HTTP 200; status becomes under_review and audit event is inserted atomically |
| GUEST-REVIEW-06 | Reviewer records a synthetic ownership decision with category and confirmation | Reviewer account | Status and ownership state update; audit event created in same database transaction |
| GUEST-REVIEW-07 | Guest checks status using both reference and recovery secret | Guest test | Safe status history returned; no private contact fields, actor ID, evidence files or secret returned |
| GUEST-REVIEW-08 | Guest attempts status lookup using reference only or wrong secret | Guest test | HTTP 400/404; no case details returned |

### Guest review implementation and database verification — 2026-11-29

- Added a separate staging guest-review route guarded by a valid Supabase Auth session and trusted `app_metadata.phone_recovery_reviewer === true`.
- Guest review queue results intentionally omit owner name, email, phone number, IMEI, recovery secret and coordinates.
- Added `phone_recovery_guest_case_events` with RLS enabled, no client policies and no direct privileges for `anon` or `authenticated`.
- Added `apply_phone_recovery_guest_review`, executable only by `service_role`. It locks the case, enforces allowed state transitions, requires an evidence category plus an explicit reviewer check for ownership decisions, updates the case and inserts the audit event in one transaction.
- Public status lookup now returns only the fixed, non-sensitive reviewer messages and status history. It still requires both the case reference and recovery secret.
- **Database rollback test passed:** a synthetic row progressed through `submitted → under_review → ownership_verified`; two audit events were confirmed. A second rollback-only check confirms missing evidence is rejected without changing the case or adding an event. Test row was rolled back and not retained.
- **Privileges check passed:** RLS is enabled on both guest tables; `anon` and `authenticated` have no SELECT privileges on either; neither role can execute the review RPC; `service_role` can execute it.
- **Not yet runtime verified:** the browser reviewer login/list/actions have not been run using a separately authorised adult staging account. That account must be created and assigned trusted app metadata by an adult project administrator before browser testing.
- The Supabase advisor's RLS-enabled/no-policy INFO notices on backend-only tables are intentional in this design; direct client access is deliberately revoked. Auth leaked-password protection remains a separate project-level warning and is not claimed as resolved.


## Reviewer-role assignment hardening — 2026-11-29

- Removed the `appoint_adult_reviewer` action from both production and staging `phone-finder` Edge Functions.
- Removed the fixed reviewer email and self-service appointment control from `studio/founder.html`.
- Production `phone-finder` is now version 12; staging `phone-finder` is now version 7.
- Reviewer access must be assigned by a parent/guardian or authorised adult project administrator through a trusted administrator-controlled Auth app-metadata process, after the adult explicitly accepts the role.
- The public Founder Console is not a role-administration surface. Founder access alone cannot appoint a reviewer.
- The staging database currently has zero accounts with the guest reviewer flag. Browser reviewer end-to-end acceptance remains pending adult-led setup; no account has been appointed.
