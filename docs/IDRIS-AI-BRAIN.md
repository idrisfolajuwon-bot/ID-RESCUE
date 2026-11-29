# IDRIS AI BRAIN

## Purpose
A server-side gateway that centralizes IDRIS AI STUDIO text conversations while reusing the existing private Cloudflare AI service. It is not a new model provider.

## Request flow
1. Studio obtains the current Supabase Auth access token.
2. Studio sends chat messages to `/functions/v1/idris-ai-brain`.
3. The Edge Function validates the token using Supabase Auth.
4. The gateway prepends the IDRIS AI BRAIN product instructions and forwards the request to the existing private AI backend at `/chat`.
5. JSON or streaming response content is passed back without storing a second copy of the prompt.

## Security
- Public client contains only the Supabase publishable key.
- Provider credentials remain in the existing server-side AI backend.
- Every POST requires a valid signed-in Supabase user.
- Browser origin is restricted to the official GitHub Pages Studio origin.
- Request body, message count, and per-message size are bounded.
- No new table, telemetry payload, user profile, or prompt archive is created by this gateway.
- The Edge Function has manual JWT verification because it performs explicit `auth.getUser(token)` validation itself.

## Deployment
- Staging project: `umrbqpncigoybiqooiwz`
- Production project: `fgkylbebokqcviqcbmoi`
- Function: `idris-ai-brain`
- Source: `supabase/functions/idris-ai-brain/index.ts`

## Scope
This gateway centralizes authenticated text/chat calls, including the intent router, standard chat, voice chat and image understanding requests that use the text endpoint. Image generation/editing endpoints remain on their existing backend routes. The existing user-controlled chat history and memory features are not replaced.
