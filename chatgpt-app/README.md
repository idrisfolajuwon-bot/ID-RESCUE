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

The Supabase custom access-token hook adds these claims only when the exact OAuth `client_id` is present in the private `private.idris_mcp_oauth_clients` allowlist. The Worker independently requires the same exact ID in the `IDRIS_MCP_OAUTH_CLIENT_ID` environment variable. Normal Studio password/Google sessions and other OAuth clients are not granted IDRIS access.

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

**Registration verified:** the owner enabled Supabase Dynamic Client Registration. The live discovery document now advertises `https://fgkylbebokqcviqcbmoi.supabase.co/auth/v1/oauth/clients/register`. The automated discovery preflight passes, along with all 19 local tests.

**Resource-audience caution:** OpenAI's MCP authorization guidance requires the client to send the MCP `resource` value through authorization and token requests and requires the issued access token to contain that resource as its audience. Supabase's current documentation now confirms that Custom Access Token Hooks run for OAuth token issuance and can customize `aud` based on `client_id`: https://supabase.com/docs/guides/auth/oauth-server/token-security and https://supabase.com/docs/guides/auth/auth-hooks/custom-access-token-hook. The prepared hook therefore pins the one allowlisted IDRIS client to the fixed IDRIS Worker origin. This is a single-resource workaround, not proof that Supabase validates or propagates the actual RFC 8707 `resource` request parameter. Supabase's upstream resource-indicator implementation remains an open pull request: https://github.com/supabase/auth/pull/2894. Keep the hook unapplied until a real authorization-code + PKCE exchange and refresh test confirms the token audience, the client identity, and the Worker validation.

The OAuth discovery preflight script is `discovery-check.mjs`. The latest GitHub Actions run on this branch passed, including Worker syntax, MCP protocol/safety tests, and live Supabase OAuth discovery. These automated checks do not replace a real OAuth authorization-code + PKCE exchange.

## Setup checklist — not applied

1. Supabase Dynamic Client Registration is already enabled and advertised by live discovery. The exact ChatGPT client ID is still unknown until a supported client registration flow is completed.
2. The Cloudflare account is currently on Workers Free, with no payment method on file. Recheck current limits and any usage-based costs before deployment. No Worker has been deployed.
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
- Supabase OAuth server: enabled; authorization path confirmed; Dynamic Client Registration advertised; discovery preflight passes
- Custom access-token hook: SQL template updated with a private OAuth-client allowlist; not applied
- Exact OAuth client ID: not yet known; both server and hook will fail closed until the same verified ID is configured
- Cloudflare MCP Worker: not deployed
- ChatGPT connection: not configured
- OpenAI directory review: not submitted; public submission requires a stable public HTTPS MCP endpoint, domain verification, completed listing metadata (including website, support, privacy and terms URLs), publisher identity verification, tool scanning, reviewer test cases/credentials where authentication is required, and OpenAI review
- Charges incurred by this preparation work: none

## Deployment

The future Worker endpoint will be `https://<worker-host>/mcp`; its health check will be `https://<worker-host>/health`. Do not deploy until the owner has reviewed the code, the exact Worker origin, and any provider usage costs.

## ChatGPT availability

A deployed MCP endpoint does not automatically become a public ChatGPT app. OpenAI's current help guidance says private custom MCP server connections are available on ChatGPT Business and Enterprise/Edu workspaces through ChatGPT web; mobile setup is not supported. Public app-directory submission is a separate route with its own eligibility, domain-verification, safety review, and publishing requirements. See https://help.openai.com/en/articles/12584461-connecting-custom-mcp-servers-in-chatgpt and https://help.openai.com/en/articles/12515353-building-with-the-apps-sdk. Do not promise that a personal Free account can privately add this server. Keep the integration in draft until a supported test account/workspace and all OAuth checks are available.


## OpenAI Agent Plugin directory package — preparation draft

The current OpenAI public directory workflow uses an Agent Plugin ZIP containing a root `plugin.json` and `mcp.json`; it is not the retired legacy ChatGPT plugin manifest format. The source templates and package preparation validator are in `openai-plugin/`.

Prepared on this branch:
- Listing metadata template with website, support, privacy and terms URLs.
- Supabase OAuth 2.1 authorization, token and Dynamic Client Registration endpoints in the MCP configuration template.
- IDRIS AI STUDIO listing icon in SVG format.
- Five positive and three negative proposed reviewer cases, clearly marked as unexecuted.
- A package preparation script that refuses to build without a real public HTTPS MCP URL ending in `/mcp`.

Important: the terms page is visibly marked as a draft and must be reviewed and approved before publication. The privacy page now describes the ChatGPT integration's prompt processing, account verification and rate-limit identifier use. The new support and terms pages are on this feature branch and are not public until the website deployment includes them.

### Official submission requirements

OpenAI's current remote MCP plugin review guidance requires a publicly reachable production MCP endpoint, verified publisher identity, the `api.apps.write` permission, domain verification, a successful tool scan, and completed listing details. An MCP submission also needs exactly five positive and three negative test cases, a tested reviewer account if sign-in is required, and an accessible video walkthrough. Reviewer credentials are entered in the secure dashboard and must never be committed to this repository.

The submission portal accepts a ZIP with `plugin.json` and `mcp.json`. The `mcp.json.template` uses Supabase's documented HTTPS OAuth endpoints and Dynamic Client Registration. The final MCP URL must be set only after the Worker has been deployed and its exact URL verified. Never put OAuth client secrets, private keys, passwords or tokens in the ZIP.

### Remaining blockers — do not submit yet

1. The MCP Worker is not deployed; no production endpoint exists yet.
2. The actual OpenAI OAuth registration, resource audience and full authorization-code + PKCE + refresh flow have not been verified end to end.
3. The Supabase access-token hook is a template only; it has not been applied.
4. The proposed reviewer cases have not been run. A dedicated review account with sample data and a walkthrough recording still need to be prepared.
5. The Terms of Service draft requires human/legal review and approval.
6. Publisher identity verification and the required OpenAI Platform organization permissions must be completed by the actual publisher through the official dashboard.

Run the package template check from this directory:

```sh
node openai-plugin/prepare-package.mjs --check-only
```

When the endpoint is ready, build the package folder with `MCP_SERVER_URL=https://YOUR-VERIFIED-HOST/mcp node openai-plugin/prepare-package.mjs`. The output is a package folder, not yet a submission; complete the end-to-end tests and add verified review evidence before creating and uploading the ZIP.


The package validator also checks the listing text limits, square SVG icon, required listing URLs, five/three review-case draft counts, and brand-color contrast. The check uses a dummy `.invalid` MCP URL only in check-only mode; it does not produce a deployable package or claim that the service is live.

## Product identity

IDRIS AI STUDIO is an independent I D LABS product. It is not ChatGPT and is not affiliated with or endorsed by OpenAI.
