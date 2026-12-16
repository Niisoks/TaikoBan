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
