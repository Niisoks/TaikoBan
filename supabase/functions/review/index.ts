// Approves or declines what players submitted, and lets admins correct scores. The only way anything
// becomes VERIFIED.
//
//   POST { "kind": "score" | "song", "id": "<id>", "decision": "<decision>" }
//
// - score, review queue (needs to be PENDING): "approve" -> VERIFIED, "decline" -> UNVERIFIED.
// - score, from the leaderboard (any state): "verify" -> VERIFIED (no photo needed), "unverify" ->
//   UNVERIFIED, "delete" -> the score is removed.
//   Every score decision deletes the proof photo (if there is one) and clears the pointer to it.
// - song (needs to be UNVERIFIED): "approve" -> VERIFIED, "decline" removes the song (nothing in it is personal).
//
// Deploy with the JWT check ON (the default): only signed-in callers get this far, and this then checks
// the caller is an admin, as the caller, with the same function the database rules use.

import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

const BUCKET = "score-photos";
const SCORE_DECISIONS = ["approve", "decline", "verify", "unverify", "delete"];
const SONG_DECISIONS = ["approve", "decline"];

function reply(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), { status, headers: { "Content-Type": "application/json" } });
}

Deno.serve(async (req) => {
  if (req.method !== "POST") return reply({ error: "POST only" }, 405);

  const url = Deno.env.get("SUPABASE_URL")!;
  const asCaller = createClient(url, Deno.env.get("SUPABASE_ANON_KEY")!, {
    global: { headers: { Authorization: req.headers.get("Authorization") ?? "" } },
  });
  const { data: isAdmin, error: adminError } = await asCaller.rpc("is_admin");
  if (adminError || isAdmin !== true) return reply({ error: "Admins only" }, 403);

  let input: { kind?: string; id?: string; decision?: string };
  try {
    input = await req.json();
  } catch {
    return reply({ error: "Send JSON" }, 400);
  }
  const { kind, id, decision } = input;
  const allowed = kind === "score" ? SCORE_DECISIONS : kind === "song" ? SONG_DECISIONS : [];
  if (typeof id !== "string" || id.length === 0 || id.length > 80 || typeof decision !== "string" || !allowed.includes(decision)) {
    return reply({ error: "Needs kind (score or song), id and a decision that fits the kind" }, 400);
  }

  // The service role key is set by Supabase for every function. It bypasses the access rules, which is
  // the point here, so it stays in this function and never in the app.
  const admin = createClient(url, Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!);
  return kind === "score" ? await reviewScore(admin, id, decision) : await reviewSong(admin, id, decision);
});

// deno-lint-ignore no-explicit-any
async function reviewScore(admin: any, id: string, decision: string) {
  const { data: row, error } = await admin.from("scores").select("id, photo_path, verification").eq("id", id).maybeSingle();
  if (error) return reply({ error: error.message }, 500);
  if (!row) return reply({ error: "No such score" }, 404);
  // approve and decline are for the review queue; the others work on a score in any state.
  const queueDecision = decision === "approve" || decision === "decline";
  if (queueDecision && row.verification !== "PENDING") return reply({ error: "That score isn't waiting for review" }, 409);

  // File first: if this fails nothing changed and it can be tried again. A file that's already gone is fine.
  if (row.photo_path) {
    const { error: removeError } = await admin.storage.from(BUCKET).remove([row.photo_path]);
    if (removeError) return reply({ error: removeError.message }, 500);
  }
  if (decision === "delete") {
    const { error: deleteError } = await admin.from("scores").delete().eq("id", id);
    if (deleteError) return reply({ error: deleteError.message }, 500);
    return reply({ ok: true });
  }
  const verified = decision === "approve" || decision === "verify";
  const { error: updateError } = await admin
    .from("scores")
    .update({ verification: verified ? "VERIFIED" : "UNVERIFIED", photo_path: null })
    .eq("id", id);
  if (updateError) return reply({ error: updateError.message }, 500);
  return reply({ ok: true });
}

// deno-lint-ignore no-explicit-any
async function reviewSong(admin: any, id: string, decision: string) {
  const { data: row, error } = await admin.from("songs").select("id, verification").eq("id", id).maybeSingle();
  if (error) return reply({ error: error.message }, 500);
  if (!row) return reply({ error: "No such song" }, 404);
  if (row.verification !== "UNVERIFIED") return reply({ error: "That song isn't waiting for review" }, 409);

  const { error: changeError } = decision === "approve"
    ? await admin.from("songs").update({ verification: "VERIFIED" }).eq("id", id)
    : await admin.from("songs").delete().eq("id", id);
  if (changeError) return reply({ error: changeError.message }, 500);
  return reply({ ok: true });
}
