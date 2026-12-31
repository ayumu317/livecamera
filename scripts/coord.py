"""LiveCamera shared Git worktree guard. Python 3.10+, standard library only."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import sqlite3
import subprocess
import tempfile
import time
import uuid
import xml.etree.ElementTree as ET

BRANCHES = ("develop", "ui/anime-visual-redesign", "codex/maps-stage1")
BASE = "6ee8136af1321b14c939d034b04debae4c917354"
PACKAGE = "com.example.livecamera"


def require(ok, why):
    if not ok:
        raise ValueError(why)


def run(*args, cwd=None):
    return subprocess.check_output(args, cwd=cwd, encoding="utf-8", errors="replace").strip()


def git(*args, cwd=None):
    return run("git", *args, cwd=cwd)


def ancestor(old, new):
    return subprocess.run(["git", "merge-base", "--is-ancestor", old, new], check=False).returncode == 0


def check(strict=False, claimed=()):
    branch = git("branch", "--show-current")
    require(branch in BRANCHES, "Unknown branch or detached HEAD")
    require(not strict or branch == "develop", "Install only from develop")
    require(not git("status", "--porcelain"), "Current worktree is dirty")
    remote = {}
    for line in git("ls-remote", "--heads", "origin", *["refs/heads/"+b for b in BRANCHES]).splitlines():
        sha, ref = line.split()
        remote[ref.removeprefix("refs/heads/")] = sha
    local = {b: git("rev-parse", "refs/heads/"+b) for b in BRANCHES}
    require(ancestor(BASE, local["develop"]), "Missing joint baseline")
    for name, sha in local.items():
        require(name in remote, "Missing origin/"+name)
        require(sha == remote[name] or (not strict and name != "develop" and ancestor(remote[name], sha)),
                "Remote changed or diverged: "+name)
        if strict:
            require(sha == local["develop"], "Unintegrated branch: "+name)
    require(ancestor(local["develop"], local[branch]), "Integrate develop before starting")
    for entry in git("worktree", "list", "--porcelain").split("\n\n"):
        lines = entry.splitlines()
        name = next((s[18:] for s in lines if s.startswith("branch refs/heads/")), "")
        if name not in BRANCHES:
            continue
        path = lines[0][9:]
        dirty = git("status", "--porcelain", "--untracked-files=all", cwd=path)
        in_progress = any(Path(git("rev-parse", "--path-format=absolute", "--git-path", item, cwd=path)).exists()
                          for item in ("MERGE_HEAD", "CHERRY_PICK_HEAD", "rebase-merge", "rebase-apply", "REVERT_HEAD"))
        if dirty or in_progress:
            require(not strict and name != branch and name in claimed, "Unclean or integrating: "+name)
            print("Peer work in progress:", name)
    require(git("rev-parse", "HEAD") == local[branch], "HEAD moved")
    print("Verified against origin:", branch, local[branch])
    return branch, local[branch]


def scope(raw):
    raw = raw.strip().replace("\\", "/").rstrip("/")
    if raw == ".":
        return raw
    require(raw and not re.search(r'[:*?"<>|\x00-\x1f]', raw)
            and all(x and not x.endswith((" ", ".")) and x.lower() != ".git" for x in raw.split("/")),
            "Use literal repository-relative files or directories")
    root = Path.cwd().resolve()
    path = (root / raw).resolve()
    require(path.is_relative_to(root), "Scope outside repository")
    return path.relative_to(root).as_posix().casefold()


def overlap(a, b):
    return "." in (a, b) or (a+"/").startswith(b+"/") or (b+"/").startswith(a+"/")


def claim(db, owner, branch, head, task, paths):
    paths = sorted(set(map(scope, paths)))
    require(paths and task.strip() and owner.strip(), "Missing task or scope")
    for who, other, files in db.execute("select owner,branch,paths from tasks"):
        require(other != branch and not any(overlap(a, b) for a in paths for b in json.loads(files)),
                "Busy: "+who+" on "+other+" "+files)
    key = uuid.uuid4().hex
    db.execute("insert into tasks values(?,?,?,?,?,?,?)",
               (key, owner, branch, head, task, json.dumps(paths), int(time.time())))
    return key


def release(db, key, owner, branch):
    row = db.execute("select head,paths from tasks where id=? and owner=? and branch=?",
                     (key, owner, branch)).fetchone()
    require(row, "Task ID, owner or branch mismatch")
    require(not git("ls-files", "-u"), "Resolve conflicts before releasing")
    require(not git("status", "--porcelain"), "Commit or resolve your outstanding work first")
    require(ancestor(row[0], "HEAD"), "Task baseline lost")
    files = git("-c", "core.quotePath=false", "diff", "--no-renames", "--name-only", "-z", row[0], "HEAD")
    for name in filter(None, files.split("\0")):
        require(any(overlap(scope(name), p) for p in json.loads(row[1])), "Outside claim: "+name)
    db.execute("delete from tasks where id=?", (key,))


def apk_digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def installed(adb):
    require(run(*adb, "shell", "getprop", "ro.product.model") == "PJZ110", "Wrong device")
    package = run(*adb, "shell", "pm", "path", PACKAGE)
    require(re.fullmatch(r"package:/data/app/[\w./=+~-]+/base\.apk", package), "Unexpected package layout")
    digest = run(*adb, "shell", "sha256sum", package[8:]).split()[0]
    require(re.fullmatch("[0-9a-f]{64}", digest), "Invalid package hash")
    return digest


def install(db, serial, execute):
    require(re.fullmatch(r"[A-Za-z0-9_-]+", serial), "Specify a USB serial")
    require(not db.execute("select 1 from tasks").fetchone(), "Active tasks; finish and integrate first")
    _, revision = check(True)
    sdk = Path(os.environ["ANDROID_HOME"])
    adb = [str(sdk/"platform-tools"/"adb.exe"), "-s", serial]
    identity = hashlib.sha256(serial.encode()).hexdigest()
    last = db.execute("select revision,digest from devices where device=?", (identity,)).fetchone()
    # First install only from the agreed PJZ110 package. Unknown builds need reconciliation.
    old, digest = last or (BASE, "69b8422b0679df4bebab49ed6957ca518c4e510bbe7fbc53ced144926b2b8a16")
    require(ancestor(old, revision), "Rollback refused")
    require(installed(adb) == digest, "Device changed outside handoff; reconcile before install")
    print("Device baseline verified", old, digest)
    if not execute:
        print("Preflight only. No build or installation.")
        return
    with tempfile.TemporaryDirectory(prefix="xunli-") as folder:
        # No old build outputs, local debug overrides or third-party APK input.
        git("clone", "--local", "--single-branch", "--branch", "develop", ".", folder)
        require(git("rev-parse", "HEAD", cwd=folder) == revision, "Clone drift")
        subprocess.run(["powershell.exe", "-NoProfile", "-ExecutionPolicy", "Bypass", "-File",
                        "scripts/scan-secrets.ps1", "-Mode", "WorkingTree"], cwd=folder, check=True)
        subprocess.run([str(Path(folder)/"gradlew.bat"), "--offline", "--no-build-cache",
                        ":app:testDebugUnitTest", ":app:assembleDebug"], cwd=folder, check=True)
        build = Path(folder)/"app/build"
        suites = [ET.parse(f).getroot() for f in (build/"test-results/testDebugUnitTest").glob("TEST-*.xml")]
        require(suites and all(int(s.attrib[k]) == 0 for s in suites for k in ("errors","failures","skipped"))
                and sum(int(s.attrib["tests"]) for s in suites) > 0, "Tests missing or incomplete")
        apk = build/"outputs/apk/debug/app-debug.apk"
        expected = apk_digest(apk)
        tools = max((sdk/"build-tools").glob("*/aapt.exe"), key=lambda p: p.parent.name)
        require(run(str(tools), "dump", "badging", str(apk)).startswith("package: name='"+PACKAGE+"'"),
                "Unexpected application ID")
        signer = tools.with_name("apksigner.bat")
        certificate = run(str(signer), "verify", "--print-certs", str(apk))
        require("certificate SHA-256 digest: e4b3d72da1be51b187c4dba5e8c2682e0b608f46e7f59d6ea42125e4e431372b" in certificate,
                "Wrong signing certificate")
        require(check(True)[1] == revision and not git("status", "--porcelain", cwd=folder), "Build drift")
        require(installed(adb) == digest and apk_digest(apk) == expected, "Device or package changed")
        require(git("rev-parse", "HEAD", cwd=folder) == revision, "Temporary checkout moved")
        print("Installing", revision, expected, flush=True)
        require("Success" in run(*adb, "install", "-r", str(apk)), "Installation failed")
        require(installed(adb) == expected, "Installed hash mismatch")
        db.execute("insert or replace into devices values(?,?,?)", (identity, revision, expected))
        db.commit()
        print("Installed and verified", revision, expected)


def handoff():
    folder = Path("D:/codex/pa/chat/status")
    for name in ("multi-agent-coordination", "antigravity-ui", "codex-livecamera-assistant"):
        note = folder/(name+".md")
        if note.is_file():
            print("Read before work:", note, time.strftime("%Y-%m-%d %H:%M", time.localtime(note.stat().st_mtime)))


def main():
    parser = argparse.ArgumentParser()
    sub = parser.add_subparsers(dest="action", required=True)
    sub.add_parser("status")
    sub.add_parser("check")
    for action in ("start", "finish", "extend"):
        cmd = sub.add_parser(action)
        cmd.add_argument("owner")
        cmd.add_argument("task" if action == "start" else "id")
        if action != "finish":
            cmd.add_argument("paths", nargs="+")
    cmd = sub.add_parser("install")
    cmd.add_argument("serial")
    cmd.add_argument("--execute", action="store_true")
    args = parser.parse_args()
    os.chdir(git("rev-parse", "--show-toplevel"))
    if args.action in ("check", "status", "start"):
        handoff()
    common = Path(git("rev-parse", "--path-format=absolute", "--git-common-dir"))
    with sqlite3.connect(common/"xunli-coordination.sqlite", timeout=5) as db:
        db.execute("create table if not exists tasks(id text primary key, owner, branch unique, head, task, paths, started)")
        db.execute("create table if not exists devices(device text primary key, revision, digest)")
        if args.action != "status":
            db.execute("begin immediate")
        branch = git("branch", "--show-current")
        if args.action in ("check", "start"):
            branch, head = check(claimed={r[0] for r in db.execute("select branch from tasks")})
            if args.action == "start":
                print("Claimed", claim(db, args.owner, branch, head, args.task, args.paths))
        elif args.action == "finish":
            release(db, args.id, args.owner, branch)
            print("Released", args.id, git("rev-parse", "HEAD"))
        elif args.action == "extend":
            row = db.execute("select head,task,paths from tasks where id=? and owner=? and branch=?",
                             (args.id, args.owner, branch)).fetchone()
            require(row, "Task mismatch")
            db.execute("delete from tasks where id=?", (args.id,))
            key = claim(db, args.owner, branch, row[0], row[1], json.loads(row[2])+args.paths)
            db.execute("update tasks set id=? where id=?", (args.id, key))
        elif args.action == "install":
            install(db, args.serial, args.execute)
        for key, owner, name, head, task, paths, started in db.execute("select * from tasks"):
            print(time.strftime("%Y-%m-%d %H:%M:%S", time.localtime(started)), key, owner, name, head[:10], task, json.loads(paths))


if __name__ == "__main__":
    try:
        main()
    except (ValueError, OSError, sqlite3.Error, subprocess.CalledProcessError, KeyError, ET.ParseError) as error:
        raise SystemExit("BLOCKED: "+str(error))
