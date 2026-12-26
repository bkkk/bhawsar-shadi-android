-- Owner-bound API for setting basic two-way matrimonial preferences.
create or replace function public.save_partner_preferences(
  p_profile_id uuid,
  p_min_age smallint default null,
  p_max_age smallint default null,
  p_min_height_cm smallint default null,
  p_max_height_cm smallint default null,
  p_preferred_genders text[] default '{}'::text[]
)
returns void
language plpgsql
security definer
set search_path = public, pg_temp
as $$
declare
  v_genders text[] := coalesce(p_preferred_genders, '{}'::text[]);
begin
  if auth.uid() is null or not public.owns_profile(p_profile_id) then
    raise exception 'Not authorized to update preferences for this profile';
  end if;

  if p_min_age is not null and p_min_age not between 18 and 100 then
    raise exception 'Minimum age must be between 18 and 100';
  end if;
  if p_max_age is not null and p_max_age not between 18 and 100 then
    raise exception 'Maximum age must be between 18 and 100';
  end if;
  if p_min_age is not null and p_max_age is not null and p_min_age > p_max_age then
    raise exception 'Minimum age cannot exceed maximum age';
  end if;

  if p_min_height_cm is not null and p_min_height_cm not between 120 and 230 then
    raise exception 'Minimum height must be between 120 and 230 cm';
  end if;
  if p_max_height_cm is not null and p_max_height_cm not between 120 and 230 then
    raise exception 'Maximum height must be between 120 and 230 cm';
  end if;
  if p_min_height_cm is not null and p_max_height_cm is not null
     and p_min_height_cm > p_max_height_cm then
    raise exception 'Minimum height cannot exceed maximum height';
  end if;

  if cardinality(v_genders) > 4 or exists (
    select 1 from unnest(v_genders) as gender
    where gender not in ('woman','man','non_binary','prefer_not_to_say')
  ) then
    raise exception 'Invalid preferred gender';
  end if;

  insert into public.partner_preferences (
    profile_id, min_age, max_age, min_height_cm, max_height_cm, preferred_genders, updated_at
  ) values (
    p_profile_id, p_min_age, p_max_age, p_min_height_cm, p_max_height_cm, v_genders, now()
  )
  on conflict (profile_id) do update set
    min_age = excluded.min_age,
    max_age = excluded.max_age,
    min_height_cm = excluded.min_height_cm,
    max_height_cm = excluded.max_height_cm,
    preferred_genders = excluded.preferred_genders,
    updated_at = now();
end;
$$;

revoke all on function public.save_partner_preferences(uuid,smallint,smallint,smallint,smallint,text[]) from public, anon, authenticated;
grant execute on function public.save_partner_preferences(uuid,smallint,smallint,smallint,smallint,text[]) to authenticated;
