// Deletes the caller's account: their proof photos, then the account itself. Deleting the account
// cascades to their profile and scores; songs they added stay, with no owner (a song holds nothing
// personal). The caller can only ever delete themselves: who they are comes from their own sign-in.
//
//   POST { "confirm": true }
//
// Deploy with the JWT check ON (the default).

import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

const BUCKET = "score-photos";

function reply(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), { status, headers: { "Content-Type": "application/json" } });
}

Deno.serve(async (req) => {
  if (req.method !== "POST") return reply({ error: "POST only" }, 405);

  let input: { confirm?: boolean };
  try {
    input = await req.json();
  } catch {
    return reply({ error: "Send JSON" }, 400);
  }
  if (input.confirm !== true) return reply({ error: "Needs confirm: true" }, 400);

  const url = Deno.env.get("SUPABASE_URL")!;
  const asCaller = createClient(url, Deno.env.get("SUPABASE_ANON_KEY")!, {
    global: { headers: { Authorization: req.headers.get("Authorization") ?? "" } },
  });
  const { data, error } = await asCaller.auth.getUser();
  if (error || !data.user) return reply({ error: "Sign in first" }, 401);
  const uid = data.user.id;

  // The service role key is set by Supabase for every function. It stays here, never in the app.
  const admin = createClient(url, Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!);

  // Photos first (storage files can't be deleted from SQL, and the account deletion can't undo this):
  // if anything fails nothing about the account has changed and it can be tried again.
  for (;;) {
    const { data: files, error: listError } = await admin.storage.from(BUCKET).list(uid, { limit: 100 });
    if (listError) return reply({ error: listError.message }, 500);
    if (!files || files.length === 0) break;
    const { error: removeError } = await admin.storage.from(BUCKET).remove(files.map((f) => `${uid}/${f.name}`));
    if (removeError) return reply({ error: removeError.message }, 500);
  }

  const { error: deleteError } = await admin.auth.admin.deleteUser(uid);
  if (deleteError) return reply({ error: deleteError.message }, 500);
  return reply({ ok: true });
});
