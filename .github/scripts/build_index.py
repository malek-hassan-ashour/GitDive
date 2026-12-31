#!/usr/bin/env python3
"""
GitDive Zero-Cost Cloud Indexer.

Collects latest & popular Android apps from:
  1. GitHub REST API (uses Actions GITHUB_TOKEN — zero user quota impact)
  2. F-Droid index-v2.json
  3. IzzyOnDroid index-v2.json (with index-v1.json fallback)
  4. Codeberg API (v1/repos/search)

Categorizes, deduplicates canonically, filters out checksum/signature files,
and writes:
  - public/index.json
  - public/index.json.gz  (gzip level 9 for ultra-fast client loading)
  - public/meta.json      (timestamp, counts, SHA-256 of index.json.gz)
  - public/index.html     (lightweight status page)

Pure Python 3.11+ standard library (zero external pip dependencies).
"""

from __future__ import annotations

import argparse
import concurrent.futures
import datetime as dt
import gzip
import hashlib
import html
import json
import os
import re
import sys
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path
from typing import Any

SCHEMA_VERSION = 1
USER_AGENT = "GitDive-CloudIndexer/1.0 (+https://github.com/gitdive)"

GITHUB_API = "https://api.github.com"
FDROID_REPO = "https://f-droid.org/repo"
IZZY_REPO = "https://apt.izzysoft.de/fdroid/repo"
CODEBERG_API = "https://codeberg.org/api/v1"

IGNORED_EXTENSIONS = (
    ".sha256",
    ".sha256sum",
    ".sha1",
    ".sha512",
    ".md5",
    ".asc",
    ".sig",
    ".minisig",
    ".gpg",
    ".pem",
    ".idsig",
    ".txt",
    ".json",
    ".yml",
    ".yaml",
    ".xml",
    ".sum",
    ".checksum",
    ".checksums",
    ".zsync",
)

GITHUB_SLUG_RE = re.compile(
    r"https?://github\.com/([A-Za-z0-9_.-]+)/([A-Za-z0-9_.-]+?)(?:\.git)?(?:/|$|\?|#)"
)
CODEBERG_SLUG_RE = re.compile(
    r"https?://codeberg\.org/([A-Za-z0-9_.-]+)/([A-Za-z0-9_.-]+?)(?:\.git)?(?:/|$|\?|#)"
)

ABI_PATTERNS: list[tuple[str, re.Pattern[str]]] = [
    ("arm64-v8a", re.compile(r"(?:^|[^a-z0-9])(arm64[-_]?v8a|arm64|aarch64|armv8l?|v8a)(?:[^a-z0-9]|$)", re.I)),
    ("armeabi-v7a", re.compile(r"(?:^|[^a-z0-9])(armeabi[-_]?v7a|armeabi|armv7a?|arm32|v7a)(?:[^a-z0-9]|$)", re.I)),
    ("x86_64", re.compile(r"(?:^|[^a-z0-9])(x86[-_]?64|amd64|x64)(?:[^a-z0-9]|$)", re.I)),
    ("x86", re.compile(r"(?:^|[^a-z0-9])(x86|i686|i386|ia32)(?:[^a-z0-9]|$)", re.I)),
    ("universal", re.compile(r"(?:^|[^a-z0-9])(universal|fat|all|noarch)(?:[^a-z0-9]|$)", re.I)),
]

CATEGORY_KEYWORDS: list[tuple[str, tuple[str, ...]]] = [
    ("privacy", ("privacy", "security", "2fa", "totp", "otp", "password", "vpn", "firewall", "adblock", "tracker", "encrypt", "tor", "keepass")),
    ("communication", ("chat", "messenger", "matrix", "mastodon", "lemmy", "email", "mail", "sms", "call", "voip", "xmpp", "signal", "fediverse")),
    ("media", ("music", "video", "audio", "podcast", "radio", "player", "youtube", "media", "gallery", "camera", "photo", "stream", "manga", "comic", "ebook", "epub")),
    ("productivity", ("note", "notes", "todo", "task", "calendar", "rss", "reader", "markdown", "pdf", "office", "habit", "journal", "scan", "dict", "translate")),
    ("development", ("developer", "git", "terminal", "ssh", "code", "ide", "editor", "debug", "logcat", "adb", "shell", "api", "http", "regex")),
    ("crossplatform", ("flutter", "react-native", "kotlin-multiplatform", "kmp", "compose-multiplatform")),
    ("games", ("game", "emulator", "retro", "arcade", "puzzle", "chess", "rpg", "minecraft")),
    ("utilities", ("utility", "utilities", "file-manager", "launcher", "keyboard", "calculator", "weather", "clock", "timer", "backup", "sync", "qr", "barcode", "battery", "widget", "download")),
]


def utc_now_iso() -> str:
    return dt.datetime.now(dt.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")


def ms_to_iso(value: Any) -> str:
    if isinstance(value, (int, float)) and value > 0:
        seconds = value / 1000.0 if value > 10_000_000_000 else value
        try:
            return dt.datetime.fromtimestamp(seconds, tz=dt.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
        except (OSError, OverflowError, ValueError):
            return ""
    if isinstance(value, str):
        return value.strip()
    return ""


def is_installable_apk(name: str, size: int = -1) -> bool:
    lower = name.strip().lower()
    if not lower or any(lower.endswith(ext) for ext in IGNORED_EXTENSIONS):
        return False
    if not lower.endswith(".apk"):
        return False
    if size >= 0 and not (10_000 <= size <= 2_000_000_000):
        return False
    return True


def detect_abi(name: str) -> str | None:
    for abi, pattern in ABI_PATTERNS:
        if pattern.search(name):
            return abi
    return None


def parse_sha256(digest: Any) -> str | None:
    if not isinstance(digest, str) or not digest.strip():
        return None
    val = digest.strip()
    if val.lower().startswith("sha256:"):
        val = val.split(":", 1)[1]
    val = val.strip().lower()
    if len(val) == 64 and all(c in "0123456789abcdef" for c in val):
        return val
    return None


def classify_category(text: str, topics: list[str] | None = None) -> str:
    haystack = " ".join([text.lower()] + [t.lower() for t in (topics or [])])
    for slug, keywords in CATEGORY_KEYWORDS:
        if any(k in haystack for k in keywords):
            return slug
    return "android"


def http_get_json(url: str, headers: dict[str, str] | None = None, timeout: int = 25) -> tuple[Any, dict[str, str]]:
    req_headers = {
        "User-Agent": USER_AGENT,
        "Accept": "application/json",
    }
    if headers:
        req_headers.update(headers)
    req = urllib.request.Request(url, headers=req_headers, method="GET")
    with urllib.request.urlopen(req, timeout=timeout) as resp:
        raw = resp.read()
        encoding = (resp.headers.get("Content-Encoding") or "").lower()
        if encoding == "gzip" or raw[:2] == b"\x1f\x8b":
            raw = gzip.decompress(raw)
        data = json.loads(raw.decode("utf-8", errors="replace"))
        return data, {k.lower(): v for k, v in resp.headers.items()}


def fetch_github_apps(token: str | None, max_release_lookups: int = 90) -> list[dict[str, Any]]:
    headers = {
        "Accept": "application/vnd.github+json",
        "X-GitHub-Api-Version": "2022-11-28",
    }
    if token:
        headers["Authorization"] = f"Bearer {token.strip()}"

    since_week = (dt.datetime.now(dt.timezone.utc) - dt.timedelta(days=14)).strftime("%Y-%m-%d")
    queries = [
        ("topic:android-app", "stars", 40),
        (f"topic:android-app pushed:>{since_week}", "updated", 40),
        ("topic:android topic:apk", "stars", 30),
        ("topic:flutter topic:android", "stars", 25),
        ("topic:privacy topic:android", "stars", 25),
        ("topic:music-player topic:android", "stars", 20),
    ]

    seen_repos: dict[str, dict[str, Any]] = {}
    remaining_budget = 5000 if token else 50

    for query, sort, per_page in queries:
        if remaining_budget < 5:
            break
        qs = urllib.parse.urlencode({"q": query, "sort": sort, "order": "desc", "per_page": per_page})
        url = f"{GITHUB_API}/search/repositories?{qs}"
        try:
            payload, resp_headers = http_get_json(url, headers=headers, timeout=20)
            rem = resp_headers.get("x-ratelimit-remaining")
            if rem and rem.isdigit():
                remaining_budget = int(rem)
            for item in payload.get("items", []):
                full_name = (item.get("full_name") or "").strip()
                if not full_name or item.get("archived"):
                    continue
                key = full_name.lower()
                if key not in seen_repos:
                    seen_repos[key] = item
        except Exception as exc:
            print(f"[warn] GitHub search failed for {query!r}: {exc}", file=sys.stderr)

    ranked = sorted(
        seen_repos.values(),
        key=lambda r: (r.get("stargazers_count", 0), r.get("pushed_at", "")),
        reverse=True,
    )

    def enrich(repo: dict[str, Any]) -> dict[str, Any]:
        full_name = repo["full_name"]
        owner = (repo.get("owner") or {}).get("login", "")
        name = repo.get("name", "")
        topics = list(repo.get("topics") or [])
        desc = (repo.get("description") or "").strip()
        apks: list[dict[str, Any]] = []
        version_name: str | None = None
        published_at = repo.get("pushed_at") or repo.get("updated_at") or ""

        return {
            "id": full_name,
            "owner": owner,
            "repo": name,
            "name": name,
            "fullName": full_name,
            "description": desc,
            "htmlUrl": repo.get("html_url") or f"https://github.com/{full_name}",
            "homepage": (repo.get("homepage") or "").strip() or None,
            "iconUrl": (repo.get("owner") or {}).get("avatar_url") or None,
            "source": "github",
            "packageName": None,
            "category": classify_category(f"{name} {desc}", topics),
            "topics": topics[:12],
            "license": ((repo.get("license") or {}).get("spdx_id") or None),
            "language": repo.get("language"),
            "stars": int(repo.get("stargazers_count") or 0),
            "forks": int(repo.get("forks_count") or 0),
            "openIssues": int(repo.get("open_issues_count") or 0),
            "versionName": version_name,
            "versionCode": 0,
            "publishedAt": published_at,
            "updatedAt": repo.get("pushed_at") or repo.get("updated_at") or "",
            "apks": apks,
        }

    apps = [enrich(r) for r in ranked]

    # Fetch latest release APKs concurrently for top repos (only when rate-limit headroom exists).
    lookup_count = min(max_release_lookups, len(apps), max(0, remaining_budget - 15))
    if lookup_count > 0:
        def fetch_release(entry: dict[str, Any]) -> None:
            rel_url = f"{GITHUB_API}/repos/{entry['fullName']}/releases/latest"
            try:
                rel, _ = http_get_json(rel_url, headers=headers, timeout=15)
            except urllib.error.HTTPError as err:
                if err.code in (403, 404, 429):
                    return
                return
            except Exception:
                return

            if not isinstance(rel, dict):
                return
            entry["versionName"] = (rel.get("tag_name") or rel.get("name") or "").strip() or None
            if rel.get("published_at"):
                entry["publishedAt"] = rel["published_at"]
            apk_list: list[dict[str, Any]] = []
            for asset in rel.get("assets") or []:
                aname = (asset.get("name") or "").strip()
                asize = int(asset.get("size") or 0)
                aurl = (asset.get("browser_download_url") or "").strip()
                if not aurl.startswith("https://") or not is_installable_apk(aname, asize):
                    continue
                if asset.get("state") == "failure":
                    continue
                apk_list.append({
                    "name": aname,
                    "url": aurl,
                    "size": asize,
                    "sha256": parse_sha256(asset.get("digest")),
                    "abi": detect_abi(aname),
                    "downloads": int(asset.get("download_count") or 0),
                })
            entry["apks"] = apk_list[:12]

        with concurrent.futures.ThreadPoolExecutor(max_workers=8) as pool:
            list(pool.map(fetch_release, apps[:lookup_count]))

    print(f"[info] GitHub collected: {len(apps)} repos ({lookup_count} release checks)")
    return apps


def localized_text(value: Any) -> str:
    if isinstance(value, str):
        return value.strip()
    if isinstance(value, dict):
        for lang in ("en-US", "en", "ar"):
            v = value.get(lang)
            if isinstance(v, str) and v.strip():
                return v.strip()
        for v in value.values():
            if isinstance(v, str) and v.strip():
                return v.strip()
    return ""


def parse_fdroid_v2(data: dict[str, Any], repo_base: str, source_name: str, limit: int = 800) -> list[dict[str, Any]]:
    packages = data.get("packages")
    if not isinstance(packages, dict):
        return []

    items: list[dict[str, Any]] = []
    for pkg_name, pkg_obj in packages.items():
        if not isinstance(pkg_obj, dict):
            continue
        meta = pkg_obj.get("metadata") or {}
        versions = pkg_obj.get("versions") or {}
        if not isinstance(versions, dict) or not versions:
            continue

        best_ver: dict[str, Any] | None = None
        best_code = -1
        for ver_entry in versions.values():
            if not isinstance(ver_entry, dict):
                continue
            manifest = ver_entry.get("manifest") or {}
            vc = int(manifest.get("versionCode") or 0)
            file_info = ver_entry.get("file") or {}
            fname = str(file_info.get("name") or "").lstrip("/")
            if not fname or not is_installable_apk(fname):
                continue
            if vc >= best_code:
                best_code = vc
                best_ver = ver_entry

        if best_ver is None:
            continue

        manifest = best_ver.get("manifest") or {}
        file_info = best_ver.get("file") or {}
        rel_path = str(file_info.get("name") or "").lstrip("/")
        size = int(file_info.get("size") or 0)
        sha256 = parse_sha256(file_info.get("sha256"))
        ver_name = str(manifest.get("versionName") or best_code)
        added_ms = best_ver.get("added") or meta.get("lastUpdated") or 0
        updated_iso = ms_to_iso(meta.get("lastUpdated") or added_ms)
        published_iso = ms_to_iso(added_ms)

        name = localized_text(meta.get("name")) or pkg_name.rsplit(".", 1)[-1]
        summary = localized_text(meta.get("summary"))
        source_url = (meta.get("sourceCode") or "").strip() or None
        web_site = (meta.get("webSite") or "").strip() or None
        license_id = (meta.get("license") or "").strip() or None
        categories = [str(c) for c in (meta.get("categories") or []) if isinstance(c, str)]

        icon_url: str | None = None
        icon_meta = meta.get("icon")
        if isinstance(icon_meta, dict):
            icon_val = icon_meta.get("en-US") or next(iter(icon_meta.values()), None)
            if isinstance(icon_val, dict) and icon_val.get("name"):
                icon_url = f"{repo_base}/{str(icon_val['name']).lstrip('/')}"

        gh_match = GITHUB_SLUG_RE.search(source_url or "")
        cb_match = CODEBERG_SLUG_RE.search(source_url or "")
        if gh_match:
            owner, repo = gh_match.group(1), gh_match.group(2)
            app_id = f"{owner}/{repo}"
            full_name = f"{owner}/{repo}"
        elif cb_match:
            owner, repo = cb_match.group(1), cb_match.group(2)
            app_id = f"codeberg:{owner}/{repo}"
            full_name = f"{owner}/{repo}"
        else:
            owner = source_name
            repo = pkg_name
            app_id = f"{source_name}:{pkg_name}"
            full_name = pkg_name

        apk_url = f"{repo_base}/{rel_path}"
        if not apk_url.startswith("https://"):
            continue

        items.append({
            "id": app_id,
            "owner": owner,
            "repo": repo,
            "name": name,
            "fullName": full_name,
            "description": summary,
            "htmlUrl": source_url or web_site or f"https://f-droid.org/packages/{pkg_name}/",
            "homepage": web_site or f"https://f-droid.org/packages/{pkg_name}/",
            "iconUrl": icon_url,
            "source": source_name,
            "packageName": pkg_name,
            "category": classify_category(f"{name} {summary}", categories),
            "topics": ["android", source_name] + [c.lower() for c in categories[:6]],
            "license": license_id,
            "language": None,
            "stars": 0,
            "forks": 0,
            "openIssues": 0,
            "versionName": ver_name,
            "versionCode": best_code,
            "publishedAt": published_iso,
            "updatedAt": updated_iso,
            "apks": [{
                "name": rel_path.rsplit("/", 1)[-1],
                "url": apk_url,
                "size": size,
                "sha256": sha256,
                "abi": detect_abi(rel_path),
                "downloads": 0,
            }],
        })

    items.sort(key=lambda x: x.get("updatedAt") or "", reverse=True)
    return items[:limit]


def parse_fdroid_v1(data: dict[str, Any], repo_base: str, source_name: str, limit: int = 500) -> list[dict[str, Any]]:
    apps = data.get("apps") or []
    packages = data.get("packages") or {}
    if not isinstance(apps, list) or not isinstance(packages, dict):
        return []

    items: list[dict[str, Any]] = []
    for app in apps:
        if not isinstance(app, dict):
            continue
        pkg_name = (app.get("packageName") or "").strip()
        if not pkg_name:
            continue
        vers = packages.get(pkg_name) or []
        if not isinstance(vers, list) or not vers:
            continue
        best = max(vers, key=lambda v: int(v.get("versionCode") or 0))
        apk_name = str(best.get("apkName") or "").lstrip("/")
        if not apk_name or not is_installable_apk(apk_name):
            continue

        apk_url = f"{repo_base}/{apk_name}"
        if not apk_url.startswith("https://"):
            continue

        name = str(app.get("name") or pkg_name.rsplit(".", 1)[-1])
        summary = str(app.get("summary") or "")
        source_url = (app.get("sourceCode") or "").strip() or None
        web_site = (app.get("webSite") or "").strip() or None
        updated_iso = ms_to_iso(app.get("lastUpdated") or best.get("added") or 0)
        icon_name = (app.get("icon") or "").strip()
        icon_url = f"{repo_base}/icons/{icon_name}" if icon_name else None
        categories = [str(c) for c in (app.get("categories") or []) if isinstance(c, str)]

        items.append({
            "id": f"{source_name}:{pkg_name}",
            "owner": source_name,
            "repo": pkg_name,
            "name": name,
            "fullName": pkg_name,
            "description": summary,
            "htmlUrl": source_url or web_site or apk_url,
            "homepage": web_site,
            "iconUrl": icon_url,
            "source": source_name,
            "packageName": pkg_name,
            "category": classify_category(f"{name} {summary}", categories),
            "topics": ["android", source_name] + [c.lower() for c in categories[:6]],
            "license": (app.get("license") or "").strip() or None,
            "language": None,
            "stars": 0,
            "forks": 0,
            "openIssues": 0,
            "versionName": str(best.get("versionName") or best.get("versionCode") or ""),
            "versionCode": int(best.get("versionCode") or 0),
            "publishedAt": ms_to_iso(best.get("added") or 0),
            "updatedAt": updated_iso,
            "apks": [{
                "name": apk_name.rsplit("/", 1)[-1],
                "url": apk_url,
                "size": int(best.get("size") or 0),
                "sha256": parse_sha256(best.get("hash")),
                "abi": detect_abi(apk_name),
                "downloads": 0,
            }],
        })

    items.sort(key=lambda x: x.get("updatedAt") or "", reverse=True)
    return items[:limit]


def fetch_fdroid_style(repo_base: str, source_name: str, limit: int) -> list[dict[str, Any]]:
    try:
        data, _ = http_get_json(f"{repo_base}/index-v2.json", timeout=45)
        items = parse_fdroid_v2(data, repo_base, source_name, limit=limit)
        if items:
            print(f"[info] {source_name} (index-v2) collected: {len(items)} apps")
            return items
    except Exception as exc:
        print(f"[warn] {source_name} index-v2 failed ({exc}); trying index-v1.json", file=sys.stderr)

    try:
        data, _ = http_get_json(f"{repo_base}/index-v1.json", timeout=45)
        items = parse_fdroid_v1(data, repo_base, source_name, limit=limit)
        print(f"[info] {source_name} (index-v1) collected: {len(items)} apps")
        return items
    except Exception as exc:
        print(f"[warn] {source_name} index-v1 failed: {exc}", file=sys.stderr)
        return []


def fetch_codeberg_apps(limit: int = 80) -> list[dict[str, Any]]:
    urls = [
        f"{CODEBERG_API}/repos/search?topic=true&q=android&sort=stars&order=desc&limit=40",
        f"{CODEBERG_API}/repos/search?topic=true&q=android&sort=updated&order=desc&limit=40",
    ]
    seen: dict[str, dict[str, Any]] = {}
    for url in urls:
        try:
            payload, _ = http_get_json(url, timeout=20)
            for repo in payload.get("data") or []:
                full_name = (repo.get("full_name") or "").strip()
                if not full_name or repo.get("archived"):
                    continue
                key = full_name.lower()
                if key not in seen:
                    seen[key] = repo
        except Exception as exc:
            print(f"[warn] Codeberg search failed for {url}: {exc}", file=sys.stderr)

    items: list[dict[str, Any]] = []
    for repo in list(seen.values())[:limit]:
        full_name = repo["full_name"]
        owner = (repo.get("owner") or {}).get("login", "") or full_name.split("/")[0]
        name = repo.get("name", "") or full_name.split("/")[-1]
        desc = (repo.get("description") or "").strip()
        updated = repo.get("updated_at") or ""

        apks: list[dict[str, Any]] = []
        version_name: str | None = None
        published_at = updated
        if repo.get("has_releases"):
            try:
                rels, _ = http_get_json(f"{CODEBERG_API}/repos/{full_name}/releases?limit=1", timeout=12)
                if isinstance(rels, list) and rels:
                    latest = rels[0]
                    version_name = (latest.get("tag_name") or latest.get("name") or "").strip() or None
                    published_at = latest.get("published_at") or updated
                    for asset in latest.get("assets") or []:
                        aname = (asset.get("name") or "").strip()
                        asize = int(asset.get("size") or 0)
                        aurl = (asset.get("browser_download_url") or "").strip()
                        if aurl.startswith("https://") and is_installable_apk(aname, asize):
                            apks.append({
                                "name": aname,
                                "url": aurl,
                                "size": asize,
                                "sha256": None,
                                "abi": detect_abi(aname),
                                "downloads": int(asset.get("download_count") or 0),
                            })
            except Exception:
                pass

        items.append({
            "id": f"codeberg:{full_name}",
            "owner": owner,
            "repo": name,
            "name": name,
            "fullName": full_name,
            "description": desc,
            "htmlUrl": repo.get("html_url") or f"https://codeberg.org/{full_name}",
            "homepage": (repo.get("website") or "").strip() or None,
            "iconUrl": (repo.get("owner") or {}).get("avatar_url") or None,
            "source": "codeberg",
            "packageName": None,
            "category": classify_category(f"{name} {desc}", ["android", "codeberg"]),
            "topics": ["android", "codeberg"],
            "license": None,
            "language": repo.get("language"),
            "stars": int(repo.get("stars_count") or 0),
            "forks": int(repo.get("forks_count") or 0),
            "openIssues": int(repo.get("open_issues_count") or 0),
            "versionName": version_name,
            "versionCode": 0,
            "publishedAt": published_at,
            "updatedAt": updated,
            "apks": apks[:10],
        })

    print(f"[info] Codeberg collected: {len(items)} repos")
    return items


def canonical_key(app: dict[str, Any]) -> str:
    pkg = (app.get("packageName") or "").strip().lower()
    src_id = (app.get("id") or "").strip().lower()
    if src_id and not src_id.startswith(("fdroid:", "izzyondroid:")):
        return src_id
    if pkg:
        return f"pkg:{pkg}"
    return src_id


def deduplicate_and_merge(all_apps: list[dict[str, Any]]) -> list[dict[str, Any]]:
    merged: dict[str, dict[str, Any]] = {}
    for app in all_apps:
        key = canonical_key(app)
        existing = merged.get(key)
        if existing is None:
            merged[key] = dict(app)
            continue

        # Merge richer metadata while preserving both sources.
        existing_sources = set(existing["source"].split("+"))
        existing_sources.add(app["source"])
        existing["source"] = "both" if {"github", "fdroid"}.issubset(existing_sources) else (
            app["source"] if existing["source"] == "github" and not existing["apks"] and app["apks"] else existing["source"]
        )
        if not existing.get("packageName") and app.get("packageName"):
            existing["packageName"] = app["packageName"]
        if not existing.get("iconUrl") and app.get("iconUrl"):
            existing["iconUrl"] = app["iconUrl"]
        if not existing.get("description") and app.get("description"):
            existing["description"] = app["description"]
        if not existing.get("license") and app.get("license"):
            existing["license"] = app["license"]
        if int(app.get("stars") or 0) > int(existing.get("stars") or 0):
            existing["stars"] = int(app["stars"])
        if not existing.get("apks") and app.get("apks"):
            existing["apks"] = app["apks"]
            existing["versionName"] = app.get("versionName") or existing.get("versionName")
        elif app.get("apks"):
            seen_urls = {a["url"] for a in existing["apks"]}
            for apk in app["apks"]:
                if apk["url"] not in seen_urls and len(existing["apks"]) < 14:
                    existing["apks"].append(apk)
                    seen_urls.add(apk["url"])
        if (app.get("updatedAt") or "") > (existing.get("updatedAt") or ""):
            existing["updatedAt"] = app["updatedAt"]
        existing["topics"] = list(dict.fromkeys(list(existing.get("topics") or []) + list(app.get("topics") or [])))[:12]

    result = list(merged.values())
    result.sort(
        key=lambda a: (
            1 if a.get("apks") else 0,
            a.get("updatedAt") or "",
            int(a.get("stars") or 0),
        ),
        reverse=True,
    )
    return result


def build_status_html(meta: dict[str, Any]) -> str:
    rows = "".join(
        f"<tr><td>{html.escape(src)}</td><td>{count}</td></tr>"
        for src, count in sorted(meta["sources"].items())
    )
    return f"""<!doctype html>
<html lang="en">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width,initial-scale=1" />
  <title>GitDive Cloud Index</title>
  <style>
    body {{ font-family: system-ui, sans-serif; max-width: 720px; margin: 2rem auto; padding: 0 1rem; color: #0f172a; }}
    code {{ background: #e2e8f0; padding: 2px 6px; border-radius: 6px; }}
    table {{ border-collapse: collapse; width: 100%; margin-top: 1rem; }}
    th, td {{ border: 1px solid #cbd5e1; padding: 8px 12px; text-align: left; }}
  </style>
</head>
<body>
  <h1>GitDive Zero-Cost Cloud Index</h1>
  <p>Generated at: <code>{html.escape(meta['generatedAt'])}</code></p>
  <p>Total apps: <strong>{meta['totalApps']}</strong> • Compressed size: <strong>{meta['gzipBytes']:,} bytes</strong></p>
  <p>Endpoints: <a href="index.json.gz">index.json.gz</a> • <a href="index.json">index.json</a> • <a href="meta.json">meta.json</a></p>
  <table>
    <thead><tr><th>Source</th><th>Apps</th></tr></thead>
    <tbody>{rows}</tbody>
  </table>
</body>
</html>
"""


def main() -> int:
    parser = argparse.ArgumentParser(description="Build GitDive compressed cloud index.")
    parser.add_argument("--out", default="public", help="Output directory (default: public)")
    parser.add_argument("--fdroid-limit", type=int, default=600, help="Max F-Droid packages")
    parser.add_argument("--izzy-limit", type=int, default=400, help="Max IzzyOnDroid packages")
    parser.add_argument("--codeberg-limit", type=int, default=60, help="Max Codeberg repos")
    args = parser.parse_args()

    token = os.environ.get("GITHUB_TOKEN") or os.environ.get("GH_TOKEN")

    with concurrent.futures.ThreadPoolExecutor(max_workers=4) as pool:
        f_gh = pool.submit(fetch_github_apps, token)
        f_fd = pool.submit(fetch_fdroid_style, FDROID_REPO, "fdroid", args.fdroid_limit)
        f_iz = pool.submit(fetch_fdroid_style, IZZY_REPO, "izzyondroid", args.izzy_limit)
        f_cb = pool.submit(fetch_codeberg_apps, args.codeberg_limit)

        gh_apps = f_gh.result()
        fd_apps = f_fd.result()
        iz_apps = f_iz.result()
        cb_apps = f_cb.result()

    all_apps = gh_apps + fd_apps + iz_apps + cb_apps
    if not all_apps:
        print("[error] All upstream sources returned 0 apps — aborting without overwriting index.", file=sys.stderr)
        return 1

    apps = deduplicate_and_merge(all_apps)
    sources = {
        "github": len(gh_apps),
        "fdroid": len(fd_apps),
        "izzyondroid": len(iz_apps),
        "codeberg": len(cb_apps),
    }
    generated_at = utc_now_iso()

    snapshot = {
        "schemaVersion": SCHEMA_VERSION,
        "generatedAt": generated_at,
        "sources": sources,
        "totalApps": len(apps),
        "apps": apps,
    }

    out_dir = Path(args.out)
    out_dir.mkdir(parents=True, exist_ok=True)

    raw_json = json.dumps(snapshot, ensure_ascii=False, separators=(",", ":")).encode("utf-8")
    (out_dir / "index.json").write_bytes(raw_json)

    gz_bytes = gzip.compress(raw_json, compresslevel=9, mtime=0)
    (out_dir / "index.json.gz").write_bytes(gz_bytes)

    gz_sha256 = hashlib.sha256(gz_bytes).hexdigest()
    meta = {
        "schemaVersion": SCHEMA_VERSION,
        "generatedAt": generated_at,
        "totalApps": len(apps),
        "gzipBytes": len(gz_bytes),
        "gzipSha256": gz_sha256,
        "sources": sources,
    }
    (out_dir / "meta.json").write_text(json.dumps(meta, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    (out_dir / "index.html").write_text(build_status_html(meta), encoding="utf-8")

    print(
        f"[done] Built GitDive index: {len(apps)} apps | "
        f"raw={len(raw_json):,}B | gz={len(gz_bytes):,}B | sha256={gz_sha256[:16]}..."
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
