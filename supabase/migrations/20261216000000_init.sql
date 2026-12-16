-- TaikoBan: first schema. Run once in the Supabase dashboard (SQL Editor), or with `supabase db push`.
--
-- Rules this file enforces, whatever a (possibly modified) app sends:
--   * Everyone can read leaderboards (profiles' display names, scores, songs). Nobody can read admins.
--   * You can only write rows as yourself. Server sets owners and timestamps, not the client.
--   * Clients can never mark anything VERIFIED. Only admins (through a server function, later) can.
--   * Scores and songs are sanity checked, and inserts are rate limited.
--   * Score photos live in a private bucket, max 200 KB, WebP/JPEG only, in a folder per user.

-- Helpers live in `private`, which the API doesn't expose.
create schema if not exists private;
grant usage on schema private to anon, authenticated;

-- ---------------------------------------------------------------------------------------------
-- Admins. Granted only from the dashboard: insert into private.admins (user_id) values ('<uuid>');
-- ---------------------------------------------------------------------------------------------
create table private.admins (
    user_id uuid primary key references auth.users (id) on delete cascade,
    added_at timestamptz not null default now()
);

create function private.is_admin() returns boolean
    language sql stable security definer set search_path = ''
as $$
    select exists (select 1 from private.admins where user_id = (select auth.uid()));
$$;
revoke all on function private.is_admin() from public;
grant execute on function private.is_admin() to anon, authenticated;

-- ---------------------------------------------------------------------------------------------
-- Profiles: only what the leaderboard shows. No email, no Google photo.
-- ---------------------------------------------------------------------------------------------
create table public.profiles (
    id uuid primary key references auth.users (id) on delete cascade,
    display_name text not null check (char_length(btrim(display_name)) between 1 and 16),
    avatar text not null default 'DON_CHAN' check (avatar in ('DON_CHAN', 'MOCHI')),
    -- Enum names from the app; unknown ones fall back to the default there.
    mochi_colour text check (char_length(mochi_colour) <= 32),
    mochi_face text check (char_length(mochi_face) <= 32),
    mochi_hat text check (char_length(mochi_hat) <= 32),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);
alter table public.profiles enable row level security;

create policy "Profiles are public" on public.profiles
    for select to anon, authenticated using (true);
create policy "You can create your own profile" on public.profiles
    for insert to authenticated with check (id = (select auth.uid()));
create policy "You can change your own profile" on public.profiles
    for update to authenticated using (id = (select auth.uid())) with check (id = (select auth.uid()));

-- ---------------------------------------------------------------------------------------------
-- Songs players added. The built-in catalogue is in the app for now, so scores.song_id has no
-- foreign key (a score can be on a built-in song that isn't in this table).
-- ---------------------------------------------------------------------------------------------
create table public.songs (
    id text primary key check (id ~ '^added-[0-9a-f-]{36}$'),
    en_name text not null check (char_length(btrim(en_name)) between 1 and 120),
    jp_name text not null default '' check (char_length(jp_name) <= 120),
    artist text not null default '' check (char_length(artist) <= 120),
    series text not null default '' check (char_length(series) <= 120),
    genre text not null check (genre in ('POP', 'ANIME', 'VOCALOID_MUSIC', 'VARIETY', 'CLASSICAL', 'GAME_MUSIC', 'NAMCO_ORIGINAL')),
    easy int not null check (easy between 1 and 10),
    medium int not null check (medium between 1 and 10),
    hard int not null check (hard between 1 and 10),
    extreme int not null check (extreme between 1 and 10),
    extra_extreme int check (extra_extreme between 1 and 10),
    verification text not null default 'UNVERIFIED' check (verification in ('UNVERIFIED', 'PENDING', 'VERIFIED')),
    -- Kept if the player deletes their account; a song holds nothing personal.
    added_by uuid default auth.uid() references auth.users (id) on delete set null,
    created_at timestamptz not null default now()
);
-- Same duplicate rule as the app: either title, ignoring case and spaces.
create unique index songs_en_name_unique on public.songs (lower(regexp_replace(en_name, '\s', '', 'g')));
create unique index songs_jp_name_unique on public.songs (lower(regexp_replace(jp_name, '\s', '', 'g'))) where jp_name <> '';
alter table public.songs enable row level security;

create policy "Songs are public" on public.songs
    for select to anon, authenticated using (true);
create policy "You can add an unverified song" on public.songs
    for insert to authenticated
    with check (added_by = (select auth.uid()) and verification = 'UNVERIFIED');
-- No update/delete policies: only admins change songs, through a server function.

-- ---------------------------------------------------------------------------------------------
-- Scores. The id is made on the phone, so re-sending after a dropped connection can't duplicate.
-- ---------------------------------------------------------------------------------------------
create table public.scores (
    id uuid primary key,
    user_id uuid not null default auth.uid() references auth.users (id) on delete cascade,
    song_id text not null check (char_length(song_id) between 1 and 80),
    difficulty text not null check (difficulty in ('EASY', 'MEDIUM', 'HARD', 'EXTREME', 'EXTRA_EXTREME')),
    good int not null check (good between 0 and 5000),
    ok int not null check (ok between 0 and 5000),
    bad int not null check (bad between 0 and 5000),
    points int not null check (points between 0 and 3000000),
    combo int not null check (combo between 0 and 5000),
    drum_roll int not null check (drum_roll between 0 and 5000),
    gauge real not null check (gauge between 0 and 1),
    crown text not null check (crown in ('DONDER_FULL_COMBO', 'FULL_COMBO', 'PASS', 'FAIL')),
    rank text check (rank in ('IKI_WHITE', 'IKI_BRONZE', 'IKI_SILVER', 'MIYABI_GOLD', 'MIYABI_PINK', 'MIYABI_PURPLE', 'KIWAMI')),
    best_increase int check (best_increase between 0 and 3000000),
    peripheral text not null default 'UNKNOWN' check (peripheral in ('DRUM', 'TOUCH_SCREEN', 'CONTROLLER_KEYBOARD', 'UNKNOWN')),
    submitted_at timestamptz not null,
    created_at timestamptz not null default now(),
    verification text not null default 'UNVERIFIED' check (verification in ('UNVERIFIED', 'PENDING', 'VERIFIED')),
    -- Path in the score-photos bucket while an admin hasn't reviewed it; cleared afterwards.
    photo_path text check (char_length(photo_path) <= 200),
    -- Same rules as the app's submit form.
    constraint combo_fits check (combo <= good + ok),
    constraint donderful_has_no_ok_or_bad check (crown <> 'DONDER_FULL_COMBO' or (ok = 0 and bad = 0)),
    constraint full_combo_has_no_bad check (crown <> 'FULL_COMBO' or bad = 0),
    constraint pending_has_a_photo check ((verification = 'PENDING') = (photo_path is not null))
);
create index scores_board on public.scores (song_id, difficulty, points desc);
create index scores_user on public.scores (user_id);
alter table public.scores enable row level security;

create policy "Scores are public" on public.scores
    for select to anon, authenticated using (true);
create policy "You can submit your own unverified score" on public.scores
    for insert to authenticated
    with check (
        user_id = (select auth.uid())
        and (
            (verification = 'UNVERIFIED' and photo_path is null)
            or (verification = 'PENDING' and photo_path like (select auth.uid())::text || '/%')
        )
    );
create policy "You can delete your own scores" on public.scores
    for delete to authenticated using (user_id = (select auth.uid()));
-- No update policy: withdrawing a photo goes through withdraw_photo(), verifying through admins.

-- ---------------------------------------------------------------------------------------------
-- Server-set fields and rate limits.
-- ---------------------------------------------------------------------------------------------
create function private.before_insert_score() returns trigger
    language plpgsql security definer set search_path = ''
as $$
begin
    new.user_id := auth.uid();
    new.created_at := now();
    if new.submitted_at > now() + interval '1 day' then
        raise exception 'submitted_at is in the future';
    end if;
    if (select count(*) from public.scores where user_id = new.user_id and created_at > now() - interval '1 hour') >= 60 then
        raise exception 'Too many scores in the last hour';
    end if;
    return new;
end;
$$;
create trigger before_insert_score before insert on public.scores
    for each row execute function private.before_insert_score();

create function private.before_insert_song() returns trigger
    language plpgsql security definer set search_path = ''
as $$
begin
    new.added_by := auth.uid();
    new.created_at := now();
    new.verification := 'UNVERIFIED';
    if (select count(*) from public.songs where added_by = new.added_by and created_at > now() - interval '1 day') >= 20 then
        raise exception 'Too many songs added today';
    end if;
    return new;
end;
$$;
create trigger before_insert_song before insert on public.songs
    for each row execute function private.before_insert_song();

create function private.touch_updated_at() returns trigger
    language plpgsql set search_path = ''
as $$
begin
    new.updated_at := now();
    return new;
end;
$$;
create trigger touch_profile before update on public.profiles
    for each row execute function private.touch_updated_at();

-- ---------------------------------------------------------------------------------------------
-- Withdrawing a pending photo (the "pending approval" tab). The app deletes the file from storage
-- first (its storage policy allows that), then calls this to mark the score unverified.
-- ---------------------------------------------------------------------------------------------
create function public.withdraw_photo(score_id uuid) returns void
    language plpgsql security definer set search_path = ''
as $$
begin
    update public.scores
       set verification = 'UNVERIFIED', photo_path = null
     where id = score_id and user_id = (select auth.uid()) and verification = 'PENDING';
end;
$$;
revoke all on function public.withdraw_photo(uuid) from public, anon;
grant execute on function public.withdraw_photo(uuid) to authenticated;

-- ---------------------------------------------------------------------------------------------
-- Score photos: private bucket, small WebP/JPEG only, one folder per user (<user id>/<score id>.webp).
-- ---------------------------------------------------------------------------------------------
insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values ('score-photos', 'score-photos', false, 204800, array['image/webp', 'image/jpeg'])
on conflict (id) do nothing;

create policy "You can upload photos to your own folder" on storage.objects
    for insert to authenticated
    with check (bucket_id = 'score-photos' and (storage.foldername(name))[1] = (select auth.uid())::text);
create policy "You and admins can see your photos" on storage.objects
    for select to authenticated
    using (bucket_id = 'score-photos' and ((storage.foldername(name))[1] = (select auth.uid())::text or private.is_admin()));
create policy "You and admins can delete your photos" on storage.objects
    for delete to authenticated
    using (bucket_id = 'score-photos' and ((storage.foldername(name))[1] = (select auth.uid())::text or private.is_admin()));

-- ---------------------------------------------------------------------------------------------
-- Belt and braces: the API can't do these anyway, but nobody but the owner should be able to.
-- ---------------------------------------------------------------------------------------------
revoke truncate, references, trigger on all tables in schema public from anon, authenticated;
revoke insert, update, delete on all tables in schema public from anon;
