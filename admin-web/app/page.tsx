"use client";

import { useState } from "react";

const sections = [
  { id: "overview", label: "Overview", icon: "▦" },
  { id: "profiles", label: "Profiles", icon: "♙" },
  { id: "swipes", label: "Swipe decisions", icon: "♡" },
  { id: "matches", label: "Matches", icon: "✦" },
  { id: "chats", label: "Conversations", icon: "☷" },
  { id: "reports", label: "Reports", icon: "⚑" },
  { id: "photos", label: "Photo review", icon: "▧" },
  { id: "limits", label: "Restrictions", icon: "⊘" },
  { id: "admins", label: "Admin users", icon: "♧" },
  { id: "audit", label: "Audit log", icon: "≡" },
  { id: "settings", label: "Platform settings", icon: "⚙" },
] as const;

type SectionId = (typeof sections)[number]["id"];

const descriptions: Record<SectionId, string> = {
  overview: "Review platform health and moderation workload.",
  profiles: "Find profiles and manage verification, visibility and account status.",
  swipes: "Review current private decisions for moderation purposes.",
  matches: "Inspect mutual matches and ended-match history.",
  chats: "Review conversations with a documented moderation reason.",
  reports: "Investigate profile reports and record outcomes.",
  photos: "Approve or reject profile photos before they are discoverable.",
  limits: "Set profile-level discovery, like, chat and usage limits.",
  admins: "Manage Super Admin, Moderator and Support Admin access.",
  audit: "Review privileged reads and moderation actions.",
  settings: "Configure registration, community discovery and retention policies.",
};

export default function AdminHome() {
  const [active, setActive] = useState<SectionId>("overview");
  const [reason, setReason] = useState("");
  const [chatGate, setChatGate] = useState(false);
  const current = sections.find((section) => section.id === active)!;

  return (
    <main className="admin-shell">
      <aside className="sidebar">
        <div className="brand">
          <div className="brand-mark">B</div>
          <div>
            <strong>Bhawsar Shadi</strong>
            <span>ADMIN CONSOLE</span>
          </div>
        </div>
        <div className="nav-label">WORKSPACE</div>
        <nav aria-label="Admin navigation">
          {sections.map((section) => (
            <button
              key={section.id}
              className={active === section.id ? "nav-item active" : "nav-item"}
              onClick={() => {
                setActive(section.id);
                setChatGate(false);
                setReason("");
              }}
            >
              <span className="nav-icon">{section.icon}</span>
              {section.label}
            </button>
          ))}
        </nav>
        <div className="sidebar-footer">
          <span className="status-dot" />
          <span>Preview · backend not connected</span>
        </div>
      </aside>

      <section className="main-panel">
        <header className="topbar">
          <div>
            <div className="eyebrow">BHawsar SHADI / ADMIN</div>
            <h1>{current.label}</h1>
          </div>
          <div className="admin-chip">
            <div className="avatar">A</div>
            <div><strong>Admin preview</strong><span>Role not authenticated</span></div>
          </div>
        </header>

        <div className="notice">
          <strong>Demo interface only</strong>
          <span>Connect Supabase and implement server-side admin authentication before using real profile, match or chat data.</span>
        </div>

        <div className="section-heading">
          <div>
            <h2>{current.label}</h2>
            <p>{descriptions[active]}</p>
          </div>
          <span className="environment-pill">STAGING DESIGN</span>
        </div>

        {active === "overview" ? (
          <>
            <div className="metric-grid">
              {[
                ["Total profiles", "—", "Live count not connected"],
                ["Active matches", "—", "Mutual likes only"],
                ["Open reports", "—", "Moderation queue"],
                ["Pending photos", "—", "Awaiting review"],
              ].map(([label, value, hint]) => (
                <article className="metric-card" key={label}>
                  <span>{label}</span><strong>{value}</strong><small>{hint}</small>
                </article>
              ))}
            </div>
            <div className="content-grid">
              <article className="panel-card">
                <div className="card-head"><h3>Safety controls</h3><span>POLICY</span></div>
                <ul className="control-list">
                  <li><span>One-sided likes visible to users</span><b className="good">No</b></li>
                  <li><span>Chat requires active mutual match</span><b className="good">Yes</b></li>
                  <li><span>Admin chat reads audited</span><b className="good">Required</b></li>
                  <li><span>Support Admin chat access</span><b className="good">Denied</b></li>
                </ul>
              </article>
              <article className="panel-card">
                <div className="card-head"><h3>Deployment checklist</h3><span>STATUS</span></div>
                <div className="check-row"><span>Database migrations</span><b>Not applied</b></div>
                <div className="check-row"><span>Admin authentication</span><b>Not connected</b></div>
                <div className="check-row"><span>Audit and moderation</span><b>SQL baseline added</b></div>
                <div className="check-row"><span>Production deployment</span><b>Not deployed</b></div>
              </article>
            </div>
          </>
        ) : active === "chats" ? (
          <article className="panel-card moderation-card">
            <div className="card-head"><h3>Restricted conversation review</h3><span>MODERATOR / SUPER ADMIN</span></div>
            <p>Opening a conversation must be a documented moderation action. The backend records the administrator, conversation, reason and timestamp before returning message content.</p>
            <label htmlFor="reason">Case reference or moderation reason</label>
            <textarea id="reason" value={reason} onChange={(event) => setReason(event.target.value)} placeholder="Example: Review report #123 for alleged harassment…" />
            <button
              className="primary-button"
              disabled={reason.trim().length < 5}
              onClick={() => setChatGate(true)}
            >
              Validate review reason
            </button>
            {chatGate && <p className="inline-note">Reason entered. Live chat access is unavailable in this preview; the server must independently authorize and audit the request.</p>}
          </article>
        ) : active === "limits" ? (
          <article className="panel-card">
            <div className="card-head"><h3>Restriction controls</h3><span>SERVER ENFORCED</span></div>
            <div className="limit-grid">
              <label>Daily swipe limit<input type="number" min="0" defaultValue="100" /></label>
              <label>Daily message limit<input type="number" min="0" defaultValue="100" /></label>
              <label>Maximum active matches<input type="number" min="0" defaultValue="100" /></label>
              <label>Restriction expiry<input type="date" /></label>
            </div>
            <div className="switch-row">Allow discovery <input type="checkbox" defaultChecked /></div>
            <div className="switch-row">Allow likes <input type="checkbox" defaultChecked /></div>
            <div className="switch-row">Allow chat <input type="checkbox" defaultChecked /></div>
            <p className="inline-note">This is a layout prototype. Save must call the audited admin restriction RPC.</p>
          </article>
        ) : (
          <article className="panel-card empty-state">
            <div className="empty-icon">⌁</div>
            <h3>{current.label} workspace</h3>
            <p>Connect Supabase to load this view through its role-checked RPC. No real user data is displayed in this prototype.</p>
            <code>{active === "swipes" ? "admin_list_swipes" : active === "matches" ? "admin_list_matches" : active === "profiles" ? "admin_list_profiles" : active === "reports" ? "admin_list_reports" : active === "audit" ? "admin_list_audit_logs" : "role-gated admin RPC"}</code>
          </article>
        )}

        <footer>Bhawsar Shadi · Access to private conversations is restricted and audited.</footer>
      </section>
    </main>
  );
}
