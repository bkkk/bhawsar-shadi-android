-- Bhawsar Shadi: ensure blocks and account suspension terminate active matches.
-- Apply after migrations 001-008.

-- A connection is valid only while a mutual match remains active.
create or replace function public.are_connected(p_one uuid, p_two uuid)
returns boolean
language sql stable security definer
set search_path = public, pg_temp
as $$
  select exists (
    select 1 from public.matches m
    where m.profile_a=least(p_one,p_two)
      and m.profile_b=greatest(p_one,p_two)
      and m.status='active'
  );
$$;

-- Any block between participants ends their active match and disables participant chat.
create or replace function public.end_matches_for_block()
returns trigger
language plpgsql security definer
set search_path = public, pg_temp
as $$
declare
  v_conversation_id uuid;
begin
  update public.matches m
  set status='ended',
      ended_at=now(),
      ended_by_profile_id=new.blocker_profile_id,
      end_reason='A participant blocked the other profile'
  where m.profile_a=least(new.blocker_profile_id,new.blocked_profile_id)
    and m.profile_b=greatest(new.blocker_profile_id,new.blocked_profile_id)
    and m.status='active'
  returning m.conversation_id into v_conversation_id;

  if v_conversation_id is not null then
    insert into public.notifications(recipient_profile_id,actor_profile_id,kind,title,body)
    values(new.blocked_profile_id,new.blocker_profile_id,'match_ended',
      'Match ended','This match is no longer active.');
  end if;
  return new;
end;
$$;

drop trigger if exists end_matches_after_block on public.blocks;
create trigger end_matches_after_block
after insert on public.blocks
for each row execute function public.end_matches_for_block();

-- Suspending a profile is an admin block: end every active match involving it.
create or replace function public.end_matches_for_suspended_profile()
returns trigger
language plpgsql security definer
set search_path = public, pg_temp
as $$
declare
  v_match record;
  v_other_profile_id uuid;
begin
  if new.profile_status='suspended' and old.profile_status is distinct from new.profile_status then
    for v_match in
      select m.id,m.profile_a,m.profile_b,m.conversation_id
      from public.matches m
      where m.status='active' and (m.profile_a=new.id or m.profile_b=new.id)
      for update
    loop
      update public.matches
      set status='ended',ended_at=now(),ended_by_profile_id=null,
          end_reason='Profile suspended by platform moderation'
      where id=v_match.id;

      v_other_profile_id := case when v_match.profile_a=new.id then v_match.profile_b else v_match.profile_a end;
      insert into public.notifications(recipient_profile_id,actor_profile_id,kind,title,body)
      values(v_other_profile_id,null,'match_ended','Match ended',
        'This match is no longer active.');
    end loop;
  end if;
  return new;
end;
$$;

drop trigger if exists end_matches_after_profile_suspension on public.profiles;
create trigger end_matches_after_profile_suspension
after update of profile_status on public.profiles
for each row execute function public.end_matches_for_suspended_profile();

-- Explicitly prevent sending a message if either profile is no longer active.
create or replace function public.send_match_message(
  p_profile_id uuid,
  p_conversation_id uuid,
  p_body text
)
returns uuid
language plpgsql security definer
set search_path = public, pg_temp
as $$
declare
  v_message_id uuid;
  v_recipient uuid;
  v_limit integer;
  v_used integer;
begin
  if auth.uid() is null or not public.owns_profile(p_profile_id) then
    raise exception 'Not authorized to send from this profile';
  end if;
  if p_body is null or char_length(trim(p_body)) not between 1 and 4000 then
    raise exception 'Message must contain between 1 and 4000 characters';
  end if;
  if exists (
    select 1 from public.user_restrictions r
    where r.profile_id=p_profile_id and (r.expires_at is null or r.expires_at>now())
      and not r.can_chat
  ) then raise exception 'Messaging is currently restricted'; end if;

  select case when c.participant_a=p_profile_id then c.participant_b else c.participant_a end
  into v_recipient
  from public.conversations c
  join public.matches m on m.conversation_id=c.id and m.status='active'
  join public.profiles sender on sender.id=p_profile_id and sender.profile_status='active'
  join public.profiles recipient on recipient.id=
    case when c.participant_a=p_profile_id then c.participant_b else c.participant_a end
    and recipient.profile_status='active'
  where c.id=p_conversation_id
    and (c.participant_a=p_profile_id or c.participant_b=p_profile_id)
    and not exists (
      select 1 from public.blocks b
      where (b.blocker_profile_id=c.participant_a and b.blocked_profile_id=c.participant_b)
         or (b.blocker_profile_id=c.participant_b and b.blocked_profile_id=c.participant_a)
    );
  if v_recipient is null then raise exception 'Conversation is unavailable'; end if;

  select coalesce(r.daily_message_limit,100) into v_limit
  from public.user_restrictions r
  where r.profile_id=p_profile_id and (r.expires_at is null or r.expires_at>now());
  if v_limit is null then v_limit:=100; end if;
  select count(*) into v_used from public.messages m
  where m.sender_profile_id=p_profile_id and m.created_at>=date_trunc('day',now());
  if v_used>=v_limit then raise exception 'Daily message limit reached'; end if;

  insert into public.messages(conversation_id,sender_profile_id,body)
  values(p_conversation_id,p_profile_id,trim(p_body))
  returning id into v_message_id;

  update public.conversations set last_message_at=now() where id=p_conversation_id;
  insert into public.notifications(recipient_profile_id,actor_profile_id,kind,title,body)
  values(v_recipient,p_profile_id,'new_message','New message','You received a new message.');
  return v_message_id;
end;
$$;

revoke all on function public.send_match_message(uuid,uuid,text) from public,anon;
grant execute on function public.send_match_message(uuid,uuid,text) to authenticated;
