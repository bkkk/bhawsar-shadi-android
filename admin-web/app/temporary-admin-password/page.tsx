"use client";

import { useEffect, useState } from "react";
import { createClient } from "@supabase/supabase-js";

const supabaseUrl = process.env.NEXT_PUBLIC_SUPABASE_URL!;
const publishableKey = process.env.NEXT_PUBLIC_SUPABASE_PUBLISHABLE_KEY!;
const functionUrl = `${supabaseUrl}/functions/v1/admin-password-bootstrap`;

export default function TemporaryAdminPasswordPage() {
  const [token, setToken] = useState("");
  const [password, setPassword] = useState("");
  const [confirm, setConfirm] = useState("");
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState("");
  const [error, setError] = useState("");

  useEffect(() => {
    const hash = window.location.hash.slice(1);
    if (hash) setToken(hash);
    window.history.replaceState(null, "", window.location.pathname);
  }, []);

  async function submit() {
    setError(""); setMessage("");
    if (!token) { setError("This setup link is missing its one-time token. Open the original link again."); return; }
    if (password.length < 12) { setError("Use at least 12 characters."); return; }
    if (password !== confirm) { setError("The passwords do not match."); return; }
    setBusy(true);
    try {
      const response = await fetch(functionUrl, {
        method: "POST",
        headers: { "Content-Type": "application/json", "apikey": publishableKey },
        body: JSON.stringify({ token, password }),
        cache: "no-store",
      });
      const result = await response.json();
      if (!response.ok || result.ok !== true) throw new Error(result.error || "Password update failed.");
      setToken("");
      setPassword("");
      setConfirm("");
      setMessage("Password saved successfully. Signing you into the admin dashboard…");
      const supabase = createClient(supabaseUrl, publishableKey);
      const signIn = await supabase.auth.signInWithPassword({ email: "kangaonkar@gmail.com", password });
      if (signIn.error) throw new Error("Password was updated, but automatic sign-in failed. Return to the admin dashboard and sign in with the password you just set.");
      window.location.replace("/");
    } catch (e) {
      setError(e instanceof Error ? e.message : "Could not update the password.");
    } finally {
      setBusy(false);
    }
  }

  return (
    <main style={{minHeight:"100vh",display:"grid",placeItems:"center",padding:20,background:"#f5f2ee",color:"#29221f"}}>
      <section style={{width:"min(100%,440px)",background:"#fff",border:"1px solid #e8ddd5",borderRadius:22,padding:28,display:"grid",gap:14,boxShadow:"0 12px 40px #35231912"}}>
        <div style={{width:62,height:62,display:"grid",placeItems:"center",borderRadius:18,background:"#8b5744",color:"#fff",fontSize:34}}>B</div>
        <h1 style={{margin:0,fontSize:28}}>Set admin password</h1>
        <p style={{margin:0,color:"#71645c"}}>Create a new password for kangaonkar@gmail.com. This secure setup link works once and expires shortly.</p>
        <label style={{display:"grid",gap:6,fontWeight:600}}>New password
          <input type="password" autoComplete="new-password" value={password} onChange={e=>setPassword(e.target.value)} style={{padding:13,border:"1px solid #d8cbc2",borderRadius:10}} />
        </label>
        <label style={{display:"grid",gap:6,fontWeight:600}}>Confirm password
          <input type="password" autoComplete="new-password" value={confirm} onChange={e=>setConfirm(e.target.value)} style={{padding:13,border:"1px solid #d8cbc2",borderRadius:10}} />
        </label>
        <button onClick={submit} disabled={busy || !password || !confirm} style={{padding:14,border:0,borderRadius:10,background:"#6d3e2d",color:"#fff",fontWeight:700,opacity:busy ? 0.6 : 1}}>{busy ? "Updating password…" : "Set password and sign in"}</button>
        {message && <p role="status" style={{color:"#246b42"}}>{message}</p>}
        {error && <p role="alert" style={{color:"#a52d23"}}>{error}</p>}
        <small style={{color:"#71645c"}}>At least 12 characters. Your password is sent directly to Supabase over HTTPS, never saved in this page or in GitHub.</small>
      </section>
    </main>
  );
}
