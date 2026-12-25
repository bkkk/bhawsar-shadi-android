-- Bhawsar Shadi: safe profile APIs and preference-aware discovery.
-- Apply after 20261225000400_mutual_swipes_and_moderation.sql.
-- Discovery policy must be explicitly configured before pilot onboarding.

-- Restrict raw profiles table reads. The Android app uses safe allow-list RPCs.
drop policy if exists profiles_select on public.profiles;
create policy profiles_select on public.profiles for select to authenticated
using (public.owns_profile(id));
revoke select on public.profiles from authenticated;

create or replace function public.get_my_profiles()
returns table (
  profile_id uuid, profile_for text, display_name text, gender text, age smallint,
  height_cm smallint, marital_status text, community text, sub_community text,
  mother_tongue text, city text, state text, native_place text,
  education_level text, education_detail text, occupation text, income_range text,
  about text, family_summary text, profile_status text, is_verified boolean,
  created_at timestamptz, updated_at timestamptz
)
language plpgsql stable security definer
set search_path = public, pg_temp
as $$
begin
  if auth.uid() is null then raise exception 'Authentication required'; end if;
  return query
  select p.id,p.profile_for,p.display_name,p.gender,p.age,p.height_cm,p.marital_status,
    p.community,p.sub_community,p.mother_tongue,p.city,p.state,p.native_place,
    p.education_level,p.education_detail,p.occupation,p.income_range,p.about,
    p.family_summary,p.profile_status,p.is_verified,p.created_at,p.updated_at
  from public.profiles p where p.account_user_id=auth.uid()
  order by p.created_at desc;
end;
$$;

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
begin
  if auth.uid() is null or not public.owns_profile(p_viewer_profile_id) then
    raise exception 'Not authorized to discover from this profile';
  end if;
  select * into v_viewer from public.profiles p
  where p.id=p_viewer_profile_id and p.profile_status='active';
  if not found then raise exception 'Your profile must be active to discover'; end if;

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
    p.id,p.display_name,p.gender,p.age,p.height_cm,p.marital_status,p.community,
    p.sub_community,p.mother_tongue,p.city,p.state,p.native_place,p.education_level,
    p.education_detail,p.occupation,p.income_range,p.about,p.family_summary,
    p.is_verified,p.created_at,photo.storage_path
  from public.profiles p
  left join lateral (
    select ph.storage_path from public.profile_photos ph
    where ph.profile_id=p.id and ph.is_primary=true
      and ph.moderation_status='approved' and ph.visibility='discoverable'
    order by ph.sort_order,ph.created_at limit 1
  ) photo on true
  left join public.partner_preferences target_pref on target_pref.profile_id=p.id
  where p.profile_status='active'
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
    and (p_min_age is null or p.age>=p_min_age)
    and (p_max_age is null or p.age<=p_max_age)
    and (p_city is null or p.city ilike '%'||p_city||'%')
    and (p_community is null or p.community ilike '%'||p_community||'%')
    and (p_search is null or p.display_name ilike '%'||p_search||'%' or p.city ilike '%'||p_search||'%')
    and (v_policy_mode='all'
      or (v_policy_mode='bhawsar_only' and lower(coalesce(p.community,''))='bhawsar')
      or (v_policy_mode='selected_communities' and p.community=any(v_communities)))
    -- Viewer preferences against candidate.
    and (coalesce(array_length(v_pref.preferred_genders,1),0)=0 or p.gender=any(v_pref.preferred_genders))
    and (v_pref.min_age is null or p.age>=v_pref.min_age)
    and (v_pref.max_age is null or p.age<=v_pref.max_age)
    and (v_pref.min_height_cm is null or p.height_cm is null or p.height_cm>=v_pref.min_height_cm)
    and (v_pref.max_height_cm is null or p.height_cm is null or p.height_cm<=v_pref.max_height_cm)
    and (coalesce(array_length(v_pref.marital_statuses,1),0)=0 or p.marital_status=any(v_pref.marital_statuses))
    and (coalesce(array_length(v_pref.communities,1),0)=0 or p.community=any(v_pref.communities))
    and (coalesce(array_length(v_pref.sub_communities,1),0)=0 or p.sub_community=any(v_pref.sub_communities))
    and (coalesce(array_length(v_pref.cities,1),0)=0 or p.city=any(v_pref.cities))
    and (coalesce(array_length(v_pref.states,1),0)=0 or p.state=any(v_pref.states))
    -- Candidate preferences against viewer (two-way compatibility).
    and (target_pref.profile_id is null or coalesce(array_length(target_pref.preferred_genders,1),0)=0 or v_viewer.gender=any(target_pref.preferred_genders))
    and (target_pref.min_age is null or v_viewer.age>=target_pref.min_age)
    and (target_pref.max_age is null or v_viewer.age<=target_pref.max_age)
    and (target_pref.min_height_cm is null or v_viewer.height_cm is null or v_viewer.height_cm>=target_pref.min_height_cm)
    and (target_pref.max_height_cm is null or v_viewer.height_cm is null or v_viewer.height_cm<=target_pref.max_height_cm)
    and (coalesce(array_length(target_pref.marital_statuses,1),0)=0 or v_viewer.marital_status=any(target_pref.marital_statuses))
    and (coalesce(array_length(target_pref.communities,1),0)=0 or v_viewer.community=any(target_pref.communities))
    and (coalesce(array_length(target_pref.sub_communities,1),0)=0 or v_viewer.sub_community=any(target_pref.sub_communities))
    and (coalesce(array_length(target_pref.cities,1),0)=0 or v_viewer.city=any(target_pref.cities))
    and (coalesce(array_length(target_pref.states,1),0)=0 or v_viewer.state=any(target_pref.states))
  order by p.created_at desc,p.id
  limit least(greatest(p_limit,1),50) offset greatest(p_offset,0);
end;
$$;

-- Returns only decisions made by the signed-in profile; never returns inbound likes.
create or replace function public.get_my_swipes(p_profile_id uuid)
returns table (
  target_profile_id uuid, target_display_name text, target_age smallint,
  target_community text, target_city text, decision text, updated_at timestamptz,
  active_match_id uuid, match_status text
)
language plpgsql stable security definer
set search_path = public, pg_temp
as $$
begin
  if auth.uid() is null or not public.owns_profile(p_profile_id) then
    raise exception 'Not authorized';
  end if;
  return query
  select s.target_profile_id,p.display_name,p.age,p.community,p.city,s.decision,s.updated_at,
    m.id,m.status
  from public.swipes s
  join public.profiles p on p.id=s.target_profile_id
  left join public.matches m on m.profile_a=least(s.actor_profile_id,s.target_profile_id)
    and m.profile_b=greatest(s.actor_profile_id,s.target_profile_id) and m.status='active'
  where s.actor_profile_id=p_profile_id
  order by s.updated_at desc;
end;
$$;

revoke all on function public.get_my_profiles() from public,anon;
revoke all on function public.discover_profiles(uuid,text,smallint,smallint,text,text,integer,integer) from public,anon;
revoke all on function public.get_my_swipes(uuid) from public,anon;
grant execute on function public.get_my_profiles() to authenticated;
grant execute on function public.discover_profiles(uuid,text,smallint,smallint,text,text,integer,integer) to authenticated;
grant execute on function public.get_my_swipes(uuid) to authenticated;

-- Do not allow users to modify their own profile moderation state or verification flag.
create or replace function public.protect_profile_verification()
returns trigger language plpgsql set search_path = public, pg_temp
as $$
begin
  if auth.uid() is not null and not public.is_active_admin() then
    if tg_op='INSERT' then
      new.is_verified := false;
      new.profile_status := 'draft';
    else
      if new.is_verified is distinct from old.is_verified then
        raise exception 'Verification status can only be changed by an administrator';
      end if;
      if new.profile_status is distinct from old.profile_status
         and new.profile_status not in ('hidden') then
        raise exception 'Only an administrator can activate or suspend a profile; users may hide their own profile';
      end if;
    end if;
  end if;
  return new;
end;
$$;

-- The app may update only an owner's own profile row. It should call get_my_profiles()
-- rather than SELECT the base table. Never grant service_role to client builds.
