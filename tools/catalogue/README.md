# Song catalogue

Builds `app/src/main/assets/catalogue/songs.json` from the per-game song lists on taikotime.blogspot.com
(robots.txt allows it; the lists are compiled from the games themselves). It ships with a credit to
Taiko Time: the app's Credits panel (profile screen) and `docs/privacy-policy.md` carry it.

Everything is slow and polite (one request every 1.5 seconds) and kept in `tools/catalogue/taikotime/`
(also excluded). Run each step with `<venv python> -I -X utf8`:

1. Put the post paths to fetch in `taikotime/post_paths.txt` (taken from the site's Arcade and Console index pages).
2. `fetch_posts.py`  fetches those posts.
3. `fetch_extras.py` fetches a few extra posts (Rhythm Festival, Nijiiro) and the CSV of every published Google Sheet embedded in the posts.
4. `extract.py`      reads the three formats (star tables, `x6` tables, sheet CSVs) into `taikotime/rows.json`.
5. `build.py <out songs.json> <builtin.json>` merges the rows into unique songs with their games.
   `builtin.json` is `[[id, en, jp], ...]` for the songs the app lists by hand (they keep their ids).

Notes: the first game in `games` is only a best guess at the origin (the numbered arcade versions first, then post date).
