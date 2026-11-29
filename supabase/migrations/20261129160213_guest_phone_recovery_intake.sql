create table if not exists public.phone_recovery_guest_cases (
  id uuid primary key default gen_random_uuid(),
  case_reference text not null unique,
  owner_name text not null,
  contact_email text not null,
  contact_phone text not null,
  brand text not null,
  model text not null,
  imei text,
  network_operator text not null,
  last_seen_area text not null,
  last_seen_at timestamptz not null,
  status text not null default 'submitted',
  ownership_status text not null default 'unverified',
  recovery_secret_hash text not null,
  email_hash text not null,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  constraint phone_recovery_guest_case_ref_format check (case_reference ~ '^IDF-G-[A-F0-9]{12}$'),
  constraint phone_recovery_guest_imei_format check (imei is null or imei ~ '^[0-9]{15}$'),
  constraint phone_recovery_guest_operator_check check (network_operator in ('MTN','Airtel','Glo','9mobile','Unknown')),
  constraint phone_recovery_guest_status_check check (status in ('submitted','under_review','more_information_needed','closed'))
);

create index if not exists phone_recovery_guest_email_created_idx
  on public.phone_recovery_guest_cases (email_hash, created_at desc);

alter table public.phone_recovery_guest_cases enable row level security;
revoke all on table public.phone_recovery_guest_cases from public, anon, authenticated;
grant all on table public.phone_recovery_guest_cases to service_role;

create or replace function public.create_phone_recovery_guest_case_limited(
  p_case_reference text,
  p_owner_name text,
  p_contact_email text,
  p_contact_phone text,
  p_brand text,
  p_model text,
  p_imei text,
  p_network_operator text,
  p_last_seen_area text,
  p_last_seen_at timestamptz,
  p_recovery_secret_hash text,
  p_email_hash text
)
returns table(case_reference text, status text, created_at timestamptz)
language plpgsql
set search_path = ''
as $$
declare
  v_count integer;
begin
  if p_case_reference !~ '^IDF-G-[A-F0-9]{12}$'
     or length(btrim(p_owner_name)) < 2 or length(p_owner_name) > 100
     or p_contact_email !~* '^[^[:space:]@]+@[^[:space:]@]+\.[^[:space:]@]+$'
     or length(p_contact_phone) < 8 or length(p_contact_phone) > 20
     or length(p_brand) < 2 or length(p_brand) > 40
     or length(p_model) < 1 or length(p_model) > 80
     or length(p_last_seen_area) < 2 or length(p_last_seen_area) > 120
     or p_last_seen_at is null or p_last_seen_at > now() + interval '5 minutes'
     or p_recovery_secret_hash !~ '^[a-f0-9]{64}$'
     or p_email_hash !~ '^[a-f0-9]{64}$'
     or p_network_operator not in ('MTN','Airtel','Glo','9mobile','Unknown')
     or (p_imei is not null and p_imei !~ '^[0-9]{15}$') then
    raise exception 'GUEST_CASE_INVALID' using errcode = '22023';
  end if;

  perform pg_catalog.pg_advisory_xact_lock(pg_catalog.hashtextextended(p_email_hash, 0));
  select count(*) into v_count
  from public.phone_recovery_guest_cases g
  where g.email_hash = p_email_hash
    and g.created_at > now() - interval '24 hours';

  if v_count >= 3 then
    raise exception 'GUEST_CASE_RATE_LIMIT' using errcode = 'P0001';
  end if;

  return query
  insert into public.phone_recovery_guest_cases (
    case_reference, owner_name, contact_email, contact_phone, brand, model,
    imei, network_operator, last_seen_area, last_seen_at,
    recovery_secret_hash, email_hash
  ) values (
    p_case_reference, btrim(p_owner_name), lower(btrim(p_contact_email)),
    btrim(p_contact_phone), btrim(p_brand), btrim(p_model),
    nullif(btrim(coalesce(p_imei,'')),''), p_network_operator,
    btrim(p_last_seen_area), p_last_seen_at,
    p_recovery_secret_hash, p_email_hash
  )
  returning phone_recovery_guest_cases.case_reference,
            phone_recovery_guest_cases.status,
            phone_recovery_guest_cases.created_at;
end;
$$;

revoke all on function public.create_phone_recovery_guest_case_limited(
  text,text,text,text,text,text,text,text,text,timestamptz,text,text
) from public, anon, authenticated;
grant execute on function public.create_phone_recovery_guest_case_limited(
  text,text,text,text,text,text,text,text,text,timestamptz,text,text
) to service_role;
