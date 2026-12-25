-- Bhawsar Shadi: mutual swipes, match lifecycle and audited moderation.
-- Apply after migrations 001-003 on a STAGING project first.
-- This migration intentionally keeps the old interests table as legacy data;
-- the app must stop using send_interest/respond_to_interest.

create table if not exists public.swipes (
  id uuid primary key default gen_random_uuid(),
  actor_profile_id uuid not null references public.profiles(id) on delete cascade,
  target_profile_id uuid not null references public.profiles(id) on delete cascade,
  decision text not null check (decision in ('interested','uninterested')),
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  check (actor_profile_id <> target_profile_id),
  unique (actor_profile_id, target_profile_id)
);
create index if not exists swipes_target_decision_idx
  on public.swipes(target_profile_id, decision, updated_at desc);

-- A pair may have historical ended matches, but only one active match.
alter table public.conversations
  drop constraint if exists conversations_participant_a_participant_b_key;

create table if not exists public.matches (
  id uuid primary key default gen_random_uuid(),
  profile_a uuid not null references public.profiles(id) on delete cascade,
  profile_b uuid not null references public.profiles(id) on delete cascade,
  conversation_id uuid not null unique references public.conversations(id) on delete restrict,
  status text not null default 'active' check (status in ('active','ended')),
  matched_at timestamptz not null default now(),
  ended_at timestamptz,
  ended_by_profile_id uuid references public.profiles(id) on delete set null,
  end_reason text check (end_reason is null or char_length(end_reason) <= 500),
  check (profile_a < profile_b),
  check ((status = 'active' and ended_at is null) or (status = 'ended' and ended_at is not null))
);
create unique index if not exists matches_one_active_pair_idx
  on public.matches(profile_a, profile_b) where status = 'active';
create index if not exists matches_profile_a_idx on public.matches(profile_a, matched_at desc);
create index if not exists matches_profile_b_idx on public.matches(profile_b, matched_at desc);

create table if not exists public.admin_users (
  user_id uuid primary key references auth.users(id) on delete cascade,
  role text not null check (role in ('super_admin','moderator','support_admin')),
  is_active boolean not null default true,
  created_at timestamptz not null default now(),
  created_by uuid references auth.users(id) on delete set null
);

create table if not exists public.admin_audit_logs (
  id uuid primary key default gen_random_uuid(),
  admin_user_id uuid not null references auth.users(id) on delete restrict,
  action text not null,
  target_type text not null,
  target_id uuid,
  reason text not null check (char_length(trim(reason)) between 5 and 1000),
  metadata jsonb not null default '{}'::jsonb,
  created_at timestamptz not null default now()
);
create index if not exists admin_audit_logs_created_idx on public.admin_audit_logs(created_at desc);
create index if not exists admin_audit_logs_target_idx on public.admin_audit_logs(target_type, target_id, created_at desc);

create table if not exists public.moderation_actions (
  id uuid primary key default gen_random_uuid(),
  admin_user_id uuid not null references auth.users(id) on delete restrict,
  profile_id uuid not null references public.profiles(id) on delete cascade,
  action text not null check (action in ('verified','hidden','suspended','restored','restricted','unrestricted','photo_approved','photo_rejected')),
  reason text not null check (char_length(trim(reason)) between 5 and 1000),
  created_at timestamptz not null default now()
);
create index if not exists moderation_actions_profile_idx
  on public.moderation_actions(profile_id, created_at desc);

create table if not exists public.user_restrictions (
  profile_id uuid primary key references public.profiles(id) on delete cascade,
  can_discover boolean not null default true,
  can_like boolean not null default true,
  can_chat boolean not null default true,
  daily_swipe_limit integer not null default 100 check (daily_swipe_limit between 0 and 10000),
  daily_message_limit integer not null default 100 check (daily_message_limit between 0 and 10000),
  max_active_matches integer not null default 100 check (max_active_matches between 0 and 10000),
  expires_at timestamptz,
  reason text not null check (char_length(trim(reason)) between 5 and 1000),
  updated_by uuid not null references auth.users(id) on delete restrict,
  updated_at timestamptz not null default now()
);

create table if not exists public.platform_settings (
  setting_key text primary key,
  setting_value jsonb not null,
  updated_by uuid references auth.users(id) on delete set null,
  updated_at timestamptz not null default now()
);
insert into public.platform_settings(setting_key, setting_value)
values
  ('registration_policy', '{"mode":"not_configured"}'::jsonb),
  ('discovery_policy', '{"mode":"not_configured"}'::jsonb),
  ('chat_retention_days_after_match_end', 'null'::jsonb)
on conflict (setting_key) do nothing;

alter table public.swipes enable row level security;
alter table public.matches enable row level security;
alter table public.admin_users enable row level security;
alter table public.admin_audit_logs enable row level security;
alter table public.moderation_actions enable row level security;
alter table public.user_restrictions enable row level security;
alter table public.platform_settings enable row level security;

-- Swipe rows are not client-readable: each user's one-sided like remains private.
revoke all on public.swipes, public.matches, public.admin_users,
  public.admin_audit_logs, public.moderation_actions,
  public.user_restrictions, public.platform_settings
from anon, authenticated;

-- No client may create conversations or messages directly.
revoke insert, update, delete on public.conversations from authenticated;
revoke insert, update, delete on public.messages from authenticated;

-- Existing notifications support the old flow; retain those values while adding match events.
alter table public.notifications drop constraint if exists notifications_kind_check;
alter table public.notifications add constraint notifications_kind_check
  check (kind in (
    'interest_received','interest_accepted','interest_declined','new_message','profile_update',
    'match_created','match_ended','profile_suspended'
  ));

create or replace function public.is_active_admin()
returns boolean
language sql stable security definer
set search_path = public, pg_temp
as $$
  select exists (
    select 1 from public.admin_users a
    where a.user_id = auth.uid() and a.is_active = true
  );
$$;

create or replace function public.has_admin_role(p_roles text[])
returns boolean
language sql stable security definer
set search_path = public, pg_temp
as $$
  select exists (
    select 1 from public.admin_users a
    where a.user_id = auth.uid() and a.is_active = true and a.role = any(p_roles)
  );
$$;

create or replace function public.write_admin_audit(
  p_action text, p_target_type text, p_target_id uuid, p_reason text, p_metadata jsonb default '{}'::jsonb
)
returns uuid
language plpgsql security definer
set search_path = public, pg_temp
as $$
declare v_id uuid;
begin
  if not public.is_active_admin() then raise exception 'Admin access required'; end if;
  if p_reason is null or char_length(trim(p_reason)) < 5 then
    raise exception 'A moderation reason of at least 5 characters is required';
  end if;
  insert into public.admin_audit_logs(admin_user_id, action, target_type, target_id, reason, metadata)
  values (auth.uid(), p_action, p_target_type, p_target_id, trim(p_reason), coalesce(p_metadata, '{}'::jsonb))
  returning id into v_id;
  return v_id;
end;
$$;

-- Record or change the current decision. Mutual interest creates a fresh match and chat.
create or replace function public.record_swipe(
  p_profile_id uuid,
  p_target_profile_id uuid,
  p_decision text
)
returns jsonb
language plpgsql security definer
set search_path = public, pg_temp
as $$
declare
  v_pair_a uuid;
  v_pair_b uuid;
  v_reciprocal boolean;
  v_match_id uuid;
  v_conversation_id uuid;
  v_existing_active boolean;
  v_limit integer;
  v_used integer;
  v_active_matches integer;
begin
  if auth.uid() is null or not public.owns_profile(p_profile_id) then
    raise exception 'Not authorized to act for this profile';
  end if;
  if p_decision not in ('interested','uninterested') then
    raise exception 'Decision must be interested or uninterested';
  end if;
  if p_profile_id = p_target_profile_id then raise exception 'Cannot swipe on yourself'; end if;

  v_pair_a := least(p_profile_id, p_target_profile_id);
  v_pair_b := greatest(p_profile_id, p_target_profile_id);

  -- Deterministic row-lock order serializes opposite-direction swipes.
  perform 1 from public.profiles
  where id in (v_pair_a, v_pair_b)
  order by id
  for update;

  if not exists (
    select 1 from public.profiles p
    where p.id = p_profile_id and p.profile_status = 'active'
  ) then raise exception 'Your profile is not active'; end if;
  if not exists (
    select 1 from public.profiles p
    where p.id = p_target_profile_id and p.profile_status = 'active'
  ) then raise exception 'Profile is unavailable'; end if;
  if exists (
    select 1 from public.blocks b
    where (b.blocker_profile_id = p_profile_id and b.blocked_profile_id = p_target_profile_id)
       or (b.blocker_profile_id = p_target_profile_id and b.blocked_profile_id = p_profile_id)
  ) then raise exception 'This profile is unavailable'; end if;

  if exists (
    select 1 from public.user_restrictions r
    where r.profile_id = p_profile_id and (r.expires_at is null or r.expires_at > now())
      and (not r.can_discover or not r.can_like)
  ) and p_decision = 'interested' then
    raise exception 'Your profile is currently restricted from liking';
  end if;

  select coalesce(r.daily_swipe_limit, 100) into v_limit
  from public.user_restrictions r
  where r.profile_id = p_profile_id and (r.expires_at is null or r.expires_at > now());
  if v_limit is null then v_limit := 100; end if;
  select count(*) into v_used from public.swipes s
  where s.actor_profile_id = p_profile_id and s.updated_at >= date_trunc('day', now());
  if v_used >= v_limit then raise exception 'Daily swipe limit reached'; end if;

  insert into public.swipes(actor_profile_id, target_profile_id, decision)
  values (p_profile_id, p_target_profile_id, p_decision)
  on conflict (actor_profile_id, target_profile_id)
  do update set decision = excluded.decision, updated_at = now();

  if p_decision = 'uninterested' then
    update public.matches m
    set status = 'ended', ended_at = now(), ended_by_profile_id = p_profile_id,
        end_reason = 'A participant withdrew interest'
    where m.profile_a = v_pair_a and m.profile_b = v_pair_b and m.status = 'active'
    returning m.id, m.conversation_id into v_match_id, v_conversation_id;

    if v_match_id is not null then
      insert into public.notifications(recipient_profile_id, actor_profile_id, kind, title, body)
      values (p_target_profile_id, p_profile_id, 'match_ended',
        'Match ended', 'This match is no longer active.');
      return jsonb_build_object('decision', p_decision, 'matched', false, 'match_ended', true);
    end if;
    return jsonb_build_object('decision', p_decision, 'matched', false, 'match_ended', false);
  end if;

  select exists (
    select 1 from public.swipes s
    where s.actor_profile_id = p_target_profile_id
      and s.target_profile_id = p_profile_id
      and s.decision = 'interested'
  ) into v_reciprocal;

  if not v_reciprocal then
    return jsonb_build_object('decision', p_decision, 'matched', false, 'match_ended', false);
  end if;

  select exists (
    select 1 from public.matches m
    where m.profile_a = v_pair_a and m.profile_b = v_pair_b and m.status = 'active'
  ) into v_existing_active;
  if v_existing_active then
    select m.id, m.conversation_id into v_match_id, v_conversation_id
    from public.matches m
    where m.profile_a = v_pair_a and m.profile_b = v_pair_b and m.status = 'active';
    return jsonb_build_object('decision', p_decision, 'matched', true,
      'match_id', v_match_id, 'conversation_id', v_conversation_id);
  end if;

  select count(*) into v_active_matches
  from public.matches m where m.status = 'active'
    and (m.profile_a = p_profile_id or m.profile_b = p_profile_id);
  select coalesce(r.max_active_matches, 100) into v_limit
  from public.user_restrictions r
  where r.profile_id = p_profile_id and (r.expires_at is null or r.expires_at > now());
  if v_limit is null then v_limit := 100; end if;
  if v_active_matches >= v_limit then raise exception 'Maximum active matches reached'; end if;

  insert into public.conversations(participant_a, participant_b)
  values (v_pair_a, v_pair_b)
  returning id into v_conversation_id;

  insert into public.matches(profile_a, profile_b, conversation_id)
  values (v_pair_a, v_pair_b, v_conversation_id)
  returning id into v_match_id;

  insert into public.notifications(recipient_profile_id, actor_profile_id, kind, title, body)
  values
    (p_profile_id, p_target_profile_id, 'match_created', 'You have a match', 'You both expressed interest. You can now chat.'),
    (p_target_profile_id, p_profile_id, 'match_created', 'You have a match', 'You both expressed interest. You can now chat.');

  return jsonb_build_object('decision', p_decision, 'matched', true,
    'match_id', v_match_id, 'conversation_id', v_conversation_id);
end;
$$;

-- Messages are sent only by this RPC, never by direct client INSERT.
create or replace function public.send_match_message(
  p_profile_id uuid,
  p_conversation_id uuid,
  p_body text
)
returns uuid
language plpgsql security definer
set search_path = public, pg_temp
as $$
declare
  v_message_id uuid;
  v_recipient uuid;
  v_limit integer;
  v_used integer;
begin
  if auth.uid() is null or not public.owns_profile(p_profile_id) then
    raise exception 'Not authorized to send from this profile';
  end if;
  if p_body is null or char_length(trim(p_body)) not between 1 and 4000 then
    raise exception 'Message must contain between 1 and 4000 characters';
  end if;
  if exists (
    select 1 from public.user_restrictions r
    where r.profile_id = p_profile_id and (r.expires_at is null or r.expires_at > now())
      and not r.can_chat
  ) then raise exception 'Messaging is currently restricted'; end if;

  select case when c.participant_a = p_profile_id then c.participant_b else c.participant_a end
  into v_recipient
  from public.conversations c
  join public.matches m on m.conversation_id = c.id and m.status = 'active'
  where c.id = p_conversation_id
    and (c.participant_a = p_profile_id or c.participant_b = p_profile_id)
    and not exists (
      select 1 from public.blocks b
      where (b.blocker_profile_id = c.participant_a and b.blocked_profile_id = c.participant_b)
         or (b.blocker_profile_id = c.participant_b and b.blocked_profile_id = c.participant_a)
    );
  if v_recipient is null then raise exception 'Conversation is unavailable'; end if;

  select coalesce(r.daily_message_limit, 100) into v_limit
  from public.user_restrictions r
  where r.profile_id = p_profile_id and (r.expires_at is null or r.expires_at > now());
  if v_limit is null then v_limit := 100; end if;
  select count(*) into v_used from public.messages m
  where m.sender_profile_id = p_profile_id and m.created_at >= date_trunc('day', now());
  if v_used >= v_limit then raise exception 'Daily message limit reached'; end if;

  insert into public.messages(conversation_id, sender_profile_id, body)
  values (p_conversation_id, p_profile_id, trim(p_body))
  returning id into v_message_id;

  update public.conversations set last_message_at = now() where id = p_conversation_id;
  insert into public.notifications(recipient_profile_id, actor_profile_id, kind, title, body)
  values (v_recipient, p_profile_id, 'new_message', 'New message', 'You received a new message.');

  return v_message_id;
end;
$$;

-- Participant reads are allowed only while the corresponding match is active.
drop policy if exists conversations_select on public.conversations;
create policy conversations_select on public.conversations for select to authenticated
using (
  (public.owns_profile(participant_a) or public.owns_profile(participant_b))
  and exists (
    select 1 from public.matches m where m.conversation_id = id and m.status = 'active'
  )
  and not exists (
    select 1 from public.blocks b
    where (b.blocker_profile_id = participant_a and b.blocked_profile_id = participant_b)
       or (b.blocker_profile_id = participant_b and b.blocked_profile_id = participant_a)
  )
);

drop policy if exists messages_select on public.messages;
create policy messages_select on public.messages for select to authenticated
using (
  exists (
    select 1 from public.conversations c
    join public.matches m on m.conversation_id = c.id and m.status = 'active'
    where c.id = conversation_id
      and (public.owns_profile(c.participant_a) or public.owns_profile(c.participant_b))
      and not exists (
        select 1 from public.blocks b
        where (b.blocker_profile_id = c.participant_a and b.blocked_profile_id = c.participant_b)
           or (b.blocker_profile_id = c.participant_b and b.blocked_profile_id = c.participant_a)
      )
  )
);
drop policy if exists messages_insert on public.messages;
revoke insert, update, delete on public.messages from authenticated;

-- Keep admin-only tables inaccessible directly; all access is through checked RPCs.
revoke all on function public.record_swipe(uuid,uuid,text) from public, anon;
revoke all on function public.send_match_message(uuid,uuid,text) from public, anon;
revoke all on function public.is_active_admin() from public, anon;
revoke all on function public.has_admin_role(text[]) from public, anon;
revoke all on function public.write_admin_audit(text,text,uuid,text,jsonb) from public, anon;
grant execute on function public.record_swipe(uuid,uuid,text) to authenticated;
grant execute on function public.send_match_message(uuid,uuid,text) to authenticated;
grant execute on function public.is_active_admin() to authenticated;
grant execute on function public.has_admin_role(text[]) to authenticated;

create or replace function public.admin_list_profiles(
  p_reason text, p_status text default null, p_search text default null,
  p_limit integer default 50, p_offset integer default 0
)
returns table (
  profile_id uuid, display_name text, age smallint, community text, city text,
  profile_status text, is_verified boolean, created_at timestamptz
)
language plpgsql security definer
set search_path = public, pg_temp
as $$
begin
  if not public.has_admin_role(array['super_admin','moderator','support_admin']) then
    raise exception 'Admin access required';
  end if;
  perform public.write_admin_audit('profiles.list','profiles',null,p_reason,
    jsonb_build_object('status',p_status,'search',p_search,'limit',least(greatest(p_limit,1),100)));
  return query
  select p.id,p.display_name,p.age,p.community,p.city,p.profile_status,p.is_verified,p.created_at
  from public.profiles p
  where (p_status is null or p.profile_status = p_status)
    and (p_search is null or p.display_name ilike '%'||p_search||'%' or p.city ilike '%'||p_search||'%')
  order by p.created_at desc
  limit least(greatest(p_limit,1),100) offset greatest(p_offset,0);
end;
$$;

create or replace function public.admin_list_swipes(
  p_reason text, p_decision text default null, p_limit integer default 100, p_offset integer default 0
)
returns table (
  swipe_id uuid, actor_profile_id uuid, actor_name text, target_profile_id uuid,
  target_name text, decision text, updated_at timestamptz
)
language plpgsql security definer
set search_path = public, pg_temp
as $$
begin
  if not public.has_admin_role(array['super_admin','moderator']) then raise exception 'Moderator access required'; end if;
  perform public.write_admin_audit('swipes.list','swipes',null,p_reason,jsonb_build_object('decision',p_decision));
  return query
  select s.id,s.actor_profile_id,a.display_name,s.target_profile_id,t.display_name,s.decision,s.updated_at
  from public.swipes s
  join public.profiles a on a.id=s.actor_profile_id
  join public.profiles t on t.id=s.target_profile_id
  where p_decision is null or s.decision=p_decision
  order by s.updated_at desc
  limit least(greatest(p_limit,1),200) offset greatest(p_offset,0);
end;
$$;

create or replace function public.admin_list_matches(
  p_reason text, p_status text default null, p_limit integer default 100, p_offset integer default 0
)
returns table (
  match_id uuid, profile_a uuid, profile_a_name text, profile_b uuid,
  profile_b_name text, status text, matched_at timestamptz, ended_at timestamptz,
  conversation_id uuid
)
language plpgsql security definer
set search_path = public, pg_temp
as $$
begin
  if not public.has_admin_role(array['super_admin','moderator','support_admin']) then raise exception 'Admin access required'; end if;
  perform public.write_admin_audit('matches.list','matches',null,p_reason,jsonb_build_object('status',p_status));
  return query
  select m.id,m.profile_a,a.display_name,m.profile_b,b.display_name,m.status,m.matched_at,m.ended_at,m.conversation_id
  from public.matches m
  join public.profiles a on a.id=m.profile_a
  join public.profiles b on b.id=m.profile_b
  where p_status is null or m.status=p_status
  order by m.matched_at desc
  limit least(greatest(p_limit,1),200) offset greatest(p_offset,0);
end;
$$;

create or replace function public.admin_get_chat_messages(
  p_conversation_id uuid, p_reason text, p_limit integer default 100, p_before timestamptz default null
)
returns table (
  message_id uuid, sender_profile_id uuid, sender_name text, body text, created_at timestamptz
)
language plpgsql security definer
set search_path = public, pg_temp
as $$
begin
  if not public.has_admin_role(array['super_admin','moderator']) then raise exception 'Moderator access required'; end if;
  if not exists (select 1 from public.conversations c where c.id=p_conversation_id) then
    raise exception 'Conversation not found';
  end if;
  perform public.write_admin_audit('chat.read','conversation',p_conversation_id,p_reason,
    jsonb_build_object('limit',least(greatest(p_limit,1),200),'before',p_before));
  return query
  select m.id,m.sender_profile_id,p.display_name,m.body,m.created_at
  from public.messages m join public.profiles p on p.id=m.sender_profile_id
  where m.conversation_id=p_conversation_id and (p_before is null or m.created_at<p_before)
  order by m.created_at desc
  limit least(greatest(p_limit,1),200);
end;
$$;

create or replace function public.admin_set_profile_status(
  p_profile_id uuid, p_status text, p_reason text
)
returns void
language plpgsql security definer
set search_path = public, pg_temp
as $$
begin
  if not public.has_admin_role(array['super_admin','moderator']) then raise exception 'Moderator access required'; end if;
  if p_status not in ('active','hidden','suspended') then raise exception 'Invalid profile status'; end if;
  update public.profiles set profile_status=p_status, updated_at=now() where id=p_profile_id;
  if not found then raise exception 'Profile not found'; end if;
  insert into public.moderation_actions(admin_user_id,profile_id,action,reason)
  values(auth.uid(),p_profile_id,
    case p_status when 'active' then 'restored' when 'hidden' then 'hidden' else 'suspended' end,
    trim(p_reason));
  perform public.write_admin_audit('profile.status.update','profile',p_profile_id,p_reason,
    jsonb_build_object('status',p_status));
end;
$$;

create or replace function public.admin_set_profile_restrictions(
  p_profile_id uuid, p_can_discover boolean, p_can_like boolean, p_can_chat boolean,
  p_daily_swipe_limit integer, p_daily_message_limit integer, p_max_active_matches integer,
  p_expires_at timestamptz, p_reason text
)
returns void
language plpgsql security definer
set search_path = public, pg_temp
as $$
begin
  if not public.has_admin_role(array['super_admin','moderator']) then raise exception 'Moderator access required'; end if;
  insert into public.user_restrictions(
    profile_id,can_discover,can_like,can_chat,daily_swipe_limit,daily_message_limit,
    max_active_matches,expires_at,reason,updated_by,updated_at
  ) values (
    p_profile_id,p_can_discover,p_can_like,p_can_chat,p_daily_swipe_limit,
    p_daily_message_limit,p_max_active_matches,p_expires_at,trim(p_reason),auth.uid(),now()
  )
  on conflict(profile_id) do update set
    can_discover=excluded.can_discover,can_like=excluded.can_like,can_chat=excluded.can_chat,
    daily_swipe_limit=excluded.daily_swipe_limit,daily_message_limit=excluded.daily_message_limit,
    max_active_matches=excluded.max_active_matches,expires_at=excluded.expires_at,
    reason=excluded.reason,updated_by=excluded.updated_by,updated_at=now();
  perform public.write_admin_audit('profile.restrictions.update','profile',p_profile_id,p_reason,
    jsonb_build_object('can_discover',p_can_discover,'can_like',p_can_like,'can_chat',p_can_chat,
      'daily_swipe_limit',p_daily_swipe_limit,'daily_message_limit',p_daily_message_limit,
      'max_active_matches',p_max_active_matches,'expires_at',p_expires_at));
end;
$$;

-- Admin review functions may update moderation fields; regular users cannot.
create or replace function public.protect_photo_moderation_fields()
returns trigger language plpgsql set search_path = public, pg_temp
as $$
begin
  if auth.uid() is not null and not public.is_active_admin() then
    if tg_op='INSERT' then
      new.moderation_status := 'pending';
    elsif new.moderation_status is distinct from old.moderation_status then
      raise exception 'Photo moderation status can only be changed by an administrator';
    end if;
  end if;
  return new;
end;
$$;

create or replace function public.protect_profile_verification()
returns trigger language plpgsql set search_path = public, pg_temp
as $$
begin
  if auth.uid() is not null and not public.is_active_admin() then
    if tg_op='INSERT' then
      new.is_verified := false;
    elsif new.is_verified is distinct from old.is_verified then
      raise exception 'Verification status can only be changed by an administrator';
    end if;
  end if;
  return new;
end;
$$;

create or replace function public.admin_review_photo(
  p_photo_id uuid, p_status text, p_reason text
)
returns void
language plpgsql security definer
set search_path = public, pg_temp
as $$
declare v_profile_id uuid;
begin
  if not public.has_admin_role(array['super_admin','moderator']) then raise exception 'Moderator access required'; end if;
  if p_status not in ('approved','rejected') then raise exception 'Invalid photo moderation status'; end if;
  update public.profile_photos set moderation_status=p_status
  where id=p_photo_id returning profile_id into v_profile_id;
  if v_profile_id is null then raise exception 'Photo not found'; end if;
  insert into public.moderation_actions(admin_user_id,profile_id,action,reason)
  values(auth.uid(),v_profile_id,case p_status when 'approved' then 'photo_approved' else 'photo_rejected' end,trim(p_reason));
  perform public.write_admin_audit('photo.review','profile_photo',p_photo_id,p_reason,jsonb_build_object('status',p_status));
end;
$$;

-- Optional manual creation is tied to an already-existing Auth account; no anonymous
-- or unowned profiles are created through this function.
create or replace function public.admin_create_profile(
  p_account_user_id uuid, p_display_name text, p_gender text, p_age smallint,
  p_community text, p_city text, p_reason text
)
returns uuid
language plpgsql security definer
set search_path = public, pg_temp
as $$
declare v_profile_id uuid;
begin
  if not public.has_admin_role(array['super_admin','moderator','support_admin']) then raise exception 'Admin access required'; end if;
  if p_display_name is null or char_length(trim(p_display_name)) not between 2 and 100 then raise exception 'Invalid display name'; end if;
  if p_gender not in ('woman','man','non_binary','prefer_not_to_say') then raise exception 'Invalid gender value'; end if;
  if p_age not between 18 and 100 then raise exception 'Profiles must be for adults aged 18 or above'; end if;
  if not exists(select 1 from auth.users u where u.id=p_account_user_id) then raise exception 'Auth account not found'; end if;
  insert into public.profiles(account_user_id,display_name,gender,age,community,city,profile_status)
  values(p_account_user_id,trim(p_display_name),p_gender,p_age,p_community,p_city,'draft')
  returning id into v_profile_id;
  perform public.write_admin_audit('profile.create','profile',v_profile_id,p_reason,
    jsonb_build_object('account_user_id',p_account_user_id));
  return v_profile_id;
end;
$$;

-- Restrict all privileged RPCs to authenticated callers; each performs its own role check.
revoke all on function public.admin_list_profiles(text,text,text,integer,integer) from public,anon;
revoke all on function public.admin_list_swipes(text,text,integer,integer) from public,anon;
revoke all on function public.admin_list_matches(text,text,integer,integer) from public,anon;
revoke all on function public.admin_get_chat_messages(uuid,text,integer,timestamptz) from public,anon;
revoke all on function public.admin_set_profile_status(uuid,text,text) from public,anon;
revoke all on function public.admin_set_profile_restrictions(uuid,boolean,boolean,boolean,integer,integer,integer,timestamptz,text) from public,anon;
revoke all on function public.admin_review_photo(uuid,text,text) from public,anon;
revoke all on function public.admin_create_profile(uuid,text,text,smallint,text,text,text) from public,anon;

grant execute on function public.admin_list_profiles(text,text,text,integer,integer) to authenticated;
grant execute on function public.admin_list_swipes(text,text,integer,integer) to authenticated;
grant execute on function public.admin_list_matches(text,text,integer,integer) to authenticated;
grant execute on function public.admin_get_chat_messages(uuid,text,integer,timestamptz) to authenticated;
grant execute on function public.admin_set_profile_status(uuid,text,text) to authenticated;
grant execute on function public.admin_set_profile_restrictions(uuid,boolean,boolean,boolean,integer,integer,integer,timestamptz,text) to authenticated;
grant execute on function public.admin_review_photo(uuid,text,text) to authenticated;
grant execute on function public.admin_create_profile(uuid,text,text,smallint,text,text,text) to authenticated;

-- Helper execute grants. This function reveals only an authorization boolean.
grant execute on function public.has_admin_role(text[]) to authenticated;
revoke all on function public.write_admin_audit(text,text,uuid,text,jsonb) from public,anon,authenticated;

