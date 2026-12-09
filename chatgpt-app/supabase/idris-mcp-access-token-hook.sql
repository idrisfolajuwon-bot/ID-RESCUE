-- IDRIS AI STUDIO MCP OAuth audience hook
--
-- PRE-DEPLOYMENT TEMPLATE ONLY. Do not apply before the exact Worker origin
-- and the exact ChatGPT OAuth client_id are known and reviewed.
--
-- First register the intended public OAuth client with Supabase DCR. Then add
-- ONLY its exact client_id to private.idris_mcp_oauth_clients. The Worker must
-- also be configured with the same ID in IDRIS_MCP_OAUTH_CLIENT_ID.
--
-- The allowlist prevents unrelated OAuth clients in this Supabase project from
-- receiving IDRIS MCP permissions. Normal Studio password/Google sessions and
-- unapproved OAuth clients are left unchanged.
--
-- Supabase Custom Access Token Hooks run for OAuth token issuance and can
-- customize aud. This template pins one allowlisted client to one fixed MCP
-- resource origin. It does NOT prove that Supabase propagated/validated the
-- RFC 8707 resource parameter. Keep this hook unapplied until a real OAuth
-- authorization-code + PKCE exchange and refresh test confirms the audience.

create schema if not exists private;

create table if not exists private.idris_mcp_oauth_clients (
  client_id text primary key,
  enabled boolean not null default true,
  created_at timestamptz not null default now(),
  constraint idris_mcp_oauth_client_id_nonempty check (length(trim(client_id)) > 0)
);

grant usage on schema private to supabase_auth_admin;
revoke all on table private.idris_mcp_oauth_clients from public, anon, authenticated;
grant select on table private.idris_mcp_oauth_clients to supabase_auth_admin;

-- After DCR registration, insert the exact client ID using the Supabase SQL
-- Editor as the project owner. Do not add arbitrary or unverified client IDs:
-- INSERT INTO private.idris_mcp_oauth_clients (client_id)
-- VALUES ('PASTE_THE_EXACT_REGISTERED_CHATGPT_CLIENT_ID_HERE');

create or replace function public.idris_mcp_access_token_hook(event jsonb)
returns jsonb
language plpgsql
stable
set search_path = ''
as $$
declare
  claims jsonb := coalesce(event -> 'claims', '{}'::jsonb);
  oauth_client_id text;
  mcp_resource_origin text := 'REPLACE_WITH_DEPLOYED_MCP_HTTPS_ORIGIN';
  approved_client boolean := false;
begin
  oauth_client_id := claims ->> 'client_id';

  if nullif(oauth_client_id, '') is not null then
    select exists (
      select 1
      from private.idris_mcp_oauth_clients c
      where c.client_id = oauth_client_id
        and c.enabled = true
    ) into approved_client;

    if approved_client then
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
    end if;
  end if;

  -- Supabase expects the hook result to contain the updated claims object.
  -- Return unchanged claims for every client outside the private allowlist.
  return jsonb_build_object('claims', claims);
end;
$$;

grant usage on schema public to supabase_auth_admin;
grant execute on function public.idris_mcp_access_token_hook(jsonb)
  to supabase_auth_admin;
revoke execute on function public.idris_mcp_access_token_hook(jsonb)
  from public, anon, authenticated;

-- After reviewing the allowlist and function, enable it in:
-- Supabase Dashboard > Authentication > Hooks (Beta)
-- Select: public.idris_mcp_access_token_hook
--
-- Do not change the project's JWT signing algorithm or enable the "openid"
-- scope without checking the current OpenAI requirements and Supabase's
-- asymmetric signing-key requirements first.
