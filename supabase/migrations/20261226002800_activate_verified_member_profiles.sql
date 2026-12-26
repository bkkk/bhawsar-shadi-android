-- Verified Google OAuth or email-confirmed accounts may create active member profiles
-- without routine administrator approval. Email verification is not real-world identity verification.
create or replace function public.create_my_profile(
  p_display_name text,
  p_gender text,
  p_age smallint,
  p_height_cm smallint default null,
  p_community text default 'Bhawsar',
  p_city text default null,
  p_state text default null,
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
  v_policy jsonb;
  v_mode text;
  v_community text;
  v_email_confirmed_at timestamptz;
begin
  if auth.uid() is null then
    raise exception 'Authentication required';
  end if;

  select u.email_confirmed_at
    into v_email_confirmed_at
  from auth.users u
  where u.id = auth.uid();

  if v_email_confirmed_at is null then
    raise exception 'Verify your email address with Google or the confirmation email before creating a profile.';
  end if;

  select setting_value into v_policy
  from public.platform_settings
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

  if p_display_name is null or char_length(trim(p_display_name)) < 2
     or char_length(trim(p_display_name)) > 120 then
    raise exception 'Enter a valid display name';
  end if;
  if p_gender not in ('woman', 'man', 'non_binary', 'prefer_not_to_say') then
    raise exception 'Invalid gender value';
  end if;
  if p_age not between 18 and 100 then
    raise exception 'Profiles are for adults aged 18 to 100';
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
    auth.uid(), p_profile_for, trim(p_display_name), p_gender, p_age, p_height_cm,
    nullif(trim(p_community), ''), nullif(trim(p_city), ''), nullif(trim(p_state), ''),
    'active', false,
    case when p_profile_for <> 'self' then now() else null end,
    case when p_profile_for <> 'self' then auth.uid() else null end
  )
  returning id into v_profile_id;

  return v_profile_id;
end;
$$;

revoke all on function public.create_my_profile(text, text, smallint, smallint, text, text, text, text)
  from public, anon, authenticated;
revoke all on function public.create_my_profile(text, text, smallint, smallint, text, text, text, text, boolean)
  from public, anon, authenticated;
grant execute on function public.create_my_profile(text, text, smallint, smallint, text, text, text, text, boolean)
  to authenticated;
