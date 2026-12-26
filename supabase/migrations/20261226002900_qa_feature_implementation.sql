-- QA implementation batch: DOB-derived age, verified-member activation,
-- private DOB reads for owner, secure DOB edits, and DOB-aware discovery.

-- Create profiles using DOB, calculate age server-side, and activate verified users.
create or replace function public.create_my_profile(
  p_display_name text,
  p_gender text,
  p_height_cm smallint default null,
  p_community text default 'Bhawsar',
  p_city text default null,
  p_state text default null,
  p_date_of_birth date,
  p_profile_for text default 'self',
  p_family_member_consent boolean default false
)
returns uuid
language plpgsql
security definer
set search_path = public, pg_temp
as $$
declare
  v_profile_id uuid;
  v_age smallint;
  v_policy jsonb;
  v_mode text;
  v_community text;
  v_email_confirmed_at timestamptz;
begin
  if auth.uid() is null then raise exception 'Authentication required'; end if;

  select u.email_confirmed_at into v_email_confirmed_at
  from auth.users u where u.id = auth.uid();

  if v_email_confirmed_at is null then
    raise exception 'Verify your email address with Google or the confirmation email before creating a profile.';
  end if;
  if p_date_of_birth is null or p_date_of_birth > current_date then
    raise exception 'Enter a valid date of birth.';
  end if;

  v_age := extract(year from age(current_date, p_date_of_birth))::smallint;
  if v_age < 18 or v_age > 100 then
    raise exception 'Profiles are for adults aged 18 to 100.';
  end if;

  select setting_value into v_policy from public.platform_settings
  where setting_key = 'registration_policy';
  v_mode := coalesce(v_policy->>'mode', 'not_configured');
  v_community := lower(trim(coalesce(p_community, '')));

  if v_mode = 'not_configured' then
    raise exception 'Registration is not open yet. Please try again after the community registration policy is configured.';
  elsif v_mode = 'invite_only' then
    raise exception 'Invite-only registration is not available in this version. Contact the administrator.';
  elsif v_mode = 'bhawsar_only' and v_community <> 'bhawsar' then
    raise exception 'Registration is currently limited to Bhawsar community profiles.';
  elsif v_mode not in ('open', 'approval_required', 'bhawsar_only') then
    raise exception 'Invalid registration policy configuration';
  end if;

  if p_display_name is null or char_length(trim(p_display_name)) < 2 or char_length(trim(p_display_name)) > 120 then
    raise exception 'Enter a valid display name';
  end if;
  if p_gender not in ('woman', 'man', 'non_binary', 'prefer_not_to_say') then
    raise exception 'Invalid gender value';
  end if;
  if p_height_cm is not null and p_height_cm not between 120 and 230 then
    raise exception 'Height must be between 120 and 230 cm';
  end if;
  if p_profile_for not in ('self', 'son', 'daughter', 'brother', 'sister', 'relative') then
    raise exception 'Invalid profile owner relationship';
  end if;
  if p_profile_for <> 'self' and coalesce(p_family_member_consent, false) is not true then
    raise exception 'Confirm that the adult family member has agreed to this profile before continuing.';
  end if;

  insert into public.profiles (
    account_user_id, profile_for, display_name, gender, age, height_cm,
    community, city, state, profile_status, is_verified,
    family_member_consent_at, family_member_consent_by
  ) values (
    auth.uid(), p_profile_for, trim(p_display_name), p_gender, v_age, p_height_cm,
    nullif(trim(p_community), ''), nullif(trim(p_city), ''), nullif(trim(p_state), ''),
    'active', false,
    case when p_profile_for <> 'self' then now() else null end,
    case when p_profile_for <> 'self' then auth.uid() else null end
  )
  returning id into v_profile_id;

  insert into public.profile_private(profile_id, date_of_birth, updated_at)
  values (v_profile_id, p_date_of_birth, now())
  on conflict (profile_id) do update
    set date_of_birth = excluded.date_of_birth, updated_at = now();

  return v_profile_id;
end;
$$;

-- Disable all legacy overloads which accepted a caller-supplied age.
revoke all on function public.create_my_profile(text,text,smallint,smallint,text,text,text,text) from public, anon, authenticated;
revoke all on function public.create_my_profile(text,text,smallint,smallint,text,text,text,text,boolean) from public, anon, authenticated;
revoke all on function public.create_my_profile(text,text,smallint,smallint,text,text,text,text,date,text,boolean) from public, anon, authenticated;
grant execute on function public.create_my_profile(text,text,smallint,text,text,text,date,text,boolean) to authenticated;

-- Enforce the verified-user activation rule in the existing profile guard trigger.
-- Direct inserts are revoked from authenticated clients; creation is only through the owner-bound RPC.
create or replace function public.protect_profile_verification()
returns trigger
language plpgsql
set search_path = public, pg_temp
as $$
declare
  v_confirmed_at timestamptz;
begin
  if auth.uid() is not null and not public.is_active_admin() then
    if tg_op = 'INSERT' then
      select u.email_confirmed_at into v_confirmed_at from auth.users u where u.id = auth.uid();
      if v_confirmed_at is null then
        raise exception 'Verified account required before profile activation';
      end if;
      new.is_verified := false;
      new.profile_status := 'active';
    else
      if new.is_verified is distinct from old.is_verified then
        raise exception 'Verification status can only be changed by an administrator';
      end if;
      if new.profile_status is distinct from old.profile_status
         and new.profile_status not in ('hidden') then
        raise exception 'Only an administrator can change profile activation or suspension status; users may hide their own profile';
      end if;
    end if;
  end if;
  return new;
end;
$$;

-- Update profile and its private DOB together; derive age on the server.
create or replace function public.update_my_profile(
  p_profile_id uuid,
  p_display_name text,
  p_gender text,
  p_age smallint,
  p_height_cm smallint default null,
  p_marital_status text default null,
  p_sub_community text default null,
  p_mother_tongue text default null,
  p_city text default null,
  p_state text default null,
  p_native_place text default null,
  p_education_level text default null,
  p_education_detail text default null,
  p_occupation text default null,
  p_income_range text default null,
  p_about text default null,
  p_family_summary text default null,
  p_date_of_birth date
)
returns void
language plpgsql
security definer
set search_path = public, pg_temp
as $$
declare
  v_age smallint;
begin
  if auth.uid() is null or not public.owns_profile(p_profile_id) then
    raise exception 'Not authorized to edit this profile';
  end if;
  if p_date_of_birth is null or p_date_of_birth > current_date then
    raise exception 'Enter a valid date of birth.';
  end if;
  v_age := extract(year from age(current_date, p_date_of_birth))::smallint;
  if v_age < 18 or v_age > 100 then
    raise exception 'Profiles are for adults aged 18 to 100.';
  end if;
  if p_display_name is null or char_length(trim(p_display_name)) < 2 or char_length(trim(p_display_name)) > 120 then
    raise exception 'Enter a valid display name';
  end if;
  if p_gender not in ('woman','man','non_binary','prefer_not_to_say') then
    raise exception 'Invalid gender value';
  end if;
  if p_height_cm is not null and p_height_cm not between 120 and 230 then
    raise exception 'Height must be between 120 and 230 cm';
  end if;
  if p_about is not null and char_length(p_about) > 2000 then
    raise exception 'About section must be 2,000 characters or fewer';
  end if;
  if p_family_summary is not null and char_length(p_family_summary) > 1500 then
    raise exception 'Family summary must be 1,500 characters or fewer';
  end if;

  update public.profiles
  set display_name = trim(p_display_name),
      gender = p_gender,
      age = v_age,
      height_cm = p_height_cm,
      marital_status = nullif(trim(coalesce(p_marital_status,'')),''),
      sub_community = nullif(trim(coalesce(p_sub_community,'')),''),
      mother_tongue = nullif(trim(coalesce(p_mother_tongue,'')),''),
      city = nullif(trim(coalesce(p_city,'')),''),
      state = nullif(trim(coalesce(p_state,'')),''),
      native_place = nullif(trim(coalesce(p_native_place,'')),''),
      education_level = nullif(trim(coalesce(p_education_level,'')),''),
      education_detail = nullif(trim(coalesce(p_education_detail,'')),''),
      occupation = nullif(trim(coalesce(p_occupation,'')),''),
      income_range = nullif(trim(coalesce(p_income_range,'')),''),
      about = nullif(trim(coalesce(p_about,'')),''),
      family_summary = nullif(trim(coalesce(p_family_summary,'')),''),
      updated_at = now()
  where id = p_profile_id and account_user_id = auth.uid();
  if not found then raise exception 'Profile not found or access denied'; end if;

  insert into public.profile_private(profile_id, date_of_birth, updated_at)
  values (p_profile_id, p_date_of_birth, now())
  on conflict (profile_id) do update
    set date_of_birth = excluded.date_of_birth, updated_at = now();
end;
$$;

revoke all on function public.update_my_profile(uuid,text,text,smallint,smallint,text,text,text,text,text,text,text,text,text,text,text,text) from public, anon, authenticated;
revoke all on function public.update_my_profile(uuid,text,text,smallint,smallint,text,text,text,text,text,text,text,text,text,text,text,text,date) from public, anon, authenticated;
grant execute on function public.update_my_profile(uuid,text,text,smallint,smallint,text,text,text,text,text,text,text,text,text,text,text,text,date) to authenticated;

-- Return private DOB only to the signed-in owner; age is derived from DOB.
drop function if exists public.get_my_profiles();
create function public.get_my_profiles()
returns table (
  profile_id uuid, profile_for text, display_name text, gender text, age smallint,
  height_cm smallint, marital_status text, community text, sub_community text,
  mother_tongue text, city text, state text, native_place text,
  education_level text, education_detail text, occupation text, income_range text,
  about text, family_summary text, profile_status text, is_verified boolean,
  created_at timestamptz, updated_at timestamptz, date_of_birth date
)
language plpgsql stable security definer
set search_path = public, pg_temp
as $$
begin
  if auth.uid() is null then raise exception 'Authentication required'; end if;
  return query
  select p.id,p.profile_for,p.display_name,p.gender,
    coalesce(extract(year from age(current_date, pp.date_of_birth))::smallint, p.age),
    p.height_cm,p.marital_status,p.community,p.sub_community,p.mother_tongue,
    p.city,p.state,p.native_place,p.education_level,p.education_detail,p.occupation,
    p.income_range,p.about,p.family_summary,p.profile_status,p.is_verified,
    p.created_at,p.updated_at,pp.date_of_birth
  from public.profiles p
  left join public.profile_private pp on pp.profile_id=p.id
  where p.account_user_id=auth.uid()
  order by p.created_at desc;
end;
$$;
revoke all on function public.get_my_profiles() from public, anon;
grant execute on function public.get_my_profiles() to authenticated;

-- DOB-aware discovery; the stored age remains a compatibility snapshot for older APIs.
create or replace function public.discover_profiles(
  p_viewer_profile_id uuid,
  p_search text default null,
  p_min_age smallint default null,
  p_max_age smallint default null,
  p_city text default null,
  p_community text default null,
  p_limit integer default 20,
  p_offset integer default 0
)
returns table (
  profile_id uuid, display_name text, gender text, age smallint, height_cm smallint,
  marital_status text, community text, sub_community text, mother_tongue text,
  city text, state text, native_place text, education_level text,
  education_detail text, occupation text, income_range text, about text,
  family_summary text, is_verified boolean, created_at timestamptz,
  primary_photo_path text
)
language plpgsql stable security definer
set search_path = public, pg_temp
as $$
declare
  v_viewer public.profiles%rowtype;
  v_pref public.partner_preferences%rowtype;
  v_policy jsonb;
  v_policy_mode text;
  v_communities text[];
  v_viewer_age smallint;
begin
  if auth.uid() is null or not public.owns_profile(p_viewer_profile_id) then
    raise exception 'Not authorized to discover from this profile';
  end if;

  select * into v_viewer from public.profiles p
  where p.id=p_viewer_profile_id and p.profile_status='active';
  if not found then raise exception 'Your profile must be active to discover'; end if;

  select coalesce(extract(year from age(current_date, pp.date_of_birth))::smallint, v_viewer.age)
    into v_viewer_age
  from (select 1) x
  left join public.profile_private pp on pp.profile_id=p_viewer_profile_id;

  if exists (
    select 1 from public.user_restrictions r
    where r.profile_id=p_viewer_profile_id
      and (r.expires_at is null or r.expires_at>now())
      and not r.can_discover
  ) then raise exception 'Discovery is currently restricted'; end if;

  select * into v_pref from public.partner_preferences pp
  where pp.profile_id=p_viewer_profile_id;

  select s.setting_value into v_policy from public.platform_settings s
  where s.setting_key='discovery_policy';
  v_policy_mode := coalesce(v_policy->>'mode','not_configured');
  if v_policy_mode='not_configured' then
    raise exception 'Discovery eligibility policy must be configured by an administrator';
  end if;
  if v_policy_mode not in ('all','selected_communities','bhawsar_only') then
    raise exception 'Invalid discovery policy configuration';
  end if;
  if v_policy_mode='selected_communities' then
    select array_agg(value) into v_communities
    from jsonb_array_elements_text(coalesce(v_policy->'communities','[]'::jsonb)) as x(value);
    if coalesce(array_length(v_communities,1),0)=0 then
      raise exception 'Selected community discovery requires at least one community';
    end if;
  end if;

  return query
  select
    p.id,p.display_name,p.gender,
    coalesce(extract(year from age(current_date, candidate_private.date_of_birth))::smallint, p.age),
    p.height_cm,p.marital_status,p.community,p.sub_community,p.mother_tongue,
    p.city,p.state,p.native_place,p.education_level,p.education_detail,p.occupation,
    p.income_range,p.about,p.family_summary,p.is_verified,p.created_at,photo.storage_path
  from public.profiles p
  left join public.profile_private candidate_private on candidate_private.profile_id=p.id
  left join lateral (
    select ph.storage_path from public.profile_photos ph
    where ph.profile_id=p.id and ph.is_primary=true
      and ph.moderation_status='approved' and ph.visibility='discoverable'
    order by ph.sort_order,ph.created_at limit 1
  ) photo on true
  left join public.partner_preferences target_pref on target_pref.profile_id=p.id
  where p.profile_status='active'
    and not p.hidden_from_discovery
    and p.id<>p_viewer_profile_id
    and p.account_user_id<>auth.uid()
    and not exists (
      select 1 from public.swipes s
      where s.actor_profile_id=p_viewer_profile_id and s.target_profile_id=p.id
    )
    and not exists (
      select 1 from public.blocks b
      where (b.blocker_profile_id=p_viewer_profile_id and b.blocked_profile_id=p.id)
         or (b.blocker_profile_id=p.id and b.blocked_profile_id=p_viewer_profile_id)
    )
    and not exists (
      select 1 from public.user_restrictions r
      where r.profile_id=p.id and (r.expires_at is null or r.expires_at>now())
        and not r.can_discover
    )
    and (p_min_age is null or coalesce(extract(year from age(current_date, candidate_private.date_of_birth))::smallint, p.age)>=p_min_age)
    and (p_max_age is null or coalesce(extract(year from age(current_date, candidate_private.date_of_birth))::smallint, p.age)<=p_max_age)
    and (p_city is null or p.city ilike '%'||p_city||'%')
    and (p_community is null or p.community ilike '%'||p_community||'%')
    and (p_search is null or p.display_name ilike '%'||p_search||'%' or p.city ilike '%'||p_search||'%')
    and (v_policy_mode='all'
      or (v_policy_mode='bhawsar_only' and lower(coalesce(p.community,''))='bhawsar')
      or (v_policy_mode='selected_communities' and p.community=any(v_communities)))
    and (coalesce(array_length(v_pref.preferred_genders,1),0)=0 or p.gender=any(v_pref.preferred_genders))
    and (v_pref.min_age is null or coalesce(extract(year from age(current_date, candidate_private.date_of_birth))::smallint, p.age)>=v_pref.min_age)
    and (v_pref.max_age is null or coalesce(extract(year from age(current_date, candidate_private.date_of_birth))::smallint, p.age)<=v_pref.max_age)
    and (v_pref.min_height_cm is null or p.height_cm is null or p.height_cm>=v_pref.min_height_cm)
    and (v_pref.max_height_cm is null or p.height_cm is null or p.height_cm<=v_pref.max_height_cm)
    and (coalesce(array_length(v_pref.marital_statuses,1),0)=0 or exists (select 1 from unnest(v_pref.marital_statuses) x where lower(trim(x))=lower(trim(coalesce(p.marital_status,'')))))
    and (coalesce(array_length(v_pref.communities,1),0)=0 or exists (select 1 from unnest(v_pref.communities) x where lower(trim(x))=lower(trim(coalesce(p.community,'')))))
    and (coalesce(array_length(v_pref.sub_communities,1),0)=0 or exists (select 1 from unnest(v_pref.sub_communities) x where lower(trim(x))=lower(trim(coalesce(p.sub_community,'')))))
    and (coalesce(array_length(v_pref.cities,1),0)=0 or exists (select 1 from unnest(v_pref.cities) x where lower(trim(x))=lower(trim(coalesce(p.city,'')))))
    and (coalesce(array_length(v_pref.states,1),0)=0 or exists (select 1 from unnest(v_pref.states) x where lower(trim(x))=lower(trim(coalesce(p.state,'')))))
    and (coalesce(array_length(v_pref.education_levels,1),0)=0 or exists (select 1 from unnest(v_pref.education_levels) x where lower(trim(x))=lower(trim(coalesce(p.education_level,'')))))
    and (coalesce(array_length(v_pref.occupations,1),0)=0 or exists (select 1 from unnest(v_pref.occupations) x where lower(trim(x))=lower(trim(coalesce(p.occupation,'')))))
    and (coalesce(array_length(v_pref.income_ranges,1),0)=0 or exists (select 1 from unnest(v_pref.income_ranges) x where lower(trim(x))=lower(trim(coalesce(p.income_range,'')))))
    and (target_pref.profile_id is null or coalesce(array_length(target_pref.preferred_genders,1),0)=0 or v_viewer.gender=any(target_pref.preferred_genders))
    and (target_pref.min_age is null or v_viewer_age>=target_pref.min_age)
    and (target_pref.max_age is null or v_viewer_age<=target_pref.max_age)
    and (target_pref.min_height_cm is null or v_viewer.height_cm is null or v_viewer.height_cm>=target_pref.min_height_cm)
    and (target_pref.max_height_cm is null or v_viewer.height_cm is null or v_viewer.height_cm<=target_pref.max_height_cm)
    and (coalesce(array_length(target_pref.marital_statuses,1),0)=0 or exists (select 1 from unnest(target_pref.marital_statuses) x where lower(trim(x))=lower(trim(coalesce(v_viewer.marital_status,'')))))
    and (coalesce(array_length(target_pref.communities,1),0)=0 or exists (select 1 from unnest(target_pref.communities) x where lower(trim(x))=lower(trim(coalesce(v_viewer.community,'')))))
    and (coalesce(array_length(target_pref.sub_communities,1),0)=0 or exists (select 1 from unnest(target_pref.sub_communities) x where lower(trim(x))=lower(trim(coalesce(v_viewer.sub_community,'')))))
    and (coalesce(array_length(target_pref.cities,1),0)=0 or exists (select 1 from unnest(target_pref.cities) x where lower(trim(x))=lower(trim(coalesce(v_viewer.city,'')))))
    and (coalesce(array_length(target_pref.states,1),0)=0 or exists (select 1 from unnest(target_pref.states) x where lower(trim(x))=lower(trim(coalesce(v_viewer.state,'')))))
    and (coalesce(array_length(target_pref.education_levels,1),0)=0 or exists (select 1 from unnest(target_pref.education_levels) x where lower(trim(x))=lower(trim(coalesce(v_viewer.education_level,'')))))
    and (coalesce(array_length(target_pref.occupations,1),0)=0 or exists (select 1 from unnest(target_pref.occupations) x where lower(trim(x))=lower(trim(coalesce(v_viewer.occupation,'')))))
    and (coalesce(array_length(target_pref.income_ranges,1),0)=0 or exists (select 1 from unnest(target_pref.income_ranges) x where lower(trim(x))=lower(trim(coalesce(v_viewer.income_range,'')))))
  order by p.created_at desc,p.id
  limit least(greatest(p_limit,1),50) offset greatest(p_offset,0);
end;
$$;

revoke all on function public.discover_profiles(uuid,text,smallint,smallint,text,text,integer,integer) from public, anon;
grant execute on function public.discover_profiles(uuid,text,smallint,smallint,text,text,integer,integer) to authenticated;
