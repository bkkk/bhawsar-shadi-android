# Bootstrap the first Bhawsar Shadi Super Admin

This is a one-time manual bootstrap for the first administrator. Do not put this SQL in a public API, Android app or browser JavaScript.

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

The account must already exist in `auth.users`. This step cannot be safely automated until the owner identifies the actual Auth account. Never create an admin account for an unverified email or expose an admin self-promotion endpoint.
