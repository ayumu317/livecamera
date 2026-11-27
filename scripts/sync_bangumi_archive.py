import argparse
import gzip
import hashlib
import json
import os
import re
import shutil
import sqlite3
import subprocess
import sys
import tempfile
import unicodedata
from contextlib import closing
from datetime import datetime, timezone
from pathlib import Path
from urllib.request import Request, urlopen
from zipfile import ZipFile


LATEST = "https://raw.githubusercontent.com/bangumi/Archive/master/aux/latest.json"
RELEASE = "https://github.com/bangumi/Archive/releases/download/archive/"
CACHE = Path(__file__).resolve().parents[1] / ".bangumi-cache"
CATALOG = CACHE / "assets" / "bangumi-anime.sqlite"
SCHEMA_VERSION = 1
GITHUB_REPO = "ayumu317/livecamera"
CATALOG_TAG = "bangumi-catalog"
PLATFORMS = {1: "TV", 2: "OVA", 3: "剧场版", 4: "短片", 5: "WEB", 2006: "动态漫画"}


def open_url(url):
    return urlopen(Request(url, headers={"User-Agent": "LiveCamera-LBS-ArchiveSync"}), timeout=60)


def latest_release():
    with open_url(LATEST) as response:
        release = json.load(response)
    name = release["name"]
    if (not re.fullmatch(r"dump-\d{4}-\d{2}-\d{2}\.\d{6}Z\.zip", name)
            or release["browser_download_url"] != RELEASE + name
            or not re.fullmatch(r"sha256:[a-f0-9]{64}", release["digest"])
            or type(release["size"]) is not int or release["size"] <= 0):
        raise ValueError("Unexpected Bangumi release metadata")
    created_at = datetime.fromisoformat(release["created_at"]).astimezone(timezone.utc)
    release["created_at"] = created_at.strftime("%Y%m%dT%H%M%SZ")
    return release


def read_catalog():
    if not CATALOG.is_file():
        return None
    try:
        with closing(sqlite3.connect(CATALOG.as_uri() + "?mode=ro", uri=True)) as db:
            if db.execute("PRAGMA user_version").fetchone()[0] != SCHEMA_VERSION:
                return None
            return db.execute("SELECT created_at, digest, anime_count FROM snapshot").fetchone()
    except sqlite3.DatabaseError:
        return None


def read_archive(release, archive, downloaded):
    digest = hashlib.sha256()
    size = 0
    with (archive.open("rb") if archive else open_url(release["browser_download_url"])) as source:
        with (open(os.devnull, "wb") if archive else downloaded.open("wb")) as target:
            for block in iter(lambda: source.read(1024 * 1024), b""):
                size += len(block)
                if size > release["size"]:
                    raise ValueError("Bangumi archive exceeds the published size")
                digest.update(block)
                if not archive:
                    target.write(block)
    if size != release["size"] or "sha256:" + digest.hexdigest() != release["digest"]:
        raise ValueError("Bangumi archive does not match the published size and SHA-256")
    return archive or downloaded


def search_key(title):
    return unicodedata.normalize("NFKC", title).strip().lower()


def anime_rows(archive):
    with archive.open("subject.jsonlines") as subjects:
        for line in subjects:
            subject = json.loads(line)
            if subject["type"] != 2 or subject["nsfw"] is not False:
                continue
            subject_id, name, name_cn = subject["id"], subject["name"], subject["name_cn"]
            if type(subject_id) is not int or subject_id <= 0:
                raise ValueError("Invalid Bangumi subject ID")
            if not (name.strip() or name_cn.strip()):
                continue
            yield (subject_id, name, name_cn, subject["summary"], subject["date"],
                   PLATFORMS.get(subject["platform"]), search_key(name), search_key(name_cn))


def build_catalog(archive_path, output, release):
    with ZipFile(archive_path) as archive, closing(sqlite3.connect(output)) as db, db:
        db.executescript(f"""
            PRAGMA user_version = {SCHEMA_VERSION};
            CREATE TABLE anime (
                id INTEGER PRIMARY KEY, name TEXT NOT NULL, name_cn TEXT NOT NULL,
                summary TEXT, date TEXT, platform TEXT, name_key TEXT NOT NULL,
                name_cn_key TEXT NOT NULL
            );
            CREATE TABLE snapshot (created_at TEXT, digest TEXT, anime_count INTEGER);
        """)
        db.executemany("INSERT INTO anime VALUES (?, ?, ?, ?, ?, ?, ?, ?)", anime_rows(archive))
        count = db.execute("SELECT count(*) FROM anime").fetchone()[0]
        if count == 0:
            raise ValueError("The Bangumi archive contains no usable animation subjects")
        db.execute("CREATE INDEX anime_name ON anime(name_key)")
        db.execute("CREATE INDEX anime_name_cn ON anime(name_cn_key)")
        db.execute("INSERT INTO snapshot VALUES (?, ?, ?)", (release["created_at"], release["digest"], count))
        if db.execute("PRAGMA quick_check").fetchone() != ("ok",):
            raise ValueError("The generated catalog failed SQLite validation")
    return count


def current_release(release):
    current = read_catalog()
    if current and (current[0] > release["created_at"] or current[1] == release["digest"]):
        print(f"Up to date: {current[0]} / {current[2]:,} animation subjects")
        return True
    return False


def sync(archive):
    release = latest_release()
    if current_release(release):
        return
    CATALOG.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(prefix="sync-", dir=CACHE) as work_dir:
        work = Path(work_dir)
        archive_path = read_archive(release, archive, work / release["name"])
        output = work / CATALOG.name
        count = build_catalog(archive_path, output, release)

        # Serialize the final comparison and replacement across sync invocations.
        with closing(sqlite3.connect(CACHE / "sync-lock.sqlite", timeout=30)) as lock:
            lock.execute("BEGIN IMMEDIATE")
            if current_release(release):
                return
            output.replace(CATALOG)
    print(f"Synced {release['name']}: {count:,} animation subjects")


def publish_catalog():
    with closing(sqlite3.connect(CACHE / "sync-lock.sqlite", timeout=60)) as lock:
        lock.execute("BEGIN IMMEDIATE")
        snapshot = read_catalog()
        if not snapshot:
            raise ValueError("No verified catalog to publish")

        version, _, count = snapshot
        asset_name = f"bangumi-anime-v{SCHEMA_VERSION}-{version}.sqlite.gz"
        release = subprocess.run(
            ["gh", "api", f"repos/{GITHUB_REPO}/releases/tags/{CATALOG_TAG}"],
            check=True, capture_output=True, text=True, encoding="utf-8",
        )
        assets = json.loads(release.stdout)["assets"]
        existing = next((asset for asset in assets if asset["name"] == asset_name), None)

        with tempfile.TemporaryDirectory(prefix="publish-", dir=CACHE) as work_dir:
            package = Path(work_dir) / asset_name
            with CATALOG.open("rb") as source, package.open("wb") as output:
                with gzip.GzipFile(filename="", fileobj=output, mode="wb", mtime=0) as compressed:
                    shutil.copyfileobj(source, compressed)
            with package.open("rb") as source:
                digest = "sha256:" + hashlib.file_digest(source, "sha256").hexdigest()
            if existing:
                if existing["state"] != "uploaded" or existing.get("digest") != digest:
                    raise ValueError(f"Published asset {asset_name} does not match the local catalog")
                print(f"Already published: {asset_name}")
                return

            subprocess.run(["gh", "release", "upload", CATALOG_TAG, str(package), "--repo", GITHUB_REPO], check=True)
            print(f"Published {asset_name}: {count:,} animation subjects / {digest}")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description="Sync the official Bangumi animation catalog used by the Android app.")
    parser.add_argument("--archive", type=Path, help="Use a local ZIP if it matches the official latest release")
    parser.add_argument("--publish", action="store_true", help="Upload the verified catalog to the data release if absent")
    args = parser.parse_args()
    try:
        sync(args.archive)
        if args.publish:
            publish_catalog()
    except Exception as error:
        sys.exit(f"Bangumi Archive sync failed: {error}")
