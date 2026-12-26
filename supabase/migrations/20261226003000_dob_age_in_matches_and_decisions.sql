-- Use owner-private DOB to calculate the displayed age in Matches and My decisions.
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
language plpgsql
stable
security definer
set search_path = public, pg_temp
as $$
begin
  if auth.uid() is null or not public.owns_profile(p_profile_id) then
    raise exception 'Not authorized';
  end if;

  return query
  select
    m.id,
    other.id,
    other.display_name,
    coalesce(extract(year from age(current_date, other_private.date_of_birth))::smallint, other.age),
    other.city,
    other.community,
    m.conversation_id,
    m.status,
    m.matched_at,
    m.ended_at
  from public.matches m
  join public.profiles other
    on other.id = case when m.profile_a = p_profile_id then m.profile_b else m.profile_a end
  left join public.profile_private other_private on other_private.profile_id = other.id
  where m.profile_a = p_profile_id or m.profile_b = p_profile_id
  order by m.matched_at desc;
end;
$$;

create or replace function public.get_my_swipes(p_profile_id uuid)
returns table (
  target_profile_id uuid,
  target_display_name text,
  target_age smallint,
  target_community text,
  target_city text,
  decision text,
  updated_at timestamptz,
  active_match_id uuid,
  match_status text
)
language plpgsql
stable
security definer
set search_path = public, pg_temp
as $$
begin
  if auth.uid() is null or not public.owns_profile(p_profile_id) then
    raise exception 'Not authorized';
  end if;

  return query
  select
    s.target_profile_id,
    p.display_name,
    coalesce(extract(year from age(current_date, pp.date_of_birth))::smallint, p.age),
    p.community,
    p.city,
    s.decision,
    s.updated_at,
    m.id,
    m.status
  from public.swipes s
  join public.profiles p on p.id = s.target_profile_id
  left join public.profile_private pp on pp.profile_id = p.id
  left join public.matches m on m.profile_a = least(s.actor_profile_id, s.target_profile_id)
    and m.profile_b = greatest(s.actor_profile_id, s.target_profile_id) and m.status = 'active'
  where s.actor_profile_id = p_profile_id
  order by s.updated_at desc;
end;
$$;

revoke all on function public.get_my_matches(uuid) from public, anon;
grant execute on function public.get_my_matches(uuid) to authenticated;
revoke all on function public.get_my_swipes(uuid) from public, anon;
grant execute on function public.get_my_swipes(uuid) to authenticated;
