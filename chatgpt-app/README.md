# IDRIS AI STUDIO — ChatGPT MCP integration

This folder contains the remote MCP server for connecting IDRIS AI STUDIO to a compatible ChatGPT app/client.

## Tools

- `ask_idris_ai` — sends a text question to the existing IDRIS AI STUDIO backend.
- `create_image` — sends an image prompt to the existing IDRIS AI STUDIO image endpoint and returns the generated image.

The MCP server wraps the existing backend. It does not replace the Studio website, its account system, or the current AI backend.

## Authentication design

The MCP endpoint is protected by Supabase OAuth 2.1. It is not intended to expose anonymous access to the AI tools.

- Supabase Auth is the authorization server and uses existing IDRIS accounts.
- `studio/oauth-consent.html` is the account sign-in and approval screen. It only approves HTTPS callback URLs on ChatGPT's documented `chatgpt.com` callback paths and requires the `email` scope.
- The Worker publishes OAuth protected-resource metadata at `/.well-known/oauth-protected-resource`.
- Tool calls require a valid Bearer access token.
- The Worker checks the token issuer, expiry, authenticated role, OAuth client ID, exact MCP audience, and an IDRIS-specific access/scope claim. It then calls Supabase Auth's `/user` endpoint with that token to verify the signed token and live user session before allowing the tool call.
- Rate limits are applied per authenticated account and globally. Missing or failing rate-limit bindings fail closed.
- Only the user's Supabase ID is used as the per-user limit key. The Worker does not store chat messages or image prompts.

The tools require the `email` scope only. OpenAI may request all OIDC scopes advertised by the authorization server, not just the per-tool scope. Inspect Supabase's live discovery metadata before enabling OAuth; Supabase requires asymmetric signing for OIDC ID tokens when `openid` is requested.

## Setup checklist — not yet applied

This checklist is deliberately separate from the code changes. Do not configure the production Auth hook until the Worker has a final public HTTPS address.

1. Deploy the Worker only after reviewing Cloudflare's current plan and usage costs. Obtain its exact HTTPS origin.
2. Set these Worker environment variables:
   - `SUPABASE_URL` = `https://fgkylbebokqcviqcbmoi.supabase.co`
   - `SUPABASE_PUBLISHABLE_KEY` = the project's publishable key (not a secret/service-role key)
   - `MCP_RESOURCE_URL` = the exact HTTPS origin of the deployed MCP Worker (no path or trailing slash)
3. In the Supabase dashboard, open Authentication → URL Configuration. Set the Site URL to the Studio's published base URL:
   `https://idrisfolajuwon-bot.github.io/ID-RESCUE/studio`
4. Open Authentication → OAuth Server. Inspect the authorization-server discovery document before enabling it. OpenAI requests OIDC scopes that the provider advertises; if `openid` is advertised, confirm the project uses an asymmetric JWT signing key (RS256 or ES256) before continuing. Then enable the OAuth 2.1 server and set the authorization path to `/oauth-consent.html`. Enable dynamic client registration only after reviewing the allowed-client and redirect-URI controls. The resulting consent page should be:
   `https://idrisfolajuwon-bot.github.io/ID-RESCUE/studio/oauth-consent.html`
5. Replace the resource-origin placeholder in `supabase/idris-mcp-access-token-hook.sql` with the exact Worker origin. Review the SQL, then apply it and select `public.idris_mcp_access_token_hook` under Authentication → Hooks (Beta).
6. Verify Supabase's OAuth discovery metadata advertises authorization-code + PKCE with S256 and a token endpoint authentication method ChatGPT supports. Confirm the \`email\` scope is enabled, and test the complete flow, including consent denial, expired tokens, wrong audiences, and revoked grants.
7. Only after those checks, configure the ChatGPT connection and consider directory submission.

The custom access-token hook changes the JWT audience only when Supabase is issuing or refreshing an OAuth token that contains a `client_id`. It retains the `authenticated` audience, adds the MCP Worker origin, and adds `idris_mcp_access` plus `idris_mcp_scopes: ["email"]`. The resource server requires these claims. Ordinary Studio password sign-ins and other non-MCP tokens are left unchanged. This matters because the MCP server needs a resource-specific audience and explicit app permission claim.

## Environment and secrets

The publishable Supabase key is designed for use in public clients and is already used by the Studio frontend. Never put a Supabase secret/service-role key, OAuth client secret, password, or signing secret in this repository or in browser code.

The Worker also depends on the existing private Cloudflare service binding `IDRIS_API` and rate-limit bindings defined in `wrangler.toml`. Do not replace the private service binding with a public backend URL.

## Automated tests

Run from this directory:

```sh
npm test
node --check worker.js
```

The test suite covers public MCP discovery, OAuth challenge behavior, token issuer/audience/expiry checks, Supabase user verification, per-user rate limiting, malformed requests, and legacy/modern protocol discovery. Unit tests mock the Supabase Auth `/user` endpoint; they do not replace a real end-to-end OAuth test.

## Current status

- OAuth-protected MCP source: prepared on a feature branch
- OAuth consent page: prepared on the feature branch
- Supabase OAuth server settings: not enabled or changed
- Custom access-token hook: SQL template only; not applied
- Cloudflare MCP Worker: not deployed
- ChatGPT connection: not configured
- OpenAI directory review: not submitted
- Charges incurred by this work: none

## Deployment

The Worker endpoint will be `https://<worker-host>/mcp`; its health check will be `https://<worker-host>/health`. Deploy only after the account owner has reviewed the code and any applicable Cloudflare usage costs.

## ChatGPT availability

A deployed MCP endpoint does not automatically become a public ChatGPT app. Custom connections and public app-directory submission have separate eligibility, domain-verification, security-review, and publishing requirements. Review the current official OpenAI Apps SDK and submission documentation before proceeding.

## Product identity

IDRIS AI STUDIO is an independent I D LABS product. It is not ChatGPT and is not affiliated with or endorsed by OpenAI.
