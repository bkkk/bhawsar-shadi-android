-- Bhawsar Shadi: retire one-sided interest workflow and migrate accepted legacy interests.
-- This cutover makes one-sided interest history private and disables the old accept/decline RPCs.

-- Convert legacy accepted interests into reciprocal swipe decisions.
insert into public.swipes(actor_profile_id,target_profile_id,decision,created_at,updated_at)
select i.sender_profile_id,i.receiver_profile_id,'interested',coalesce(i.created_at,now()),now()
from public.interests i
where i.status='accepted'
on conflict(actor_profile_id,target_profile_id) do update
set decision='interested',updated_at=now();

insert into public.swipes(actor_profile_id,target_profile_id,decision,created_at,updated_at)
select i.receiver_profile_id,i.sender_profile_id,'interested',coalesce(i.responded_at,i.created_at,now()),now()
from public.interests i
where i.status='accepted'
on conflict(actor_profile_id,target_profile_id) do update
set decision='interested',updated_at=now();

-- Existing accepted interest conversations become active mutual matches.
insert into public.matches(profile_a,profile_b,conversation_id,status,matched_at)
select distinct on (least(i.sender_profile_id,i.receiver_profile_id),greatest(i.sender_profile_id,i.receiver_profile_id))
  least(i.sender_profile_id,i.receiver_profile_id),
  greatest(i.sender_profile_id,i.receiver_profile_id),
  c.id,'active',coalesce(i.responded_at,i.created_at,now())
from public.interests i
join public.conversations c
  on c.participant_a=least(i.sender_profile_id,i.receiver_profile_id)
 and c.participant_b=greatest(i.sender_profile_id,i.receiver_profile_id)
where i.status='accepted'
order by least(i.sender_profile_id,i.receiver_profile_id),
         greatest(i.sender_profile_id,i.receiver_profile_id),
         coalesce(i.responded_at,i.created_at) desc
on conflict (profile_a,profile_b) where status='active' do nothing;

-- A match notification replaces historical request/accept/decline inbox events.
delete from public.notifications
where kind in ('interest_received','interest_accepted','interest_declined');

-- Legacy table is retained for audit/migration reference but is no longer readable or writable by app clients.
revoke all on public.interests from anon,authenticated;
revoke all on function public.send_interest(uuid,uuid,text) from public,anon,authenticated;
revoke all on function public.respond_to_interest(uuid,boolean) from public,anon,authenticated;
