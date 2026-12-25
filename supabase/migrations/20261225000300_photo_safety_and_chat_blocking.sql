-- Bhawsar Shadi: close client-side photo moderation and blocked-chat gaps.
-- Apply after the initial schema and interest RPC migrations.

create or replace function public.protect_photo_moderation_fields()
returns trigger
language plpgsql
set search_path = public
as $$
begin
  -- Authenticated app clients may upload pending photos and edit their display
  -- preferences, but cannot self-approve a photo.
  if auth.uid() is not null then
    if tg_op = 'INSERT' then
      new.moderation_status := 'pending';
    elsif new.moderation_status is distinct from old.moderation_status then
      raise exception 'Photo moderation status can only be changed by an administrator';
    end if;
  end if;
  return new;
end;
$$;

drop trigger if exists protect_photo_moderation_fields on public.profile_photos;
create trigger protect_photo_moderation_fields
before insert or update on public.profile_photos
for each row execute function public.protect_photo_moderation_fields();

-- A block also removes access to existing conversations and message history.
drop policy if exists conversations_select on public.conversations;
create policy conversations_select on public.conversations for select to authenticated
using (
  (public.owns_profile(participant_a) or public.owns_profile(participant_b))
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
    where c.id = conversation_id
      and (public.owns_profile(c.participant_a) or public.owns_profile(c.participant_b))
      and not exists (
        select 1 from public.blocks b
        where (b.blocker_profile_id = c.participant_a and b.blocked_profile_id = c.participant_b)
           or (b.blocker_profile_id = c.participant_b and b.blocked_profile_id = c.participant_a)
      )
  )
);

-- App users cannot self-assign a verified badge.
create or replace function public.protect_profile_verification()
returns trigger
language plpgsql
set search_path = public
as $$
begin
  if auth.uid() is not null then
    if tg_op = 'INSERT' then
      new.is_verified := false;
    elsif new.is_verified is distinct from old.is_verified then
      raise exception 'Verification status can only be changed by an administrator';
    end if;
  end if;
  return new;
end;
$$;

drop trigger if exists protect_profile_verification on public.profiles;
create trigger protect_profile_verification
before insert or update on public.profiles
for each row execute function public.protect_profile_verification();
