# IDRIS FIND — Exploratory Telecom Cooperation Concept Note

**Project:** IDRIS FIND, part of IDRIS AI STUDIO  
**Project identity:** I D LABS  
**Document status:** Discussion draft only — not a contract, regulatory filing, partnership announcement or request for unauthorised network access.  
**Prepared:** 29 November 2026

## 1. Purpose

IDRIS FIND is a prototype intended to help a phone owner organise a missing-device report, understand safe next steps and follow a transparent case record. The project would like to learn whether Nigerian mobile network operators and the Nigerian Communications Commission (NCC) have an approved, lawful process for referring verified lost/stolen-device cases.

The proposal is **not** to give the public an IMEI search box that returns someone's location. IDRIS does not currently have access to operator location systems, and it must not attempt to obtain that access without formal authorisation.

## 2. What exists today

The current prototype has two separate workflows:

1. **Registered-device reports.** An Android companion can report a location only after the phone was paired beforehand, the owner granted the required permissions, and the device has power, connectivity and an active companion service. These are last-known reports, not guaranteed continuous or live tracking.
2. **Unregistered-phone case intake.** A signed-in account can submit the phone brand, model, approximate last-seen area and time. IDRIS creates a private case reference and displays review progress. This workflow does not locate the phone.

The backend keeps recovery cases and review events restricted to the server-side service. A separate reviewer role is required for case review. No operator integration or carrier referral is connected; carrier referral is disabled in the production function.

## 3. Proposed discussion

IDRIS would welcome an introductory discussion about whether an operator-approved referral process could be designed for a future pilot.

Possible high-level flow, subject to the operator's rules and legal advice:

1. The phone owner reports the loss through the appropriate official channels and receives guidance on protecting the SIM and accounts.
2. The owner submits a minimal case to IDRIS. Any future sensitive evidence collection would be designed only after a privacy and security review.
3. An authorised adult reviewer checks whether the case meets the operator's documented evidence and referral requirements.
4. Only if the operator confirms a lawful and approved route would IDRIS transmit a referral through that route.
5. The operator decides what assistance, if any, can be provided and what information may lawfully be returned.
6. IDRIS records only the permitted status/result, the source, timestamp and case audit history.

The operator and relevant authorities retain control of any network-side action. IDRIS would not expose network location data to arbitrary users.

## 4. Questions for a prospective operator or the NCC

- What is the official process for a customer reporting a missing or stolen handset?
- What documents and ownership checks are required before a handset can be blocked or a case escalated?
- Which NCC or operator route applies to device blocking across networks?
- Is any network-assisted location support legally available in particular circumstances, and what authority or police involvement is required?
- Does the operator have a documented partner, API or secure case-referral process for this type of use?
- What organisation, registration, security assessment, insurance, personnel and service-level requirements must a prospective partner meet?
- What information may be collected, transmitted, retained and returned, and for how long?
- What audit, abuse-prevention, dispute, correction, deletion and incident-reporting requirements apply?
- Is a non-production sandbox available for an approved technical evaluation?

## 5. Privacy, security and safeguarding principles

- **Purpose limitation:** use information only for a verified missing-device case and the specific purpose approved by the relevant parties.
- **Data minimisation:** collect no more than the approved process requires. The current form intentionally does not collect IMEIs, phone numbers, passwords, one-time codes or identity documents.
- **Ownership verification:** signing into an IDRIS account is not proof of ownership of a missing phone.
- **No self-approval:** a case owner cannot approve their own case.
- **Least privilege:** reviewers must be vetted and explicitly authorised; internal notes and evidence must not be exposed to ordinary users.
- **Transparency:** display whether a case is merely submitted, under review, verified or referred. Never describe a status as a location.
- **Safety:** do not encourage users to confront or personally retrieve a device from a suspected thief. Direct them to police and official provider channels.
- **Data protection:** obtain qualified advice on the Nigeria Data Protection Act, 2023, including lawful basis, privacy notices, data-subject rights, security, children, controller/processor responsibilities and whether a Data Protection Impact Assessment or registration obligations apply.
- **Security by design:** use provider-approved secure transfer, access logs, retention controls, incident handling and independent testing before a pilot.

## 6. Suggested stages

**Stage 1 — Discovery:** an adult representative and qualified adviser review the concept; NCC/operator representatives explain the official process and eligibility requirements.

**Stage 2 — Requirements:** parties agree on lawful scope, evidence standards, user notices, security controls, roles, retention and referral responsibilities.

**Stage 3 — Sandbox:** if invited and approved, build a limited integration using synthetic data and provider test credentials only.

**Stage 4 — Controlled pilot:** launch only after written approvals, legal/privacy review, security testing, support readiness and an agreed pilot plan.

**Stage 5 — Evaluation:** assess case quality, false-report handling, response times, privacy compliance, abuse attempts and user safety before deciding whether to expand.

## 7. What IDRIS is not claiming

IDRIS FIND is not currently:
- connected to MTN, Airtel, Globacom, 9mobile, NCC or police systems;
- authorised to request subscriber or network-location information;
- able to convert an IMEI into GPS coordinates;
- able to locate an unregistered phone by itself;
- a substitute for reporting a theft to the police or contacting the phone's network operator;
- a guaranteed recovery service.

Any future connection would depend on the relevant provider's approval, legal authority, documented process and successful technical/security review.

## 8. Official background references

- [NCC: A Nigerian Mobile User's Guide to Battling a Lost or Stolen Smartphone](https://consumer.ncc.gov.ng/articles/90-a-nigerian-mobile-users-guide-to-battling-a-lost-or-stolen-smartphone)
- [NCC: Device Checker and Type Approval FAQ](https://www.ncc.gov.ng/frequently-asked-questions/ncc-device-checker-and-type-approval?page=0)
- [MTN Nigeria: What to Do If Your SIM Card Is Lost or Stolen](https://www.mtn.ng/what-to-do-if-your-sim-card-is-lost-or-stolen/)
- [Nigeria Data Protection Act, 2023 — NDPC](https://ndpc.gov.ng/wp-content/uploads/2024/03/Nigeria_Data_Protection_Act_2023.pdf)
- [NDPC: Guidance Notice on Registration of Data Controllers and Data Processors of Major Importance](https://ndpc.gov.ng/wp-content/uploads/2026/01/NDP-ACT-GAID-2025-MARCH-20-1.pdf)

## 9. Review and representation

This concept note should be reviewed by a parent/guardian or responsible adult and a qualified legal/privacy adviser before any external approach. Any formal communication, contractual discussion, handling of real third-party cases or exchange of personal data must be managed by an appropriately authorised adult or registered organisation representative. No real customer records, IMEIs, phone numbers, identity documents or precise locations should be included in a public copy of this note.
