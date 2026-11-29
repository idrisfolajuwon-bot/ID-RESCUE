# IDRIS FIND staging integration runner

This runner checks authentication, owner privacy, the three-case limit, and concurrent submissions against a disposable Supabase staging project.

## Safety requirements

- Do not run against production. The runner hard-blocks the current production project ref `fgkylbebokqcviqcbmoi`.
- Use a separate staging project owned/managed by the project owner or an adult guardian, plus two fictional, disposable Auth accounts.
- Use only fictional phone details and broad dummy area labels.
- The test creates up to six dummy recovery cases. It does not delete them; review and remove the dummy records/accounts in staging after the run.
- Never paste access tokens, anon keys, service-role keys, or passwords into ChatGPT, GitHub, source code, screenshots, or reports. Store them only in the local shell environment.
- Do not create a staging project or enable billing without the account owner's approval.

## Prepare staging

1. Create a separate Supabase project for testing. Do not use the production project.
2. Apply the IDRIS FIND schema migrations and deploy the same `phone-finder` Edge Function version being evaluated.
3. Create two fictional email/password Auth users in staging, confirm them, and sign in as each one to obtain their short-lived access tokens.
4. Set the environment variables below in a local terminal. Do not commit a `.env` file.

```sh
export STAGING_SUPABASE_URL="https://YOUR_STAGING_REF.supabase.co"
export STAGING_PROJECT_REF="YOUR_STAGING_REF"
export STAGING_SUPABASE_ANON_KEY="YOUR_STAGING_ANON_KEY"
export STAGING_USER_A_ACCESS_TOKEN="TOKEN_FOR_FICTIONAL_USER_A"
export STAGING_USER_B_ACCESS_TOKEN="TOKEN_FOR_FICTIONAL_USER_B"
export CONFIRM_DISPOSABLE_STAGING="YES"
node tests/staging-phone-finder.mjs
```

The URL host and project ref must match exactly. The runner refuses the known production ref and requires the explicit disposable-staging confirmation.

## Expected checks

- The Studio origin's browser preflight returns HTTP 204 and allows `authorization`, `apikey`, `content-type`, and `x-client-info` headers.
- Anonymous and invalid-token case creation return HTTP 401.
- Account A can create three dummy cases; its fourth within 24 hours returns HTTP 429.
- Account B's case list does not contain Account A's case references.
- Six simultaneous submissions from fresh Account B produce exactly three HTTP 201 responses and three HTTP 429 responses.

A passing run is evidence for these specific staging checks only. It does not test device enrollment/location reporting, reviewer workflows, carrier integrations, production isolation, or every row-level security policy. Record the terminal output and clean up staging test data after the run.
