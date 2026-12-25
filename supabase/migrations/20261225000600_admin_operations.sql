-- Bhawsar Shadi: admin operations for reports, audit, platform policy and admin roster.
-- Apply after 001-005. All operations are audited and role-checked.

create or replace function public.admin_list_conversations(
  p_reason text, p_status text default null, p_limit integer default 100, p_offset integer default 0
)
returns table (
  conversation_id uuid, profile_a uuid, profile_a_name text,
  profile_b uuid, profile_b_name text, match_id uuid,
  match_status text, matched_at timestamptz, ended_at timestamptz,
  last_message_at timestamptz
)
language plpgsql security definer
set search_path = public, pg_temp
as $$
begin
  if not public.has_admin_role(array['super_admin','moderator']) then
    raise exception 'Moderator access required';
  end if;
  perform public.write_admin_audit('conversations.list','conversations',null,p_reason,
    jsonb_build_object('status',p_status));
  return query
  select c.id,c.participant_a,a.display_name,c.participant_b,b.display_name,
    m.id,m.status,m.matched_at,m.ended_at,c.last_message_at
  from public.conversations c
  join public.matches m on m.conversation_id=c.id
  join public.profiles a on a.id=c.participant_a
  join public.profiles b on b.id=c.participant_b
  where p_status is null or m.status=p_status
  order by coalesce(c.last_message_at,m.matched_at) desc
  limit least(greatest(p_limit,1),200) offset greatest(p_offset,0);
end;
$$;

create or replace function public.admin_list_reports(
  p_reason text, p_status text default 'open', p_limit integer default 100, p_offset integer default 0
)
returns table (
  report_id uuid, reporter_profile_id uuid, reporter_name text,
  reported_profile_id uuid, reported_name text, report_reason text,
  details text, report_status text, created_at timestamptz
)
language plpgsql security definer
set search_path = public, pg_temp
as $$
begin
  if not public.has_admin_role(array['super_admin','moderator']) then
    raise exception 'Moderator access required';
  end if;
  perform public.write_admin_audit('reports.list','reports',null,p_reason,jsonb_build_object('status',p_status));
  return query
  select r.id,r.reporter_profile_id,reporter.display_name,r.reported_profile_id,
    reported.display_name,r.reason,r.details,r.status,r.created_at
  from public.reports r
  join public.profiles reporter on reporter.id=r.reporter_profile_id
  join public.profiles reported on reported.id=r.reported_profile_id
  where p_status is null or r.status=p_status
  order by r.created_at desc
  limit least(greatest(p_limit,1),200) offset greatest(p_offset,0);
end;
$$;

create or replace function public.admin_update_report(
  p_report_id uuid, p_status text, p_reason text
)
returns void
language plpgsql security definer
set search_path = public, pg_temp
as $$
begin
  if not public.has_admin_role(array['super_admin','moderator']) then
    raise exception 'Moderator access required';
  end if;
  if p_status not in ('open','reviewing','resolved','dismissed') then
    raise exception 'Invalid report status';
  end if;
  update public.reports set status=p_status where id=p_report_id;
  if not found then raise exception 'Report not found'; end if;
  perform public.write_admin_audit('report.status.update','report',p_report_id,p_reason,
    jsonb_build_object('status',p_status));
end;
$$;

create or replace function public.admin_set_admin_role(
  p_user_id uuid, p_role text, p_is_active boolean, p_reason text
)
returns void
language plpgsql security definer
set search_path = public, pg_temp
as $$
declare v_super_count integer;
begin
  if not public.has_admin_role(array['super_admin']) then
    raise exception 'Super Admin access required';
  end if;
  if p_role not in ('super_admin','moderator','support_admin') then
    raise exception 'Invalid admin role';
  end if;
  if not exists(select 1 from auth.users u where u.id=p_user_id) then
    raise exception 'Auth user not found';
  end if;
  if p_user_id=auth.uid() and (p_role<>'super_admin' or not p_is_active) then
    select count(*) into v_super_count from public.admin_users
    where role='super_admin' and is_active=true;
    if v_super_count<=1 then raise exception 'Cannot remove the last active Super Admin'; end if;
  end if;
  insert into public.admin_users(user_id,role,is_active,created_by)
  values(p_user_id,p_role,p_is_active,auth.uid())
  on conflict(user_id) do update set role=excluded.role,is_active=excluded.is_active;
  perform public.write_admin_audit('admin.role.update','admin_user',p_user_id,p_reason,
    jsonb_build_object('role',p_role,'is_active',p_is_active));
end;
$$;

create or replace function public.admin_set_platform_setting(
  p_setting_key text, p_setting_value jsonb, p_reason text
)
returns void
language plpgsql security definer
set search_path = public, pg_temp
as $$
declare v_mode text;
begin
  if not public.has_admin_role(array['super_admin']) then
    raise exception 'Super Admin access required';
  end if;
  if p_setting_key='registration_policy' then
    v_mode := p_setting_value->>'mode';
    if v_mode not in ('open','invite_only','approval_required','bhawsar_only') then
      raise exception 'Invalid registration policy mode';
    end if;
  elsif p_setting_key='discovery_policy' then
    v_mode := p_setting_value->>'mode';
    if v_mode not in ('all','selected_communities','bhawsar_only') then
      raise exception 'Invalid discovery policy mode';
    end if;
    if v_mode='selected_communities'
      and jsonb_typeof(p_setting_value->'communities')<>'array' then
      raise exception 'Selected community policy needs a communities array';
    end if;
  elsif p_setting_key='chat_retention_days_after_match_end' then
    if jsonb_typeof(p_setting_value)<>'number'
      or (p_setting_value#>>'{}')::integer not between 1 and 3650 then
      raise exception 'Retention must be between 1 and 3650 days';
    end if;
  else
    raise exception 'Unsupported platform setting';
  end if;

  insert into public.platform_settings(setting_key,setting_value,updated_by,updated_at)
  values(p_setting_key,p_setting_value,auth.uid(),now())
  on conflict(setting_key) do update set
    setting_value=excluded.setting_value,updated_by=excluded.updated_by,updated_at=now();
  perform public.write_admin_audit('platform.setting.update','platform_setting',null,p_reason,
    jsonb_build_object('setting_key',p_setting_key,'setting_value',p_setting_value));
end;
$$;

create or replace function public.admin_list_audit_logs(
  p_reason text, p_action text default null, p_limit integer default 100, p_offset integer default 0
)
returns table (
  audit_id uuid, admin_user_id uuid, action text, target_type text,
  target_id uuid, reason text, metadata jsonb, created_at timestamptz
)
language plpgsql security definer
set search_path = public, pg_temp
as $$
begin
  if not public.has_admin_role(array['super_admin']) then
    raise exception 'Super Admin access required';
  end if;
  perform public.write_admin_audit('audit_logs.list','admin_audit_logs',null,p_reason,
    jsonb_build_object('action_filter',p_action));
  return query
  select l.id,l.admin_user_id,l.action,l.target_type,l.target_id,l.reason,l.metadata,l.created_at
  from public.admin_audit_logs l
  where p_action is null or l.action=p_action
  order by l.created_at desc
  limit least(greatest(p_limit,1),200) offset greatest(p_offset,0);
end;
$$;

revoke all on function public.admin_list_conversations(text,text,integer,integer) from public,anon;
revoke all on function public.admin_list_reports(text,text,integer,integer) from public,anon;
revoke all on function public.admin_update_report(uuid,text,text) from public,anon;
revoke all on function public.admin_set_admin_role(uuid,text,boolean,text) from public,anon;
revoke all on function public.admin_set_platform_setting(text,jsonb,text) from public,anon;
revoke all on function public.admin_list_audit_logs(text,text,integer,integer) from public,anon;

grant execute on function public.admin_list_conversations(text,text,integer,integer) to authenticated;
grant execute on function public.admin_list_reports(text,text,integer,integer) to authenticated;
grant execute on function public.admin_update_report(uuid,text,text) to authenticated;
grant execute on function public.admin_set_admin_role(uuid,text,boolean,text) to authenticated;
grant execute on function public.admin_set_platform_setting(text,jsonb,text) to authenticated;
grant execute on function public.admin_list_audit_logs(text,text,integer,integer) to authenticated;

