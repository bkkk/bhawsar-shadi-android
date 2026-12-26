-- Evaluate auth.uid() once per statement instead of once per candidate row.
drop policy if exists device_tokens_owner_all on public.device_tokens;
create policy device_tokens_owner_all on public.device_tokens
for all to authenticated
using (account_user_id = (select auth.uid()))
with check (account_user_id = (select auth.uid()));

-- Retain the policy as an additional ownership guard; profile creation is RPC-only.
drop policy if exists profiles_insert on public.profiles;
create policy profiles_insert on public.profiles
for insert to authenticated
with check (account_user_id = (select auth.uid()));

drop policy if exists photos_select on public.profile_photos;
create policy photos_select on public.profile_photos
for select to authenticated
using (
  public.owns_profile(profile_id)
  or (
    moderation_status = 'approved'
    and not public.is_blocked_for_current_user(profile_id)
    and public.is_active_profile(profile_id)
    and (
      visibility = 'discoverable'
      or (
        visibility = 'connections'
        and exists (
          select 1 from public.profiles mine
          where mine.account_user_id = (select auth.uid())
            and public.are_connected(mine.id, public.profile_photos.profile_id)
        )
      )
    )
  )
);
