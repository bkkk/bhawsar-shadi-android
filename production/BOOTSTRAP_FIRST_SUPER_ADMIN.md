# Bootstrap the first Bhawsar Shadi Super Admin

<aside>
**Completed on 26 December 2026.** The project's only email-confirmed Auth account has been assigned the active `super_admin` role. The bootstrap action was recorded in `admin_audit_logs`. Do not run the SQL below again unless you are deliberately recovering a database after verifying its current admin state.
</aside>

This is a one-time owner-level recovery procedure only. Never put this SQL in a public API, Android app or browser JavaScript.

## Steps
1. Create a normal user account using a trusted email address (email signup in the app or Supabase Dashboard > Authentication > Users).
2. In Supabase Dashboard > Authentication > Users, copy the user's UUID.
3. Open SQL Editor and execute the statement below after replacing the placeholder with that UUID.
4. Sign in to the Admin Console using that user's email/password and confirm that the role shows `super_admin`.
5. Keep the first Super Admin account protected with a unique password and MFA where available. Do not share the login.

```sql
insert into public.admin_users (user_id, role, is_active, created_by)
values ('PASTE_AUTH_USER_UUID_HERE'::uuid, 'super_admin', true, null)
on conflict (user_id) do update
set role = 'super_admin', is_active = true;
```

The account must already exist in `auth.users` and have a confirmed email. This project already has its first active Super Admin; this document is retained for recovery/reference. Never create an admin account for an unverified email or expose an admin self-promotion endpoint.
