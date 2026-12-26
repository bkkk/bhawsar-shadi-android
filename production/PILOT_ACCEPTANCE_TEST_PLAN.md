# Bhawsar Shadi — Pilot Acceptance and Security Test Plan

**Status:** Prepared; tests are not yet executed.  
**Target environment:** Separate Supabase staging project with synthetic adult profiles.  
**Required test identities:** User A, User B, User C, Moderator, Support Admin and Super Admin.  
**Do not run destructive deletion tests against real accounts.**

## 1. Registration and account ownership

| ID | Scenario | Expected result | Evidence |
|---|---|---|---|
| REG-01 | Create an account with email/password | Auth account is created; no profile is created automatically | Auth user record |
| REG-02 | Create an adult Bhawsar profile | Profile is created in draft status; not discoverable | Profile status and discovery result |
| REG-03 | Submit a non-Bhawsar community value | Server rejects profile creation even if client UI is modified | RPC error |
| REG-04 | Submit age below 18 or above 100 | Server rejects the profile | RPC error |
| REG-05 | Create a profile for son/daughter/sibling/relative | Only adult profile data can be submitted; profile remains owned by the signed-in account | Profile owner and profile_for |
| REG-06 | Sign in from a second account and try to read/update User A profile | Access is denied by RLS/owner-checked RPC | SQL/API response |
| REG-07 | Create two family profiles under one account | Both profiles appear in managed-profile switcher and can be selected independently | Android screen recording |
| REG-08 | Create a profile for an adult family member without the permission checkbox / direct RPC consent flag | Server rejects the request; old eight-argument RPC overload is not executable by authenticated users | RPC permission and error response |
| REG-09 | Create a family profile with explicit permission confirmation | Profile is created in draft with server-side consent timestamp/account ID | Profile row; do not store the relative's unnecessary private data |

## 2. Profile approval, visibility and moderation

| ID | Scenario | Expected result | Evidence |
|---|---|---|---|
| MOD-01 | New draft profile searches discovery | Draft profile does not appear | Discovery results |
| MOD-02 | Moderator approves profile | Profile becomes eligible for discovery subject to filters | Audit log and discovery |
| MOD-03 | Member tries to set own verified/status fields | Direct table update is denied; user profile RPC cannot change these fields | Permission/RPC response |
| MOD-04 | Member hides profile from discovery | Profile is excluded from other users' discovery; account and active chats remain available | Two-account check |
| MOD-05 | Member restores discovery visibility | Profile becomes eligible again | Two-account check |
| MOD-06 | Moderator hides/suspends/restores profile | Only authorized roles can do so; action is recorded | Admin audit log |

## 3. Partner preferences and discovery

| ID | Scenario | Expected result | Evidence |
|---|---|---|---|
| PREF-01 | Save minimum/maximum age and height | Owner RPC accepts valid ranges | Stored preference row |
| PREF-02 | Save inverted age or height ranges | Server rejects the change | RPC error |
| PREF-03 | User A prefers ages 25–30; User B is 34 | User B is excluded from A's results | Discovery result |
| PREF-04 | A fits B's criteria but B does not fit A's | They are not shown as a two-way compatible pair | Discovery result |
| PREF-05 | Clear a range and preferred-gender list | Empty fields mean unrestricted for that dimension | Discovery result |
| PREF-06 | User A requests discovery of another community | Server returns only Bhawsar community profiles | Discovery result |
| PREF-07 | Save city/state, education, occupation, income and sub-community preferences | Both profiles must satisfy these preferences, using case-insensitive matching | Two-account discovery results |
| PREF-08 | Clear advanced preference lists | Empty lists do not restrict that dimension | Discovery result |

## 4. Interested, Uninterested, matching and chat

| ID | Scenario | Expected result | Evidence |
|---|---|---|---|
| MATCH-01 | A marks B Interested; B has not responded | No match; B cannot see A's one-sided interest or receive an incoming-like notification | Both accounts |
| MATCH-02 | B also marks A Interested | Exactly one active mutual match and a new conversation are created | Match and conversation rows |
| MATCH-03 | A changes Interested to Uninterested | Active match ends; participant chat access stops | Match status and chat query |
| MATCH-04 | A and B later both mark Interested again | New match and a new conversation; old conversation is not reactivated | Match/conversation IDs |
| MATCH-05 | User C tries to read A/B messages | Denied | RLS query |
| MATCH-06 | A/B chat while match is active | Only participants can send/read messages | Two-account chat |
| MATCH-07 | Match ends while chat screen is open | Further reads/sends are denied; UI returns to active matches | Android + API response |
| MATCH-08 | Realtime message arrives for active conversation | Participants receive insert event; unrelated user does not | Device logs/two clients |
| MATCH-09 | User A blocks B | Match ends and chat access is revoked | Block and match rows |
| DISC-01 | Search by name, age range and city | Results narrow accordingly while server-side community and two-way rules remain enforced | Discovery result |
| DISC-02 | Open discovery without search filters | Profiles are ordered newest-first and respect the 20-profile page size | Discovery result |
| DISC-03 | Review the first 20 profiles and request more | The next page loads without duplicating the first page; filters and two-way rules still apply | Android two-account test |
| DISC-04 | Reach the final discovery page | The app reports that no more eligible profiles are available and does not loop indefinitely | Android test |

## 5. Photos and private Storage

| ID | Scenario | Expected result | Evidence |
|---|---|---|---|
| PHOTO-01 | Owner uploads JPEG under 3 MB | Object stored in private bucket; metadata starts pending review | Storage and photo rows |
| PHOTO-02 | Upload a non-JPEG or invalid path through the metadata RPC | Registration RPC rejects it | RPC response |
| PHOTO-03 | Upload more than five registered photos for one profile | Server rejects the sixth photo | Photo count |
| PHOTO-04 | Another user requests a pending/private photo | No usable signed URL or object access | Storage response |
| PHOTO-05 | Moderator approves the photo | It can be shown only according to its visibility setting | Discovery/photo preview |
| PHOTO-06 | Owner marks photo private | Other members cannot retrieve it | Two-account storage test |
| PHOTO-07 | Owner selects approved primary photo | One approved primary image is used in discovery | Photo metadata and UI |
| PHOTO-08 | A user tries to change moderation status or verify a photo | Client cannot update protected metadata | Permission/RPC response |
| PHOTO-09 | Owner deletes photo | Object and metadata row are removed | Storage/DB records |

## 6. Report, block and admin roles

| ID | Scenario | Expected result | Evidence |
|---|---|---|---|
| ADMIN-01 | User reports another profile | Report is created under reporter ownership | Report row |
| ADMIN-02 | User attempts to create report as another user | Denied | API response |
| ADMIN-03 | Support Admin opens chat content | Denied | Admin UI/RPC response |
| ADMIN-04 | Moderator opens chat without a reason | Denied | Admin UI/RPC response |
| ADMIN-05 | Moderator opens chat with a case reason | Access is allowed and audit event is written before content is returned | Audit log |
| ADMIN-06 | User tries to call admin RPC | Denied | RPC response |
| ADMIN-07 | Moderator attempts to manage Super Admin roles/settings | Denied | Admin UI/RPC response |
| ADMIN-08 | Super Admin manages roles/settings | Allowed and audited | Audit log |
| ADMIN-09 | A signed-in user probes `are_connected` with two profiles neither of which they own | The function returns false; it must not disclose another pair's match status | Two-account RPC test |
| ADMIN-10 | First Super Admin signs into the deployed admin console | The verified owner account is recognized as `super_admin` | Admin console session and role check |

## 7. Account deletion and retention

| ID | Scenario | Expected result | Evidence |
|---|---|---|---|
| DEL-01 | Call delete-account without a valid JWT | Rejected by Edge Function JWT verification | HTTP response |
| DEL-02 | Signed-in user sends confirmation other than DELETE | Rejected; account remains active | HTTP response |
| DEL-03 | Signed-in non-admin confirms DELETE in staging | Auth account and cascading profile-related rows are deleted | Auth/DB checks |
| DEL-04 | Verify photo cleanup after account deletion | Private objects are removed; cleanup-pending is surfaced if removal fails | Storage bucket |
| DEL-05 | Admin attempts member self-delete flow | Rejected; admin must use controlled offboarding | HTTP response |
| DEL-06 | Delete-account is called twice | Second call rejects invalid session; no unrelated user is affected | HTTP response |
| DEL-07 | Confirm backup and audit retention | Data retained only for documented period and legal/safety basis | Operations evidence |

## 8. Platform security checks

- [ ] Test every user-facing table and RPC using two independent Auth accounts.
- [ ] Verify no client role has TRUNCATE, REFERENCES or TRIGGER privileges on application tables.
- [ ] Verify direct client UPDATE on profiles remains revoked.
- [ ] Verify photo metadata insert/update is RPC-only.
- [ ] Verify Storage policies enforce profile-folder ownership.
- [ ] Verify all SECURITY DEFINER functions have a fixed safe search_path and an explicit owner/admin check appropriate to the operation.
- [ ] Verify Support Admin has no chat-content path, including direct RPC attempts.
- [ ] Verify admin chat access always requires a reason and emits an audit record.
- [ ] Verify rate limits and pagination under realistic load.
- [ ] Verify no service-role key, database password or FCM service-account key is present in Android/admin browser assets or repository history.
- [ ] Confirm staging backup restore, incident response and data deletion procedures.

## 9. Device and release acceptance

- [ ] Install APK on at least one supported Android 11+ device and one newer Android device.
- [ ] Test poor network, offline mode, retry, session expiry and OAuth return handling.
- [ ] Test image picker, compression, orientation and signed-image refresh.
- [ ] Test Realtime delivery using two separate physical devices.
- [ ] Test accessibility, keyboard behavior, small screens and large text.
- [ ] Run internal/closed Play testing with synthetic or explicitly consenting users.
- [ ] Create and verify a signed release AAB; debug APK is not a store release.
- [ ] Complete privacy, terms, grievance/support and community-safety sign-off before public release.

**Pilot rule:** Do not onboard real users until registration, two-way matching, chat authorization, photo privacy, admin role boundaries and deletion have passed on staging.
