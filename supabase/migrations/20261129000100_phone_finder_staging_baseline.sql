-- IDRIS FIND staging baseline. No production rows or user data are copied.
-- Tables are backend-only; all client access must go through the authenticated Edge Function.
create table public.phone_recovery_cases (
  id uuid primary key default gen_random_uuid(),
  case_reference text not null unique default ('IDF-' || upper(substr(replace(gen_random_uuid()::text, '-', ''), 1, 8))),
  owner_id uuid not null references auth.users(id) on delete cascade,
  brand text not null check (char_length(btrim(brand)) between 2 and 40),
  model text not null check (char_length(btrim(model)) between 1 and 80),
  last_seen_area text not null check (char_length(btrim(last_seen_area)) between 2 and 80),
  last_seen_at timestamptz not null check (last_seen_at <= now() + interval '5 minutes'),
  status text not null default 'submitted' check (status in ('submitted','under_review','ownership_verified','referral_ready','closed')),
  ownership_status text not null default 'pending' check (ownership_status in ('pending','verified','rejected')),
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);
create index phone_recovery_cases_owner_created_idx on public.phone_recovery_cases(owner_id, created_at desc);

create table public.phone_recovery_case_events (
  id uuid primary key default gen_random_uuid(),
  case_id uuid not null references public.phone_recovery_cases(id) on delete cascade,
  actor_id uuid references auth.users(id) on delete set null,
  actor_role text not null check (actor_role in ('owner','reviewer','system')),
  event_type text not null check (event_type in ('submitted','review_started','ownership_verified','ownership_rejected','referral_ready','closed')),
  status_from text check (status_from is null or status_from in ('submitted','under_review','ownership_verified','referral_ready','closed')),
  status_to text check (status_to is null or status_to in ('submitted','under_review','ownership_verified','referral_ready','closed')),
  ownership_from text check (ownership_from is null or ownership_from in ('pending','verified','rejected')),
  ownership_to text check (ownership_to is null or ownership_to in ('pending','verified','rejected')),
  evidence_type text check (evidence_type is null or evidence_type in ('purchase_receipt','carrier_account_record','manufacturer_record','official_report','other_authorized_record')),
  referral_reference text check (referral_reference is null or char_length(referral_reference) between 6 and 100),
  public_message text not null default '' check (char_length(public_message) <= 500),
  internal_note text not null default '' check (char_length(internal_note) <= 600),
  created_at timestamptz not null default now()
);
create index phone_recovery_case_events_case_created_idx on public.phone_recovery_case_events(case_id, created_at);

create table public.phone_finder_devices (
  id uuid primary key default gen_random_uuid(),
  owner_id uuid not null references auth.users(id) on delete cascade,
  nickname text not null check (char_length(btrim(nickname)) between 1 and 40),
  brand text not null check (char_length(btrim(brand)) between 1 and 40),
  model text not null check (char_length(btrim(model)) between 1 and 80),
  platform text not null default 'android' check (platform = 'android'),
  status text not null default 'awaiting_companion' check (status in ('awaiting_companion','active','paused','revoked')),
  recovery_enabled boolean not null default false,
  last_seen_at timestamptz,
  created_at timestamptz not null default now()
);
create index phone_finder_devices_owner_idx on public.phone_finder_devices(owner_id);

create table public.device_credentials (
  device_id uuid primary key references public.phone_finder_devices(id) on delete cascade,
  token_hash text not null unique,
  created_at timestamptz not null default now(),
  last_used_at timestamptz,
  revoked_at timestamptz
);

create table public.phone_finder_last_locations (
  device_id uuid primary key references public.phone_finder_devices(id) on delete cascade,
  owner_id uuid not null references auth.users(id) on delete cascade,
  latitude double precision not null check (latitude between -90 and 90),
  longitude double precision not null check (longitude between -180 and 180),
  accuracy_m double precision check (accuracy_m is null or accuracy_m >= 0),
  reported_at timestamptz not null,
  source text not null default 'android_companion' check (source = 'android_companion')
);

create or replace function public.log_phone_recovery_case_created()
returns trigger
language plpgsql
set search_path = ''
as $$
begin
  insert into public.phone_recovery_case_events (
    case_id, actor_id, actor_role, event_type, status_to, ownership_to, public_message
  ) values (
    new.id, new.owner_id, 'owner', 'submitted', new.status, new.ownership_status,
    'Case received. It is waiting for an authorized review.'
  );
  return new;
end;
$$;
create trigger phone_recovery_case_created_event
after insert on public.phone_recovery_cases
for each row execute function public.log_phone_recovery_case_created();

alter table public.phone_recovery_cases enable row level security;
alter table public.phone_recovery_case_events enable row level security;
alter table public.phone_finder_devices enable row level security;
alter table public.device_credentials enable row level security;
alter table public.phone_finder_last_locations enable row level security;

revoke all on public.phone_recovery_cases, public.phone_recovery_case_events,
  public.phone_finder_devices, public.device_credentials, public.phone_finder_last_locations
  from public, anon, authenticated;
grant all on public.phone_recovery_cases, public.phone_recovery_case_events,
  public.phone_finder_devices, public.device_credentials, public.phone_finder_last_locations
  to service_role;
revoke all on function public.log_phone_recovery_case_created() from public, anon, authenticated;

-- Reviewer transition logic is server-only. Carrier referral remains disabled in the Edge Function.
create or replace function public.apply_phone_recovery_review(
  p_case_id uuid, p_actor_id uuid, p_decision text,
  p_evidence_type text default null, p_evidence_checked boolean default false,
  p_public_message text default '', p_internal_note text default '',
  p_referral_reference text default null, p_carrier_referral_enabled boolean default false
) returns jsonb
language plpgsql
set search_path = ''
as $$
declare
  v_case public.phone_recovery_cases%rowtype;
  v_decision text := lower(btrim(coalesce(p_decision, '')));
  v_evidence text := nullif(lower(btrim(coalesce(p_evidence_type, ''))), '');
  v_message text := left(btrim(coalesce(p_public_message, '')), 500);
  v_note text := left(btrim(coalesce(p_internal_note, '')), 600);
  v_ref text := nullif(btrim(coalesce(p_referral_reference, '')), '');
  v_old_status text;
  v_old_ownership text;
  v_next_status text;
  v_next_ownership text;
  v_event_type text;
begin
  if p_actor_id is null then raise exception 'A verified reviewer identity is required.'; end if;
  select * into v_case from public.phone_recovery_cases where id = p_case_id for update;
  if not found then raise exception 'Recovery case not found.'; end if;
  if v_case.owner_id = p_actor_id then raise exception 'A case owner cannot review their own case.'; end if;
  v_old_status := v_case.status;
  v_old_ownership := v_case.ownership_status;
  v_next_status := v_old_status;
  v_next_ownership := v_old_ownership;

  if v_decision = 'start_review' then
    if v_old_status <> 'submitted' or v_old_ownership <> 'pending' then raise exception 'Only a newly submitted pending case can enter review.'; end if;
    v_next_status := 'under_review'; v_event_type := 'review_started';
    if v_message = '' then v_message := 'An authorized reviewer has started reviewing this case.'; end if;
  elsif v_decision in ('verify_ownership','reject_ownership') then
    if v_old_status <> 'under_review' or v_old_ownership <> 'pending' then raise exception 'Ownership can only be decided on a pending case under review.'; end if;
    if p_evidence_checked is not true then raise exception 'The reviewer must confirm that evidence was checked through an approved secure process.'; end if;
    if v_evidence is null or v_evidence not in ('purchase_receipt','carrier_account_record','manufacturer_record','official_report','other_authorized_record') then raise exception 'Choose a valid evidence category.'; end if;
    if v_decision = 'verify_ownership' then
      v_next_status := 'ownership_verified'; v_next_ownership := 'verified'; v_event_type := 'ownership_verified';
      if v_message = '' then v_message := 'An authorized reviewer has verified ownership evidence.'; end if;
    else
      v_next_status := 'closed'; v_next_ownership := 'rejected'; v_event_type := 'ownership_rejected';
      if v_message = '' then v_message := 'The ownership review was not approved. This case is closed.'; end if;
    end if;
  elsif v_decision = 'mark_referral_ready' then
    if v_old_status <> 'ownership_verified' or v_old_ownership <> 'verified' then raise exception 'Ownership must be verified before referral readiness.'; end if;
    if p_carrier_referral_enabled is not true then raise exception 'Authorized carrier referral is not enabled for this project.'; end if;
    if v_ref is null or char_length(v_ref) < 6 or char_length(v_ref) > 100 then raise exception 'A valid authorized referral reference is required.'; end if;
    v_next_status := 'referral_ready'; v_event_type := 'referral_ready';
    if v_message = '' then v_message := 'The verified case is ready for the authorized referral process.'; end if;
  elsif v_decision = 'close' then
    if v_old_status = 'closed' then raise exception 'This case is already closed.'; end if;
    v_next_status := 'closed'; v_event_type := 'closed';
    if v_message = '' then v_message := 'This recovery case has been closed by an authorized reviewer.'; end if;
  else
    raise exception 'Unknown review decision.';
  end if;

  update public.phone_recovery_cases
    set status = v_next_status, ownership_status = v_next_ownership, updated_at = now()
    where id = v_case.id returning * into v_case;
  insert into public.phone_recovery_case_events (
    case_id, actor_id, actor_role, event_type, status_from, status_to,
    ownership_from, ownership_to, evidence_type, referral_reference,
    public_message, internal_note
  ) values (
    v_case.id, p_actor_id, 'reviewer', v_event_type, v_old_status, v_next_status,
    v_old_ownership, v_next_ownership,
    case when v_event_type in ('ownership_verified','ownership_rejected') then v_evidence else null end,
    case when v_event_type = 'referral_ready' then v_ref else null end,
    v_message, v_note
  );
  return jsonb_build_object('case_reference',v_case.case_reference,'status',v_case.status,
    'ownership_status',v_case.ownership_status,'updated_at',v_case.updated_at);
end;
$$;
revoke all on function public.apply_phone_recovery_review(uuid,uuid,text,text,boolean,text,text,text,boolean) from public, anon, authenticated;
grant execute on function public.apply_phone_recovery_review(uuid,uuid,text,text,boolean,text,text,text,boolean) to service_role;
