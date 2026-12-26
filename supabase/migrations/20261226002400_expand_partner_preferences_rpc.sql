-- Save the complete set of supported two-way matrimonial preferences.
create or replace function public.save_advanced_partner_preferences(
  p_profile_id uuid,
  p_min_age smallint default null,
  p_max_age smallint default null,
  p_min_height_cm smallint default null,
  p_max_height_cm smallint default null,
  p_preferred_genders text[] default '{}'::text[],
  p_marital_statuses text[] default '{}'::text[],
  p_communities text[] default '{}'::text[],
  p_sub_communities text[] default '{}'::text[],
  p_cities text[] default '{}'::text[],
  p_states text[] default '{}'::text[],
  p_education_levels text[] default '{}'::text[],
  p_occupations text[] default '{}'::text[],
  p_income_ranges text[] default '{}'::text[]
)
returns void
language plpgsql
security definer
set search_path = public, pg_temp
as $$
declare
  v_genders text[] := coalesce(p_preferred_genders,'{}'::text[]);
  v_marital text[] := coalesce(p_marital_statuses,'{}'::text[]);
  v_communities text[] := coalesce(p_communities,'{}'::text[]);
  v_sub_communities text[] := coalesce(p_sub_communities,'{}'::text[]);
  v_cities text[] := coalesce(p_cities,'{}'::text[]);
  v_states text[] := coalesce(p_states,'{}'::text[]);
  v_education text[] := coalesce(p_education_levels,'{}'::text[]);
  v_occupations text[] := coalesce(p_occupations,'{}'::text[]);
  v_income text[] := coalesce(p_income_ranges,'{}'::text[]);
  v_all_values text[];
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
  if p_min_height_cm is not null and p_max_height_cm is not null and p_min_height_cm > p_max_height_cm then
    raise exception 'Minimum height cannot exceed maximum height';
  end if;

  if cardinality(v_genders) > 4 or exists (
    select 1 from unnest(v_genders) as gender
    where gender not in ('woman','man','non_binary','prefer_not_to_say')
  ) then
    raise exception 'Invalid preferred gender';
  end if;

  v_all_values := v_marital || v_communities || v_sub_communities || v_cities ||
                  v_states || v_education || v_occupations || v_income;
  if cardinality(v_marital) > 20
     or cardinality(v_communities) > 20
     or cardinality(v_sub_communities) > 20
     or cardinality(v_cities) > 20
     or cardinality(v_states) > 20
     or cardinality(v_education) > 20
     or cardinality(v_occupations) > 20
     or cardinality(v_income) > 20
     or exists (
       select 1 from unnest(v_all_values) as value
       where value is null or char_length(trim(value)) not between 1 and 120
     ) then
    raise exception 'Each preference list may contain at most 20 values; each value must be 1–120 characters';
  end if;

  v_marital := array(select distinct trim(x) from unnest(v_marital) as x order by trim(x));
  v_communities := array(select distinct trim(x) from unnest(v_communities) as x order by trim(x));
  v_sub_communities := array(select distinct trim(x) from unnest(v_sub_communities) as x order by trim(x));
  v_cities := array(select distinct trim(x) from unnest(v_cities) as x order by trim(x));
  v_states := array(select distinct trim(x) from unnest(v_states) as x order by trim(x));
  v_education := array(select distinct trim(x) from unnest(v_education) as x order by trim(x));
  v_occupations := array(select distinct trim(x) from unnest(v_occupations) as x order by trim(x));
  v_income := array(select distinct trim(x) from unnest(v_income) as x order by trim(x));

  insert into public.partner_preferences (
    profile_id,min_age,max_age,min_height_cm,max_height_cm,preferred_genders,
    marital_statuses,communities,sub_communities,cities,states,
    education_levels,occupations,income_ranges,updated_at
  ) values (
    p_profile_id,p_min_age,p_max_age,p_min_height_cm,p_max_height_cm,v_genders,
    v_marital,v_communities,v_sub_communities,v_cities,v_states,
    v_education,v_occupations,v_income,now()
  )
  on conflict(profile_id) do update set
    min_age=excluded.min_age,
    max_age=excluded.max_age,
    min_height_cm=excluded.min_height_cm,
    max_height_cm=excluded.max_height_cm,
    preferred_genders=excluded.preferred_genders,
    marital_statuses=excluded.marital_statuses,
    communities=excluded.communities,
    sub_communities=excluded.sub_communities,
    cities=excluded.cities,
    states=excluded.states,
    education_levels=excluded.education_levels,
    occupations=excluded.occupations,
    income_ranges=excluded.income_ranges,
    updated_at=now();
end;
$$;

revoke all on function public.save_advanced_partner_preferences(
  uuid,smallint,smallint,smallint,smallint,text[],text[],text[],text[],text[],text[],text[],text[],text[]
) from public,anon,authenticated;
grant execute on function public.save_advanced_partner_preferences(
  uuid,smallint,smallint,smallint,smallint,text[],text[],text[],text[],text[],text[],text[],text[],text[]
) to authenticated;
