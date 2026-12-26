-- Close a post-unmatch history gap: ordinary participants can read chat rows only
-- while the corresponding match is active. Moderation reads remain available only
-- through the audited Moderator/Super Admin RPC.

drop policy if exists conversations_select on public.conversations;
create policy conversations_select on public.conversations
for select to authenticated
using (
  (public.owns_profile(participant_a) or public.owns_profile(participant_b))
  and public.are_connected(participant_a,participant_b)
  and not exists (
    select 1 from public.blocks b
    where (b.blocker_profile_id=participant_a and b.blocked_profile_id=participant_b)
       or (b.blocker_profile_id=participant_b and b.blocked_profile_id=participant_a)
  )
);

drop policy if exists messages_select on public.messages;
create policy messages_select on public.messages
for select to authenticated
using (
  exists (
    select 1
    from public.conversations c
    where c.id=conversation_id
      and (public.owns_profile(c.participant_a) or public.owns_profile(c.participant_b))
      and public.are_connected(c.participant_a,c.participant_b)
      and not exists (
        select 1 from public.blocks b
        where (b.blocker_profile_id=c.participant_a and b.blocked_profile_id=c.participant_b)
           or (b.blocker_profile_id=c.participant_b and b.blocked_profile_id=c.participant_a)
      )
  )
);
