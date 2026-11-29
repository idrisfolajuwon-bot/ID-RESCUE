# IDRIS AI STUDIO — Product Roadmap

**Last reviewed:** 29 November 2026  
**Project:** IDRIS AI STUDIO / IDRIS FIND  
**Publisher identity used by the project:** I D LABS  
**Status:** Working prototype; consolidated recovery requirements confirmed; not a carrier-connected recovery service.

> This roadmap separates features already present from work that still needs testing, an adult-led review, or external approval. A planned item is not a live feature.

## 1. Current foundation

### IDRIS AI STUDIO
- Existing public web workspace with AI chat and creative/research tools.
- Sign-in and account session handling.
- Public project overview and documentation.

### IDRIS FIND — already implemented
- Android companion app for a phone that was paired in advance.
- Consent-based location reporting after permissions are granted; reporting also depends on power, network access and the companion service remaining active.
- Device list, last-report timestamp, stale-report indication and last-known-location map link.
- Private unregistered-phone case intake using phone brand, model, approximate last-seen area and time.
- Case reference, owner-only case list and recorded progress timeline.
- Restricted review endpoints and server-side review transitions.
- Owner self-review is blocked. Review-event data is restricted.
- Carrier referral is hard-disabled in the server function until written authorisation, legal review and a tested integration exist.

## 2. Important capability boundaries

These are **not** live features today:
- Finding an unregistered phone's GPS location.
- Turning an IMEI into GPS coordinates.
- Querying an operator's private network systems.
- Sending location requests to MTN, Airtel, Glo or 9mobile.
- Automatically blocking a device across Nigerian networks.
- Accepting identity documents or sensitive evidence uploads in the current case form.

An IMEI identifies a device; it does not itself contain GPS coordinates. IDRIS must never show a guessed location or imply that an operator has been contacted when no authorised request was made.

## 3. Work plan

### Phase A — Finish product acceptance testing
- [ ] Verify a new case can be submitted while the owner is signed in.
- [ ] Confirm the created case appears in the same owner's case list after a page refresh.
- [ ] Confirm a signed-out visitor cannot create or retrieve a private case.
- [ ] Re-test the enrolled Android companion on the owner's device with location permission, visible notification and internet access.
- [ ] Confirm a fresh report updates its timestamp, and an old report remains clearly labelled stale.
- [ ] Test the last-known-location map link and the stop/remove controls. A staging-only owner map test page is available at https://idrisfolajuwon-bot.github.io/ID-RESCUE/tests/staging-owner-location-map.html; it authenticates against staging and asks the owner-scoped Phone Finder endpoint for the last report. It refreshes every 20 seconds as a fallback, not as instant push.
- [ ] Record any bugs with screenshots that do not expose coordinates, phone numbers, IMEIs or account details.

**Manual test required:** the owner must perform the sign-in and phone-companion checks on the actual device. The project maintainer cannot safely impersonate the owner's browser session or physically test the phone from the server.

### Phase B — Privacy, security and operations
- [ ] Have a qualified adult reviewer and appropriate technical/legal adviser review the design before any real third-party case is handled.
- [ ] Enable leaked-password protection in the Supabase Auth settings after reviewing the project owner's options.
- [ ] Review the project-wide Supabase security advisories; distinguish IDRIS FIND findings from unrelated studio/chat features.
- [ ] Define case retention, deletion, incident response and user-support procedures.
- [ ] Complete a privacy review and determine whether a Data Protection Impact Assessment or other NDPA steps are required before expanding data collection.
- [ ] Keep reviewer authority in trusted server-managed metadata; never allow self-assignment through public profile fields.
- [ ] Keep IMEIs, phone numbers, identity documents and precise location out of public notes, issue trackers and screenshots.

### Phase C — Explore formal Nigerian network cooperation
- [ ] Have a parent/guardian or responsible adult and a qualified adviser review the concept note.
- [ ] Seek preliminary guidance from the Nigerian Communications Commission (NCC) on official lost/stolen-device and cross-network blocking routes.
- [ ] Ask MTN Nigeria, Airtel Nigeria, Globacom and 9mobile for their official documented lost-device escalation and partnership requirements.
- [ ] Establish whether an authorised, privacy-preserving referral workflow is possible.
- [ ] Define legal authority, ownership verification, accepted evidence, permitted data, retention, audit, abuse prevention, escalation and service levels.
- [ ] Obtain written approval and complete legal, privacy and security reviews before building any operator integration.
- [ ] Build and test against a provider-approved sandbox before any production request.

**Release gate:** no carrier referral, network query or location integration may be enabled by a UI switch or environment variable alone. It requires written provider authorisation, a documented lawful process, security review and a tested integration.

### Phase D — Improve the wider studio
- [ ] Improve mobile navigation and accessibility.
- [ ] Add a clear product status and capability page.
- [ ] Improve support, privacy and account help pages.
- [ ] Add a documented feedback/bug-report process.
- [ ] Review performance on entry-level Android phones and slower connections.
- [ ] Keep AI, creative and research features clearly labelled by what they actually do.

### Phase E — Controlled pilot and launch readiness
- [ ] Use synthetic test data first.
- [ ] Run a small, supervised pilot only after security, privacy, support and legal gates are met.
- [ ] Test on supported Android versions and a range of network conditions.
- [ ] Publish transparent limits, privacy notices, support routes and incident contacts.
- [ ] Announce only capabilities that are live and verified.

## 4. Safety and official guidance

The NCC advises phone owners to report a theft, contact their network provider about SIM blocking, use built-in device-recovery tools where available, and avoid confronting a suspected thief. The NCC's device-checker FAQ says a reported stolen device may be blocked across Nigerian mobile networks after reporting and ownership verification. Network blocking is not the same as providing a live GPS location.

- [NCC: A Nigerian Mobile User's Guide to Battling a Lost or Stolen Smartphone](https://consumer.ncc.gov.ng/articles/90-a-nigerian-mobile-users-guide-to-battling-a-lost-or-stolen-smartphone)
- [NCC: Device Checker and Type Approval FAQ](https://www.ncc.gov.ng/frequently-asked-questions/ncc-device-checker-and-type-approval?page=0)
- [MTN Nigeria: What to Do If Your SIM Card Is Lost or Stolen](https://www.mtn.ng/what-to-do-if-your-sim-card-is-lost-or-stolen/)
- [Nigeria Data Protection Act, 2023 — NDPC](https://ndpc.gov.ng/wp-content/uploads/2024/03/Nigeria_Data_Protection_Act_2023.pdf)
- [NDPC: Guidance Notice on Registration of Data Controllers and Data Processors of Major Importance](https://ndpc.gov.ng/wp-content/uploads/2026/01/NDP-ACT-GAID-2025-MARCH-20-1.pdf)

## 5. Confirmed product decisions\n\nThe consolidated requirements are recorded in [IDRIS FIND — Consolidated Recovery Product Specification](IDRIS-FIND-CONSOLIDATED-SPEC.md). Confirmed choices include guest reporting without prior sign-in, a unique case reference plus separate secure retrieval verification, an owner-only map showing genuine last-reported locations, map refresh on new authorised reports, SMS and email notifications without precise location in message bodies, and prospective pathways for MTN, Airtel, Glo and 9mobile. Proof of ownership is optional for initial reporting but must be handled under the verification rules before sensitive location access or external referrals. Carrier referral remains disabled.\n\n## 6. Immediate next checkpoint

The next checkpoint is Phase A: the owner manually confirms case creation and the companion's fresh-report behaviour on the real signed-in device. Until those tests pass, IDRIS FIND should be described as a working prototype, not a finished nationwide phone-recovery service.
