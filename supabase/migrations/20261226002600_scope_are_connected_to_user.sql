-- Prevent arbitrary profile-pair probing through the public SECURITY DEFINER helper.
-- The caller must own at least one of the two profile IDs being checked.
create or replace function public.are_connected(p_one uuid, p_two uuid)
returns boolean
language sql
stable
security definer
set search_path = public, pg_temp
as $$
  select
    auth.uid() is not null
    and (
      exists (
        select 1
        from public.profiles p
        where p.id = p_one
          and p.account_user_id = auth.uid()
      )
      or exists (
        select 1
        from public.profiles p
        where p.id = p_two
          and p.account_user_id = auth.uid()
      )
    )
    and exists (
      select 1
      from public.matches m
      where m.profile_a = least(p_one, p_two)
        and m.profile_b = greatest(p_one, p_two)
        and m.status = 'active'
    );
$$;

revoke all on function public.are_connected(uuid, uuid) from public, anon;
grant execute on function public.are_connected(uuid, uuid) to authenticated;
