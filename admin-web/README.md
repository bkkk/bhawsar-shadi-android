# Bhawsar Shadi Admin Console

The production admin is a separate web app, not a hidden Android screen.

## Required screens
- Overview and operational counts
- Profiles: search, inspect, add for an existing Auth account, verify, hide, suspend/block and restore
- Swipes: moderator-only view of current directed decisions
- Matches: current and ended reciprocal matches
- Conversations: list and audited message review
- Reports and photo moderation
- Restrictions: discovery/like/chat switches, daily swipe limit, daily message limit, maximum active matches and expiry
- Admin roster and roles
- Platform settings and append-only audit log

## Backend contract
Use Supabase Auth for sign-in. Every admin route must check the signed-in user against \`admin_users\` on the server. Use the role-gated RPCs in migrations 004 and 006; do not grant broad table reads and do not put a service-role key in browser JavaScript.

Chat content is personal data. The UI must require a reason/case reference before opening a conversation. The backend independently enforces moderator role, validates the reason and records every read to \`admin_audit_logs\`. Support Admin cannot read chats.

## Delivery state
A Next.js 16.5.3 / React 19.3.1 admin UI shell now exists in app/. It includes navigation, an overview, safety controls, restriction layout and a reason-entry screen for chat review. It is a UI prototype only: no real records are shown, no admin is authenticated, and no mutation or chat read is submitted. Complete server-side Supabase session handling and role-checked RPC integration before deployment.
