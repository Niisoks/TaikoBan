-- The default avatar is now "the drum" instead of a character: the stored value changes from DON_CHAN to DRUM.
-- Run once in the SQL Editor (safe to run twice). Until it's run, the app's profile upload is refused for the new
-- value (the app ignores that and tries again on the next change), so run it before using a build with the drum.

alter table public.profiles drop constraint if exists profiles_avatar_check;
update public.profiles set avatar = 'DRUM' where avatar = 'DON_CHAN';
alter table public.profiles alter column avatar set default 'DRUM';
alter table public.profiles add constraint profiles_avatar_check check (avatar in ('DRUM', 'MOCHI'));
