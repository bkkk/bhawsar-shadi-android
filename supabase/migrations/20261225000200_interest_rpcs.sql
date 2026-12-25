-- Bhawsar Shadi: secure transactional interest operations.
-- Apply after 20261225000100_initial_schema.sql.

-- Do not permit clients to directly create or mutate interest status.
drop policy if exists interests_insert on public.interests;
drop policy if exists interests_update on public.interests;
revoke insert, update, delete on public.interests from authenticated;
grant select on public.interests to authenticated;

create or replace function public.send_interest(
  p_sender_profile_id uuid,
  p_receiver_profile_id uuid,
  p_message text default null
)
returns uuid
language plpgsql
security definer
set search_path = public
as $$
declare
  v_interest_id uuid;
begin
  if auth.uid() is null or not public.owns_profile(p_sender_profile_id) then
    raise exception 'Not authorized to send from this profile';
  end if;
  if p_sender_profile_id = p_receiver_profile_id then
    raise exception 'Cannot send interest to the same profile';
  end if;
  if not exists (
    select 1 from public.profiles p
    where p.id = p_receiver_profile_id and p.profile_status = 'active'
  ) or public.is_blocked_for_current_user(p_receiver_profile_id) then
    raise exception 'Profile is unavailable';
  end if;
  if exists (
    select 1 from public.blocks b
    where (b.blocker_profile_id = p_sender_profile_id and b.blocked_profile_id = p_receiver_profile_id)
       or (b.blocker_profile_id = p_receiver_profile_id and b.blocked_profile_id = p_sender_profile_id)
  ) then
    raise exception 'Interest cannot be sent';
  end if;

  insert into public.interests(sender_profile_id, receiver_profile_id, message)
  values (p_sender_profile_id, p_receiver_profile_id, left(p_message, 500))
  on conflict (sender_profile_id, receiver_profile_id) do update
    set status = 'pending', message = excluded.message,
        created_at = now(), responded_at = null
    where public.interests.status in ('declined','cancelled')
  returning id into v_interest_id;

  if v_interest_id is null then
    select i.id into v_interest_id
    from public.interests i
    where i.sender_profile_id = p_sender_profile_id
      and i.receiver_profile_id = p_receiver_profile_id;
  else
    insert into public.notifications(recipient_profile_id, actor_profile_id, kind, title, body)
    values (p_receiver_profile_id, p_sender_profile_id, 'interest_received',
            'New interest received', 'Someone has expressed interest in this profile.');
  end if;

  return v_interest_id;
end;
$$;

create or replace function public.respond_to_interest(
  p_interest_id uuid,
  p_accept boolean
)
returns uuid
language plpgsql
security definer
set search_path = public
as $$
declare
  v_interest public.interests%rowtype;
  v_conversation_id uuid;
begin
  select * into v_interest
  from public.interests
  where id = p_interest_id
  for update;

  if not found or not public.owns_profile(v_interest.receiver_profile_id) then
    raise exception 'Interest not found or not authorized';
  end if;
  if v_interest.status <> 'pending' then
    raise exception 'Interest is no longer pending';
  end if;
  if exists (
    select 1 from public.blocks b
    where (b.blocker_profile_id = v_interest.sender_profile_id and b.blocked_profile_id = v_interest.receiver_profile_id)
       or (b.blocker_profile_id = v_interest.receiver_profile_id and b.blocked_profile_id = v_interest.sender_profile_id)
  ) then
    raise exception 'This interest is no longer available';
  end if;

  update public.interests
  set status = case when p_accept then 'accepted' else 'declined' end,
      responded_at = now()
  where id = p_interest_id;

  if p_accept then
    insert into public.conversations(participant_a, participant_b)
    values (least(v_interest.sender_profile_id, v_interest.receiver_profile_id),
            greatest(v_interest.sender_profile_id, v_interest.receiver_profile_id))
    on conflict (participant_a, participant_b) do update
      set participant_a = excluded.participant_a
    returning id into v_conversation_id;

    insert into public.notifications(recipient_profile_id, actor_profile_id, kind, title, body)
    values (v_interest.sender_profile_id, v_interest.receiver_profile_id,
            'interest_accepted', 'Interest accepted', 'Your interest was accepted.');
  else
    insert into public.notifications(recipient_profile_id, actor_profile_id, kind, title, body)
    values (v_interest.sender_profile_id, v_interest.receiver_profile_id,
            'interest_declined', 'Interest update', 'Your interest received a response.');
  end if;

  return v_conversation_id;
end;
$$;

revoke all on function public.send_interest(uuid, uuid, text) from public, anon;
revoke all on function public.respond_to_interest(uuid, boolean) from public, anon;
grant execute on function public.send_interest(uuid, uuid, text) to authenticated;
grant execute on function public.respond_to_interest(uuid, boolean) to authenticated;
