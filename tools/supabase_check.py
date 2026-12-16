"""Checks the live Supabase project behaves as supabase/migrations says, from the outside.

Run from the repo root: python -I tools/supabase_check.py
Reads keys from local.properties and never prints them. Uses the publishable key for what the app
can do, and the secret key only to read the bucket's settings (nothing is written).
"""
import json
import pathlib
import sys
import urllib.error
import urllib.request


def settings():
    values = {}
    for line in pathlib.Path('local.properties').read_text(encoding='utf-8').splitlines():
        if '=' in line and not line.lstrip().startswith('#'):
            k, v = line.split('=', 1)
            values[k.strip()] = v.strip()
    return values


def call(method, url, key, body=None):
    headers = {'apikey': key, 'Content-Type': 'application/json'}
    if not key.startswith('sb_'):
        headers['Authorization'] = f'Bearer {key}'
    data = json.dumps(body).encode() if body is not None else None
    req = urllib.request.Request(url, data=data, method=method, headers=headers)
    try:
        with urllib.request.urlopen(req, timeout=15) as r:
            return r.status, r.read().decode()
    except urllib.error.HTTPError as e:
        return e.code, e.read().decode()


def main():
    s = settings()
    url, public, secret = s['SUPABASE_URL'].rstrip('/'), s['SUPABASE_PUBLISHABLE_KEY'], s.get('SUPABASE_SECRET_KEY', '')
    results = []

    def check(name, ok, detail=''):
        results.append(ok)
        print(('PASS ' if ok else 'FAIL ') + name + (f'  ({detail})' if detail and not ok else ''))

    for table in ('profiles', 'scores', 'songs'):
        status, body = call('GET', f'{url}/rest/v1/{table}?select=*&limit=1', public)
        check(f'anyone can read {table}', status == 200, f'{status} {body[:120]}')

    status, body = call('POST', f'{url}/rest/v1/scores', public, {
        'id': '00000000-0000-0000-0000-000000000000', 'song_id': 'gurenge', 'difficulty': 'EASY',
        'good': 1, 'ok': 0, 'bad': 0, 'points': 1, 'combo': 1, 'drum_roll': 0, 'gauge': 0, 'crown': 'PASS',
        'submitted_at': '2026-01-01T00:00:00Z'})
    check('signed out, submitting a score is refused', status in (401, 403), f'{status} {body[:120]}')

    status, body = call('POST', f'{url}/rest/v1/songs', public, {
        'id': 'added-00000000-0000-0000-0000-000000000000', 'en_name': 'x', 'genre': 'POP',
        'easy': 1, 'medium': 1, 'hard': 1, 'extreme': 1})
    check('signed out, adding a song is refused', status in (401, 403), f'{status} {body[:120]}')

    status, body = call('GET', f'{url}/rest/v1/admins?select=*', public)
    check('the admins list is not reachable', status in (401, 404, 406), f'{status} {body[:120]}')

    status, body = call('POST', f'{url}/rest/v1/rpc/withdraw_photo', public, {'score_id': '00000000-0000-0000-0000-000000000000'})
    check('signed out, withdraw_photo is refused', status in (401, 403, 404), f'{status} {body[:120]}')

    status, body = call('GET', f'{url}/auth/v1/settings', public)
    auth = json.loads(body) if status == 200 else {}
    on = sorted(k for k, v in auth.get('external', {}).items() if v)
    check('sign-in is Google only', on == ['google'], f'providers on: {on}')

    if secret:
        status, body = call('GET', f'{url}/storage/v1/bucket/score-photos', secret)
        bucket = json.loads(body) if status == 200 else {}
        check('photo bucket exists and is private', status == 200 and bucket.get('public') is False, f'{status}')
        check('photo bucket takes 200 KB at most', bucket.get('file_size_limit') == 204800, str(bucket.get('file_size_limit')))
        check('photo bucket takes WebP/JPEG only', sorted(bucket.get('allowed_mime_types') or []) == ['image/jpeg', 'image/webp'],
              str(bucket.get('allowed_mime_types')))

    print(f'{sum(results)}/{len(results)} passed')
    sys.exit(0 if all(results) else 1)


if __name__ == '__main__':
    main()
