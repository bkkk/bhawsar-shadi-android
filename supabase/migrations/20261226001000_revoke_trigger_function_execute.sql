-- Bhawsar Shadi: trigger functions are invoked by PostgreSQL triggers only.
-- They must not be exposed as callable PostgREST RPCs to anon or authenticated clients.
revoke all on function public.end_matches_for_block() from public, anon, authenticated;
revoke all on function public.end_matches_for_suspended_profile() from public, anon, authenticated;
