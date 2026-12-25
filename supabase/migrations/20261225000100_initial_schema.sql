-- Bhawsar Shadi MVP schema
-- Apply to a NEW Supabase project using the SQL Editor or Supabase CLI.
-- Review policies and test with two separate user accounts before onboarding real users.

create extension if not exists pgcrypto;

create table if not exists public.profiles (
  id uuid primary key default gen_random_uuid(),
  account_user_id uuid not null references auth.users(id) on delete cascade,
  profile_for text not null default 'self'
    check (profile_for in ('self','son','daughter','brother','sister','relative')),
  display_name text not null,
  gender text not null check (gender in ('woman','man','non_binary','prefer_not_to_say')),
  age smallint not null check (age between 18 and 100),
  height_cm smallint check (height_cm between 120 and 230),
  marital_status text,
  community text,
  sub_community text,
  mother_tongue text,
  city text,
  state text,
  native_place text,
  education_level text,
  education_detail text,
  occupation text,
  income_range text,
  about text check (char_length(about) <= 2000),
  family_summary text check (char_length(family_summary) <= 1500),
  profile_status text not null default 'draft'
    check (profile_status in ('draft','active','hidden','suspended')),
  is_verified boolean not null default false,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create index if not exists profiles_discovery_idx
  on public.profiles (profile_status, gender, age, city, created_at desc);
create index if not exists profiles_owner_idx on public.profiles(account_user_id);

create table if not exists public.profile_private (
  profile_id uuid primary key references public.profiles(id) on delete cascade,
  contact_name text,
  contact_phone text,
  contact_email text,
  date_of_birth date,
  exact_income numeric(14,2),
  private_notes text,
  updated_at timestamptz not null default now()
);

create table if not exists public.partner_preferences (
  profile_id uuid primary key references public.profiles(id) on delete cascade,
  min_age smallint check (min_age between 18 and 100),
  max_age smallint check (max_age between 18 and 100),
  min_height_cm smallint,
  max_height_cm smallint,
  preferred_genders text[] not null default '{}',
  marital_statuses text[] not null default '{}',
  communities text[] not null default '{}',
  sub_communities text[] not null default '{}',
  cities text[] not null default '{}',
  states text[] not null default '{}',
  education_levels text[] not null default '{}',
  occupations text[] not null default '{}',
  income_ranges text[] not null default '{}',
  updated_at timestamptz not null default now(),
  check (min_age is null or max_age is null or min_age <= max_age),
  check (min_height_cm is null or max_height_cm is null or min_height_cm <= max_height_cm)
);

create table if not exists public.profile_photos (
  id uuid primary key default gen_random_uuid(),
  profile_id uuid not null references public.profiles(id) on delete cascade,
  storage_path text not null unique,
  visibility text not null default 'discoverable'
    check (visibility in ('discoverable','connections','private')),
  moderation_status text not null default 'pending'
    check (moderation_status in ('pending','approved','rejected')),
  is_primary boolean not null default false,
  sort_order smallint not null default 0,
  created_at timestamptz not null default now()
);
create index if not exists profile_photos_profile_idx
  on public.profile_photos(profile_id, moderation_status, sort_order);

create table if not exists public.interests (
  id uuid primary key default gen_random_uuid(),
  sender_profile_id uuid not null references public.profiles(id) on delete cascade,
  receiver_profile_id uuid not null references public.profiles(id) on delete cascade,
  status text not null default 'pending'
    check (status in ('pending','accepted','declined','cancelled')),
  message text check (char_length(message) <= 500),
  created_at timestamptz not null default now(),
  responded_at timestamptz,
  check (sender_profile_id <> receiver_profile_id),
  unique(sender_profile_id, receiver_profile_id)
);
create index if not exists interests_receiver_idx
  on public.interests(receiver_profile_id, status, created_at desc);
create index if not exists interests_sender_idx
  on public.interests(sender_profile_id, status, created_at desc);

create table if not exists public.shortlists (
  owner_profile_id uuid not null references public.profiles(id) on delete cascade,
  saved_profile_id uuid not null references public.profiles(id) on delete cascade,
  created_at timestamptz not null default now(),
  primary key(owner_profile_id, saved_profile_id),
  check(owner_profile_id <> saved_profile_id)
);

create table if not exists public.profile_skips (
  viewer_profile_id uuid not null references public.profiles(id) on delete cascade,
  skipped_profile_id uuid not null references public.profiles(id) on delete cascade,
  created_at timestamptz not null default now(),
  primary key(viewer_profile_id, skipped_profile_id),
  check(viewer_profile_id <> skipped_profile_id)
);

create table if not exists public.blocks (
  blocker_profile_id uuid not null references public.profiles(id) on delete cascade,
  blocked_profile_id uuid not null references public.profiles(id) on delete cascade,
  created_at timestamptz not null default now(),
  primary key(blocker_profile_id, blocked_profile_id),
  check(blocker_profile_id <> blocked_profile_id)
);

create table if not exists public.reports (
  id uuid primary key default gen_random_uuid(),
  reporter_profile_id uuid not null references public.profiles(id) on delete cascade,
  reported_profile_id uuid not null references public.profiles(id) on delete cascade,
  reason text not null check (reason in ('fake_profile','harassment','inappropriate_photo','spam','fraud','other')),
  details text check (char_length(details) <= 2000),
  status text not null default 'open' check (status in ('open','reviewing','resolved','dismissed')),
  created_at timestamptz not null default now(),
  check(reporter_profile_id <> reported_profile_id)
);

create table if not exists public.conversations (
  id uuid primary key default gen_random_uuid(),
  participant_a uuid not null references public.profiles(id) on delete cascade,
  participant_b uuid not null references public.profiles(id) on delete cascade,
  created_at timestamptz not null default now(),
  last_message_at timestamptz,
  check(participant_a < participant_b),
  unique(participant_a, participant_b)
);

create table if not exists public.messages (
  id uuid primary key default gen_random_uuid(),
  conversation_id uuid not null references public.conversations(id) on delete cascade,
  sender_profile_id uuid not null references public.profiles(id) on delete cascade,
  body text not null check (char_length(body) between 1 and 4000),
  created_at timestamptz not null default now(),
  read_at timestamptz
);
create index if not exists messages_conversation_idx
  on public.messages(conversation_id, created_at desc);

create table if not exists public.notifications (
  id uuid primary key default gen_random_uuid(),
  recipient_profile_id uuid not null references public.profiles(id) on delete cascade,
  actor_profile_id uuid references public.profiles(id) on delete set null,
  kind text not null check (kind in ('interest_received','interest_accepted','interest_declined','new_message','profile_update')),
  title text not null,
  body text,
  data jsonb not null default '{}'::jsonb,
  read_at timestamptz,
  created_at timestamptz not null default now()
);
create index if not exists notifications_recipient_idx
  on public.notifications(recipient_profile_id, created_at desc);

create table if not exists public.device_tokens (
  id uuid primary key default gen_random_uuid(),
  account_user_id uuid not null references auth.users(id) on delete cascade,
  fcm_token text not null unique,
  platform text not null default 'android' check (platform = 'android'),
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

-- Ownership helper: family-managed profiles are owned by the account that created them.
create or replace function public.owns_profile(p_profile_id uuid)
returns boolean
language sql stable security definer
set search_path = public
as $$
  select exists (
    select 1 from public.profiles p
    where p.id = p_profile_id and p.account_user_id = auth.uid()
  );
$$;

create or replace function public.is_blocked_for_current_user(p_profile_id uuid)
returns boolean
language sql stable security definer
set search_path = public
as $$
  select exists (
    select 1
    from public.blocks b
    join public.profiles mine on mine.id = b.blocker_profile_id
    where mine.account_user_id = auth.uid()
      and b.blocked_profile_id = p_profile_id
  ) or exists (
    select 1
    from public.blocks b
    join public.profiles mine on mine.id = b.blocked_profile_id
    where mine.account_user_id = auth.uid()
      and b.blocker_profile_id = p_profile_id
  );
$$;

create or replace function public.are_connected(p_one uuid, p_two uuid)
returns boolean
language sql stable security definer
set search_path = public
as $$
  select exists (
    select 1 from public.conversations c
    where c.participant_a = least(p_one, p_two)
      and c.participant_b = greatest(p_one, p_two)
  );
$$;

-- Every app-facing table has RLS enabled. Keep private contact data separate.
alter table public.profiles enable row level security;
alter table public.profile_private enable row level security;
alter table public.partner_preferences enable row level security;
alter table public.profile_photos enable row level security;
alter table public.interests enable row level security;
alter table public.shortlists enable row level security;
alter table public.profile_skips enable row level security;
alter table public.blocks enable row level security;
alter table public.reports enable row level security;
alter table public.conversations enable row level security;
alter table public.messages enable row level security;
alter table public.notifications enable row level security;
alter table public.device_tokens enable row level security;

-- Profiles: only active profiles are discoverable; owners can always see their own.
drop policy if exists profiles_select on public.profiles;
create policy profiles_select on public.profiles for select to authenticated
using (
  public.owns_profile(id)
  or (profile_status = 'active' and not public.is_blocked_for_current_user(id))
);
drop policy if exists profiles_insert on public.profiles;
create policy profiles_insert on public.profiles for insert to authenticated
with check (account_user_id = auth.uid());
drop policy if exists profiles_update on public.profiles;
create policy profiles_update on public.profiles for update to authenticated
using (public.owns_profile(id)) with check (public.owns_profile(id));
drop policy if exists profiles_delete on public.profiles;
create policy profiles_delete on public.profiles for delete to authenticated
using (public.owns_profile(id));

drop policy if exists profile_private_owner_all on public.profile_private;
create policy profile_private_owner_all on public.profile_private for all to authenticated
using (public.owns_profile(profile_id)) with check (public.owns_profile(profile_id));

drop policy if exists preferences_owner_all on public.partner_preferences;
create policy preferences_owner_all on public.partner_preferences for all to authenticated
using (public.owns_profile(profile_id)) with check (public.owns_profile(profile_id));

drop policy if exists photos_select on public.profile_photos;
create policy photos_select on public.profile_photos for select to authenticated
using (
  public.owns_profile(profile_id)
  or (
    moderation_status = 'approved'
    and not public.is_blocked_for_current_user(profile_id)
    and exists (
      select 1 from public.profiles p
      where p.id = profile_id and p.profile_status = 'active'
    )
    and (
      visibility = 'discoverable'
      or (visibility = 'connections' and exists (
        select 1 from public.profiles mine
        where mine.account_user_id = auth.uid()
          and public.are_connected(mine.id, profile_id)
      ))
    )
  )
);
drop policy if exists photos_owner_insert on public.profile_photos;
create policy photos_owner_insert on public.profile_photos for insert to authenticated
with check (public.owns_profile(profile_id));
drop policy if exists photos_owner_update on public.profile_photos;
create policy photos_owner_update on public.profile_photos for update to authenticated
using (public.owns_profile(profile_id)) with check (public.owns_profile(profile_id));
drop policy if exists photos_owner_delete on public.profile_photos;
create policy photos_owner_delete on public.profile_photos for delete to authenticated
using (public.owns_profile(profile_id));

drop policy if exists interests_select on public.interests;
create policy interests_select on public.interests for select to authenticated
using (public.owns_profile(sender_profile_id) or public.owns_profile(receiver_profile_id));
drop policy if exists interests_insert on public.interests;
create policy interests_insert on public.interests for insert to authenticated
with check (
  public.owns_profile(sender_profile_id)
  and exists (select 1 from public.profiles p where p.id = receiver_profile_id and p.profile_status = 'active')
  and not public.is_blocked_for_current_user(receiver_profile_id)
);
drop policy if exists interests_update on public.interests;
create policy interests_update on public.interests for update to authenticated
using (public.owns_profile(receiver_profile_id) or public.owns_profile(sender_profile_id))
with check (public.owns_profile(receiver_profile_id) or public.owns_profile(sender_profile_id));

drop policy if exists shortlist_owner_all on public.shortlists;
create policy shortlist_owner_all on public.shortlists for all to authenticated
using (public.owns_profile(owner_profile_id)) with check (public.owns_profile(owner_profile_id));
drop policy if exists skips_owner_all on public.profile_skips;
create policy skips_owner_all on public.profile_skips for all to authenticated
using (public.owns_profile(viewer_profile_id)) with check (public.owns_profile(viewer_profile_id));

drop policy if exists blocks_owner_all on public.blocks;
create policy blocks_owner_all on public.blocks for all to authenticated
using (public.owns_profile(blocker_profile_id)) with check (public.owns_profile(blocker_profile_id));
drop policy if exists reports_insert on public.reports;
create policy reports_insert on public.reports for insert to authenticated
with check (public.owns_profile(reporter_profile_id) and reporter_profile_id <> reported_profile_id);
drop policy if exists reports_select on public.reports;
create policy reports_select on public.reports for select to authenticated
using (public.owns_profile(reporter_profile_id));

drop policy if exists conversations_select on public.conversations;
create policy conversations_select on public.conversations for select to authenticated
using (public.owns_profile(participant_a) or public.owns_profile(participant_b));

drop policy if exists messages_select on public.messages;
create policy messages_select on public.messages for select to authenticated
using (
  exists (
    select 1 from public.conversations c
    where c.id = conversation_id
      and (public.owns_profile(c.participant_a) or public.owns_profile(c.participant_b))
  )
);
drop policy if exists messages_insert on public.messages;
create policy messages_insert on public.messages for insert to authenticated
with check (
  public.owns_profile(sender_profile_id)
  and exists (
    select 1 from public.conversations c
    where c.id = conversation_id
      and (c.participant_a = sender_profile_id or c.participant_b = sender_profile_id)
  )
);

drop policy if exists notifications_owner_all on public.notifications;
create policy notifications_owner_all on public.notifications for all to authenticated
using (public.owns_profile(recipient_profile_id)) with check (public.owns_profile(recipient_profile_id));

drop policy if exists device_tokens_owner_all on public.device_tokens;
create policy device_tokens_owner_all on public.device_tokens for all to authenticated
using (account_user_id = auth.uid()) with check (account_user_id = auth.uid());

-- Create a private bucket. Paths must be: <profile-uuid>/<random-file-name>.
insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values ('profile-photos', 'profile-photos', false, 3145728, array['image/jpeg','image/png','image/webp'])
on conflict (id) do update set public = false, file_size_limit = 3145728,
  allowed_mime_types = array['image/jpeg','image/png','image/webp'];

drop policy if exists profile_photo_upload_owner on storage.objects;
create policy profile_photo_upload_owner on storage.objects for insert to authenticated
with check (
  bucket_id = 'profile-photos'
  and public.owns_profile(((storage.foldername(name))[1])::uuid)
);
drop policy if exists profile_photo_read_authorized on storage.objects;
create policy profile_photo_read_authorized on storage.objects for select to authenticated
using (
  bucket_id = 'profile-photos'
  and exists (
    select 1 from public.profile_photos ph
    where ph.storage_path = name
      and (
        public.owns_profile(ph.profile_id)
        or (
          ph.moderation_status = 'approved'
          and not public.is_blocked_for_current_user(ph.profile_id)
          and exists (select 1 from public.profiles p where p.id = ph.profile_id and p.profile_status = 'active')
          and (
            ph.visibility = 'discoverable'
            or (ph.visibility = 'connections' and exists (
              select 1 from public.profiles mine
              where mine.account_user_id = auth.uid()
                and public.are_connected(mine.id, ph.profile_id)
            ))
          )
        )
      )
  )
);
drop policy if exists profile_photo_update_owner on storage.objects;
create policy profile_photo_update_owner on storage.objects for update to authenticated
using (bucket_id = 'profile-photos' and public.owns_profile(((storage.foldername(name))[1])::uuid))
with check (bucket_id = 'profile-photos' and public.owns_profile(((storage.foldername(name))[1])::uuid));
drop policy if exists profile_photo_delete_owner on storage.objects;
create policy profile_photo_delete_owner on storage.objects for delete to authenticated
using (bucket_id = 'profile-photos' and public.owns_profile(((storage.foldername(name))[1])::uuid));

-- Keep helper functions unavailable to anonymous clients.
revoke all on function public.owns_profile(uuid) from public, anon;
revoke all on function public.is_blocked_for_current_user(uuid) from public, anon;
revoke all on function public.are_connected(uuid, uuid) from public, anon;
grant execute on function public.owns_profile(uuid) to authenticated;
grant execute on function public.is_blocked_for_current_user(uuid) to authenticated;
grant execute on function public.are_connected(uuid, uuid) to authenticated;

-- Supabase Auth users can read/write their own app data through RLS.
grant select, insert, update, delete on
  public.profiles, public.profile_private, public.partner_preferences,
  public.profile_photos, public.interests, public.shortlists, public.profile_skips,
  public.blocks, public.reports, public.conversations, public.messages,
  public.notifications, public.device_tokens
to authenticated;

-- Do not grant anonymous access to matrimonial profile data.
revoke all on
  public.profiles, public.profile_private, public.partner_preferences,
  public.profile_photos, public.interests, public.shortlists, public.profile_skips,
  public.blocks, public.reports, public.conversations, public.messages,
  public.notifications, public.device_tokens
from anon;
