do $$
declare
  v_definition text;
  v_pattern text;
begin
  select pg_get_functiondef(
    'public.discover_profiles(uuid,text,smallint,smallint,text,text,integer,integer)'::regprocedure
  ) into v_definition;

  foreach v_pattern in array array[
    'and (coalesce(array_length(v_pref.states,1),0)=0 or p.state=any(v_pref.states))',
    'and (coalesce(array_length(target_pref.states,1),0)=0 or v_viewer.state=any(target_pref.states))',
    'p.marital_status=any(v_pref.marital_statuses)',
    'p.community=any(v_pref.communities)',
    'p.sub_community=any(v_pref.sub_communities)',
    'p.city=any(v_pref.cities)',
    'p.state=any(v_pref.states)',
    'v_viewer.marital_status=any(target_pref.marital_statuses)',
    'v_viewer.community=any(target_pref.communities)',
    'v_viewer.sub_community=any(target_pref.sub_communities)',
    'v_viewer.city=any(target_pref.cities)',
    'v_viewer.state=any(target_pref.states)'
  ] loop
    if position(v_pattern in v_definition)=0 then
      raise exception 'Expected discovery filter expression not found: %',v_pattern;
    end if;
  end loop;

  v_definition := replace(v_definition,'p.marital_status=any(v_pref.marital_statuses)',
    'exists (select 1 from unnest(v_pref.marital_statuses) x where lower(trim(x))=lower(trim(coalesce(p.marital_status,''''))))');
  v_definition := replace(v_definition,'p.community=any(v_pref.communities)',
    'exists (select 1 from unnest(v_pref.communities) x where lower(trim(x))=lower(trim(coalesce(p.community,''''))))');
  v_definition := replace(v_definition,'p.sub_community=any(v_pref.sub_communities)',
    'exists (select 1 from unnest(v_pref.sub_communities) x where lower(trim(x))=lower(trim(coalesce(p.sub_community,''''))))');
  v_definition := replace(v_definition,'p.city=any(v_pref.cities)',
    'exists (select 1 from unnest(v_pref.cities) x where lower(trim(x))=lower(trim(coalesce(p.city,''''))))');
  v_definition := replace(v_definition,'p.state=any(v_pref.states)',
    'exists (select 1 from unnest(v_pref.states) x where lower(trim(x))=lower(trim(coalesce(p.state,''''))))');

  v_definition := replace(v_definition,'v_viewer.marital_status=any(target_pref.marital_statuses)',
    'exists (select 1 from unnest(target_pref.marital_statuses) x where lower(trim(x))=lower(trim(coalesce(v_viewer.marital_status,''''))))');
  v_definition := replace(v_definition,'v_viewer.community=any(target_pref.communities)',
    'exists (select 1 from unnest(target_pref.communities) x where lower(trim(x))=lower(trim(coalesce(v_viewer.community,''''))))');
  v_definition := replace(v_definition,'v_viewer.sub_community=any(target_pref.sub_communities)',
    'exists (select 1 from unnest(target_pref.sub_communities) x where lower(trim(x))=lower(trim(coalesce(v_viewer.sub_community,''''))))');
  v_definition := replace(v_definition,'v_viewer.city=any(target_pref.cities)',
    'exists (select 1 from unnest(target_pref.cities) x where lower(trim(x))=lower(trim(coalesce(v_viewer.city,''''))))');
  v_definition := replace(v_definition,'v_viewer.state=any(target_pref.states)',
    'exists (select 1 from unnest(target_pref.states) x where lower(trim(x))=lower(trim(coalesce(v_viewer.state,''''))))');

  v_definition := replace(
    v_definition,
    'and (coalesce(array_length(v_pref.states,1),0)=0 or exists (select 1 from unnest(v_pref.states) x where lower(trim(x))=lower(trim(coalesce(p.state,'''')))))',
    'and (coalesce(array_length(v_pref.states,1),0)=0 or exists (select 1 from unnest(v_pref.states) x where lower(trim(x))=lower(trim(coalesce(p.state,'''')))))' || E'\n    and (coalesce(array_length(v_pref.education_levels,1),0)=0 or exists (select 1 from unnest(v_pref.education_levels) x where lower(trim(x))=lower(trim(coalesce(p.education_level,'''')))))' || E'\n    and (coalesce(array_length(v_pref.occupations,1),0)=0 or exists (select 1 from unnest(v_pref.occupations) x where lower(trim(x))=lower(trim(coalesce(p.occupation,'''')))))' || E'\n    and (coalesce(array_length(v_pref.income_ranges,1),0)=0 or exists (select 1 from unnest(v_pref.income_ranges) x where lower(trim(x))=lower(trim(coalesce(p.income_range,'''')))))'
  );

  v_definition := replace(
    v_definition,
    'and (coalesce(array_length(target_pref.states,1),0)=0 or exists (select 1 from unnest(target_pref.states) x where lower(trim(x))=lower(trim(coalesce(v_viewer.state,'''')))))',
    'and (coalesce(array_length(target_pref.states,1),0)=0 or exists (select 1 from unnest(target_pref.states) x where lower(trim(x))=lower(trim(coalesce(v_viewer.state,'''')))))' || E'\n    and (coalesce(array_length(target_pref.education_levels,1),0)=0 or exists (select 1 from unnest(target_pref.education_levels) x where lower(trim(x))=lower(trim(coalesce(v_viewer.education_level,'''')))))' || E'\n    and (coalesce(array_length(target_pref.occupations,1),0)=0 or exists (select 1 from unnest(target_pref.occupations) x where lower(trim(x))=lower(trim(coalesce(v_viewer.occupation,'''')))))' || E'\n    and (coalesce(array_length(target_pref.income_ranges,1),0)=0 or exists (select 1 from unnest(target_pref.income_ranges) x where lower(trim(x))=lower(trim(coalesce(v_viewer.income_range,'''')))))'
  );

  if position('v_pref.education_levels' in v_definition)=0
     or position('target_pref.education_levels' in v_definition)=0 then
    raise exception 'Failed to add education/occupation/income preference filters';
  end if;

  execute v_definition;
end;
$$;
