import concurrent.futures
import json
import os
import re
import requests
import subprocess
import time
import urllib.parse
import urllib.request
import yt_dlp
from flask import Flask, request, jsonify, Response
from flask_cors import CORS

try:
    import pymysql
except ImportError:
    pymysql = None

def _load_local_env():
    env_path = os.path.join(os.path.dirname(os.path.abspath(__file__)), ".env")
    if not os.path.isfile(env_path):
        return
    try:
        with open(env_path, "r", encoding="utf-8") as f:
            for line in f:
                line = line.strip()
                if not line or line.startswith("#") or "=" not in line:
                    continue
                key, val = line.split("=", 1)
                key = key.strip()
                val = val.strip().strip('"').strip("'")
                if key and key not in os.environ:
                    os.environ[key] = val
    except Exception:
        pass

_load_local_env()

app = Flask(__name__)
CORS(app)

DB_HOST = os.environ.get("DB_HOST", "127.0.0.1")
DB_PORT = int(os.environ.get("DB_PORT", 3306))
DB_NAME = os.environ.get("DB_NAME", "veloura_db")
DB_USER = os.environ.get("DB_USER", "")
DB_PASSWORD = os.environ.get("DB_PASSWORD", "")
_DB_INITIALIZED = False

_CACHE_TABLE_MAP = {
    "search_cache": ("query_key", "results_json"),
    "lyrics_cache": ("cache_key", "lyrics_json"),
}

def get_db_connection():
    if pymysql is None or os.environ.get("VERCEL") or not DB_USER or not DB_PASSWORD:
        return None
    try:
        return pymysql.connect(
            host=DB_HOST,
            port=DB_PORT,
            user=DB_USER,
            password=DB_PASSWORD,
            database=DB_NAME,
            charset="utf8mb4",
            connect_timeout=3,
            read_timeout=5,
            write_timeout=5,
            autocommit=True
        )
    except Exception as e:
        print(f"[DB_NOTICE] Connection unavailable: {e}")
        return None

def init_db():
    global _DB_INITIALIZED
    if _DB_INITIALIZED:
        return True
    conn = get_db_connection()
    if conn is None:
        return False
    try:
        with conn.cursor() as cur:
            cur.execute("""
                CREATE TABLE IF NOT EXISTS search_cache (
                    query_key VARCHAR(255) PRIMARY KEY,
                    results_json MEDIUMTEXT NOT NULL,
                    updated_at DOUBLE NOT NULL
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
            """)
            cur.execute("""
                CREATE TABLE IF NOT EXISTS lyrics_cache (
                    cache_key VARCHAR(255) PRIMARY KEY,
                    lyrics_json MEDIUMTEXT NOT NULL,
                    updated_at DOUBLE NOT NULL
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
            """)
            cur.execute("""
                CREATE TABLE IF NOT EXISTS stream_logs (
                    track_id VARCHAR(64) PRIMARY KEY,
                    title VARCHAR(255) NOT NULL DEFAULT '',
                    artist VARCHAR(255) NOT NULL DEFAULT '',
                    play_count INT NOT NULL DEFAULT 1,
                    last_played DOUBLE NOT NULL
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
            """)
        _DB_INITIALIZED = True
        return True
    except Exception as e:
        print(f"[DB_NOTICE] Init failed: {e}")
        return False
    finally:
        try:
            conn.close()
        except Exception:
            pass

def db_get_cache(table, key, ttl_seconds):
    if table not in _CACHE_TABLE_MAP or not init_db():
        return None
    key_col, val_col = _CACHE_TABLE_MAP[table]
    conn = get_db_connection()
    if conn is None:
        return None
    try:
        with conn.cursor() as cur:
            cur.execute(
                f"SELECT {val_col}, updated_at FROM {table} WHERE {key_col} = %s",
                (key[:255],)
            )
            row = cur.fetchone()
            if row and (time.time() - float(row[1]) < ttl_seconds):
                return json.loads(row[0])
    except Exception as e:
        print(f"[DB_NOTICE] Cache read error ({table}): {e}")
    finally:
        try:
            conn.close()
        except Exception:
            pass
    return None

def db_set_cache(table, key, data):
    if table not in _CACHE_TABLE_MAP or not init_db():
        return
    key_col, val_col = _CACHE_TABLE_MAP[table]
    conn = get_db_connection()
    if conn is None:
        return
    try:
        payload = json.dumps(data, ensure_ascii=False)
        now = time.time()
        with conn.cursor() as cur:
            cur.execute(
                f"INSERT INTO {table} ({key_col}, {val_col}, updated_at) VALUES (%s, %s, %s) "
                f"ON DUPLICATE KEY UPDATE {val_col} = VALUES({val_col}), updated_at = VALUES(updated_at)",
                (key[:255], payload, now)
            )
    except Exception as e:
        print(f"[DB_NOTICE] Cache write error ({table}): {e}")
    finally:
        try:
            conn.close()
        except Exception:
            pass

def db_log_stream(track_id, title="", artist=""):
    if not track_id or not init_db():
        return
    conn = get_db_connection()
    if conn is None:
        return
    try:
        with conn.cursor() as cur:
            cur.execute(
                "INSERT INTO stream_logs (track_id, title, artist, play_count, last_played) "
                "VALUES (%s, %s, %s, 1, %s) "
                "ON DUPLICATE KEY UPDATE "
                "title = IF(VALUES(title) <> '', VALUES(title), title), "
                "artist = IF(VALUES(artist) <> '', VALUES(artist), artist), "
                "play_count = play_count + 1, last_played = VALUES(last_played)",
                (track_id[:64], (title or "")[:255], (artist or "")[:255], time.time())
            )
    except Exception as e:
        print(f"[DB_NOTICE] Stream log error: {e}")
    finally:
        try:
            conn.close()
        except Exception:
            pass

def check_db_status():
    conn = get_db_connection()
    if conn is None:
        return "memory_only"
    try:
        with conn.cursor() as cur:
            cur.execute("SELECT 1")
            cur.fetchone()
        return "connected"
    except Exception:
        return "memory_only"
    finally:
        try:
            conn.close()
        except Exception:
            pass

class VercelRouteMiddleware:
    """Restores the original requested URL path when running under Vercel serverless rewrites."""
    def __init__(self, wsgi_app):
        self.wsgi_app = wsgi_app

    def __call__(self, environ, start_response):
        query_string = environ.get("QUERY_STRING", "")
        if "__route__=" in query_string:
            params = urllib.parse.parse_qs(query_string)
            if "__route__" in params and params["__route__"]:
                route = params["__route__"][0]
                if not route.startswith("/"):
                    route = "/" + route
                environ["PATH_INFO"] = route
                params.pop("__route__", None)
                environ["QUERY_STRING"] = urllib.parse.urlencode(params, doseq=True)
        elif environ.get("HTTP_X_FORWARDED_URI"):
            uri = environ["HTTP_X_FORWARDED_URI"].split("?")[0]
            environ["PATH_INFO"] = uri

        return self.wsgi_app(environ, start_response)

app.wsgi_app = VercelRouteMiddleware(app.wsgi_app)

PORT = int(os.environ.get("PORT", 5000))

# Legacy ID map for backward compatibility with cached client data
LEGACY_ID_MAP = {
    "track_1": "34Na4j8AVgA",
    "track_2": "4NRXx6U8ABQ",
    "track_3": "dX3k_QDnzHE",
    "track_4": "H5v3kku4y6Q",
    "track_5": "5NV6Rdv1a3I",
    "track_6": "TUVcZfQe-Kw",
    "d5gf9dXHeG4": "d5gf9dXbPi0",
    "g46u-5aJ32g": "7Jm2Il2U-c0"
}

# Curated tracks with REAL YouTube video IDs matching the actual songs
CURATED_TRACKS = [
    {
        "id": "kJQP7kiw5Fk",
        "title": "Die With A Smile",
        "artist": "Lady Gaga & Bruno Mars",
        "album": "Die With A Smile",
        "thumbnail": "https://i.ytimg.com/vi/kJQP7kiw5Fk/hqdefault.jpg",
        "duration": 251,
        "streamUrl": "/api/stream/kJQP7kiw5Fk",
        "source": "youtube"
    },
    {
        "id": "eVli-tstM5E",
        "title": "Espresso",
        "artist": "Sabrina Carpenter",
        "album": "Short n' Sweet",
        "thumbnail": "https://i.ytimg.com/vi/eVli-tstM5E/hqdefault.jpg",
        "duration": 175,
        "streamUrl": "/api/stream/eVli-tstM5E",
        "source": "youtube"
    },
    {
        "id": "d5gf9dXbPi0",
        "title": "Birds of a Feather",
        "artist": "Billie Eilish",
        "album": "Hit Me Hard and Soft",
        "thumbnail": "https://i.ytimg.com/vi/d5gf9dXbPi0/hqdefault.jpg",
        "duration": 212,
        "streamUrl": "/api/stream/d5gf9dXbPi0",
        "source": "youtube"
    },
    {
        "id": "34Na4j8AVgA",
        "title": "Starboy",
        "artist": "The Weeknd ft. Daft Punk",
        "album": "Starboy",
        "thumbnail": "https://i.ytimg.com/vi/34Na4j8AVgA/hqdefault.jpg",
        "duration": 230,
        "streamUrl": "/api/stream/34Na4j8AVgA",
        "source": "youtube"
    },
    {
        "id": "4NRXx6U8ABQ",
        "title": "Blinding Lights",
        "artist": "The Weeknd",
        "album": "After Hours",
        "thumbnail": "https://i.ytimg.com/vi/4NRXx6U8ABQ/hqdefault.jpg",
        "duration": 200,
        "streamUrl": "/api/stream/4NRXx6U8ABQ",
        "source": "youtube"
    },
    {
        "id": "dX3k_QDnzHE",
        "title": "Midnight City",
        "artist": "M83",
        "album": "Hurry Up, We're Dreaming",
        "thumbnail": "https://i.ytimg.com/vi/dX3k_QDnzHE/hqdefault.jpg",
        "duration": 243,
        "streamUrl": "/api/stream/dX3k_QDnzHE",
        "source": "youtube"
    },
    {
        "id": "H5v3kku4y6Q",
        "title": "As It Was",
        "artist": "Harry Styles",
        "album": "Harry's House",
        "thumbnail": "https://i.ytimg.com/vi/H5v3kku4y6Q/hqdefault.jpg",
        "duration": 167,
        "streamUrl": "/api/stream/H5v3kku4y6Q",
        "source": "youtube"
    },
    {
        "id": "5NV6Rdv1a3I",
        "title": "Get Lucky",
        "artist": "Daft Punk ft. Pharrell Williams",
        "album": "Random Access Memories",
        "thumbnail": "https://i.ytimg.com/vi/5NV6Rdv1a3I/hqdefault.jpg",
        "duration": 248,
        "streamUrl": "/api/stream/5NV6Rdv1a3I",
        "source": "youtube"
    },
    {
        "id": "TUVcZfQe-Kw",
        "title": "Levitating",
        "artist": "Dua Lipa",
        "album": "Future Nostalgia",
        "thumbnail": "https://i.ytimg.com/vi/TUVcZfQe-Kw/hqdefault.jpg",
        "duration": 203,
        "streamUrl": "/api/stream/TUVcZfQe-Kw",
        "source": "youtube"
    },
    {
        "id": "yKNxeF4KMsY",
        "title": "Yellow",
        "artist": "Coldplay",
        "album": "Parachutes",
        "thumbnail": "https://i.ytimg.com/vi/yKNxeF4KMsY/hqdefault.jpg",
        "duration": 269,
        "streamUrl": "/api/stream/yKNxeF4KMsY",
        "source": "youtube"
    },
    {
        "id": "7Jm2Il2U-c0",
        "title": "Satu Bulan",
        "artist": "Bernadya",
        "album": "Sialnya, Hidup Harus Tetap Berjalan",
        "thumbnail": "https://i.ytimg.com/vi/7Jm2Il2U-c0/hqdefault.jpg",
        "duration": 199,
        "streamUrl": "/api/stream/7Jm2Il2U-c0",
        "source": "youtube"
    },
    {
        "id": "ic8j13piAhQ",
        "title": "Cruel Summer",
        "artist": "Taylor Swift",
        "album": "Lover",
        "thumbnail": "https://i.ytimg.com/vi/ic8j13piAhQ/hqdefault.jpg",
        "duration": 178,
        "streamUrl": "/api/stream/ic8j13piAhQ",
        "source": "youtube"
    }
]

STREAM_CACHE = {}

def parse_duration_seconds(dur_str):
    if not dur_str:
        return 0
    parts = dur_str.replace('.', ':').split(':')
    try:
        if len(parts) == 3:
            return int(parts[0]) * 3600 + int(parts[1]) * 60 + int(parts[2])
        elif len(parts) == 2:
            return int(parts[0]) * 60 + int(parts[1])
        return int(parts[0])
    except Exception:
        return 0

def scrape_youtube_search(query, limit=12):
    """Fast, accurate YouTube search parser without CLI dependencies."""
    url = "https://www.youtube.com/results?search_query=" + urllib.parse.quote(query)
    req = urllib.request.Request(
        url,
        headers={"User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"}
    )
    try:
        with urllib.request.urlopen(req, timeout=8) as resp:
            html = resp.read().decode("utf-8", errors="ignore")
        match = re.search(r'var ytInitialData\s*=\s*({.+?});</script>', html)
        if not match:
            return []
        data = json.loads(match.group(1))
        contents = data.get("contents", {}).get("twoColumnSearchResultsRenderer", {}).get("primaryContents", {}).get("sectionListRenderer", {}).get("contents", [])
        results = []
        for section in contents:
            items = section.get("itemSectionRenderer", {}).get("contents", [])
            for item in items:
                vr = item.get("videoRenderer")
                if vr:
                    vid = vr.get("videoId")
                    if not vid:
                        continue
                    title = vr.get("title", {}).get("runs", [{}])[0].get("text", "Unknown Title")
                    channel = vr.get("ownerText", {}).get("runs", [{}])[0].get("text", "YouTube Artist")
                    dur_text = vr.get("lengthText", {}).get("simpleText", "0:00")
                    thumbnails = vr.get("thumbnail", {}).get("thumbnails", [])
                    thumb = thumbnails[-1].get("url") if thumbnails else f"https://i.ytimg.com/vi/{vid}/hqdefault.jpg"
                    
                    results.append({
                        "id": str(vid),
                        "title": title,
                        "artist": channel,
                        "album": "YouTube Audio",
                        "thumbnail": thumb,
                        "duration": parse_duration_seconds(dur_text),
                        "streamUrl": f"/api/stream/{vid}",
                        "source": "youtube"
                    })
                    if len(results) >= limit:
                        return results
        return results
    except Exception as e:
        print(f"Scrape search error: {e}")
        return []

def ytdlp_search_module(query, limit=12):
    """Fallback search using yt_dlp Python library."""
    try:
        ydl_opts = {
            "quiet": True,
            "extract_flat": True,
            "skip_download": True,
            "no_warnings": True
        }
        with yt_dlp.YoutubeDL(ydl_opts) as ydl:
            res = ydl.extract_info(f"ytsearch{limit}:{query}", download=False)
            entries = res.get("entries", [])
            tracks = []
            for item in entries:
                if not item:
                    continue
                vid = item.get("id") or item.get("url")
                tracks.append({
                    "id": str(vid),
                    "title": item.get("title", "Unknown Title"),
                    "artist": item.get("uploader") or item.get("channel") or "Unknown Artist",
                    "album": "YouTube Audio",
                    "thumbnail": f"https://i.ytimg.com/vi/{vid}/hqdefault.jpg",
                    "duration": int(item.get("duration") or 0),
                    "streamUrl": f"/api/stream/{vid}",
                    "source": "youtube"
                })
            return tracks
    except Exception as e:
        print(f"yt_dlp search error: {e}")
        return []

def search_tracks(query, limit=12):
    """Executes high-speed search with multiple fallbacks."""
    cache_key = f"{query.strip().lower()}::{limit}"
    cached = db_get_cache("search_cache", cache_key, 86400)
    if isinstance(cached, list) and cached:
        return cached

    tracks = scrape_youtube_search(query, limit=limit)
    if not tracks:
        tracks = ytdlp_search_module(query, limit=limit)
    if tracks:
        db_set_cache("search_cache", cache_key, tracks)
    else:
        matched = [
            t for t in CURATED_TRACKS 
            if query.lower() in t["title"].lower() or query.lower() in t["artist"].lower()
        ]
        tracks = matched if matched else CURATED_TRACKS
    return tracks

def extract_stream_url(video_id, force_refresh=False):
    """Extracts direct audio stream URL using yt_dlp Python library with multiple player clients."""
    clean_id = re.sub(r'_sp_\d+', '', video_id)
    clean_id = LEGACY_ID_MAP.get(clean_id, clean_id)
    now = time.time()
    
    # Check cache
    if not force_refresh and clean_id in STREAM_CACHE and (now - STREAM_CACHE[clean_id]["time"] < 7200):
        return STREAM_CACHE[clean_id]["url"], None

    last_err = ""
    is_bot = False
    # Attempt 1: clients returning directly playable URLs without forced Range PO-Token errors
    try:
        ydl_opts_primary = {
            "quiet": True,
            "format": "ba[protocol^=http]/b[protocol^=http]/ba/b",
            "skip_download": True,
            "no_warnings": True,
            "extractor_args": {
                "youtube": {
                    "player_client": ["android", "tv_embedded", "visionos", "android_music", "android_vr"]
                }
            }
        }
        with yt_dlp.YoutubeDL(ydl_opts_primary) as ydl:
            info = ydl.extract_info(f"https://www.youtube.com/watch?v={clean_id}", download=False)
            url = info.get("url")
            if url and url.startswith("http"):
                STREAM_CACHE[clean_id] = {
                    "url": url,
                    "headers": info.get("http_headers") or {},
                    "time": now,
                }
                return url, None
    except Exception as e:
        err_str = str(e)
        if "Sign in to confirm you" in err_str or "not a bot" in err_str:
            is_bot = True
        last_err = f"primary_clients: {err_str}"

    # Attempt 2: android_creator fallback
    try:
        ydl_opts_creator = {
            "quiet": True,
            "format": "ba[protocol^=http]/b[protocol^=http]/ba/b",
            "skip_download": True,
            "no_warnings": True,
            "extractor_args": {"youtube": {"player_client": ["android_creator"]}}
        }
        with yt_dlp.YoutubeDL(ydl_opts_creator) as ydl:
            info = ydl.extract_info(f"https://www.youtube.com/watch?v={clean_id}", download=False)
            url = info.get("url")
            if url and url.startswith("http"):
                STREAM_CACHE[clean_id] = {
                    "url": url,
                    "headers": info.get("http_headers") or {},
                    "time": now,
                }
                return url, None
    except Exception as ex:
        err_str2 = str(ex)
        if "Sign in to confirm you" in err_str2 or "not a bot" in err_str2:
            is_bot = True
        last_err += f" | android_creator: {err_str2}"

    if is_bot:
        print(f"[EXTRACTOR_WARNING] YouTube anti-bot verification encountered for track {clean_id}")
    else:
        print(f"[EXTRACTOR_NOTICE] Audio stream extraction unavailable for track {clean_id}: {last_err[:120]}")

    return None, last_err

@app.route("/", methods=["GET"])
@app.route("/api", methods=["GET"])
@app.route("/api/", methods=["GET"])
@app.route("/api/index", methods=["GET"])
@app.route("/api/index.py", methods=["GET"])
def root():
    return jsonify({
        "status": "online",
        "service": "Veloura Audio Backend",
        "version": "1.0.0",
        "message": "Welcome to Veloura Backend API",
        "endpoints": {
            "health": "/api/health",
            "recommendations": "/api/recommendations",
            "search": "/api/search?q={query}",
            "stream": "/api/stream/{track_id}",
            "lyrics": "/api/lyrics?title={title}&artist={artist}"
        }
    })

@app.route("/api/health", methods=["GET"])
@app.route("/health", methods=["GET"])
def health():
    try:
        ytdlp_ver = getattr(yt_dlp, "__version__", getattr(yt_dlp.version, "__version__", "unknown"))
    except Exception:
        ytdlp_ver = "unknown"

    return jsonify({
        "status": "online",
        "service": "Veloura Audio Backend",
        "version": "1.0.0",
        "yt_dlp_version": ytdlp_ver,
        "database": check_db_status(),
        "environment": "vercel" if os.environ.get("VERCEL") else "standalone"
    })

@app.errorhandler(404)
def handle_not_found(e):
    path = request.path or ""
    norm = path.strip("/")
    if norm in ["", "api", "api/index", "api/index.py"]:
        return root()
    if "health" in norm:
        return health()
    if "recommendations" in norm:
        return recommendations()
    if "search" in norm:
        return search()
    if norm.startswith("api/stream/audio/") or norm.startswith("stream/audio/"):
        sub_id = norm.split("audio/")[-1]
        return proxy_audio_stream(sub_id)
    if norm.startswith("api/stream/") or norm.startswith("stream/"):
        sub_id = norm.split("stream/")[-1]
        return get_stream(sub_id)
    if norm.startswith("api/track/") or norm.startswith("track/"):
        sub_id = norm.split("track/")[-1]
        return get_track(sub_id)
    if "lyrics" in norm:
        return get_lyrics()
    return jsonify({
        "status": "error",
        "code": 404,
        "message": f"Endpoint not found: {request.path}",
        "method": request.method,
        "available_endpoints": [
            "/api/health",
            "/api/search?q={query}",
            "/api/recommendations",
            "/api/stream/{track_id}",
            "/api/stream/audio/{track_id}"
        ]
    }), 404

@app.route("/api/search", methods=["GET"])
@app.route("/search", methods=["GET"])
def search():
    query = request.args.get("q", "").strip()
    category = request.args.get("category", "songs").lower()
    
    if not query:
        return jsonify({"tracks": [], "artists": [], "albums": []})
        
    try:
        search_q = query
        if category == "albums" and "album" not in query.lower():
            search_q = f"{query} full album"
        elif category == "playlists" and "playlist" not in query.lower() and "mix" not in query.lower():
            search_q = f"{query} mix playlist"

        raw_tracks = search_tracks(search_q, limit=18)
        if category == "songs":
            song_candidates = [
                t for t in raw_tracks
                if (t.get("duration") or 0) == 0 or (1 <= t.get("duration", 0) <= 720)
            ]
            tracks = song_candidates if len(song_candidates) >= 3 else raw_tracks
        else:
            tracks = raw_tracks

        tracks = tracks[:12]
        artists = list({t["artist"] for t in tracks if t.get("artist")})
        albums = list({t["album"] for t in tracks if t.get("album")})
        
        return jsonify({
            "tracks": tracks,
            "artists": artists,
            "albums": albums
        })
    except Exception as e:
        print(f"Search error: {e}")
        return jsonify({"tracks": CURATED_TRACKS, "artists": [], "albums": []})

@app.route("/api/track/<path:track_id>", methods=["GET"])
@app.route("/track/<path:track_id>", methods=["GET"])
def get_track(track_id):
    clean_id = LEGACY_ID_MAP.get(track_id, track_id)
    # Check curated first
    for t in CURATED_TRACKS:
        if t["id"] == clean_id or t["id"] == track_id:
            return jsonify(t)
            
    try:
        ydl_opts = {
            "quiet": True,
            "extract_flat": True,
            "skip_download": True,
            "no_warnings": True
        }
        with yt_dlp.YoutubeDL(ydl_opts) as ydl:
            info = ydl.extract_info(f"https://www.youtube.com/watch?v={clean_id}", download=False)
            if info:
                return jsonify({
                    "id": str(clean_id),
                    "title": info.get("title", f"Track {clean_id}"),
                    "artist": info.get("uploader") or info.get("channel") or "Unknown Artist",
                    "album": "YouTube Audio",
                    "thumbnail": info.get("thumbnail") or f"https://i.ytimg.com/vi/{clean_id}/hqdefault.jpg",
                    "duration": int(info.get("duration") or 0),
                    "streamUrl": f"/api/stream/{clean_id}",
                    "source": "youtube"
                })
    except Exception:
        pass

    return jsonify({
        "id": track_id,
        "title": f"Track {track_id}",
        "artist": "Veloura Artist",
        "album": "Veloura Session",
        "thumbnail": f"https://i.ytimg.com/vi/{clean_id}/hqdefault.jpg",
        "duration": 210,
        "streamUrl": f"/api/stream/{clean_id}",
        "source": "youtube"
    })

def _get_external_base_url():
    host = request.host_url.rstrip("/")
    fwd_proto = request.headers.get("X-Forwarded-Proto", "")
    cf_visitor = request.headers.get("CF-Visitor", "")
    if ("https" in fwd_proto.lower() or "https" in cf_visitor.lower()) and host.startswith("http://"):
        host = "https://" + host[len("http://"):]
    return host

@app.route("/api/stream/<path:track_id>", methods=["GET"])
@app.route("/stream/<path:track_id>", methods=["GET"])
def get_stream(track_id):
    clean_id = track_id
    if clean_id.startswith("api/stream/"):
        clean_id = clean_id.replace("api/stream/", "")
    elif clean_id.startswith("stream/"):
        clean_id = clean_id.replace("stream/", "")
        
    title = request.args.get("title", "").strip()
    artist = request.args.get("artist", "").strip()
    
    # If legacy Spotify imported track with dummy id, search real YouTube video
    is_sp_legacy = "_sp_" in clean_id or clean_id.startswith("track_")
    if is_sp_legacy and (title or artist):
        q = f"{artist} - {title}".strip() if artist else title
        found = search_tracks(q, limit=1)
        if found:
            clean_id = found[0]["id"]
    else:
        clean_id = re.sub(r'_sp_\d+', '', clean_id)
        clean_id = LEGACY_ID_MAP.get(clean_id, clean_id)
        
    stream_url, err = extract_stream_url(clean_id)
    if stream_url:
        db_log_stream(clean_id, title, artist)
        host = _get_external_base_url()
        proxy_url = f"{host}/api/stream/audio/{clean_id}"
        return jsonify({
            "status": "success",
            "id": track_id,
            "youtubeId": clean_id,
            "streamUrl": proxy_url,
            "directUrl": stream_url,
            "format": "m4a",
            "source": "youtube"
        })
        
    # If direct extraction failed but song title/artist is available, search YouTube as fallback
    if title or artist:
        q = f"{artist} - {title}".strip() if artist else title
        found = search_tracks(q, limit=1)
        if found and found[0]["id"] != clean_id:
            fallback_id = found[0]["id"]
            fallback_url, _ = extract_stream_url(fallback_id)
            if fallback_url:
                db_log_stream(fallback_id, title, artist)
                host = _get_external_base_url()
                proxy_url = f"{host}/api/stream/audio/{fallback_id}"
                return jsonify({
                    "status": "success",
                    "id": track_id,
                    "youtubeId": fallback_id,
                    "streamUrl": proxy_url,
                    "directUrl": fallback_url,
                    "format": "m4a",
                    "source": "youtube"
                })
        
    # Categorize error specifically for client and diagnostics
    is_bot_error = ("Sign in to confirm you" in (err or "") or "not a bot" in (err or ""))
    if is_bot_error:
        return jsonify({
            "status": "error",
            "code": "YOUTUBE_BOT_VERIFICATION",
            "error": "YouTube bot verification required",
            "message": "YouTube blocked this cloud server IP (Sign in to confirm you're not a bot). Silakan gunakan backend lokal atau hosting VPS.",
            "id": track_id,
            "detail": "YouTube has flagged the hosting provider datacenter IP range."
        }), 403

    return jsonify({
        "status": "error",
        "code": "TRACK_NOT_FOUND",
        "error": "Audio stream not found",
        "message": f"Audio stream tidak ditemukan untuk track {track_id}",
        "id": track_id,
        "detail": err or "No stream available"
    }), 404

@app.route("/api/stream/audio/<path:track_id>", methods=["GET", "HEAD"])
@app.route("/stream/audio/<path:track_id>", methods=["GET", "HEAD"])
def proxy_audio_stream(track_id):
    clean_id = track_id
    if clean_id.startswith("api/stream/"):
        clean_id = clean_id.replace("api/stream/", "")
    elif clean_id.startswith("stream/"):
        clean_id = clean_id.replace("stream/", "")
    clean_id = re.sub(r'_sp_\d+', '', clean_id)
    clean_id = LEGACY_ID_MAP.get(clean_id, clean_id)

    stream_url, err = extract_stream_url(clean_id)
    if not stream_url:
        return jsonify({"error": "Audio stream not found", "id": track_id, "detail": err}), 404

    range_header = request.headers.get("Range")
    default_ua = (
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) "
        "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/147.0.0.0 Safari/537.36"
    )

    try:
        upstream_resp = None
        for attempt in range(2):
            cached_headers = STREAM_CACHE.get(clean_id, {}).get("headers") or {}
            req_headers = {
                "User-Agent": cached_headers.get("User-Agent", default_ua)
            }
            if range_header:
                req_headers["Range"] = range_header

            upstream_resp = requests.request(
                method=request.method,
                url=stream_url,
                headers=req_headers,
                stream=True,
                timeout=(10, 20),
                allow_redirects=True,
            )

            if upstream_resp.status_code in (403, 410) and attempt == 0:
                upstream_resp.close()
                STREAM_CACHE.pop(clean_id, None)
                stream_url, err = extract_stream_url(clean_id, force_refresh=True)
                if not stream_url:
                    return jsonify({"error": "Audio stream expired", "id": track_id, "detail": err}), 502
                continue
            break

        if upstream_resp is None or upstream_resp.status_code >= 400:
            code = upstream_resp.status_code if upstream_resp is not None else 502
            if upstream_resp is not None:
                upstream_resp.close()
            return jsonify({"error": "Proxy audio stream failed", "detail": f"Upstream HTTP {code}"}), 502

        status_code = upstream_resp.status_code
        content_type = upstream_resp.headers.get("Content-Type", "audio/mp4")
        content_length = upstream_resp.headers.get("Content-Length")
        content_range = upstream_resp.headers.get("Content-Range")

        if request.method == "HEAD":
            upstream_resp.close()
            resp = Response(b"", status=status_code, content_type=content_type)
        else:
            def generate():
                try:
                    for chunk in upstream_resp.iter_content(chunk_size=64 * 1024):
                        if chunk:
                            yield chunk
                except Exception:
                    pass
                finally:
                    try:
                        upstream_resp.close()
                    except Exception:
                        pass

            resp = Response(generate(), status=status_code, content_type=content_type)

        resp.headers["Accept-Ranges"] = "bytes"
        if content_length:
            resp.headers["Content-Length"] = content_length
        if content_range:
            resp.headers["Content-Range"] = content_range
        return resp
    except Exception as e:
        return jsonify({"error": "Proxy audio stream failed", "detail": str(e)}), 502

LYRICS_CACHE = {}

@app.route("/api/lyrics", methods=["GET"])
@app.route("/lyrics", methods=["GET"])
def get_lyrics():
    title = request.args.get("title", "").strip()
    artist = request.args.get("artist", "").strip()

    if not title:
        return jsonify({"error": "Title parameter is required"}), 400

    clean_title = re.sub(r'[\(\[\{].*?[\)\]\}]', '', title).strip()
    clean_artist = re.sub(r'[\(\[\{].*?[\)\]\}]', '', artist).strip()
    # Remove "feat.", "ft.", etc. from title if present
    clean_title = re.sub(r'\b(feat|ft)\.?\s+.*$', '', clean_title, flags=re.IGNORECASE).strip()

    cache_key = f"{clean_title.lower()}__{clean_artist.lower()}"
    if cache_key in LYRICS_CACHE:
        return jsonify(LYRICS_CACHE[cache_key])

    db_cached_lyrics = db_get_cache("lyrics_cache", cache_key, 30 * 86400)
    if isinstance(db_cached_lyrics, dict):
        LYRICS_CACHE[cache_key] = db_cached_lyrics
        return jsonify(db_cached_lyrics)

    # 1. Try exact get from LRCLIB
    try:
        params = {"track_name": clean_title}
        if clean_artist:
            params["artist_name"] = clean_artist
        query_str = urllib.parse.urlencode(params)
        req = urllib.request.Request(
            f"https://lrclib.net/api/get?{query_str}",
            headers={"User-Agent": "Veloura/1.0 (Android Music Player)"}
        )
        with urllib.request.urlopen(req, timeout=6) as resp:
            data = json.loads(resp.read().decode("utf-8"))
            result = {
                "id": str(data.get("id", "")),
                "trackName": data.get("trackName") or title,
                "artistName": data.get("artistName") or artist,
                "albumName": data.get("albumName") or "",
                "duration": data.get("duration") or 0,
                "plainLyrics": data.get("plainLyrics"),
                "syncedLyrics": data.get("syncedLyrics")
            }
            LYRICS_CACHE[cache_key] = result
            db_set_cache("lyrics_cache", cache_key, result)
            return jsonify(result)
    except Exception:
        pass

    # 2. Fallback to LRCLIB search query
    try:
        search_query = f"{clean_artist} {clean_title}".strip() if clean_artist else clean_title
        req = urllib.request.Request(
            f"https://lrclib.net/api/search?q={urllib.parse.quote(search_query)}",
            headers={"User-Agent": "Veloura/1.0 (Android Music Player)"}
        )
        with urllib.request.urlopen(req, timeout=6) as resp:
            search_data = json.loads(resp.read().decode("utf-8"))
            if isinstance(search_data, list) and len(search_data) > 0:
                first = search_data[0]
                result = {
                    "id": str(first.get("id", "")),
                    "trackName": first.get("trackName") or title,
                    "artistName": first.get("artistName") or artist,
                    "albumName": first.get("albumName") or "",
                    "duration": first.get("duration") or 0,
                    "plainLyrics": first.get("plainLyrics"),
                    "syncedLyrics": first.get("syncedLyrics")
                }
                LYRICS_CACHE[cache_key] = result
                db_set_cache("lyrics_cache", cache_key, result)
                return jsonify(result)
    except Exception:
        pass

    return jsonify({
        "error": "Lyrics not found",
        "trackName": title,
        "artistName": artist,
        "plainLyrics": None,
        "syncedLyrics": None
    }), 404

@app.route("/api/recommendations", methods=["GET"])
@app.route("/recommendations", methods=["GET"])
def recommendations():
    return jsonify({
        "popular": CURATED_TRACKS,
        "madeForYou": CURATED_TRACKS[::-1],
        "recentlyPlayed": [CURATED_TRACKS[1], CURATED_TRACKS[0], CURATED_TRACKS[2]],
        "trending": CURATED_TRACKS
    })

def scrape_spotify_playlist(playlist_url_or_id):
    """Extracts playlist/album/track metadata and track list from Spotify embed."""
    raw = (playlist_url_or_id or "").strip()
    if not raw:
        return None

    # Expand short spotify.link / spotify.app.link URLs if needed
    if "spotify.link" in raw.lower() or "spotify.app.link" in raw.lower():
        try:
            target = raw if raw.lower().startswith("http") else f"https://{raw}"
            resp = requests.get(
                target,
                headers={"User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/135.0.0.0 Safari/537.36"},
                allow_redirects=True,
                timeout=10,
            )
            raw = resp.url or raw
        except Exception:
            pass

    entity_type = "playlist"
    entity_id = raw
    m = re.search(r"spotify:(playlist|album|track):([a-zA-Z0-9]+)", raw, re.IGNORECASE)
    if not m:
        m = re.search(r"open\.spotify\.com/(?:intl-[a-zA-Z-]+/)?(playlist|album|track)/([a-zA-Z0-9]+)", raw, re.IGNORECASE)
    if m:
        entity_type = m.group(1).lower()
        entity_id = m.group(2)

    embed_url = f"https://open.spotify.com/embed/{entity_type}/{entity_id}"
    try:
        resp = requests.get(
            embed_url,
            headers={"User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/135.0.0.0 Safari/537.36"},
            timeout=15,
        )
        if resp.status_code != 200:
            return None
        html = resp.text

        next_data_match = re.search(r'<script id="__NEXT_DATA__"[^>]*>(.*?)</script>', html, re.S)
        if not next_data_match:
            return None

        data = json.loads(next_data_match.group(1))
        entity = data.get("props", {}).get("pageProps", {}).get("state", {}).get("data", {}).get("entity", {})
        if not isinstance(entity, dict) or not entity:
            return None

        title = (entity.get("name") or entity.get("title") or "Imported Spotify Playlist").replace("\u00a0", " ").strip()
        subtitle = (entity.get("subtitle") or "").replace("\u00a0", " ").strip()
        description = (entity.get("description") or "").strip()
        if not description:
            description = f"By {subtitle} • Imported from Spotify" if subtitle else "Imported from Spotify"

        cover_sources = (entity.get("coverArt") or {}).get("sources") or []
        visual_images = (entity.get("visualIdentity") or {}).get("image") or []
        legacy_images = entity.get("images") or []
        artwork = ""
        for candidates in (cover_sources, visual_images, legacy_images):
            if candidates and isinstance(candidates[0], dict) and candidates[0].get("url"):
                artwork = candidates[0]["url"]
                break

        raw_track_list = entity.get("trackList") or []
        tracks = []
        for item in raw_track_list:
            if not isinstance(item, dict):
                continue
            t_name = (item.get("title") or "").replace("\u00a0", " ").strip()
            t_artist = (item.get("subtitle") or "").replace("\u00a0", " ").strip()
            t_duration = int(item.get("duration", 0) / 1000) if item.get("duration") else 180
            if t_name:
                tracks.append({
                    "title": t_name,
                    "artist": t_artist,
                    "album": title,
                    "duration": t_duration
                })

        if not tracks and entity_type == "track" and title:
            t_duration = int(entity.get("duration", 0) / 1000) if entity.get("duration") else 180
            tracks.append({
                "title": title,
                "artist": subtitle,
                "album": title,
                "duration": t_duration
            })

        # Paginate remaining items beyond Embed's 100-track cap using the embed session accessToken
        session_token = (
            data.get("props", {})
            .get("pageProps", {})
            .get("state", {})
            .get("settings", {})
            .get("session", {})
            .get("accessToken")
        )
        if entity_type == "playlist" and session_token and len(tracks) >= 50:
            offset = len(tracks)
            total_count = float("inf")
            page_guard = 0
            while offset < total_count and page_guard < 100:
                page_guard += 1
                pf_payload = {
                    "variables": {
                        "uri": f"spotify:playlist:{entity_id}",
                        "offset": offset,
                        "limit": 100,
                        "enableWatchFeedEntrypoint": False,
                    },
                    "operationName": "fetchPlaylistContents",
                    "extensions": {
                        "persistedQuery": {
                            "version": 1,
                            "sha256Hash": "9c53fb83f35c6a177be88bf1b67cb080b853e86b576ed174216faa8f9164fc8f",
                        }
                    },
                }
                pf_resp = requests.post(
                    "https://api-partner.spotify.com/pathfinder/v2/query",
                    json=pf_payload,
                    headers={
                        "Authorization": f"Bearer {session_token}",
                        "Content-Type": "application/json",
                        "User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/135.0.0.0 Safari/537.36",
                    },
                    timeout=15,
                )
                if pf_resp.status_code != 200:
                    break
                content = pf_resp.json().get("data", {}).get("playlistV2", {}).get("content") or {}
                reported_total = content.get("totalCount")
                if isinstance(reported_total, int) and reported_total > 0:
                    total_count = reported_total
                batch = content.get("items") or []
                if not batch:
                    break
                for pf_item in batch:
                    td = ((pf_item.get("itemV2") or {}).get("data") or {}) if isinstance(pf_item, dict) else {}
                    t_name = (td.get("name") or "").replace("\u00a0", " ").strip()
                    if not t_name:
                        continue
                    artist_items = ((td.get("artists") or {}).get("items") or [])
                    artists = [
                        (a.get("profile") or {}).get("name", "").replace("\u00a0", " ").strip()
                        for a in artist_items
                        if isinstance(a, dict)
                    ]
                    t_artist = ", ".join(a for a in artists if a)
                    ms = ((td.get("trackDuration") or {}).get("totalMilliseconds")) or ((td.get("duration") or {}).get("totalMilliseconds")) or 0
                    t_duration = int(ms / 1000) if ms else 180
                    tracks.append({
                        "title": t_name,
                        "artist": t_artist,
                        "album": title,
                        "duration": t_duration,
                    })
                offset += len(batch)
                if len(batch) < 100 and not isinstance(reported_total, int):
                    break

        if tracks:
            return {
                "id": entity_id,
                "title": title,
                "description": description,
                "artwork": artwork or "https://images.unsplash.com/photo-1514525253161-7a46d19cd819?w=600&auto=format&fit=crop&q=80",
                "tracks": tracks
            }
    except Exception as e:
        print(f"Spotify embed scrape notice: {e}")

    return None

@app.route("/api/spotify/import", methods=["POST"])
@app.route("/spotify/import", methods=["POST"])
def spotify_import():
    body = request.get_json(force=True, silent=True) or {}
    url = body.get("url", "").strip()
    
    if not url:
        return jsonify({"error": "Spotify URL is required"}), 400

    playlist_data = scrape_spotify_playlist(url)
    if not playlist_data:
        return jsonify({
            "error": "Could not extract Spotify playlist metadata. Ensure the link is valid and public."
        }), 422
    raw_tracks = playlist_data.get("tracks", [])
    
    def match_track(item):
        t_title = item.get("title", "").strip()
        t_artist = item.get("artist", "").strip()
        if not t_title:
            return None

        # Check exact curated match first
        for c in CURATED_TRACKS:
            if t_title.lower() == c["title"].lower() and (not t_artist or t_artist.lower() in c["artist"].lower()):
                return {
                    "id": c["id"],
                    "title": t_title,
                    "artist": t_artist or c["artist"],
                    "album": playlist_data["title"],
                    "thumbnail": c["thumbnail"],
                    "duration": c["duration"],
                    "streamUrl": c["streamUrl"],
                    "source": "youtube",
                    "status": "matched"
                }

        # Search real song on YouTube
        query = f"{t_artist} - {t_title}" if t_artist else t_title
        results = search_tracks(query, limit=1)
        if not results and t_artist:
            results = search_tracks(t_title, limit=1)

        if results:
            best = results[0]
            return {
                "id": best["id"],
                "title": t_title,
                "artist": t_artist or best.get("artist", "YouTube"),
                "album": playlist_data["title"],
                "thumbnail": best.get("thumbnail") or f"https://i.ytimg.com/vi/{best['id']}/hqdefault.jpg",
                "duration": best.get("duration") or item.get("duration", 180),
                "streamUrl": f"/api/stream/{best['id']}",
                "source": "youtube",
                "status": "matched"
            }
        else:
            return {
                "id": f"unmatched_{abs(hash(t_title)) % 10000000}",
                "title": t_title,
                "artist": t_artist,
                "album": playlist_data["title"],
                "thumbnail": "https://images.unsplash.com/photo-1511671782779-c97d3d27a1d4?w=600&auto=format&fit=crop&q=80",
                "duration": item.get("duration", 180),
                "streamUrl": "",
                "source": "spotify_imported",
                "status": "unavailable"
            }

    matched_tracks = []
    matched_count = 0
    unavailable_count = 0

    # Match concurrently up to 12 workers for speed
    with concurrent.futures.ThreadPoolExecutor(max_workers=12) as executor:
        results = list(executor.map(match_track, raw_tracks))

    for res in results:
        if res:
            if res.get("status") == "matched":
                matched_count += 1
            else:
                unavailable_count += 1
            matched_tracks.append(res)

    return jsonify({
        "playlist": {
            "id": playlist_data["id"],
            "title": playlist_data["title"],
            "description": playlist_data["description"],
            "artwork": playlist_data["artwork"],
            "trackCount": len(matched_tracks),
            "source": "spotify"
        },
        "tracks": matched_tracks,
        "matchedCount": matched_count,
        "unavailableCount": unavailable_count,
        "totalCount": len(raw_tracks)
    })

if __name__ == "__main__":
    import threading
    def prewarm():
        time.sleep(1)
        for t in CURATED_TRACKS[:4]:
            try:
                extract_stream_url(t["id"])
            except Exception:
                pass
    threading.Thread(target=prewarm, daemon=True).start()

    print(f"Starting Glassroom Backend on http://0.0.0.0:{PORT}...")
    app.run(host="0.0.0.0", port=PORT, debug=False, threaded=True)
