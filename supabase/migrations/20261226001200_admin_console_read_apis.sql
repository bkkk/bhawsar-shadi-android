-- Admin read APIs required by the operational admin console.
-- Each privileged read is role checked and written to the audit log.

create or replace function public.admin_list_pending_photos(
  p_reason text, p_limit integer default 100, p_offset integer default 0
)
returns table (
  photo_id uuid, profile_id uuid, display_name text, storage_path text,
  visibility text, created_at timestamptz
)
language plpgsql security definer
set search_path = public, pg_temp
as $$
begin
  if not public.has_admin_role(array['super_admin','moderator']) then
    raise exception 'Moderator access required';
  end if;
  perform public.write_admin_audit('photos.pending.list','profile_photos',null,p_reason,
    jsonb_build_object('limit',least(greatest(p_limit,1),200)));
  return query
  select ph.id,ph.profile_id,p.display_name,ph.storage_path,ph.visibility,ph.created_at
  from public.profile_photos ph
  join public.profiles p on p.id=ph.profile_id
  where ph.moderation_status='pending'
  order by ph.created_at asc
  limit least(greatest(p_limit,1),200) offset greatest(p_offset,0);
end;
$$;

create or replace function public.admin_list_admin_users(
  p_reason text, p_limit integer default 100, p_offset integer default 0
)
returns table (
  user_id uuid, email text, role text, is_active boolean, created_at timestamptz
)
language plpgsql security definer
set search_path = public, pg_temp
as $$
begin
  if not public.has_admin_role(array['super_admin']) then
    raise exception 'Super Admin access required';
  end if;
  perform public.write_admin_audit('admin_users.list','admin_users',null,p_reason,'{}'::jsonb);
  return query
  select a.user_id,u.email,a.role,a.is_active,a.created_at
  from public.admin_users a
  join auth.users u on u.id=a.user_id
  order by a.created_at desc
  limit least(greatest(p_limit,1),200) offset greatest(p_offset,0);
end;
$$;

create or replace function public.admin_list_platform_settings(p_reason text)
returns table (
  setting_key text, setting_value jsonb, updated_at timestamptz
)
language plpgsql security definer
set search_path = public, pg_temp
as $$
begin
  if not public.has_admin_role(array['super_admin']) then
    raise exception 'Super Admin access required';
  end if;
  perform public.write_admin_audit('platform.settings.list','platform_settings',null,p_reason,'{}'::jsonb);
  return query
  select s.setting_key,s.setting_value,s.updated_at
  from public.platform_settings s
  order by s.setting_key;
end;
$$;

revoke all on function public.admin_list_pending_photos(text,integer,integer) from public,anon;
revoke all on function public.admin_list_admin_users(text,integer,integer) from public,anon;
revoke all on function public.admin_list_platform_settings(text) from public,anon;
grant execute on function public.admin_list_pending_photos(text,integer,integer) to authenticated;
grant execute on function public.admin_list_admin_users(text,integer,integer) to authenticated;
grant execute on function public.admin_list_platform_settings(text) to authenticated;

drop policy if exists profile_photo_admin_read on storage.objects;
create policy profile_photo_admin_read on storage.objects
for select to authenticated
using (
  bucket_id='profile-photos'
  and public.has_admin_role(array['super_admin','moderator'])
);
