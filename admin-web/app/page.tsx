"use client";

import { useEffect, useMemo, useState } from "react";
import { createClient, SupabaseClient } from "@supabase/supabase-js";

type Row = Record<string, unknown>;
type Role = "super_admin" | "moderator" | "support_admin";
type LoginMode = "sign-in" | "forgot-password" | "update-password";
const sections = [
  { id: "overview", label: "Overview" },
  { id: "profiles", label: "Profiles" },
  { id: "swipes", label: "Swipe decisions" },
  { id: "matches", label: "Matches" },
  { id: "chats", label: "Chat review" },
  { id: "reports", label: "Reports" },
  { id: "photos", label: "Photo review" },
  { id: "limits", label: "Restrictions" },
  { id: "admins", label: "Admin users" },
  { id: "audit", label: "Audit log" },
  { id: "settings", label: "Platform settings" },
] as const;
type SectionId = (typeof sections)[number]["id"];
const roles: Role[] = ["super_admin", "moderator", "support_admin"];
const asRows = (data: unknown): Row[] => Array.isArray(data) ? data as Row[] : [];
const str = (value: unknown) => value == null ? "" : String(value);
const json = (value: unknown) => typeof value === "string" ? value : JSON.stringify(value, null, 2);

export default function AdminHome() {
  const url = process.env.NEXT_PUBLIC_SUPABASE_URL;
  const key = process.env.NEXT_PUBLIC_SUPABASE_PUBLISHABLE_KEY;
  const supabase = useMemo<SupabaseClient | null>(
    () => url && key ? createClient(url, key) : null,
    [url, key]
  );

  const [active, setActive] = useState<SectionId>("overview");
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [newPassword, setNewPassword] = useState("");
  const [confirmPassword, setConfirmPassword] = useState("");
  const [loginMode, setLoginMode] = useState<LoginMode>("sign-in");
  const [notice, setNotice] = useState("");
  const [userEmail, setUserEmail] = useState("");
  const [role, setRole] = useState<Role | null>(null);
  const [signedIn, setSignedIn] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [rows, setRows] = useState<Row[]>([]);
  const [reason, setReason] = useState("Admin workspace review");
  const [search, setSearch] = useState("");
  const [profileId, setProfileId] = useState("");
  const [reportId, setReportId] = useState("");
  const [photoId, setPhotoId] = useState("");
  const [conversationId, setConversationId] = useState("");
  const [chatMessages, setChatMessages] = useState<Row[]>([]);
  const [photoUrls, setPhotoUrls] = useState<Record<string, string>>({});
  const [newAdminId, setNewAdminId] = useState("");
  const [newAdminRole, setNewAdminRole] = useState<Role>("moderator");
  const [profileAccountId, setProfileAccountId] = useState("");
  const [profileDisplayName, setProfileDisplayName] = useState("");
  const [profileGender, setProfileGender] = useState("woman");
  const [profileAge, setProfileAge] = useState("18");
  const [profileCommunity, setProfileCommunity] = useState("Bhawsar");
  const [profileCity, setProfileCity] = useState("");
  const [settingKey, setSettingKey] = useState("discovery_policy");
  const [settingJson, setSettingJson] = useState("");
  const [status, setStatus] = useState("active");
  const [restriction, setRestriction] = useState({
    canDiscover: true, canLike: true, canChat: true,
    swipeLimit: 100, messageLimit: 100, matchLimit: 100
  });

  async function checkSession(client: SupabaseClient) {
    const { data: sessionData } = await client.auth.getSession();
    const session = sessionData.session;
    if (!session) { setSignedIn(false); setRole(null); setUserEmail(""); return; }
    const { data, error: roleError } = await client.rpc("has_admin_role", {
      p_roles: roles
    });
    if (roleError || data !== true) {
      await client.auth.signOut();
      setSignedIn(false);
      setRole(null);
      setError(roleError?.message || "This account does not have an active administrator role.");
      return;
    }
    let resolved: Role | null = null;
    for (const candidate of roles) {
      const result = await client.rpc("has_admin_role", { p_roles: [candidate] });
      if (!result.error && result.data === true) { resolved = candidate; break; }
    }
    if (!resolved) {
      await client.auth.signOut();
      setError("Could not verify an active admin role.");
      return;
    }
    setRole(resolved);
    setUserEmail(session.user.email || "");
    setSignedIn(true);
    setError("");
  }

  useEffect(() => {
    if (!supabase) return;

    const recoveryCallback = new URLSearchParams(window.location.search).get("mode") === "reset";
    if (recoveryCallback) setLoginMode("update-password");
    else void checkSession(supabase);

    const { data } = supabase.auth.onAuthStateChange((event, session) => {
      if (event === "PASSWORD_RECOVERY") {
        setLoginMode("update-password");
        setSignedIn(false);
        setRole(null);
        setUserEmail(session?.user.email || "");
        setPassword("");
        setNewPassword("");
        setConfirmPassword("");
        setError("");
        setNotice("");
      } else if (!session) {
        setSignedIn(false);
        setRole(null);
        setUserEmail("");
      }
    });
    return () => data.subscription.unsubscribe();
    // The Supabase client is stable for this page lifecycle.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [supabase]);

  async function signIn() {
    if (!supabase) return;
    setBusy(true); setError(""); setNotice("");
    try {
      const result = await supabase.auth.signInWithPassword({ email: email.trim(), password });
      if (result.error) throw result.error;
      await checkSession(supabase);
    } catch (e) { setError(e instanceof Error ? e.message : "Sign-in failed."); }
    finally { setBusy(false); }
  }

  async function requestPasswordReset() {
    if (!supabase) return;
    if (!email.trim()) { setError("Enter your administrator email address first."); return; }
    setBusy(true); setError(""); setNotice("");
    try {
      const { error: resetError } = await supabase.auth.resetPasswordForEmail(email.trim(), {
        redirectTo: "https://bhawsar-shadi-admin.vercel.app/?mode=reset"
      });
      if (resetError) throw resetError;
      setNotice("If an account exists for this email, a password-reset link has been sent. Check your inbox and spam folder.");
    } catch (e) {
      setError(e instanceof Error ? e.message : "Could not send the password-reset email.");
    } finally {
      setBusy(false);
    }
  }

  async function updateRecoveredPassword() {
    if (!supabase) return;
    if (newPassword.length < 8) { setError("Use a password with at least 8 characters."); return; }
    if (newPassword !== confirmPassword) { setError("The passwords do not match."); return; }
    setBusy(true); setError(""); setNotice("");
    try {
      const { error: updateError } = await supabase.auth.updateUser({ password: newPassword });
      if (updateError) throw updateError;
      await supabase.auth.signOut();
      setLoginMode("sign-in");
      setPassword("");
      setNewPassword("");
      setConfirmPassword("");
      setNotice("Password updated successfully. Sign in with your new password.");
      const cleanUrl = new URL(window.location.href);
      cleanUrl.searchParams.delete("mode");
      window.history.replaceState({}, "", cleanUrl.toString());
    } catch (e) {
      setError(e instanceof Error ? e.message : "Could not update the password. Request a new reset link and try again.");
    } finally {
      setBusy(false);
    }
  }

  async function signOut() {
    if (!supabase) return;
    await supabase.auth.signOut();
    setSignedIn(false); setRole(null); setRows([]); setChatMessages([]);
  }

  async function callRows(name: string, args: Row) {
    if (!supabase) return;
    if (reason.trim().length < 5) throw new Error("Enter a moderation reason of at least 5 characters.");
    const { data, error: rpcError } = await supabase.rpc(name, { ...args, p_reason: reason.trim() });
    if (rpcError) throw rpcError;
    setRows(asRows(data));
  }

  async function loadSection(section: SectionId = active) {
    if (!supabase || !signedIn) return;
    setBusy(true); setError(""); setChatMessages([]);
    try {
      switch (section) {
        case "overview": {
          const [p, m, r] = await Promise.all([
            supabase.rpc("admin_list_profiles", { p_reason: reason, p_limit: 200, p_offset: 0 }),
            supabase.rpc("admin_list_matches", { p_reason: reason, p_limit: 200, p_offset: 0 }),
            role === "support_admin" ? Promise.resolve({ data: [], error: null }) :
              supabase.rpc("admin_list_reports", { p_reason: reason, p_status: "open", p_limit: 200, p_offset: 0 })
          ]);
          if (p.error) throw p.error; if (m.error) throw m.error; if (r.error) throw r.error;
          setRows([{ total_profiles: asRows(p.data).length, matches_in_sample: asRows(m.data).length, open_reports_in_sample: asRows(r.data).length }]);
          break;
        }
        case "profiles":
          await callRows("admin_list_profiles", { p_status: null, p_search: search || null, p_limit: 100, p_offset: 0 }); break;
        case "swipes":
          if (role === "support_admin") throw new Error("Swipe inspection is restricted to Moderator and Super Admin.");
          await callRows("admin_list_swipes", { p_decision: null, p_limit: 100, p_offset: 0 }); break;
        case "matches":
          await callRows("admin_list_matches", { p_status: null, p_limit: 100, p_offset: 0 }); break;
        case "chats":
          if (role === "support_admin") throw new Error("Support Admin cannot read conversation content.");
          if (!conversationId.trim()) {
            await callRows("admin_list_conversations", { p_status: "active", p_limit: 100, p_offset: 0 });
            break;
          }
          await readChat(); break;
        case "reports":
          if (role === "support_admin") throw new Error("Report review is restricted to Moderator and Super Admin.");
          await callRows("admin_list_reports", { p_status: "open", p_limit: 100, p_offset: 0 }); break;
        case "photos":
          if (role === "support_admin") throw new Error("Photo review is restricted to Moderator and Super Admin.");
          await callRows("admin_list_pending_photos", { p_limit: 100, p_offset: 0 }); break;
        case "admins":
          if (role !== "super_admin") throw new Error("Only Super Admin can manage admin roles.");
          await callRows("admin_list_admin_users", { p_limit: 100, p_offset: 0 }); break;
        case "audit":
          if (role !== "super_admin") throw new Error("Only Super Admin can view the audit log.");
          await callRows("admin_list_audit_logs", { p_action: null, p_limit: 100, p_offset: 0 }); break;
        case "settings":
          if (role !== "super_admin") throw new Error("Only Super Admin can change platform settings.");
          await callRows("admin_list_platform_settings", {}); break;
        case "limits":
          setRows([]); break;
      }
    } catch (e) { setError(e instanceof Error ? e.message : "Could not load this section."); }
    finally { setBusy(false); }
  }

  async function readChat() {
    if (!supabase || !conversationId.trim()) return;
    if (role === "support_admin") throw new Error("Support Admin cannot read conversation content.");
    if (reason.trim().length < 5) throw new Error("A case reference or reason is required for every chat review.");
    const { data, error: rpcError } = await supabase.rpc("admin_get_chat_messages", {
      p_conversation_id: conversationId.trim(), p_reason: reason.trim(), p_limit: 100, p_before: null
    });
    if (rpcError) throw rpcError;
    setChatMessages(asRows(data));
    setRows([]);
  }

  async function action(name: string, args: Row) {
    if (!supabase) return;
    setBusy(true); setError("");
    try {
      if (reason.trim().length < 5) throw new Error("Enter a reason of at least 5 characters.");
      const { error: rpcError } = await supabase.rpc(name, { ...args, p_reason: reason.trim() });
      if (rpcError) throw rpcError;
      await loadSection();
    } catch (e) { setError(e instanceof Error ? e.message : "Action failed."); }
    finally { setBusy(false); }
  }

  useEffect(() => {
    if (!supabase || active !== "photos" || role === "support_admin") {
      setPhotoUrls({});
      return;
    }
    let cancelled = false;
    const pending = rows.filter((row) => typeof row.storage_path === "string");
    if (pending.length === 0) {
      setPhotoUrls({});
      return;
    }
    void Promise.all(pending.map(async (row) => {
      const photoId = str(row.photo_id);
      const path = str(row.storage_path);
      const { data, error: signedUrlError } = await supabase.storage
        .from("profile-photos")
        .createSignedUrl(path, 5 * 60);
      return signedUrlError || !data?.signedUrl ? null : [photoId, data.signedUrl] as const;
    })).then((entries) => {
      if (!cancelled) {
        setPhotoUrls(Object.fromEntries(entries.filter((entry): entry is readonly [string, string] => entry !== null)));
      }
    });
    return () => { cancelled = true; };
  }, [supabase, active, role, rows]);

  const current = sections.find((s) => s.id === active)!;
  const stats = rows[0] || {};
  const needsConfig = !url || !key;

  function tableValue(value: unknown) {
    if (value == null) return "—";
    if (typeof value === "object") return JSON.stringify(value);
    return String(value);
  }

  if (needsConfig) return (
    <main className="login-shell">
      <section className="login-card">
        <h1>Bhawsar Shadi Admin</h1>
        <p>Configure the Supabase URL and publishable key in the Vercel environment variables.</p>
        <code>NEXT_PUBLIC_SUPABASE_URL</code>
        <code>NEXT_PUBLIC_SUPABASE_PUBLISHABLE_KEY</code>
      </section>
    </main>
  );

  if (!signedIn) return (
    <main className="login-shell">
      <section className="login-card">
        <div className="brand-mark">B</div>
        <h1>Bhawsar Shadi</h1>
        {loginMode === "sign-in" && (
          <>
            <p>Secure administrator sign-in</p>
            <label>Email address<input value={email} onChange={e => setEmail(e.target.value)} type="email" autoComplete="username" /></label>
            <label>Password<input value={password} onChange={e => setPassword(e.target.value)} type="password" autoComplete="current-password" /></label>
            <button className="primary-button" onClick={signIn} disabled={busy || !email || !password}>{busy ? "Signing in…" : "Sign in"}</button>
            <button type="button" className="text-button" onClick={() => { setLoginMode("forgot-password"); setError(""); setNotice(""); }}>Forgot password?</button>
            <small>Only active accounts with an assigned admin role can enter.</small>
          </>
        )}
        {loginMode === "forgot-password" && (
          <>
            <p>Reset your administrator password</p>
            <label>Email address<input value={email} onChange={e => setEmail(e.target.value)} type="email" autoComplete="email" /></label>
            <button className="primary-button" onClick={requestPasswordReset} disabled={busy || !email.trim()}>{busy ? "Sending…" : "Send reset link"}</button>
            <button type="button" className="text-button" onClick={() => { setLoginMode("sign-in"); setError(""); setNotice(""); }}>Back to sign in</button>
          </>
        )}
        {loginMode === "update-password" && (
          <>
            <p>Choose a new administrator password</p>
            <label>New password<input value={newPassword} onChange={e => setNewPassword(e.target.value)} type="password" autoComplete="new-password" /></label>
            <label>Confirm new password<input value={confirmPassword} onChange={e => setConfirmPassword(e.target.value)} type="password" autoComplete="new-password" /></label>
            <button className="primary-button" onClick={updateRecoveredPassword} disabled={busy || !newPassword || !confirmPassword}>{busy ? "Updating…" : "Update password"}</button>
            <small>The reset link must be valid and not expired. Use at least 8 characters.</small>
          </>
        )}
        {notice && <p className="success-text" role="status">{notice}</p>}
        {error && <p className="error-text" role="alert">{error}</p>}
      </section>
    </main>
  );

  return (
    <main className="admin-shell">
      <aside className="sidebar">
        <div className="brand"><div className="brand-mark">B</div><div><strong>Bhawsar Shadi</strong><span>ADMIN CONSOLE</span></div></div>
        <div className="nav-label">WORKSPACE</div>
        <nav aria-label="Admin navigation">
          {sections.map(s => (
            <button key={s.id} className={active === s.id ? "nav-item active" : "nav-item"}
              onClick={() => { setActive(s.id); setRows([]); setChatMessages([]); setError(""); }}>
              <span className="nav-icon">›</span>{s.label}
            </button>
          ))}
        </nav>
        <div className="sidebar-footer"><span className="status-dot" /><span>Authenticated · {role}</span></div>
      </aside>

      <section className="main-panel">
        <header className="topbar">
          <div><div className="eyebrow">BHAWSAR SHADI / ADMIN</div><h1>{current.label}</h1></div>
          <div className="admin-chip"><div className="avatar">A</div><div><strong>{userEmail}</strong><span>{role}</span></div><button onClick={signOut}>Sign out</button></div>
        </header>

        <div className="notice"><strong>Privileged workspace</strong><span>Every admin read/action is checked by PostgreSQL RPCs. Chat access is limited to Moderator and Super Admin and audited by case reason.</span></div>

        <div className="toolbar">
          <label>Audit reason / case reference<input value={reason} onChange={e => setReason(e.target.value)} placeholder="At least 5 characters" /></label>
          {active === "profiles" && <label>Search<input value={search} onChange={e => setSearch(e.target.value)} placeholder="Name, city or profile" /></label>}
          <button className="primary-button" onClick={() => void loadSection()} disabled={busy || reason.trim().length < 5}>{busy ? "Loading…" : "Load data"}</button>
        </div>

        {error && <div className="error-banner">{error}</div>}

        {active === "overview" && rows.length > 0 && (
          <div className="metric-grid">
            <article className="metric-card"><span>Profiles in latest sample</span><strong>{tableValue(stats.total_profiles)}</strong><small>First 200 records</small></article>
            <article className="metric-card"><span>Matches in latest sample</span><strong>{tableValue(stats.matches_in_sample)}</strong><small>Includes match history</small></article>
            <article className="metric-card"><span>Open reports in latest sample</span><strong>{tableValue(stats.open_reports_in_sample)}</strong><small>Not a global count</small></article>
          </div>
        )}

        {active === "chats" && role !== "support_admin" && (
          <article className="panel-card">
            <h3>Open a conversation for a safety review</h3>
            <label>Conversation UUID<input value={conversationId} onChange={e => setConversationId(e.target.value)} placeholder="Paste conversation ID" /></label>
            <p>Each request is recorded with your admin ID, conversation, reason and timestamp before message content is returned.</p>
            <button className="primary-button" disabled={busy || !conversationId || reason.trim().length < 5}
              onClick={() => { setBusy(true); setError(""); void readChat().catch(e => setError(e instanceof Error ? e.message : "Chat review failed.")).finally(() => setBusy(false)); }}>
              Review messages
            </button>
          </article>
        )}

        {active === "profiles" && (
          <article className="panel-card action-panel">
            <h3>Profile status action</h3>
            <label>Selected profile UUID<input value={profileId} onChange={e => setProfileId(e.target.value)} /></label>
            <label>New status<select value={status} onChange={e => setStatus(e.target.value)}><option value="active">Active / restore</option><option value="hidden">Hidden</option><option value="suspended">Suspended</option></select></label>
            <button className="primary-button" disabled={busy || !profileId} onClick={() => void action("admin_set_profile_status", { p_profile_id: profileId, p_status: status })}>Apply status</button>
          </article>
        )}

        {active === "reports" && role !== "support_admin" && (
          <article className="panel-card action-panel">
            <h3>Update report</h3>
            <label>Selected report UUID<input value={reportId} onChange={e => setReportId(e.target.value)} /></label>
            <label>Outcome<select id="report-status"><option value="reviewing">Reviewing</option><option value="resolved">Resolved</option><option value="dismissed">Dismissed</option><option value="open">Open</option></select></label>
            <button className="primary-button" disabled={busy || !reportId} onClick={() => {
              const value=(document.getElementById("report-status") as HTMLSelectElement | null)?.value || "reviewing";
              void action("admin_update_report", { p_report_id: reportId, p_status: value });
            }}>Save report outcome</button>
          </article>
        )}

        {active === "photos" && role !== "support_admin" && (
          <article className="panel-card action-panel">
            <h3>Photo review</h3>
            <label>Selected photo UUID<input value={photoId} onChange={e => setPhotoId(e.target.value)} /></label>
            <label>Decision<select id="photo-status"><option value="approved">Approve</option><option value="rejected">Reject</option></select></label>
            <button className="primary-button" disabled={busy || !photoId} onClick={() => {
              const value=(document.getElementById("photo-status") as HTMLSelectElement | null)?.value || "rejected";
              void action("admin_review_photo", { p_photo_id: photoId, p_status: value });
            }}>Save photo decision</button>
          </article>
        )}

        {active === "limits" && role !== "support_admin" && (
          <article className="panel-card action-panel">
            <h3>Profile restrictions</h3>
            <label>Profile UUID<input value={profileId} onChange={e => setProfileId(e.target.value)} /></label>
            <div className="switch-row">Allow discovery <input type="checkbox" checked={restriction.canDiscover} onChange={e => setRestriction(v => ({...v,canDiscover:e.target.checked}))} /></div>
            <div className="switch-row">Allow likes <input type="checkbox" checked={restriction.canLike} onChange={e => setRestriction(v => ({...v,canLike:e.target.checked}))} /></div>
            <div className="switch-row">Allow chat <input type="checkbox" checked={restriction.canChat} onChange={e => setRestriction(v => ({...v,canChat:e.target.checked}))} /></div>
            <div className="limit-grid">
              <label>Daily swipes<input type="number" min="0" value={restriction.swipeLimit} onChange={e=>setRestriction(v=>({...v,swipeLimit:Number(e.target.value)}))} /></label>
              <label>Daily messages<input type="number" min="0" value={restriction.messageLimit} onChange={e=>setRestriction(v=>({...v,messageLimit:Number(e.target.value)}))} /></label>
              <label>Max active matches<input type="number" min="0" value={restriction.matchLimit} onChange={e=>setRestriction(v=>({...v,matchLimit:Number(e.target.value)}))} /></label>
            </div>
            <button className="primary-button" disabled={busy || !profileId} onClick={() => void action("admin_set_profile_restrictions", {
              p_profile_id:profileId,p_can_discover:restriction.canDiscover,p_can_like:restriction.canLike,p_can_chat:restriction.canChat,
              p_daily_swipe_limit:restriction.swipeLimit,p_daily_message_limit:restriction.messageLimit,p_max_active_matches:restriction.matchLimit,
              p_expires_at:null
            })}>Save restrictions</button>
          </article>
        )}

        {active === "profiles" && role !== "support_admin" && (
          <article className="panel-card action-panel">
            <h3>Create a profile for an existing Auth account</h3>
            <label>Auth user UUID<input value={profileAccountId} onChange={e => setProfileAccountId(e.target.value)} /></label>
            <label>Display name<input value={profileDisplayName} onChange={e => setProfileDisplayName(e.target.value)} /></label>
            <label>Gender<select value={profileGender} onChange={e => setProfileGender(e.target.value)}><option value="woman">woman</option><option value="man">man</option><option value="non_binary">non_binary</option><option value="prefer_not_to_say">prefer_not_to_say</option></select></label>
            <label>Age<input type="number" min="18" max="100" value={profileAge} onChange={e => setProfileAge(e.target.value)} /></label>
            <label>Community<input value={profileCommunity} onChange={e => setProfileCommunity(e.target.value)} /></label>
            <label>City<input value={profileCity} onChange={e => setProfileCity(e.target.value)} /></label>
            <button className="primary-button" disabled={busy || !profileAccountId || profileDisplayName.trim().length < 2}
              onClick={() => void action("admin_create_profile", {
                p_account_user_id:profileAccountId,p_display_name:profileDisplayName.trim(),p_gender:profileGender,
                p_age:Number(profileAge),p_community:profileCommunity,p_city:profileCity || null
              })}>Create draft profile</button>
            <small>The Auth account must exist already. New profiles are created as drafts and require review before discovery.</small>
          </article>
        )}

        {active === "admins" && role === "super_admin" && (
          <article className="panel-card action-panel">
            <h3>Assign an existing Auth user as an administrator</h3>
            <label>Auth user UUID<input value={newAdminId} onChange={e=>setNewAdminId(e.target.value)} /></label>
            <label>Role<select value={newAdminRole} onChange={e=>setNewAdminRole(e.target.value as Role)}>{roles.map(r=><option key={r} value={r}>{r}</option>)}</select></label>
            <button className="primary-button" disabled={busy || !newAdminId} onClick={() => void action("admin_set_admin_role", { p_user_id:newAdminId,p_role:newAdminRole,p_is_active:true })}>Grant admin role</button>
          </article>
        )}

        {active === "settings" && role === "super_admin" && (
          <article className="panel-card action-panel">
            <h3>Platform setting</h3>
            <label>Setting<select value={settingKey} onChange={e=>setSettingKey(e.target.value)}>
              <option value="registration_policy">Registration policy</option><option value="discovery_policy">Discovery policy</option><option value="chat_retention_days_after_match_end">Chat retention days after match ends</option>
            </select></label>
            <label>JSON value<textarea rows={5} value={settingJson} onChange={e=>setSettingJson(e.target.value)} /></label>
            <button className="primary-button" disabled={busy} onClick={() => {
              try { const value=JSON.parse(settingJson); void action("admin_set_platform_setting", { p_setting_key:settingKey,p_setting_value:value }); }
              catch { setError("Enter valid JSON for the setting value."); }
            }}>Save platform setting</button>
            <small>Enter a JSON value only after deciding the policy. Use approval-required or open registration; select Bhawsar-only or all-communities discovery; enter chat retention as a number of days. Invite-only mode is not implemented yet. Discovery remains disabled until a policy is saved.</small>
          </article>
        )}

        {active === "admins" && role !== "super_admin" && <div className="notice">Only Super Admin can view or change administrator roles.</div>}
        {active === "audit" && role !== "super_admin" && <div className="notice">Only Super Admin can access audit-log listings.</div>}
        {active === "settings" && role !== "super_admin" && <div className="notice">Only Super Admin can access platform settings.</div>}
        {active === "chats" && role === "support_admin" && <div className="notice">Support Admin cannot read chat content.</div>}

        {rows.length > 0 && !["overview"].includes(active) && (
          <article className="panel-card data-panel">
            <div className="card-head"><h3>{current.label} results</h3><span>{rows.length} rows</span></div>
            <div className="table-wrap"><table><thead><tr>{Object.keys(rows[0]).map(k=><th key={k}>{k.replaceAll("_"," ")}</th>)}{active === "photos" && <th>Preview</th>}{["profiles","reports","photos","chats"].includes(active) && <th>select</th>}</tr></thead>
              <tbody>{rows.map((row,i)=><tr key={str(row.profile_id||row.report_id||row.photo_id||row.match_id||row.swipe_id||row.conversation_id||row.user_id||row.audit_id)||i}>
                {Object.entries(row).map(([k,v])=><td key={k}>{tableValue(v)}</td>)}
                {active==="photos" && <td>{photoUrls[str(row.photo_id)] ? <img className="photo-preview" src={photoUrls[str(row.photo_id)]} alt={`Pending photo for ${str(row.display_name)}`} /> : <span>Preview unavailable</span>}</td>}
                {active==="profiles" && <td><button onClick={()=>setProfileId(str(row.profile_id))}>Use</button></td>}
                {active==="reports" && <td><button onClick={()=>setReportId(str(row.report_id))}>Use</button></td>}
                {active==="photos" && <td><button onClick={()=>setPhotoId(str(row.photo_id))}>Use</button></td>}
                {active==="chats" && <td><button onClick={()=>{setConversationId(str(row.conversation_id));setChatMessages([]);}}>Review</button></td>}
              </tr>)}</tbody>
            </table></div>
          </article>
        )}

        {active === "chats" && chatMessages.length > 0 && (
          <article className="panel-card data-panel"><h3>Audited message review</h3>
            {chatMessages.map((m,i)=><div className="chat-line" key={str(m.message_id)||i}><strong>{str(m.sender_name)}</strong><time>{str(m.created_at)}</time><p>{str(m.body)}</p></div>)}
          </article>
        )}

        {active === "settings" && rows.length > 0 && (
          <article className="panel-card"><h3>Saved platform settings</h3><pre>{json(rows)}</pre></article>
        )}
        <footer>Bhawsar Shadi · No service-role key is exposed to this admin browser app.</footer>
      </section>
    </main>
  );
}
