# IDRIS FIND — Consolidated Recovery Product Specification

**Status:** Product decisions confirmed; implementation and external approvals remain outstanding.  
**Project:** IDRIS FIND, by I D LABS  
**Audience:** Product, engineering, adult project supervisor, and qualified privacy/legal reviewers.

This document consolidates the product choices confirmed during the November 2026 design session. It is a specification, not evidence that every feature is deployed.

## 1. Product goal

Build a responsible phone-recovery service with two distinct routes:

1. **Pre-enrolled Android device:** the owner's phone can send location reports after explicit setup, permission grants, and the owner starting the visible recovery service.
2. **Phone never enrolled with IDRIS:** the owner can submit a recovery case as a guest. IDRIS can manage the case and, only if a lawful provider-approved process is later established, submit an authorised referral. Guest case intake alone cannot locate the device.

Do not merge these routes or imply that a case record is a location result.

## 2. Confirmed user experience

### Guest lost-phone report
- A visitor can start a report without having an existing IDRIS account.
- The report collects only the minimum non-sensitive intake details needed for the initial case: phone brand/model, approximate last-known area, and approximate time last seen.
- IMEI, phone number, selected network, and optional ownership evidence may be offered as additional fields only after privacy/legal review and secure handling are designed. They must never be requested in public notes or chat.
- Ownership evidence is optional at initial submission so a person who has lost the receipt can still report the loss.
- Each case receives a unique reference and a separate high-entropy recovery secret or equivalent secure verification method. Store only a verifier/hash server-side; show the recovery secret once and explain that losing it may prevent guest case retrieval.
- A guest can return with the reference plus the recovery secret to check case status. A reference by itself must never reveal private case details.
- Guest-to-account linking may be offered later, but must preserve the original case owner and access controls.

### Location map
- Show a map pin only when a genuine location report has been received from an authorised source.
- Show source, received timestamp, and reported accuracy where available.
- Clearly label the result as **last reported location**, not guaranteed live tracking.
- Refresh when a new authorised report arrives. Prefer an authenticated realtime event/subscription; if the infrastructure cannot provide it, use a clearly disclosed refresh fallback rather than claiming instant updates.
- If no new report arrives, retain the previous point with its original timestamp and a stale/offline label.
- Never convert an IMEI, phone number, IP address, approximate last-seen area, or case status into coordinates.
- A phone that is offline, powered off, out of coverage, has disabled location, or has stopped the companion cannot provide a fresh phone-originated report.

### Location privacy
- Only the verified owner may view the location map for their device/case.
- Recovery reviewers may process case status and ownership evidence only through separately authorised, least-privilege workflows; reviewer access does not automatically grant map access.
- No public map links, guessable case URLs, coordinates in notification previews, or location data in ordinary logs/analytics.
- Every access to location data must be authenticated, owner-scoped, rate-limited, and audited.

### Notifications
- Support both SMS and email notifications, subject to user consent, a configured delivery provider, and verified contact ownership.
- Notify about case submission, meaningful case-status changes, and availability of a new authorised location report.
- SMS/email should not contain precise coordinates or street-level location. They should direct the owner to sign in or use the secure case-retrieval flow.
- Do not claim notifications are active until a provider is configured, delivery is tested, opt-out and abuse controls exist, and privacy/legal review is complete.
- Notifications can report case progress while the missing phone is offline; they cannot create a new location report.

## 3. Network operator pathway

The product may list MTN, Airtel, Glo/Globacom, and 9mobile as **prospective operator routes**. This is not a partnership, API connection, or promise that any operator will provide location data.

Before any carrier referral or location request:
1. A responsible adult and qualified legal/privacy adviser review the proposed process.
2. The project obtains written authorisation and documented technical requirements from the relevant operator and any required authority.
3. The lawful basis, eligible request types, ownership verification, evidence standards, permitted response fields, retention, audit, abuse prevention, and user notice are agreed.
4. A provider-approved sandbox is used with synthetic data.
5. Independent security/privacy checks and adult-led operational readiness review pass.
6. The provider and relevant authority approve production activation.

CARRIER_REFERRAL_ENABLED must remain false until all gates above are satisfied. An IMEI and phone number do not independently reveal GPS coordinates. Operator network location, if ever lawfully available, remains under the operator's control and must not be exposed to arbitrary users.

## 4. Ownership verification policy

- Do not make proof of purchase a prerequisite for opening an initial report.
- Clearly distinguish **report submitted** from **ownership verified**.
- Before an owner can view a sensitive location result or before an external network referral is submitted, apply the verification standard required by the relevant source/provider and applicable law.
- Allow a human-reviewed alternative where a receipt is unavailable, but do not lower verification to the point that a stranger can track another person's phone.
- Never accept passwords, OTPs, SIM PINs, account recovery codes, or credentials as proof of ownership.
- Real case review and evidence handling require an appropriately authorised adult-led operation, not an unsupervised teen project maintainer.

## 5. Android companion rules

- The owner must pair the device before it is lost, grant Android location permissions, and explicitly start the visible recovery service.
- Keep a persistent, clear notification while reporting is active, with a stop action.
- The owner can pause/revoke the device at any time.
- Do not hide the service, bypass Android permission controls, or attempt covert tracking.
- The app sends only the minimum report fields needed: latitude, longitude, accuracy when available, and server receipt time. Do not relabel cached data as fresh.
- Test builds must use the staging Supabase project. Production builds must use production. Never allow a staging test build to send test location reports to production.
- Verify the Android build configuration and backend environment together before distributing a test APK.

## 6. Delivery phases

### Phase 1 — Safe staging foundation
- Separate staging and production Android configuration at build time.
- Verify staging enrollment, visible consent, fresh location report, owner-only retrieval, timestamp/accuracy display, pause, and revoke.
- Build an owner-only map view against staging reports, with synthetic/test data only.
- Add automated tests for cross-account denial and revoked-device denial.

### Phase 2 — Guest case access
- Design and implement anonymous guest case creation without exposing private case data.
- Generate a high-entropy case recovery secret; store only a secure verifier.
- Add rate limits, anti-abuse controls, expiry/retention, secure recovery, and guest-to-account linking rules.
- Test that a case reference alone cannot retrieve a case and that one guest cannot read another guest's case.

### Phase 3 — Notifications
- Select and configure an approved SMS provider and email delivery provider.
- Implement verified contact ownership, consent, templates, rate limits, delivery status, opt-out, and failure handling.
- Keep location coordinates out of messages.

### Phase 4 — External operator discovery
- Adult-led contact with NCC and the four prospective operators.
- Document the official routes and requirements. No network lookup or carrier referral before written approval.
- If invited, implement only against an operator-approved sandbox.

### Phase 5 — Controlled pilot and launch
- Complete legal/privacy review, adult-led operations, incident response, retention/deletion, support, and independent security checks.
- Start with synthetic data, then a small supervised pilot only after every gate is approved.
- Public launch remains closed until launch-readiness approval.

## 7. Acceptance criteria

The system is not ready to claim "phone located" unless:
- A real location report has been received from a permitted, identified source.
- The report is tied to the correct device and verified owner.
- The owner is authenticated and authorised to view it.
- The map shows the report timestamp, source, and accuracy/staleness state.
- A second account cannot retrieve the location.
- A revoked device credential cannot submit new reports or retrieve prior location.
- No UI or notification suggests that an offline device has produced a new location.

The unregistered-phone workflow is not a location feature until a real, lawful, provider-approved source returns a location result. A successful case submission or carrier referral is not itself proof that a phone has been located.


## 9. Guest intake implementation status (staging only)

A staging-only guest workflow has been added for synthetic testing:
- Required fields: test owner label, contact email, contact phone, phone brand/model, network operator, approximate last-known area, and approximate last-seen date/time.
- IMEI is optional and format-checked only; it is not a location source.
- The staging endpoint accepts only the reserved `@example.invalid` email domain and an all-zero dummy phone number. Never enter real personal information in staging.
- A case receives an `IDF-G-` reference and a separate 256-bit recovery secret. Only a SHA-256 verifier is stored for the recovery secret. The secret is returned once and is not emailed.
- Guest status lookup requires both the case reference and recovery secret. A reference alone returns no case details.
- Staging limits each email hash to three cases per rolling 24-hour period using an atomic database function.
- Guest records are held in a backend-only table with RLS enabled and direct client access revoked. The Edge Function returns only limited case-status fields.
- No real email/SMS is sent; no ownership verification, live location lookup, or carrier referral is performed by guest intake.
- Production guest intake remains disabled until adult-led legal/privacy review, verified-contact workflow, stronger abuse controls, data-retention/deletion rules, and operational readiness are approved.

This is a staging implementation, not a public phone-recovery service. The form must be tested only with synthetic data.

## 10. Current non-goals

- IMEI-only GPS tracking.
- Public lookup of a person's phone number or location.
- Silent/hidden tracking or bypassing device permissions.
- Unauthorised access to MTN, Airtel, Glo, 9mobile, NCC, police, or other private systems.
- Guaranteed recovery, continuous live tracking, or guaranteed operator response.
- Showing a guessed pin based on the user's last-seen area.
