-- Photo metadata is written only through owner-checked RPCs. Storage object upload
-- remains separately protected by the profile-folder policy.
revoke insert, update on public.profile_photos from anon, authenticated;

create or replace function public.register_my_profile_photo(
  p_profile_id uuid,
  p_storage_path text,
  p_visibility text default 'connections'
)
returns uuid
language plpgsql
security definer
set search_path = public, pg_temp
as $$
declare
  v_photo_id uuid;
  v_next_order integer;
begin
  if auth.uid() is null or not public.owns_profile(p_profile_id) then
    raise exception 'Not authorized to add a photo to this profile';
  end if;
  if p_visibility not in ('discoverable','connections','private') then
    raise exception 'Invalid photo visibility';
  end if;
  if p_storage_path is null
     or (storage.foldername(p_storage_path))[1] <> p_profile_id::text
     or p_storage_path !~* '\\.jpe?g$'
     or p_storage_path like '%..%' then
    raise exception 'Invalid profile photo storage path';
  end if;
  if (select count(*) from public.profile_photos ph where ph.profile_id=p_profile_id) >= 5 then
    raise exception 'A profile can have at most five photos';
  end if;

  select coalesce(max(sort_order), -1) + 1 into v_next_order
  from public.profile_photos where profile_id=p_profile_id;

  insert into public.profile_photos(profile_id,storage_path,visibility,is_primary,sort_order)
  values (
    p_profile_id,
    p_storage_path,
    p_visibility,
    not exists (
      select 1 from public.profile_photos ph
      where ph.profile_id=p_profile_id and ph.is_primary=true
    ),
    v_next_order::smallint
  )
  returning id into v_photo_id;

  return v_photo_id;
end;
$$;

create or replace function public.update_profile_photo_settings(
  p_photo_id uuid,
  p_visibility text,
  p_make_primary boolean default false
)
returns void
language plpgsql
security definer
set search_path = public, pg_temp
as $$
declare
  v_profile_id uuid;
  v_status text;
begin
  select ph.profile_id, ph.moderation_status
    into v_profile_id, v_status
  from public.profile_photos ph
  where ph.id=p_photo_id;

  if not found or auth.uid() is null or not public.owns_profile(v_profile_id) then
    raise exception 'Not authorized to update this photo';
  end if;
  if p_visibility not in ('discoverable','connections','private') then
    raise exception 'Invalid photo visibility';
  end if;
  if p_make_primary and v_status <> 'approved' then
    raise exception 'Only an approved photo can be made primary';
  end if;

  if p_make_primary then
    update public.profile_photos set is_primary=false
    where profile_id=v_profile_id;
  end if;

  update public.profile_photos
  set visibility=p_visibility,
      is_primary=case when p_make_primary then true else is_primary end
  where id=p_photo_id and profile_id=v_profile_id;
end;
$$;

revoke all on function public.register_my_profile_photo(uuid,text,text) from public, anon, authenticated;
grant execute on function public.register_my_profile_photo(uuid,text,text) to authenticated;
revoke all on function public.update_profile_photo_settings(uuid,text,boolean) from public, anon, authenticated;
grant execute on function public.update_profile_photo_settings(uuid,text,boolean) to authenticated;
