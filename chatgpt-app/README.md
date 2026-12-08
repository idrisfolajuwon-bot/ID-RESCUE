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

## Setup checklist — not applied

The Supabase OAuth Server toggle has now been enabled by the owner. The remaining settings below are not yet verified, and no MCP Worker has been deployed.

1. Review Cloudflare's current usage limits and pricing. Only deploy after confirming that the intended setup can remain within the free allowance.
2. After deployment, set the Worker variables:
   - `SUPABASE_URL` = `https://fgkylbebokqcviqcbmoi.supabase.co`
   - `SUPABASE_PUBLISHABLE_KEY` = the project's public publishable key (never a secret/service-role key)
   - `MCP_RESOURCE_URL` = the exact HTTPS origin of the deployed Worker, with no path or trailing slash
3. In Supabase Authentication → URL Configuration, add the published Studio and consent-page URLs to the allowed redirect URLs. Keep the Studio Site URL as:
   `https://idrisfolajuwon-bot.github.io/ID-RESCUE/studio`
4. The owner has confirmed that Supabase Authentication → OAuth Server is now enabled. Before deploying or connecting ChatGPT, inspect the live authorization-server discovery document. Confirm authorization-code flow with PKCE S256 and a token endpoint authentication method ChatGPT supports. Check every advertised OIDC scope: OpenAI may request scopes the provider advertises. If `openid` is advertised/requested, confirm the project uses an asymmetric JWT signing key (RS256 or ES256) before proceeding, because Supabase requires asymmetric signing for OIDC ID tokens.
5. Configure the Supabase OAuth authorization path as `/oauth-consent.html` and verify that the resulting URL resolves to the consent page below. Confirm the Site URL and allowed redirect URLs are correct. Review dynamic client registration and redirect URI controls before enabling registration. The resulting page should be:
   `https://idrisfolajuwon-bot.github.io/ID-RESCUE/studio/oauth-consent.html`
6. Replace `REPLACE_WITH_DEPLOYED_MCP_HTTPS_ORIGIN` in `supabase/idris-mcp-access-token-hook.sql` with the exact Worker origin. Review the SQL, apply it, then select `public.idris_mcp_access_token_hook` under Authentication → Hooks (Beta).
7. Run a real authorization-code + PKCE test. Check approval and denial, token refresh, invalid/expired token rejection, wrong audience rejection, and grant revocation. Only after end-to-end checks should the ChatGPT connection or directory submission be considered.

The resource-specific audience is configured in the custom Auth hook because the MCP resource server must verify that a token was issued for its exact HTTPS origin. The hook retains Supabase's `authenticated` audience so Supabase Auth can continue validating the same token. OpenAI's current MCP authorization requirements also require the OAuth flow to preserve the `resource` parameter. Supabase's public OAuth/MCP guides describe PKCE and audience hooks but do not explicitly document that resource-parameter behavior; verify the live discovery and a real authorization flow before deployment. Do not assume the fixed audience alone proves full compatibility.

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
- Supabase OAuth server: enabled (confirmed by owner); authorization path and live discovery metadata not yet verified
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
