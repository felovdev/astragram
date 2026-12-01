# astraGram backend

Production service: `https://103-80-87-82.nip.io` (Caddy + Let's Encrypt).
The runtime is a single stdlib Python process on SQLite; it is intentionally
lightweight because the VPS has ~1 GB RAM.

## API

- `GET /api/v1/health`
- `GET /api/v1/stats` — online / total installs
- `POST /api/v1/heartbeat` — `{install_id,user_id,version,platform}` with `X-Astra-Key`
- `GET /api/v1/update` — latest published APK
- `GET /api/v1/users/{telegram_id}` — badge / profile overlay
- `POST /api/v1/profile/{telegram_id}` — client overlay update

## Admin

`/admin` — HTTPS, PBKDF2 password, signed HttpOnly/Secure session, CSRF,
rate limiting, parameterized SQLite queries. The dashboard shows host load,
RAM, disk and uptime, plus online users and client versions.

Uploads are stored in `/opt/astragram/uploads`; APK is validated as a ZIP and
served as `application/vnd.android.package-archive`. `config.json` with the
admin password hash and client key is mode 0600.
