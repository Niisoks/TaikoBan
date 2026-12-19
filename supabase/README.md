# TaikoBan backend (Supabase)

The database, sign-in and photo storage are a hosted Supabase project. Everything that defines it is
in this folder; nothing private is. Keys live in `local.properties`, which git ignores.

## Keys

Add these to `local.properties` (never commit them):

```
SUPABASE_URL=https://<project ref>.supabase.co
SUPABASE_PUBLISHABLE_KEY=sb_publishable_...
```

Only these two are built into the app. The publishable key is meant to be public: what it can do is
limited by the access rules in `migrations/`. The **secret key** (`sb_secret_...`) bypasses every rule.
The app never uses it, the build refuses to put it in, `NoSecretsTest` fails if it's in any tracked
file, and a local pre-commit hook blocks commits that contain it.

## One-time setup (dashboard)

1. **Region.** Settings > General: the region should be in the EU (e.g. London, `eu-west-2`) for GDPR.
   It can't be changed later; if it's elsewhere, make a new project now while it's empty.
2. **Two-factor auth** on your Supabase and GitHub accounts. They're the keys to everything.
3. **Data Processing Agreement.** Organization settings > Legal documents: sign Supabase's DPA.
4. **Sign-in: Google only.** Authentication > Sign In / Providers:
   - Turn **Email** off (right now it's on, so anyone with the publishable key can make an account).
   - Leave Phone and Anonymous off.
   - Keep "Allow new users to sign up" **on**: it also covers Google.
   - Turn **Google** on. It needs OAuth clients from Google Cloud Console (APIs & Services > Credentials):
     - a **Web** client: its client ID goes in Supabase's Google provider ("Client IDs"), and its secret
       in "Client Secret".
     - an **Android** client: package `com.niisoks.taikoban` and the SHA-1 of the signing key. Get it
       locally with `keytool -list -v -keystore <keystore> -alias <alias>` and paste it straight into
       Google Cloud Console; don't write it into this repo. Add the release key's too once there is one.
5. **Schema.** Open `migrations/20261216000000_init.sql`, copy **everything in it** (on Windows,
   `clip < supabase/migrations/20261216000000_init.sql` copies it), then SQL Editor > New query > paste > Run.
   It should finish with "Success. No rows returned".
6. **Data API.** Settings > API: exposed schemas should be `public` (and `graphql_public`) only, never
   `private`.
7. **Make yourself an admin** after your first Google sign-in (Authentication > Users shows your id):
   ```sql
   insert into private.admins (user_id) values ('<your user id>');
   ```

## Admin review

Approving and declining goes through one Edge Function, `functions/review`: it checks the caller is an
admin (as the caller, with the same `is_admin()` the database rules use), then sets the verification,
deletes the proof photo and clears the score's pointer to it. Nothing else can set VERIFIED. Songs:
approve verifies, decline removes the song. Admins can also correct any score from its leaderboard row
(`verify` without a photo, `unverify`, `delete`): same function, so redeploy it when it changes.

1. Run `migrations/20261219000000_admin.sql` in the SQL Editor (adds `public.is_admin()`, which the app
   uses to decide whether to show the review screen; the server still checks every action).
2. Deploy the function with the JWT check on (the default): `supabase functions deploy review`.
   It uses the `SUPABASE_URL`, `SUPABASE_ANON_KEY` and `SUPABASE_SERVICE_ROLE_KEY` that Supabase sets for
   every function, so there's nothing to configure and no key to copy anywhere.
3. Sign in on the app with the admin account: the profile screen then shows an Admin panel.

## Account deletion

`functions/delete-account` deletes the caller's account: their photos (storage files can't be deleted from
SQL), then the account itself, which cascades to their profile and scores. Songs they added stay, with no
owner. It only ever deletes the caller (who they are comes from their own sign-in), and needs
`{"confirm": true}`. Deploy with the JWT check on (the default): `supabase functions deploy delete-account`,
or paste `functions/delete-account/index.ts` into the dashboard. The app's "Delete my account" button
calls it.

## Deleting old proof photos (30 days)

`functions/cleanup-photos` deletes photos no admin reviewed within 30 days and leaves those scores
unverified. Storage files can't be deleted from SQL, so it's an Edge Function. Set it up once (the
Supabase CLI isn't installed on every machine; the dashboard's Edge Functions page also works):

1. Pick a long random secret (don't put it in the repo) and set it: `supabase secrets set CLEANUP_SECRET=<secret>`.
2. Deploy without the JWT check (the secret header is the check): `supabase functions deploy cleanup-photos --no-verify-jwt`.
3. Schedule it daily, in the SQL Editor, with your project ref and the same secret (Database > Extensions:
   turn on `pg_cron` and `pg_net` first):
   ```sql
   select cron.schedule('cleanup-photos', '17 3 * * *', $$
     select net.http_post(
       url := 'https://<project ref>.supabase.co/functions/v1/cleanup-photos',
       headers := '{"x-cron-secret": "<secret>"}'::jsonb
     );
   $$);
   ```
   (The secret ends up in the cron job in your database, which only you can read. Nothing goes in git.)
4. Test it by hand once with `curl -X POST -H "x-cron-secret: <secret>" https://<project ref>.supabase.co/functions/v1/cleanup-photos`.
   It answers `{"removed": 0}` when nothing is old enough.

## What the rules allow

| | Anyone | Signed in | Admin |
|---|---|---|---|
| Read profiles, scores, songs | yes | yes | yes |
| Write your own profile | | yes | |
| Submit a score | | yours, unverified (or pending with a photo) | |
| Add a song | | unverified, 20 a day | |
| Mark verified / approve, decline | | | via a server function (step 7) |
| Score photos | | upload to and delete from your own folder | see and delete all |

Scores are also checked server side (combo can't beat Good + Ok, crowns match Ok/Bad, sane ranges) and
limited to 60 an hour. Deleting an account deletes its profile and scores; added songs stay, without
an owner.

## Still to build

- Scheduled clean-up of photos nobody reviewed for 30 days (an Edge Function on a schedule: storage
  files can only be deleted through the Storage API, not plain SQL).
- The admin approve/decline function, which sets the verification and deletes the photo together.
- Account deletion and data export (GDPR).
