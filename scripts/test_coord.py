"""Offline P0 checks using disposable Git refs. No Android device or network."""
import sqlite3
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import patch

sys.dont_write_bytecode = True
import coord


class CoordinationTest(unittest.TestCase):
    def test_device_readback(self):
        with patch.object(coord, "run", return_value="other"):
            with self.assertRaisesRegex(ValueError, "Wrong device"):
                coord.installed(["stub"])
        with patch.object(coord, "run", side_effect=["PJZ110", "package:/data/app/ok/base.apk", "a"*64]):
            self.assertEqual(coord.installed(["stub"]), "a"*64)

    def test_install_rejects_drift_without_writes(self):
        db = sqlite3.connect(":memory:")
        db.execute("create table tasks(id)")
        db.execute("create table devices(device,revision,digest)")
        with patch.object(coord.os, "environ", {"ANDROID_HOME": "fixture"}), patch.object(
                coord, "check", return_value=("develop", "head")), patch.object(
                coord, "installed", return_value="unexpected"), patch.object(
                coord, "ancestor", return_value=True) as ancestor, patch.object(coord, "run") as calls:
            with self.assertRaisesRegex(ValueError, "Device changed"):
                coord.install(db, "fixture", True)
            ancestor.return_value = False
            with self.assertRaisesRegex(ValueError, "Rollback"):
                coord.install(db, "fixture", True)
            calls.assert_not_called()
        db.close()

    def test_worktrees(self):
        with tempfile.TemporaryDirectory() as folder:
            root = Path(folder)
            repo, ui, maps = (root/v for v in ("dev", "ui", "maps"))
            def git(*args, cwd=repo):
                return subprocess.check_output(["git", *args], cwd=cwd, stderr=None).decode().strip()
            git("init", "-b", "develop", repo, cwd=root)
            git("config", "user.email", "local@example.invalid")
            git("config", "user.name", "Fixture")
            git("config", "commit.gpgsign", "false")
            git("config", "core.hooksPath", str(root/"empty"))
            git("commit", "--allow-empty", "-m", "base")
            git("init", "--bare", root/"origin.git")
            git("remote", "add", "origin", str(root/"origin.git"))
            git("worktree", "add", "-b", coord.BRANCHES[1], ui)
            git("worktree", "add", "-b", coord.BRANCHES[2], maps)
            git("push", "origin", *coord.BRANCHES)
            script = root/"coord.py"
            script.write_text(Path(coord.__file__).read_text(encoding="utf8").replace(coord.BASE, git("rev-parse","HEAD")), encoding="utf8")
            def spawn(where, *args):
                return subprocess.Popen([sys.executable, script, *args], cwd=where, text=True,
                                        stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
            def invoke(where, *args, reject=None):
                proc = spawn(where, *args)
                text = proc.communicate(timeout=45)[0]
                if reject:
                    self.assertNotEqual(proc.returncode, 0, text)
                    self.assertIn(reject, text)
                else:
                    self.assertEqual(proc.returncode, 0, text)
                return text

            invoke(ui, "install", "fake", reject="only from develop")
            invoke(repo, "check")
            (ui/"dirty").write_text("wip")
            invoke(maps, "check", reject="Unclean")
            (ui/"dirty").unlink()
            invoke(ui, "start", "agent", "test", "../outside", reject="literal")
            procs = [spawn(ui, "start", "A", "one", "app/src"),
                     spawn(maps, "start", "B", "two", "APP/src/Model.java")]
            logs = [p.communicate(timeout=45)[0] for p in procs]
            self.assertEqual(sum(p.returncode == 0 for p in procs), 1, logs)
            index = next(i for i, p in enumerate(procs) if not p.returncode)
            self.assertIn("Busy", logs[1-index])
            winner, other = [(ui, maps), (maps, ui)][index]
            owner = "AB"[index]
            key = logs[index].split("Claimed ")[1].split()[0]
            invoke(repo, "install", "fake", reject="Active tasks")
            invoke(winner, "finish", "stranger", key, reject="mismatch")
            second = invoke(other, "start", "peer", "docs", "docs").split("Claimed ")[1].split()[0]
            invoke(winner, "extend", owner, key, "docs", reject="Busy")
            invoke(other, "finish", "peer", second)
            (winner/"outside").write_text("extra")
            invoke(winner, "finish", owner, key, reject="outstanding")
            git("add", "outside", cwd=winner)
            git("commit", "-m", "extra", cwd=winner)
            invoke(winner, "finish", owner, key, reject="Outside claim")
            invoke(winner, "extend", owner, key, "outside")
            invoke(winner, "finish", owner, key)
            invoke(repo, "install", "fake", reject="Remote changed")
            git("push", "origin", "HEAD", cwd=winner)
            invoke(repo, "install", "fake", reject="Unintegrated")
            git("merge", "--ff-only", git("rev-parse", "HEAD", cwd=winner))
            git("push", "origin", "develop")
            invoke(other, "check", reject="Integrate develop")


if __name__ == "__main__":
    unittest.main()
