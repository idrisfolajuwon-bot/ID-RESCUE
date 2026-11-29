# Phone Finder Edge Function source snapshots

This folder contains the exact deployed Edge Function source snapshots for the two IDRIS FIND environments, captured on 29 November 2026.

- `phone-finder.production.ts` → Supabase project `IDRIS AI STUDIO`, deployed function slug `phone-finder`, version 12.
- `phone-finder.staging.ts` → Supabase project `IDRIS FIND STAGING`, deployed function slug `phone-finder`, version 7.

The two projects deliberately have different capabilities. Guest recovery intake, public guest status lookup and guest reviewer actions exist in the **staging** source only. They are not present in production. Both sources keep `CARRIER_REFERRAL_ENABLED = false`.

The deployed function uses manual bearer validation for user-session and device-token actions, so its Supabase `verify_jwt` deployment setting is `false`. The function validates user sessions with Supabase Auth and validates device credentials by hash. Do not change this deployment setting without reviewing every action's authentication path.

## Important deployment rule

These are environment-specific snapshots, not a CI deployment pipeline. Do not deploy the staging file to production. Do not deploy the production file to staging if the staging guest workflow is needed. Before any future deployment:
1. Review the diff against the currently deployed source.
2. Verify the target Supabase project name and project reference.
3. Deploy only the matching environment's source.
4. Re-fetch the deployed function and verify the version, source hash and feature flags.
5. Run the staging acceptance tests before any production change.

Never commit a Supabase service-role/secret key, database password, user access token, device token, recovery secret or customer record to this repository.
