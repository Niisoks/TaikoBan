// Deletes proof photos that no admin looked at within 30 days, and leaves those scores unverified.
// Storage files can't be deleted from SQL, so this has to be a function. Run daily by pg_cron (see README).
//
// Deploy with --no-verify-jwt: callers are checked with the CLEANUP_SECRET header instead, so the
// service role key never has to leave the database.

import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

const BUCKET = "score-photos";
const KEEP_DAYS = 30;
const BATCH = 500;

Deno.serve(async (req) => {
  const secret = Deno.env.get("CLEANUP_SECRET");
  if (!secret || req.headers.get("x-cron-secret") !== secret) {
    return new Response("Not allowed", { status: 401 });
  }

  // The service role key is set by Supabase for every function. It bypasses the access rules, which is
  // the point here, so it stays in this function and never in the app.
  const admin = createClient(Deno.env.get("SUPABASE_URL")!, Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!);
  const cutoff = new Date(Date.now() - KEEP_DAYS * 24 * 60 * 60 * 1000).toISOString();

  const { data: stale, error } = await admin
    .from("scores")
    .select("id, photo_path")
    .eq("verification", "PENDING")
    .lt("created_at", cutoff)
    .limit(BATCH);
  if (error) return new Response(error.message, { status: 500 });
  if (!stale || stale.length === 0) return Response.json({ removed: 0 });

  // Files first: if this fails nothing is changed and tomorrow's run tries again.
  const paths = stale.map((s) => s.photo_path as string).filter(Boolean);
  if (paths.length > 0) {
    const { error: removeError } = await admin.storage.from(BUCKET).remove(paths);
    if (removeError) return new Response(removeError.message, { status: 500 });
  }

  const { error: updateError } = await admin
    .from("scores")
    .update({ verification: "UNVERIFIED", photo_path: null })
    .in("id", stale.map((s) => s.id));
  if (updateError) return new Response(updateError.message, { status: 500 });

  return Response.json({ removed: stale.length });
});
