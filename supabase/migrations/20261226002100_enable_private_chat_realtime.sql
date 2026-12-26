-- Realtime emits events only to clients whose existing SELECT RLS permits the row.
-- The messages policy permits only participants in a currently active, unblocked match.
alter publication supabase_realtime add table public.messages, public.matches, public.conversations;
