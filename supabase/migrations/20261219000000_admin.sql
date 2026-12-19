-- TaikoBan: lets the app ask "am I an admin?" so it knows whether to show the review screen.
-- Run once in the Supabase dashboard (SQL Editor), after the first migration.
--
-- This only decides what the app *shows*. Every admin action is checked again on the server:
-- the review Edge Function calls this as the caller and refuses anyone who isn't one.

create function public.is_admin() returns boolean
    language sql stable security invoker set search_path = ''
as $$
    select private.is_admin();
$$;
revoke all on function public.is_admin() from public, anon;
grant execute on function public.is_admin() to authenticated;
