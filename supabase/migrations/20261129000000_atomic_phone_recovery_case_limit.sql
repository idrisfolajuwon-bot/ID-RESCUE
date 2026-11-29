-- Atomic per-account limit for private recovery-case intake.
-- Applied to the hosted project before this migration file was committed.
-- SECURITY DEFINER is required because the Edge Function calls this with service_role;
-- execution is revoked from PUBLIC, anon and authenticated below.

create or replace function public.create_phone_recovery_case_limited(
  p_owner_id uuid,
  p_brand text,
  p_model text,
  p_last_seen_area text,
  p_last_seen_at timestamptz
)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $function$
declare
  v_count integer;
  v_case public.phone_recovery_cases%rowtype;
begin
  if p_owner_id is null
     or p_brand is null or length(btrim(p_brand)) < 2 or length(p_brand) > 40
     or p_model is null or length(btrim(p_model)) < 1 or length(p_model) > 80
     or p_last_seen_area is null or length(btrim(p_last_seen_area)) < 2 or length(p_last_seen_area) > 80
     or p_last_seen_at is null
     or p_last_seen_at > now() + interval '5 minutes' then
    raise exception using errcode = '22023', message = 'Invalid recovery case input.';
  end if;

  -- Serialize submissions from the same account within the transaction.
  perform pg_catalog.pg_advisory_xact_lock(
    pg_catalog.hashtextextended(p_owner_id::text, 0)
  );

  select count(*)::integer
    into v_count
    from public.phone_recovery_cases
   where owner_id = p_owner_id
     and created_at >= now() - interval '24 hours';

  if v_count >= 3 then
    raise exception using errcode = 'P0001', message = 'CASE_RATE_LIMIT';
  end if;

  insert into public.phone_recovery_cases (
    owner_id, brand, model, last_seen_area, last_seen_at
  ) values (
    p_owner_id, btrim(p_brand), btrim(p_model), btrim(p_last_seen_area), p_last_seen_at
  )
  returning * into v_case;

  return pg_catalog.to_jsonb(v_case);
end;
$function$;

revoke all on function public.create_phone_recovery_case_limited(uuid,text,text,text,timestamptz) from public;
revoke all on function public.create_phone_recovery_case_limited(uuid,text,text,text,timestamptz) from anon, authenticated;
grant execute on function public.create_phone_recovery_case_limited(uuid,text,text,text,timestamptz) to service_role;
