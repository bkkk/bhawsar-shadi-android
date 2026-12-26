import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "jsr:@supabase/supabase-js@2";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, apikey, content-type, x-client-info",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};

function reply(body: Record<string, unknown>, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { ...corsHeaders, "Content-Type": "application/json" },
  });
}

Deno.serve(async (request: Request) => {
  if (request.method === "OPTIONS") return new Response("ok", { headers: corsHeaders });
  if (request.method !== "POST") return reply({ error: "Method not allowed" }, 405);

  const authorization = request.headers.get("Authorization") ?? "";
  const token = authorization.startsWith("Bearer ") ? authorization.slice(7) : "";
  if (!token) return reply({ error: "A signed-in session is required." }, 401);

  let confirmation: string | undefined;
  try {
    const body = await request.json();
    confirmation = body?.confirmation;
  } catch {
    return reply({ error: "Send confirmation: DELETE to proceed." }, 400);
  }
  if (confirmation !== "DELETE") {
    return reply({ error: "Type DELETE in the app to confirm account removal." }, 400);
  }

  const supabaseUrl = Deno.env.get("SUPABASE_URL");
  const serviceRoleKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  if (!supabaseUrl || !serviceRoleKey) {
    return reply({ error: "Account deletion is not configured on the server." }, 503);
  }

  const admin = createClient(supabaseUrl, serviceRoleKey, {
    auth: { persistSession: false, autoRefreshToken: false },
  });

  try {
    const { data: userResult, error: userError } = await admin.auth.getUser(token);
    const user = userResult?.user;
    if (userError || !user) return reply({ error: "Your session is invalid or expired." }, 401);

    const { data: adminRecord, error: adminLookupError } = await admin
      .from("admin_users")
      .select("user_id")
      .eq("user_id", user.id)
      .maybeSingle();
    if (adminLookupError) return reply({ error: "Could not validate admin status." }, 500);
    if (adminRecord) {
      return reply({
        error: "Admin accounts cannot self-delete. Transfer admin ownership and deactivate this account first.",
      }, 409);
    }

    const { data: profiles, error: profilesError } = await admin
      .from("profiles")
      .select("id")
      .eq("account_user_id", user.id);
    if (profilesError) return reply({ error: "Could not load account profile records." }, 500);

    const profileIds = (profiles ?? []).map((profile) => profile.id as string);
    const storagePaths = new Set<string>();

    if (profileIds.length > 0) {
      const { data: photoRows, error: photoError } = await admin
        .from("profile_photos")
        .select("storage_path")
        .in("profile_id", profileIds);
      if (photoError) return reply({ error: "Could not prepare private photo cleanup." }, 500);
      for (const photo of photoRows ?? []) {
        if (photo.storage_path) storagePaths.add(photo.storage_path as string);
      }

      for (const profileId of profileIds) {
        const { data: objects, error: listError } = await admin.storage
          .from("profile-photos")
          .list(profileId, { limit: 100 });
        if (listError) return reply({ error: "Could not inspect private photo storage." }, 500);
        for (const object of objects ?? []) {
          if (object.name && object.id) storagePaths.add(`${profileId}/${object.name}`);
        }
      }
    }

    const { error: deleteError } = await admin.auth.admin.deleteUser(user.id);
    if (deleteError) {
      return reply({ error: "Account deletion failed. No private photos were removed. Please contact support." }, 500);
    }

    let storageCleanupPending = false;
    const paths = [...storagePaths];
    if (paths.length > 0) {
      const { error: cleanupError } = await admin.storage.from("profile-photos").remove(paths);
      storageCleanupPending = Boolean(cleanupError);
    }

    return reply({
      accountDeleted: true,
      deletedProfileCount: profileIds.length,
      storageCleanupPending,
      message: storageCleanupPending
        ? "Account deleted. Some private photo files need administrator cleanup."
        : "Account and related profiles deleted.",
    });
  } catch {
    return reply({ error: "Unexpected server error while deleting the account." }, 500);
  }
});
