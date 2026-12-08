# IDRIS AI STUDIO — ChatGPT MCP integration

This folder contains the remote MCP server source for connecting the independent IDRIS AI STUDIO service to a compatible ChatGPT app/client.

## Tools

- `ask_idris_ai` — sends a text question to the existing IDRIS AI STUDIO backend.
- `create_image` — sends an image prompt to the existing IDRIS AI STUDIO image endpoint and returns the generated image.

The MCP server wraps the existing private backend. It does not replace the Studio website, Supabase accounts, or current AI backend.

## Authentication and security

The MCP endpoint is designed to use Supabase OAuth 2.1 and does not allow anonymous tool execution.

- Supabase Auth is the authorization server and reuses existing IDRIS accounts.
- `studio/oauth-consent.html` is the account sign-in and consent screen. It checks the requesting application, requires the `email` scope, and only accepts HTTPS redirects on ChatGPT's documented `chatgpt.com` callback paths.
- The Worker publishes resource metadata at `/.well-known/oauth-protected-resource`.
- Every tool call requires a Bearer access token.
- The Worker checks token issuer, expiry, audience, authenticated role, OAuth `client_id`, and IDRIS-specific access/scope claims. It then asks Supabase Auth's `/user` endpoint to verify the token and current user before executing a tool.
- Rate limits are applied per authenticated account and globally. Missing or failing rate-limit bindings fail closed.
- Only the Supabase user ID is used as the per-user rate-limit key. The Worker does not store prompts or conversations.

The Worker accepts only tokens containing:
- `idris_mcp_access: true`
- `idris_mcp_scopes: ["email"]`
- An `aud` claim containing both `authenticated` and the exact deployed MCP HTTPS origin.

The Supabase custom access-token hook template adds these claims only to tokens containing Supabase's OAuth-specific `client_id` claim. Normal Studio password and Google sign-in sessions are not changed.

## Live OAuth preflight — 2026-12-08

The owner confirmed that the Supabase OAuth Server is enabled and that the authorization path is already configured as `/oauth-consent.html`. A GitHub Actions preflight fetched the project's live OAuth authorization-server discovery document.

Verified live metadata:
- Correct issuer: `https://fgkylbebokqcviqcbmoi.supabase.co/auth/v1`
- HTTPS authorization and token endpoints are advertised.
- PKCE `S256` is advertised.
- Public-client token authentication (`none`) is advertised.
- `authorization_code` and `refresh_token` grants are advertised.
- The `email` scope is advertised.
- `authorization_response_iss_parameter_supported` is `false`; ChatGPT should use its callback-ID-specific redirect URI, which the consent page already allows.

**Registration setting update:** the owner has now enabled Supabase Dynamic Client Registration. The live discovery document must be rechecked to confirm the registration endpoint is actually advertised before proceeding.

**Current registration blocker:** the live metadata has no `registration_endpoint` and `client_id_metadata_document_supported` is `false`. Therefore ChatGPT cannot automatically identify/register itself with this OAuth server. Enable **Allow Dynamic Client Registration** in Supabase Authentication → OAuth Server, or configure a supported pre-registered OAuth client in the OpenAI app configuration. The next preflight should confirm that the registration endpoint appears.

**Resource-audience caution:** OpenAI requires the requested MCP `resource` to be bound to the issued access token audience. Supabase's public OAuth docs list a `resource` parameter, but the implementation change that stores it in the session and adds it to `aud` is still an open upstream pull request: https://github.com/supabase/auth/pull/2894. The custom access-token hook below is prepared to add the fixed IDRIS Worker origin to `aud`, but it is only a workaround for this single resource; it has not been applied or verified with a real authorization-code exchange. Do not claim OAuth compatibility until a real token proves the exact audience and the Worker verifies it.

The OAuth discovery preflight script is `discovery-check.mjs`. The CI check is intentionally red while the registration method is unavailable; the JavaScript syntax and all 19 local MCP/consent tests passed.

## Setup checklist — not applied

1. Enable Supabase Dynamic Client Registration, then rerun the discovery preflight. If using a pre-registered client instead, configure its exact ID and token-auth method in the OpenAI app configuration.
2. Verify the Cloudflare account's current Workers plan and cost exposure before deploying. The connected Cloudflare access does not currently permit billing reads, so the plan could not be verified. No Worker has been deployed.
3. After approval to deploy, set the Worker variables:
   - `SUPABASE_URL` = `https://fgkylbebokqcviqcbmoi.supabase.co`
   - `SUPABASE_PUBLISHABLE_KEY` = the project's public publishable key (never a secret/service-role key)
   - `MCP_RESOURCE_URL` = the exact HTTPS origin of the deployed Worker, with no path or trailing slash
4. The consent page should resolve at:
   `https://idrisfolajuwon-bot.github.io/ID-RESCUE/studio/oauth-consent.html`
   The owner confirmed the OAuth authorization path is already configured; do not ask them to set it again.
5. Replace `REPLACE_WITH_DEPLOYED_MCP_HTTPS_ORIGIN` in `supabase/idris-mcp-access-token-hook.sql` with the exact Worker origin only after deployment. Review the SQL and narrow its OAuth-client permission to the intended registered client before applying it under Authentication → Hooks (Beta).
6. Run a real authorization-code + PKCE test. Check approval and denial, token refresh, invalid/expired token rejection, wrong audience rejection, and grant revocation. Only after end-to-end checks should the ChatGPT connection or directory submission be considered.

## Environment and secrets

The Supabase publishable key is intended for public clients and is already used by the Studio frontend. Never commit a Supabase secret/service-role key, OAuth client secret, password, JWT signing secret, or Auth hook secret.

The Worker also depends on the existing private Cloudflare service binding `IDRIS_API` and the two Cloudflare rate-limit bindings in `wrangler.toml`. Do not replace the private service binding with a public backend URL.

## Automated tests

Run from this folder:

```sh
npm test
node --check worker.js
```

The automated tests cover OAuth resource discovery, missing/invalid token challenges, issuer and audience checks, IDRIS permission claims, Supabase user verification (mocked), per-user rate limits, malformed/oversized requests, MCP protocol discovery, and consent-page syntax/redirect checks. They are not a substitute for a real Supabase OAuth + ChatGPT end-to-end test.

## Current status

- OAuth-protected MCP source: prepared on a separate feature branch
- OAuth consent page: prepared on the feature branch
- Supabase OAuth server: enabled; authorization path confirmed; live discovery verified, but DCR/CIMD is not advertised yet
- Custom access-token hook: SQL template only; not applied
- Cloudflare MCP Worker: not deployed
- ChatGPT connection: not configured
- OpenAI directory review: not submitted
- Charges incurred by this preparation work: none

## Deployment

The future Worker endpoint will be `https://<worker-host>/mcp`; its health check will be `https://<worker-host>/health`. Do not deploy until the owner has reviewed the code, the exact Worker origin, and any provider usage costs.

## ChatGPT availability

A deployed MCP endpoint does not automatically become a public ChatGPT app. Custom connections and public app-directory submissions have separate eligibility, domain-verification, security-review, and publishing requirements. Review OpenAI's current official Apps SDK and submission guidance before proceeding.

## Product identity

IDRIS AI STUDIO is an independent I D LABS product. It is not ChatGPT and is not affiliated with or endorsed by OpenAI.
