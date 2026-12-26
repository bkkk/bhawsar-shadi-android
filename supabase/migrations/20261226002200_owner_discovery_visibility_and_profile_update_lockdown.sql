-- Keep editable profile updates on the validated owner-bound RPC only.
-- The SECURITY DEFINER update_my_profile() continues to work; direct table UPDATE is revoked.
alter table public.profiles
  add column if not exists hidden_from_discovery boolean not null default false;

revoke update on public.profiles from anon, authenticated;

create or replace function public.set_my_profile_discovery_visibility(
  p_profile_id uuid,
  p_hidden boolean
)
returns void
language plpgsql
security definer
set search_path = public, pg_temp
as $$
begin
  if auth.uid() is null or not public.owns_profile(p_profile_id) then
    raise exception 'Not authorized to change this profile visibility';
  end if;
  if p_hidden is null then
    raise exception 'A visibility choice is required';
  end if;

  update public.profiles
  set hidden_from_discovery = p_hidden,
      updated_at = now()
  where id = p_profile_id
    and account_user_id = auth.uid()
    and profile_status = 'active';

  if not found then
    raise exception 'Only an active profile can change discovery visibility';
  end if;
end;
$$;

revoke all on function public.set_my_profile_discovery_visibility(uuid,boolean) from public, anon, authenticated;
grant execute on function public.set_my_profile_discovery_visibility(uuid,boolean) to authenticated;

-- Update the existing safe discovery function without changing its public return shape.
do $$
declare
  v_definition text;
begin
  select pg_get_functiondef(
    'public.discover_profiles(uuid,text,smallint,smallint,text,text,integer,integer)'::regprocedure
  ) into v_definition;
  if position('and not p.hidden_from_discovery' in v_definition) = 0 then
    v_definition := replace(
      v_definition,
      'and p.id<>p_viewer_profile_id',
      'and not p.hidden_from_discovery' || E'\n    and p.id<>p_viewer_profile_id'
    );
    if position('and not p.hidden_from_discovery' in v_definition) = 0 then
      raise exception 'Could not safely patch discover_profiles()';
    end if;
    execute v_definition;
  end if;
end;
$$;
