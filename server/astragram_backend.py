#!/usr/bin/env python3
"""astraGram backend: public API + protected admin panel.

Single-file stdlib service (SQLite, no third-party runtime deps) for a small VPS.
Run behind Caddy/HTTPS: python3 astragram_backend.py.
"""

from __future__ import annotations

import base64
import cgi
import hashlib
import hmac
import html
import io
import ipaddress
import json
import os
import re
import secrets
import shutil
import sqlite3
import threading
import time
import traceback
import urllib.parse
import zipfile
from http import HTTPStatus
from http.cookies import SimpleCookie
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

APP_DIR = Path(os.environ.get("ASTRA_APP_DIR", "/opt/astragram"))
DB_PATH = APP_DIR / "astragram.db"
UPLOAD_DIR = APP_DIR / "uploads"
CONFIG_PATH = APP_DIR / "config.json"
SECRET_PATH = APP_DIR / "session.secret"
LOG_PATH = APP_DIR / "backend.log"

HOST = os.environ.get("ASTRA_HOST", "127.0.0.1")
PORT = int(os.environ.get("ASTRA_PORT", "8081"))
PUBLIC_BASE = os.environ.get("ASTRA_PUBLIC_BASE", "").rstrip("/")
CLIENT_API_KEY = os.environ.get("ASTRA_CLIENT_KEY", "")
MAX_APK = 140 * 1024 * 1024
MAX_IMAGE = 12 * 1024 * 1024
SESSION_TTL = 12 * 3600
ONLINE_TTL = 100
LOGIN_FAIL_WINDOW = 15 * 60
LOGIN_FAIL_LIMIT = 6

APP_DIR.mkdir(parents=True, exist_ok=True)
UPLOAD_DIR.mkdir(parents=True, exist_ok=True)

lock = threading.RLock()
sessions: dict[str, dict] = {}
login_failures: dict[str, list[float]] = {}


def now() -> int:
    return int(time.time())


def log(message: str) -> None:
    line = f"{time.strftime('%Y-%m-%d %H:%M:%S')} {message}\n"
    try:
        with LOG_PATH.open("a", encoding="utf-8") as fh:
            fh.write(line)
    except OSError:
        pass
    print(line, end="", flush=True)


def connect() -> sqlite3.Connection:
    conn = sqlite3.connect(DB_PATH, timeout=20, check_same_thread=False)
    conn.row_factory = sqlite3.Row
    conn.execute("PRAGMA journal_mode=WAL")
    conn.execute("PRAGMA foreign_keys=ON")
    return conn


def init_db() -> None:
    with connect() as db:
        db.executescript(
            """
            CREATE TABLE IF NOT EXISTS meta(
                key TEXT PRIMARY KEY,
                value TEXT NOT NULL
            );
            CREATE TABLE IF NOT EXISTS installs(
                install_id TEXT PRIMARY KEY,
                user_id INTEGER NOT NULL DEFAULT 0,
                version TEXT NOT NULL DEFAULT '',
                platform TEXT NOT NULL DEFAULT '',
                ip TEXT NOT NULL DEFAULT '',
                first_seen INTEGER NOT NULL,
                last_seen INTEGER NOT NULL
            );
            CREATE INDEX IF NOT EXISTS idx_installs_last ON installs(last_seen);
            CREATE TABLE IF NOT EXISTS profiles(
                user_id INTEGER PRIMARY KEY,
                title TEXT NOT NULL DEFAULT '',
                username TEXT NOT NULL DEFAULT '',
                fake_phone TEXT NOT NULL DEFAULT '',
                avatar_url TEXT NOT NULL DEFAULT '',
                copied_from INTEGER NOT NULL DEFAULT 0,
                copied_json TEXT NOT NULL DEFAULT '',
                verified INTEGER NOT NULL DEFAULT 0,
                badge_type TEXT NOT NULL DEFAULT 'none',
                updated_at INTEGER NOT NULL DEFAULT 0
            );
            CREATE TABLE IF NOT EXISTS updates(
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                version TEXT NOT NULL,
                title TEXT NOT NULL,
                description TEXT NOT NULL,
                image_path TEXT NOT NULL DEFAULT '',
                apk_path TEXT NOT NULL DEFAULT '',
                apk_size INTEGER NOT NULL DEFAULT 0,
                apk_sha256 TEXT NOT NULL DEFAULT '',
                published INTEGER NOT NULL DEFAULT 1,
                created_at INTEGER NOT NULL
            );
            CREATE TABLE IF NOT EXISTS audit(
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                at INTEGER NOT NULL,
                actor TEXT NOT NULL,
                action TEXT NOT NULL,
                detail TEXT NOT NULL
            );
            """
        )


def load_config() -> dict:
    if CONFIG_PATH.exists():
        return json.loads(CONFIG_PATH.read_text(encoding="utf-8"))
    config = {
        "admin_user": "astraadmin",
        "admin_password": secrets.token_urlsafe(18),
        "admin_salt": secrets.token_hex(16),
        "client_key": secrets.token_urlsafe(24),
    }
    # First run writes credentials with a restrictive mode. The password is printed once.
    config["admin_hash"] = admin_hash(config["admin_password"], config["admin_salt"])
    tmp = CONFIG_PATH.with_suffix(".tmp")
    tmp.write_text(json.dumps(config, ensure_ascii=False, indent=2), encoding="utf-8")
    os.chmod(tmp, 0o600)
    tmp.replace(CONFIG_PATH)
    log("FIRST RUN admin credentials: user=%s password=%s" % (config["admin_user"], config["admin_password"]))
    return config


def admin_hash(password: str, salt: str) -> str:
    return hashlib.pbkdf2_hmac(
        "sha256", password.encode("utf-8"), bytes.fromhex(salt), 260_000
    ).hex()


def load_secret() -> bytes:
    if SECRET_PATH.exists():
        return SECRET_PATH.read_bytes()
    secret = secrets.token_bytes(48)
    tmp = SECRET_PATH.with_suffix(".tmp")
    tmp.write_bytes(secret)
    os.chmod(tmp, 0o600)
    tmp.replace(SECRET_PATH)
    return secret


CONFIG = load_config()
SECRET = load_secret()
CLIENT_API_KEY = CLIENT_API_KEY or CONFIG.get("client_key", "")


def b64e(value: bytes) -> str:
    return base64.urlsafe_b64encode(value).decode("ascii").rstrip("=")


def b64d(value: str) -> bytes:
    return base64.urlsafe_b64decode(value + "=" * (-len(value) % 4))


def sign_session(username: str, csrf: str, exp: int) -> str:
    payload = b64e(json.dumps({"u": username, "c": csrf, "e": exp}, separators=(",", ":")).encode())
    sig = b64e(hmac.new(SECRET, payload.encode("ascii"), hashlib.sha256).digest())
    return payload + "." + sig


def read_session(token: str) -> dict | None:
    try:
        payload, sig = token.split(".", 1)
        expected = b64e(hmac.new(SECRET, payload.encode("ascii"), hashlib.sha256).digest())
        if not hmac.compare_digest(sig, expected):
            return None
        data = json.loads(b64d(payload))
        if int(data.get("e", 0)) < now():
            return None
        if data.get("u") != CONFIG["admin_user"]:
            return None
        return data
    except Exception:
        return None


def esc(value) -> str:
    return html.escape("" if value is None else str(value), quote=True)


def json_response(handler, status: int, payload: dict) -> None:
    raw = json.dumps(payload, ensure_ascii=False).encode("utf-8")
    handler.send_response(status)
    handler.send_header("Content-Type", "application/json; charset=utf-8")
    handler.send_header("Cache-Control", "no-store")
    handler.send_header("X-Content-Type-Options", "nosniff")
    handler.send_header("Content-Length", str(len(raw)))
    handler.end_headers()
    handler.wfile.write(raw)


def redirect(handler, location: str, status: int = 303) -> None:
    handler.send_response(status)
    handler.send_header("Location", location)
    handler.send_header("Cache-Control", "no-store")
    handler.send_header("Content-Length", "0")
    handler.end_headers()


def cookie(handler, name: str, value: str, max_age: int, secure: bool = True) -> None:
    parts = [f"{name}={value}", "Path=/", "HttpOnly", "SameSite=Strict", f"Max-Age={max_age}"]
    if secure:
        parts.append("Secure")
    handler.send_header("Set-Cookie", "; ".join(parts))


def client_ip(handler) -> str:
    forwarded = handler.headers.get("X-Forwarded-For", "")
    if forwarded:
        return forwarded.split(",")[0].strip()[:64]
    return handler.client_address[0]


def check_client_key(handler) -> bool:
    if not CLIENT_API_KEY:
        return True
    supplied = handler.headers.get("X-Astra-Key", "")
    return hmac.compare_digest(supplied, CLIENT_API_KEY)


def read_json(handler) -> dict:
    try:
        length = int(handler.headers.get("Content-Length", "0"))
    except ValueError:
        length = 0
    if length <= 0 or length > 512 * 1024:
        return {}
    data = handler.rfile.read(length)
    try:
        value = json.loads(data.decode("utf-8"))
        return value if isinstance(value, dict) else {}
    except Exception:
        return {}


def stats() -> dict:
    t = now()
    with connect() as db:
        online = db.execute("SELECT COUNT(*) FROM installs WHERE last_seen >= ?", (t - ONLINE_TTL,)).fetchone()[0]
        total = db.execute("SELECT COUNT(*) FROM installs").fetchone()[0]
        updates = db.execute("SELECT COUNT(*) FROM updates WHERE published=1").fetchone()[0]
    return {"online": online, "total": total, "updates": updates, "updated_at": t}


def heartbeat(body: dict, ip: str) -> dict:
    install_id = str(body.get("install_id", "")).strip()[:96]
    if not re.fullmatch(r"[A-Za-z0-9._:-]{8,96}", install_id):
        raise ValueError("install_id")
    try:
        user_id = int(body.get("user_id", 0) or 0)
    except (TypeError, ValueError):
        user_id = 0
    version = str(body.get("version", ""))[:40]
    platform = str(body.get("platform", ""))[:40]
    t = now()
    with connect() as db:
        db.execute(
            """INSERT INTO installs(install_id,user_id,version,platform,ip,first_seen,last_seen)
               VALUES(?,?,?,?,?,?,?)
               ON CONFLICT(install_id) DO UPDATE SET
                 user_id=excluded.user_id, version=excluded.version,
                 platform=excluded.platform, ip=excluded.ip, last_seen=excluded.last_seen""",
            (install_id, user_id, version, platform, ip, t, t),
        )
    return stats()


def latest_update() -> dict | None:
    with connect() as db:
        row = db.execute(
            "SELECT * FROM updates WHERE published=1 ORDER BY created_at DESC, id DESC LIMIT 1"
        ).fetchone()
    if not row:
        return None
    base = PUBLIC_BASE
    return {
        "version": row["version"],
        "title": row["title"],
        "description": row["description"],
        "image": (base + "/media/" + urllib.parse.quote(row["image_path"])) if row["image_path"] else "",
        "apk": (base + "/download/latest.apk"),
        "size": row["apk_size"],
        "sha256": row["apk_sha256"],
        "created_at": row["created_at"],
    }


def get_profile(user_id: int) -> dict:
    with connect() as db:
        row = db.execute("SELECT * FROM profiles WHERE user_id=?", (user_id,)).fetchone()
    if not row:
        return {
            "user_id": user_id, "title": "", "username": "", "phone": "",
            "avatar": "", "verified": False, "badge_type": "none", "copied_from": 0,
        }
    return {
        "user_id": row["user_id"],
        "title": row["title"],
        "username": row["username"],
        "phone": row["fake_phone"],
        "avatar": row["avatar_url"],
        "verified": bool(row["verified"]),
        "badge_type": row["badge_type"],
        "copied_from": row["copied_from"],
        "updated_at": row["updated_at"],
    }


def upsert_profile(user_id: int, fields: dict) -> None:
    allowed = {"title", "username", "fake_phone", "avatar_url", "copied_from", "copied_json", "verified", "badge_type"}
    clean = {k: v for k, v in fields.items() if k in allowed}
    if not clean:
        return
    with connect() as db:
        db.execute("INSERT OR IGNORE INTO profiles(user_id,updated_at) VALUES(?,?)", (user_id, now()))
        sets = ", ".join(f"{key}=?" for key in clean)
        db.execute(
            f"UPDATE profiles SET {sets}, updated_at=? WHERE user_id=?",
            (*clean.values(), now(), user_id),
        )


def record_audit(actor: str, action: str, detail: str) -> None:
    with connect() as db:
        db.execute("INSERT INTO audit(at,actor,action,detail) VALUES(?,?,?,?)", (now(), actor, action, detail[:2000]))


def format_size(size: int) -> str:
    if size <= 0:
        return "—"
    units = ["Б", "КБ", "МБ", "ГБ"]
    value = float(size)
    for unit in units:
        if value < 1024 or unit == units[-1]:
            return f"{value:.1f} {unit}" if unit != "Б" else f"{int(value)} Б"
        value /= 1024
    return f"{size} Б"


def login_allowed(ip: str) -> bool:
    t = now()
    with lock:
        values = [x for x in login_failures.get(ip, []) if x > t - LOGIN_FAIL_WINDOW]
        login_failures[ip] = values
        return len(values) < LOGIN_FAIL_LIMIT


def record_failure(ip: str) -> None:
    with lock:
        login_failures.setdefault(ip, []).append(now())


def require_admin(handler) -> dict | None:
    raw = handler.headers.get("Cookie", "")
    try:
        jar = SimpleCookie(raw)
        token = jar["astra_session"].value
    except Exception:
        token = ""
    session = read_session(token) if token else None
    if not session:
        redirect(handler, "/admin/login")
        return None
    return session


def read_form(handler) -> cgi.FieldStorage:
    environ = {
        "REQUEST_METHOD": "POST",
        "CONTENT_TYPE": handler.headers.get("Content-Type", ""),
        "CONTENT_LENGTH": handler.headers.get("Content-Length", "0"),
        "QUERY_STRING": "",
    }
    return cgi.FieldStorage(fp=handler.rfile, headers=handler.headers, environ=environ, keep_blank_values=True)


def form_value(form: cgi.FieldStorage, key: str, limit: int = 4000) -> str:
    try:
        value = form.getfirst(key, "")
        return str(value)[:limit]
    except Exception:
        return ""


def form_file(form: cgi.FieldStorage, key: str):
    try:
        item = form[key]
        if isinstance(item, list):
            item = item[0]
        if getattr(item, "filename", None):
            return item
    except KeyError:
        pass
    return None


def save_upload(item, suffix: str, max_bytes: int, prefix: str) -> tuple[str, int, str]:
    data = item.file.read(max_bytes + 1)
    if not data or len(data) > max_bytes:
        raise ValueError("file too large or empty")
    if suffix == ".apk":
        if data[:2] != b"PK" or not zipfile.is_zipfile(io.BytesIO(data)):
            raise ValueError("APK must be a valid ZIP/APK")
    digest = hashlib.sha256(data).hexdigest()
    name = f"{prefix}-{digest[:16]}{suffix}"
    path = UPLOAD_DIR / name
    tmp = path.with_suffix(path.suffix + ".tmp")
    tmp.write_bytes(data)
    os.chmod(tmp, 0o644)
    tmp.replace(path)
    return name, len(data), digest


LOGIN_PAGE = """<!doctype html><html lang="ru"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>astraGram Admin</title>
<style>
:root{color-scheme:dark}*{box-sizing:border-box}body{margin:0;font-family:ui-sans-serif,system-ui,-apple-system,Segoe UI,sans-serif;background:#0b0f14;color:#e8edf4;min-height:100vh;display:grid;place-items:center}
.card{width:min(420px,92vw);background:#121923;border:1px solid #223041;border-radius:24px;padding:28px;box-shadow:0 20px 70px #0008}
h1{margin:0 0 8px;font-size:24px}p{color:#8d9bad;margin:0 0 20px;font-size:14px}
label{display:block;font-size:12px;color:#8d9bad;margin:14px 0 6px}input{width:100%;padding:12px 14px;border-radius:12px;border:1px solid #2a3a4d;background:#0d141d;color:#fff;font-size:15px}
button{margin-top:20px;width:100%;padding:13px;border:0;border-radius:12px;background:linear-gradient(135deg,#5b8cff,#21c4a0);color:#04121a;font-weight:700;font-size:15px;cursor:pointer}
.err{background:#3b1720;border:1px solid #7a2d3b;color:#ffb3c0;padding:10px 12px;border-radius:10px;font-size:13px}
</style></head><body><form class="card" method="post" action="/admin/login">
<h1>astraGram Admin</h1><p>Панель управления клиентом, обновлениями и верификацией.</p>
{error}
<label>Логин</label><input name="username" autocomplete="username" required>
<label>Пароль</label><input name="password" type="password" autocomplete="current-password" required>
<input type="hidden" name="csrf" value="{csrf}">
<button type="submit">Войти</button></form></body></html>"""


ADMIN_STYLE = """/*__ADMIN_STYLE__*/"""


def admin_layout(title: str, body: str, session: dict, active: str = "") -> str:
    def nav(name, href):
        cls = " active" if active == name else ""
        return f'<a class="nav{cls}" href="{href}">{esc(name)}</a>'
    return f"""<!doctype html><html lang="ru"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1"><title>{esc(title)} · astraGram</title>
<style>
:root{{color-scheme:dark}}*{{box-sizing:border-box}}body{{margin:0;background:#0b0f14;color:#e8edf4;font:14px/1.5 ui-sans-serif,system-ui,-apple-system,Segoe UI,sans-serif}}
a{{color:#8cb4ff;text-decoration:none}}header{{position:sticky;top:0;z-index:2;background:#0d141de8;backdrop-filter:blur(14px);border-bottom:1px solid #1f2c3b;padding:14px 22px;display:flex;gap:18px;align-items:center;flex-wrap:wrap}}
.brand{{font-weight:800;font-size:18px;letter-spacing:.2px;color:#fff;margin-right:8px}}.nav{{color:#9fb0c3;padding:7px 10px;border-radius:9px}}.nav.active,.nav:hover{{background:#1a2635;color:#fff}}
.wrap{{max-width:1120px;margin:0 auto;padding:24px 18px 60px}}h1{{font-size:26px;margin:0 0 4px}}h2{{font-size:18px;margin:26px 0 10px}}.muted{{color:#8d9bad;font-size:13px}}
.grid{{display:grid;grid-template-columns:repeat(auto-fit,minmax(170px,1fr));gap:12px;margin:18px 0}}.stat{{background:#121923;border:1px solid #213043;border-radius:16px;padding:16px}}.stat b{{display:block;font-size:28px;color:#fff}}.card{{background:#121923;border:1px solid #213043;border-radius:18px;padding:18px;margin:14px 0}}
label{{display:block;font-size:12px;color:#8d9bad;margin:12px 0 5px}}input,textarea,select{{width:100%;padding:10px 12px;border-radius:10px;border:1px solid #2a3a4d;background:#0d141d;color:#fff;font:inherit}}textarea{{min-height:120px;resize:vertical}}
button,.btn{{display:inline-block;margin-top:12px;padding:10px 15px;border:0;border-radius:10px;background:linear-gradient(135deg,#5b8cff,#21c4a0);color:#04121a;font-weight:700;cursor:pointer}}
table{{width:100%;border-collapse:collapse}}th,td{{text-align:left;padding:9px 8px;border-bottom:1px solid #1d2938;vertical-align:top}}th{{color:#8d9bad;font-size:12px;font-weight:600}}code{{background:#0b1118;padding:2px 5px;border-radius:5px}}
.ok{{color:#4ade80}}.warn{{color:#fbbf24}}.err{{color:#fb7185}}.pill{{display:inline-block;padding:2px 8px;border-radius:999px;background:#1b2a3b;font-size:12px}}
</style></head><body><header><span class="brand">astraGram</span>
{nav('Дашборд','/admin')}{nav('Обновления','/admin/updates')}{nav('Пользователи','/admin/users')}{nav('Аудит','/admin/audit')}
<span style="flex:1"></span><span class="muted">{esc(session.get('u',''))}</span>
<form method="post" action="/admin/logout" style="display:inline"><input type="hidden" name="csrf" value="{esc(session.get('c',''))}"><button style="margin:0;padding:7px 10px;background:#223041;color:#dce7f4">Выйти</button></form></header>
<div class="wrap">{body}</div></body></html>"""




def system_stats() -> dict:
    """Lightweight host stats without psutil (the VPS has ~1 GB RAM)."""
    result = {"load": "—", "mem_used": 0, "mem_total": 0, "disk_used": 0,
              "disk_total": 0, "uptime": "—", "cpu": os.cpu_count() or 1}
    try:
        result["load"] = " / ".join(Path("/proc/loadavg").read_text().split()[:3])
    except Exception:
        pass
    try:
        mem = {}
        for line in Path("/proc/meminfo").read_text().splitlines():
            key, value = line.split(":", 1)
            mem[key] = int(value.strip().split()[0]) * 1024
        result["mem_total"] = mem.get("MemTotal", 0)
        result["mem_used"] = max(0, mem.get("MemTotal", 0) - mem.get("MemAvailable", 0))
    except Exception:
        pass
    try:
        usage = shutil.disk_usage("/")
        result["disk_used"] = usage.used
        result["disk_total"] = usage.total
    except Exception:
        pass
    try:
        seconds = int(float(Path("/proc/uptime").read_text().split()[0]))
        days, rem = divmod(seconds, 86400)
        hours, rem = divmod(rem, 3600)
        result["uptime"] = f"{days}д {hours}ч"
    except Exception:
        pass
    return result


def client_stats() -> dict:
    t = now()
    with connect() as db:
        rows = db.execute(
            """SELECT version, platform, COUNT(*) total,
                      SUM(CASE WHEN last_seen>=? THEN 1 ELSE 0 END) online
               FROM installs GROUP BY version, platform
               ORDER BY total DESC LIMIT 30""",
            (t - ONLINE_TTL,),
        ).fetchall()
        users = db.execute("SELECT COUNT(DISTINCT user_id) FROM installs WHERE user_id>0").fetchone()[0]
    return {"rows": rows, "users": users}


def admin_dashboard(session: dict) -> str:
    s = stats()
    host = system_stats()
    clients = client_stats()
    with connect() as db:
        rows = db.execute("SELECT * FROM updates ORDER BY created_at DESC LIMIT 8").fetchall()
        users = db.execute("SELECT COUNT(*) FROM profiles WHERE verified=1").fetchone()[0]
    mem_pct = (host["mem_used"] / host["mem_total"] * 100) if host["mem_total"] else 0
    disk_pct = (host["disk_used"] / host["disk_total"] * 100) if host["disk_total"] else 0
    client_rows = "".join(
        f"<tr><td>{esc(r['version'] or '—')}</td><td>{esc(r['platform'] or '—')}</td>"
        f"<td>{r['total']}</td><td><b class='ok'>{r['online'] or 0}</b></td></tr>"
        for r in clients["rows"]
    ) or '<tr><td colspan=4 class="muted">Пока нет heartbeat-ов</td></tr>'
    body = f"""<h1>Панель управления</h1><div class="muted">Сервер astraGram · {esc(PUBLIC_BASE)}</div>
<div class="grid"><div class="stat"><b>{s['online']}</b><span class="muted">онлайн сейчас</span></div>
<div class="stat"><b>{s['total']}</b><span class="muted">установок всего</span></div>
<div class="stat"><b>{clients['users']}</b><span class="muted">уникальных Telegram ID</span></div>
<div class="stat"><b>{users}</b><span class="muted">верифицировано</span></div></div>
<h2>Сервер</h2><div class="grid">
<div class="stat"><b>{esc(host['load'])}</b><span class="muted">load average · {host['cpu']} CPU</span></div>
<div class="stat"><b>{mem_pct:.1f}%</b><span class="muted">RAM {format_size(host['mem_used'])} из {format_size(host['mem_total'])}</span></div>
<div class="stat"><b>{disk_pct:.1f}%</b><span class="muted">диск {format_size(host['disk_used'])} из {format_size(host['disk_total'])}</span></div>
<div class="stat"><b>{esc(host['uptime'])}</b><span class="muted">uptime сервера</span></div></div>
<h2>Клиенты</h2><div class="card"><table><tr><th>Версия клиента</th><th>Платформа</th><th>Установок</th><th>Онлайн</th></tr>{client_rows}</table>
<div class="muted" style="margin-top:8px">Онлайн = heartbeat за последние {ONLINE_TTL} секунд. Данные обновляются при открытии страницы.</div></div>
<h2>Последние обновления</h2><div class="card"><table><tr><th>Версия</th><th>Заголовок</th><th>APK</th><th>Опубликовано</th></tr>
{''.join(f"<tr><td>{esc(r['version'])}</td><td>{esc(r['title'])}</td><td>{format_size(r['apk_size'])}</td><td>{'да' if r['published'] else 'нет'}</td></tr>" for r in rows) or '<tr><td colspan=4 class="muted">Пока нет</td></tr>'}
</table><a class="btn" href="/admin/updates">Создать обновление</a></div>"""
    return admin_layout("Дашборд", body, session, "Дашборд")


def admin_updates(session: dict) -> str:
    with connect() as db:
        rows = db.execute("SELECT * FROM updates ORDER BY created_at DESC LIMIT 30").fetchall()
    body = """<h1>Обновления</h1><div class="muted">Публикация поста и APK для всех клиентов astraGram.</div>
<div class="card"><form method="post" action="/admin/updates" enctype="multipart/form-data">
<input type="hidden" name="csrf" value="{csrf}">
<label>Версия (например 1.3.0)</label><input name="version" required maxlength="40">
<label>Заголовок</label><input name="title" required maxlength="160">
<label>Описание</label><textarea name="description" maxlength="12000"></textarea>
<label>Картинка обновления (jpg/png/webp, до 12 МБ)</label><input type="file" name="image" accept="image/jpeg,image/png,image/webp">
<label>APK (release, до 140 МБ)</label><input type="file" name="apk" accept=".apk,application/vnd.android.package-archive" required>
<button type="submit">Опубликовать</button></form></div>
<h2>История</h2><div class="card"><table><tr><th>ID</th><th>Версия</th><th>Заголовок</th><th>Размер</th><th>Дата</th></tr>
{history}</table></div>"""
    history = "".join(
        f"<tr><td>{r['id']}</td><td><b>{esc(r['version'])}</b></td><td>{esc(r['title'])}</td>"
        f"<td>{format_size(r['apk_size'])}</td><td>{time.strftime('%d.%m %H:%M', time.localtime(r['created_at']))}</td></tr>"
        for r in rows
    ) or '<tr><td colspan=5 class="muted">Нет обновлений</td></tr>'
    return admin_layout("Обновления", body.format(csrf=esc(session["c"]), history=history), session, "Обновления")


def admin_users(session: dict, query: str = "") -> str:
    q = query.strip()[:64]
    with connect() as db:
        if q:
            rows = db.execute(
                "SELECT * FROM profiles WHERE CAST(user_id AS TEXT) LIKE ? OR title LIKE ? OR username LIKE ? ORDER BY updated_at DESC LIMIT 100",
                (f"%{q}%", f"%{q}%", f"%{q}%"),
            ).fetchall()
        else:
            rows = db.execute("SELECT * FROM profiles ORDER BY updated_at DESC LIMIT 100").fetchall()
    trs = []
    for r in rows:
        checked = "checked" if r["verified"] else ""
        badge = r["badge_type"] if r["badge_type"] in ("astra", "telegram", "none") else "none"
        sel = "".join(f'<option value="{v}" {"selected" if badge == v else ""}>{v}</option>' for v in ("astra", "telegram", "none"))
        trs.append(f"""<tr><td><code>{r['user_id']}</code></td><td>{esc(r['title'])}</td><td>@{esc(r['username'])}</td>
<td><form method="post" action="/admin/users" style="margin:0"><input type="hidden" name="csrf" value="{esc(session['c'])}">
<input type="hidden" name="user_id" value="{r['user_id']}"><label style="margin:0"><input type="checkbox" name="verified" value="1" {checked}> verified</label>
<select name="badge_type" style="margin-top:4px">{sel}</select><button style="padding:5px 8px;margin-top:5px">Сохранить</button></form></td>
<td>{esc(r['fake_phone'])}<br><span class="muted">{time.strftime('%d.%m %H:%M', time.localtime(r['updated_at']))}</span></td></tr>""")
    body = f"""<h1>Пользователи и верификация</h1><div class="muted">Бейдж astraGram/Telegram виден всем клиентам.</div>
<div class="card"><form method="get" action="/admin/users"><label>Поиск по ID / имени / username</label>
<input name="q" value="{esc(q)}" placeholder="123456789"><button type="submit">Найти</button></form></div>
<div class="card"><table><tr><th>ID</th><th>Имя</th><th>Username</th><th>Статус</th><th>Телефон</th></tr>{''.join(trs) or '<tr><td colspan=5 class="muted">Нет записей</td></tr>'}</table></div>"""
    return admin_layout("Пользователи", body, session, "Пользователи")


def admin_audit(session: dict) -> str:
    with connect() as db:
        rows = db.execute("SELECT * FROM audit ORDER BY id DESC LIMIT 200").fetchall()
    body = "<h1>Аудит</h1><div class='card'><table><tr><th>Время</th><th>Кто</th><th>Действие</th><th>Детали</th></tr>" + "".join(
        f"<tr><td>{time.strftime('%d.%m %H:%M', time.localtime(r['at']))}</td><td>{esc(r['actor'])}</td><td>{esc(r['action'])}</td><td>{esc(r['detail'])}</td></tr>"
        for r in rows
    ) + "</table></div>"
    return admin_layout("Аудит", body, session, "Аудит")


class Handler(BaseHTTPRequestHandler):
    server_version = "astraGram/1.2"
    protocol_version = "HTTP/1.1"

    def log_message(self, fmt, *args):
        log("%s %s" % (self.address_string(), fmt % args))

    def security_headers(self):
        self.send_header("X-Content-Type-Options", "nosniff")
        self.send_header("X-Frame-Options", "DENY")
        self.send_header("Referrer-Policy", "no-referrer")
        self.send_header("Permissions-Policy", "geolocation=(), microphone=(), camera=()")

    def serve_bytes(self, data: bytes, content_type: str, filename: str = "", cache: str = "no-store"):
        self.send_response(200)
        self.send_header("Content-Type", content_type)
        self.send_header("Content-Length", str(len(data)))
        self.send_header("Cache-Control", cache)
        self.security_headers()
        if filename:
            self.send_header("Content-Disposition", f'inline; filename="{filename}"')
        self.end_headers()
        self.wfile.write(data)

    def do_GET(self):
        parsed = urllib.parse.urlparse(self.path)
        path = parsed.path
        try:
            if path == "/api/v1/health":
                json_response(self, 200, {"ok": True, "service": "astragram", "time": now()})
            elif path == "/api/v1/stats":
                json_response(self, 200, stats())
            elif path == "/api/v1/update":
                update = latest_update()
                json_response(self, 200, update or {})
            elif path.startswith("/api/v1/users/"):
                uid = path.rsplit("/", 1)[-1]
                if not uid.isdigit():
                    json_response(self, 400, {"error": "user_id"})
                else:
                    json_response(self, 200, get_profile(int(uid)))
            elif path == "/download/latest.apk":
                update = latest_update()
                if not update:
                    json_response(self, 404, {"error": "no update"})
                    return
                with connect() as db:
                    row = db.execute("SELECT apk_path FROM updates WHERE published=1 ORDER BY created_at DESC LIMIT 1").fetchone()
                file_path = UPLOAD_DIR / row["apk_path"]
                if not file_path.is_file():
                    json_response(self, 404, {"error": "missing file"})
                    return
                self.send_response(200)
                self.send_header("Content-Type", "application/vnd.android.package-archive")
                self.send_header("Content-Length", str(file_path.stat().st_size))
                self.send_header("Content-Disposition", 'attachment; filename="astraGram-latest.apk"')
                self.send_header("Cache-Control", "no-store")
                self.security_headers()
                self.end_headers()
                with file_path.open("rb") as fh:
                    shutil.copyfileobj(fh, self.wfile)
            elif path.startswith("/media/"):
                name = urllib.parse.unquote(path[len("/media/"):])
                if not re.fullmatch(r"[A-Za-z0-9._-]{1,160}", name):
                    json_response(self, 404, {"error": "not found"})
                    return
                file_path = UPLOAD_DIR / name
                if not file_path.is_file():
                    json_response(self, 404, {"error": "not found"})
                    return
                ext = file_path.suffix.lower()
                ctype = {".jpg": "image/jpeg", ".jpeg": "image/jpeg", ".png": "image/png", ".webp": "image/webp"}.get(ext, "application/octet-stream")
                self.serve_bytes(file_path.read_bytes(), ctype, cache="public, max-age=300")
            elif path.startswith("/admin"):
                self.handle_admin_get(path, parsed)
            else:
                json_response(self, 404, {"error": "not found"})
        except Exception:
            log("GET error: " + traceback.format_exc())
            json_response(self, 500, {"error": "internal"})

    def do_POST(self):
        parsed = urllib.parse.urlparse(self.path)
        path = parsed.path
        log("POST BEGIN " + path + " len=" + str(self.headers.get("Content-Length")))
        try:
            if path == "/api/v1/heartbeat":
                body = read_json(self)
                if not check_client_key(self):
                    json_response(self, 403, {"error": "forbidden"})
                    return
                try:
                    result = heartbeat(body, client_ip(self))
                except ValueError:
                    json_response(self, 400, {"error": "bad install_id"})
                    return
                json_response(self, 200, result)
            elif path.startswith("/api/v1/profile/"):
                if not check_client_key(self):
                    json_response(self, 403, {"error": "forbidden"})
                    return
                uid = path.rsplit("/", 1)[-1]
                if not uid.isdigit():
                    json_response(self, 400, {"error": "user_id"})
                    return
                body = read_json(self)
                fields = {}
                for key in ("title", "username", "fake_phone", "avatar_url", "copied_json"):
                    if key in body and isinstance(body[key], str):
                        fields[key] = body[key][:2000]
                if "copied_from" in body:
                    try:
                        fields["copied_from"] = int(body["copied_from"])
                    except Exception:
                        pass
                upsert_profile(int(uid), fields)
                record_audit("client", "profile.update", f"user={uid} fields={','.join(fields)}")
                json_response(self, 200, get_profile(int(uid)))
            elif path.startswith("/admin"):
                self.handle_admin_post(path, parsed)
            else:
                json_response(self, 404, {"error": "not found"})
        except Exception:
            log("POST error: " + traceback.format_exc())
            json_response(self, 500, {"error": "internal"})

    def handle_admin_get(self, path: str, parsed) -> None:
        session = require_admin(self)
        if not session:
            return
        if path == "/admin/login":
            redirect(self, "/admin")
            return
        if path == "/admin":
            self.serve_bytes(admin_dashboard(session).encode(), "text/html; charset=utf-8")
        elif path == "/admin/updates":
            self.serve_bytes(admin_updates(session).encode(), "text/html; charset=utf-8")
        elif path == "/admin/users":
            q = urllib.parse.parse_qs(parsed.query).get("q", [""])[0]
            self.serve_bytes(admin_users(session, q).encode(), "text/html; charset=utf-8")
        elif path == "/admin/audit":
            self.serve_bytes(admin_audit(session).encode(), "text/html; charset=utf-8")
        else:
            redirect(self, "/admin")

    def admin_login_page(self, error: str = "", csrf: str = "") -> bytes:
        csrf = csrf or secrets.token_urlsafe(24)
        page = LOGIN_PAGE.replace("{csrf}", esc(csrf))
        page = page.replace("{error}", f'<div class="err">{esc(error)}</div>' if error else "")
        return page.encode()

    def handle_admin_post(self, path: str, parsed) -> None:
        ip = client_ip(self)
        if path == "/admin/login":
            form = read_form(self)
            csrf = form_value(form, "csrf")
            username = form_value(form, "username", 80)
            password = form_value(form, "password", 200)
            # CSRF token is signed together with the session; login page uses a short-lived token.
            valid_csrf = False
            try:
                data = json.loads(b64d(csrf))
                valid_csrf = data.get("p") == "login" and int(data.get("e", 0)) > now()
            except Exception:
                pass
            if not valid_csrf:
                self.serve_bytes(self.admin_login_page("Сессия входа истекла. Обновите страницу."), "text/html; charset=utf-8")
                return
            if not login_allowed(ip):
                self.serve_bytes(self.admin_login_page("Слишком много попыток. Повторите через 15 минут."), "text/html; charset=utf-8", cache="no-store")
                return
            expected = admin_hash(password, CONFIG["admin_salt"])
            if username == CONFIG["admin_user"] and hmac.compare_digest(expected, CONFIG["admin_hash"]):
                cookie_value = sign_session(username, secrets.token_urlsafe(24), now() + SESSION_TTL)
                self.send_response(303)
                self.send_header("Location", "/admin")
                cookie(self, "astra_session", cookie_value, SESSION_TTL)
                self.security_headers()
                self.send_header("Content-Length", "0")
                self.end_headers()
                record_audit("admin", "login", f"ip={ip}")
                return
            record_failure(ip)
            self.serve_bytes(self.admin_login_page("Неверный логин или пароль."), "text/html; charset=utf-8")
            return
        if path == "/admin/logout":
            form = read_form(self)
            self.send_response(303)
            self.send_header("Location", "/admin/login")
            cookie(self, "astra_session", "", 0)
            self.send_header("Content-Length", "0")
            self.end_headers()
            return
        session = require_admin(self)
        if not session:
            return
        if path == "/admin/updates":
            form = read_form(self)
            if form_value(form, "csrf") != session.get("c"):
                self.serve_bytes(b"CSRF error", "text/plain; charset=utf-8", cache="no-store")
                return
            version = form_value(form, "version", 40).strip()
            title = form_value(form, "title", 160).strip()
            description = form_value(form, "description", 12000).strip()
            if not version or not title:
                self.serve_bytes(b"Version and title required", "text/plain; charset=utf-8", cache="no-store")
                return
            apk_item = form_file(form, "apk")
            if apk_item is None:
                self.serve_bytes(b"APK required", "text/plain; charset=utf-8", cache="no-store")
                return
            apk_name, apk_size, apk_sha = save_upload(apk_item, ".apk", MAX_APK, "astragram-" + re.sub(r"[^0-9A-Za-z._-]", "_", version))
            image_name = ""
            image_item = form_file(form, "image")
            if image_item is not None:
                ext = Path(image_item.filename).suffix.lower()
                if ext not in (".jpg", ".jpeg", ".png", ".webp"):
                    ext = ".jpg"
                image_name, _, _ = save_upload(image_item, ext, MAX_IMAGE, "update-" + version)
            with connect() as db:
                db.execute(
                    "INSERT INTO updates(version,title,description,image_path,apk_path,apk_size,apk_sha256,published,created_at) VALUES(?,?,?,?,?,?,?,1,?)",
                    (version, title, description, image_name, apk_name, apk_size, apk_sha, now()),
                )
            record_audit("admin", "update.publish", f"{version} {apk_name}")
            redirect(self, "/admin/updates")
            return
        if path == "/admin/users":
            form = read_form(self)
            if form_value(form, "csrf") != session.get("c"):
                self.serve_bytes(b"CSRF error", "text/plain; charset=utf-8", cache="no-store")
                return
            uid = form_value(form, "user_id", 30)
            if not uid.isdigit():
                self.serve_bytes(b"bad user", "text/plain; charset=utf-8", cache="no-store")
                return
            verified = 1 if form_value(form, "verified") else 0
            badge = form_value(form, "badge_type", 20)
            if badge not in ("astra", "telegram", "none"):
                badge = "none"
            upsert_profile(int(uid), {"verified": verified, "badge_type": badge})
            record_audit("admin", "verification.update", f"user={uid} verified={verified} badge={badge}")
            redirect(self, "/admin/users")
            return
        redirect(self, "/admin")

    def do_GET_login(self):
        pass

    def send_login(self, error: str = ""):
        csrf = b64e(json.dumps({"p": "login", "e": now() + 600}).encode())
        self.serve_bytes(self.admin_login_page(error, csrf), "text/html; charset=utf-8")


# Override login GET: the generic /admin route would require auth, so handle it first.
_original_do_get = Handler.do_GET


def do_get_with_login(self):
    path = urllib.parse.urlparse(self.path).path
    if path == "/admin/login":
        if read_session_from_headers(self):
            redirect(self, "/admin")
        else:
            self.send_login()
        return
    _original_do_get(self)


Handler.do_GET = do_get_with_login


def read_session_from_headers(handler) -> dict | None:
    raw = handler.headers.get("Cookie", "")
    try:
        jar = SimpleCookie(raw)
        token = jar["astra_session"].value
        return read_session(token)
    except Exception:
        return None


def main() -> None:
    init_db()
    server = ThreadingHTTPServer((HOST, PORT), Handler)
    server.daemon_threads = True
    log(f"astraGram backend listening on {HOST}:{PORT}, public={PUBLIC_BASE}")
    server.serve_forever()


if __name__ == "__main__":
    main()
