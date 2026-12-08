-- IDRIS AI STUDIO MCP OAuth audience hook
--
-- PRE-DEPLOYMENT TEMPLATE ONLY.
-- Do not run this until the MCP Worker has been deployed and its exact HTTPS
-- origin is known. Replace the placeholder below with that origin, for example:
--   https://<your-worker>.<your-account>.workers.dev
--
-- This hook changes the audience only for Supabase OAuth authorization-code
-- tokens (which carry a client_id). Normal Studio password, Google sign-in,
-- refresh, and other non-MCP session tokens are left unchanged.
--
-- The "authenticated" audience is retained so normal Supabase Auth APIs can
-- continue validating the token. The MCP origin is added as a second audience
-- so the MCP resource server can enforce that the token was issued for it.

create or replace function public.idris_mcp_access_token_hook(event jsonb)
returns jsonb
language plpgsql
stable
set search_path = ''
as $$
declare
  claims jsonb := event -> 'claims';
  mcp_resource_origin text := 'REPLACE_WITH_DEPLOYED_MCP_HTTPS_ORIGIN';
begin
  if event ->> 'authentication_method' in ('oauth', 'token_refresh')
     and jsonb_typeof(claims) = 'object'
     and nullif(claims ->> 'client_id', '') is not null then

    if mcp_resource_origin = 'REPLACE_WITH_DEPLOYED_MCP_HTTPS_ORIGIN'
       or mcp_resource_origin !~ '^https://[^/]+$' then
      raise exception 'Configure the IDRIS MCP resource origin before enabling this Auth hook';
    end if;

    claims := jsonb_set(
      claims,
      '{aud}',
      jsonb_build_array('authenticated', mcp_resource_origin),
      true
    );
    claims := jsonb_set(claims, '{idris_mcp_access}', 'true'::jsonb, true);
    claims := jsonb_set(claims, '{idris_mcp_scopes}', '[ "email" ]'::jsonb, true);

    event := jsonb_set(event, '{claims}', claims, true);
  end if;

  return event;
end;
$$;

grant usage on schema public to supabase_auth_admin;
grant execute on function public.idris_mcp_access_token_hook(jsonb)
  to supabase_auth_admin;
revoke execute on function public.idris_mcp_access_token_hook(jsonb)
  from public, anon, authenticated;

-- After reviewing the function, enable it in:
-- Supabase Dashboard > Authentication > Hooks (Beta)
-- Select: public.idris_mcp_access_token_hook
--
-- Do not change the project's JWT signing algorithm or enable the "openid"
-- scope without checking the current OpenAI requirements and Supabase's
-- asymmetric signing-key requirements first.
