-- Bhawsar Shadi: grants and participant-safe read paths needed by the live app.
-- Apply after migrations 001-007 on staging, then run RLS tests.

-- Keep raw profile table reads owner-only, but grant the SQL privilege needed for
-- the owner-only policy and for policy expressions on related rows.
grant select on public.profiles to authenticated;
drop policy if exists profiles_select on public.profiles;
create policy profiles_select on public.profiles for select to authenticated
using (public.owns_profile(id));

-- Policy expressions must not require clients to read another user's profile row.
create or replace function public.is_active_profile(p_profile_id uuid)
returns boolean
language sql stable security definer
set search_path = public, pg_temp
as $$
  select exists (
    select 1 from public.profiles p
    where p.id=p_profile_id and p.profile_status='active'
  );
$$;
revoke all on function public.is_active_profile(uuid) from public,anon;
grant execute on function public.is_active_profile(uuid) to authenticated;

drop policy if exists photos_select on public.profile_photos;
create policy photos_select on public.profile_photos for select to authenticated
using (
  public.owns_profile(profile_id)
  or (
    moderation_status='approved'
    and not public.is_blocked_for_current_user(profile_id)
    and public.is_active_profile(profile_id)
    and (
      visibility='discoverable'
      or (
        visibility='connections'
        and exists (
          select 1 from public.profiles mine
          where mine.account_user_id=auth.uid()
            and public.are_connected(mine.id,profile_id)
        )
      )
    )
  )
);

drop policy if exists profile_photo_read_authorized on storage.objects;
create policy profile_photo_read_authorized on storage.objects for select to authenticated
using (
  bucket_id='profile-photos'
  and exists (
    select 1 from public.profile_photos ph
    where ph.storage_path=name
      and (
        public.owns_profile(ph.profile_id)
        or (
          ph.moderation_status='approved'
          and not public.is_blocked_for_current_user(ph.profile_id)
          and public.is_active_profile(ph.profile_id)
          and (
            ph.visibility='discoverable'
            or (
              ph.visibility='connections'
              and exists (
                select 1 from public.profiles mine
                where mine.account_user_id=auth.uid()
                  and public.are_connected(mine.id,ph.profile_id)
              )
            )
          )
        )
      )
  )
);

-- Participants can read only matches involving a profile owned by their account.
-- Ended match metadata remains visible to participants; ended chat remains hidden.
drop policy if exists matches_select_participant on public.matches;
create policy matches_select_participant on public.matches for select to authenticated
using (public.owns_profile(profile_a) or public.owns_profile(profile_b));
grant select on public.matches to authenticated;

create or replace function public.get_my_matches(p_profile_id uuid)
returns table (
  match_id uuid,
  other_profile_id uuid,
  other_display_name text,
  other_age smallint,
  other_city text,
  other_community text,
  conversation_id uuid,
  match_status text,
  matched_at timestamptz,
  ended_at timestamptz
)
language plpgsql stable security definer
set search_path = public, pg_temp
as $$
begin
  if auth.uid() is null or not public.owns_profile(p_profile_id) then
    raise exception 'Not authorized';
  end if;
  return query
  select
    m.id,
    case when m.profile_a=p_profile_id then m.profile_b else m.profile_a end,
    other.display_name,other.age,other.city,other.community,
    m.conversation_id,m.status,m.matched_at,m.ended_at
  from public.matches m
  join public.profiles other
    on other.id=case when m.profile_a=p_profile_id then m.profile_b else m.profile_a end
  where m.profile_a=p_profile_id or m.profile_b=p_profile_id
  order by m.matched_at desc;
end;
$$;
revoke all on function public.get_my_matches(uuid) from public,anon;
grant execute on function public.get_my_matches(uuid) to authenticated;

-- The profile owner is not permitted to set moderator-controlled states through
-- direct UPDATE. Existing trigger allows self-hide only; admins use role-checked RPCs.
