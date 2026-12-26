-- Keep privileged RLS helpers out of the exposed public RPC surface.
-- Public wrappers remain SECURITY INVOKER and delegate to private SECURITY DEFINER helpers.

create schema if not exists private;
revoke all on schema private from public, anon;
grant usage on schema private to authenticated;

create or replace function private.owns_profile(p_profile_id uuid)
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
  select exists (
    select 1
    from public.profiles p
    where p.id = p_profile_id
      and p.account_user_id = auth.uid()
  );
$$;

create or replace function private.has_admin_role(p_roles text[])
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
  select exists (
    select 1
    from public.admin_users a
    where a.user_id = auth.uid()
      and a.is_active = true
      and a.role = any(p_roles)
  );
$$;

create or replace function private.is_active_admin()
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
  select exists (
    select 1
    from public.admin_users a
    where a.user_id = auth.uid()
      and a.is_active = true
  );
$$;

create or replace function private.is_active_profile(p_profile_id uuid)
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
  select exists (
    select 1
    from public.profiles p
    where p.id = p_profile_id
      and p.profile_status = 'active'
  );
$$;

create or replace function private.is_blocked_for_current_user(p_profile_id uuid)
returns boolean
language sql
stable
security definer
set search_path = ''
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

create or replace function private.are_connected(p_one uuid, p_two uuid)
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
  select
    auth.uid() is not null
    and (
      exists (
        select 1 from public.profiles p
        where p.id = p_one and p.account_user_id = auth.uid()
      )
      or exists (
        select 1 from public.profiles p
        where p.id = p_two and p.account_user_id = auth.uid()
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

revoke all on function private.owns_profile(uuid) from public, anon;
revoke all on function private.has_admin_role(text[]) from public, anon;
revoke all on function private.is_active_admin() from public, anon;
revoke all on function private.is_active_profile(uuid) from public, anon;
revoke all on function private.is_blocked_for_current_user(uuid) from public, anon;
revoke all on function private.are_connected(uuid, uuid) from public, anon;
grant execute on function private.owns_profile(uuid) to authenticated;
grant execute on function private.has_admin_role(text[]) to authenticated;
grant execute on function private.is_active_admin() to authenticated;
grant execute on function private.is_active_profile(uuid) to authenticated;
grant execute on function private.is_blocked_for_current_user(uuid) to authenticated;
grant execute on function private.are_connected(uuid, uuid) to authenticated;

create or replace function public.owns_profile(p_profile_id uuid)
returns boolean
language sql
stable
security invoker
set search_path = ''
as $$ select private.owns_profile(p_profile_id); $$;

create or replace function public.has_admin_role(p_roles text[])
returns boolean
language sql
stable
security invoker
set search_path = ''
as $$ select private.has_admin_role(p_roles); $$;

create or replace function public.is_active_admin()
returns boolean
language sql
stable
security invoker
set search_path = ''
as $$ select private.is_active_admin(); $$;

create or replace function public.is_active_profile(p_profile_id uuid)
returns boolean
language sql
stable
security invoker
set search_path = ''
as $$ select private.is_active_profile(p_profile_id); $$;

create or replace function public.is_blocked_for_current_user(p_profile_id uuid)
returns boolean
language sql
stable
security invoker
set search_path = ''
as $$ select private.is_blocked_for_current_user(p_profile_id); $$;

create or replace function public.are_connected(p_one uuid, p_two uuid)
returns boolean
language sql
stable
security invoker
set search_path = ''
as $$ select private.are_connected(p_one, p_two); $$;

revoke all on function public.owns_profile(uuid) from public, anon;
revoke all on function public.has_admin_role(text[]) from public, anon;
revoke all on function public.is_active_admin() from public, anon;
revoke all on function public.is_active_profile(uuid) from public, anon;
revoke all on function public.is_blocked_for_current_user(uuid) from public, anon;
revoke all on function public.are_connected(uuid, uuid) from public, anon;
grant execute on function public.owns_profile(uuid) to authenticated;
grant execute on function public.has_admin_role(text[]) to authenticated;
grant execute on function public.is_active_admin() to authenticated;
grant execute on function public.is_active_profile(uuid) to authenticated;
grant execute on function public.is_blocked_for_current_user(uuid) to authenticated;
grant execute on function public.are_connected(uuid, uuid) to authenticated;
