-- Owner-bound editable profile fields. Moderation state, verification, owner,
-- profile_for and community are intentionally not editable by this RPC.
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
  p_family_summary text default null
)
returns void
language plpgsql
security definer
set search_path = public, pg_temp
as $$
begin
  if auth.uid() is null or not public.owns_profile(p_profile_id) then
    raise exception 'Not authorized to edit this profile';
  end if;

  if p_display_name is null or char_length(trim(p_display_name)) < 2
     or char_length(trim(p_display_name)) > 120 then
    raise exception 'Enter a valid display name';
  end if;
  if p_gender not in ('woman','man','non_binary','prefer_not_to_say') then
    raise exception 'Invalid gender value';
  end if;
  if p_age not between 18 and 100 then
    raise exception 'Profiles are for adults aged 18 to 100';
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
      age = p_age,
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

  if not found then
    raise exception 'Profile not found or access denied';
  end if;
end;
$$;

revoke all on function public.update_my_profile(uuid,text,text,smallint,smallint,text,text,text,text,text,text,text,text,text,text,text,text) from public, anon, authenticated;
grant execute on function public.update_my_profile(uuid,text,text,smallint,smallint,text,text,text,text,text,text,text,text,text,text,text,text) to authenticated;
