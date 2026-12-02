"""Deploy a prepared release on the cnki.help host. Run with Python 3 as root."""

import argparse
import fcntl
import gzip
import os
from pathlib import Path
import re
import shutil
import subprocess
import time


APP = Path("/opt/cnki-academic")
WEB = Path("/var/www/cnki.help")
HOST = "cnki.help"
SERVICE = "cnki-academic"
PUBLISHED_FILES = ("index.html", "index.html.gz", "home.html", "home.html.gz", "mascot-book.svg", "brand-logo.svg")


def run(*args, **kwargs):
    return subprocess.run(args, check=True, **kwargs)


def replace(source, target):
    temporary = target.with_name(target.name + ".release")
    shutil.copyfile(source, temporary)
    temporary.chmod(0o644)
    os.replace(temporary, target)


def fetch(path, compressed=False):
    args = ["curl", "--noproxy", "*", "--fail", "--silent", "--show-error", "--max-time", "8",
            "--resolve", f"{HOST}:443:127.0.0.1"]
    if compressed:
        args.append("--compressed")
    return run(*args, f"https://{HOST}{path}", capture_output=True).stdout


def wait_for_java():
    deadline = time.monotonic() + 100
    while time.monotonic() < deadline:
        try:
            if b'"UP"' in fetch("/api/health"):
                return
        except subprocess.CalledProcessError:
            pass
        time.sleep(2)
    raise RuntimeError("Java health check timed out")


def verify_web(stage):
    index = (stage / "index.html").read_bytes()
    script = re.search(rb'src="(/assets/[^"]+\.js)"', index)
    if not script:
        raise RuntimeError("Missing frontend entry asset")
    expected = script.group(1)
    for path, filename in (("/", "home.html"), ("/library", "index.html"), ("/workspace", "index.html")):
        wanted = (stage / filename).read_bytes()
        if expected not in wanted:
            raise RuntimeError(f"{filename} uses a different build")
        for compressed in (False, True):
            if fetch(path, compressed) != wanted:
                raise RuntimeError(f"Unexpected response at {path}, compressed={compressed}")
    fetch(expected.decode())


def verify_restored_web(previous):
    for path, filename in (("/", "home.html"), ("/workspace", "index.html")):
        restored = (previous / filename).read_bytes()
        for compressed in (False, True):
            if fetch(path, compressed) != restored:
                raise RuntimeError(f"Rollback entry check failed at {path}")


def backup(release):
    destination = release / "backup"
    destination.mkdir(mode=0o700)
    for name in ("app.jar", "accounts.php"):
        shutil.copy2(APP / name, destination / name)
    for name in PUBLISHED_FILES:
        if (WEB / name).is_file():
            shutil.copy2(WEB / name, destination / name)
    dump_args = ("mysqldump", "--single-transaction", "--set-gtid-purged=OFF", "--routines", "--triggers",
                 "--no-tablespaces", "cnki_academic")
    dump_file = destination / "database.sql.gz"
    with dump_file.open("wb") as output:
        dump_file.chmod(0o600)
        with subprocess.Popen(dump_args, stdout=subprocess.PIPE) as dump:
            with gzip.GzipFile(fileobj=output, mode="wb") as archive:
                shutil.copyfileobj(dump.stdout, archive)
            if dump.wait():
                raise RuntimeError("Database backup failed")
    (destination / "verified").touch()
    return destination


def rollback(release):
    previous = release / "backup"
    if not (previous / "verified").exists():
        raise RuntimeError("Verified backup missing")
    replace(previous / "accounts.php", APP / "accounts.php")
    # Older binaries can reject newer Flyway history even when the schema is additive.
    # Keep a complete database backup for point-in-time recovery.
    replace(previous / "app.jar", APP / "app.jar")
    for name in PUBLISHED_FILES:
        if (previous / name).is_file():
            replace(previous / name, WEB / name)
        elif name.endswith(".gz"):
            (WEB / name).unlink(missing_ok=True)
    rollback_override = Path("/run/systemd/system/cnki-academic.service.d/99-release-rollback.conf")
    rollback_override.parent.mkdir(parents=True, exist_ok=True)
    rollback_override.write_text("[Service]\nEnvironment=SPRING_FLYWAY_IGNORE_MIGRATION_PATTERNS=*:future\n", encoding="utf-8")
    run("systemctl", "daemon-reload")
    run("systemctl", "restart", SERVICE)
    wait_for_java()
    verify_restored_web(previous)
    print("Previous application and frontend restored. Database migrations were retained.")


def publish(release):
    stage = release / "web"
    run("php", "-l", str(release / "accounts.php"))
    run("nginx", "-t")
    for name in ("home.html", "index.html"):
        if gzip.decompress((stage / (name + ".gz")).read_bytes()) != (stage / name).read_bytes():
            raise RuntimeError(f"Invalid {name} gzip artifact")
    backup(release)
    try:
        rollback_override = Path("/run/systemd/system/cnki-academic.service.d/99-release-rollback.conf")
        if rollback_override.exists():
            rollback_override.unlink()
            run("systemctl", "daemon-reload")
        replace(release / "app.jar", APP / "app.jar")
        run("systemctl", "restart", SERVICE)
        wait_for_java()
        replace(release / "accounts.php", APP / "accounts.php")
        for source in sorted((stage / "assets").iterdir()):
            target = WEB / "assets" / source.name
            if source.is_file() and not target.exists():
                replace(source, target)
        for name in PUBLISHED_FILES:
            replace(stage / name, WEB / name)
        verify_web(stage)
        print("Verified frontend and Java health against the release")
    except Exception:
        rollback(release)
        raise


if __name__ == "__main__":
    os.umask(0o077)
    parser = argparse.ArgumentParser()
    parser.add_argument("action", choices=("publish", "rollback"))
    parser.add_argument("directory", type=Path)
    arguments = parser.parse_args()
    directory = arguments.directory.resolve()
    if directory.stat().st_uid != 0 or directory.stat().st_mode & 0o022:
        raise RuntimeError("Release directory must be owned by root and writable only by root")
    with (APP / ".release-lock").open("a") as lock:
        fcntl.flock(lock, fcntl.LOCK_EX | fcntl.LOCK_NB)
        (publish if arguments.action == "publish" else rollback)(directory)
