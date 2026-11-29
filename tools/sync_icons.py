#!/usr/bin/env python3
"""Refresh the app icons drawn on the map from each app's latest release.

Run from the semestanya repo (see .github/workflows/sync-icons.yml). For every
app on the map (<g class="appicon"><title>NAME</title>) it downloads
res/drawable/ic_launcher.png from the app repo at its latest release tag,
resizes to 96px and swaps the inline image in index.html, then regenerates
the Android asset. Only index.html and android/.../map.html change.
Without --apply it prints which icons would change. Needs Pillow.
"""
import argparse, base64, hashlib, io, json, os, re, subprocess, sys, urllib.request

OWNER = "irvan-putra"
ROOT = os.path.abspath(os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))
SEMVER = re.compile(r"^v?\d+\.\d+\.\d+$")
# the map's own app lives in this repo, not in a repo named after it
OVERRIDE = {"irvan": ("semestanya", "android/app")}


def api(path):
    req = urllib.request.Request("https://api.github.com/" + path, headers={"Accept": "application/vnd.github+json"})
    if os.environ.get("GITHUB_TOKEN"):
        req.add_header("Authorization", "Bearer " + os.environ["GITHUB_TOKEN"])
    with urllib.request.urlopen(req, timeout=30) as r:
        return json.load(r)


def fetch(url):
    with urllib.request.urlopen(url, timeout=60) as r:
        return r.read()


def launcher_icon(repo, tag, hint=None):
    """res/drawable/ic_launcher.png at a tag, wherever the module is."""
    tree = api("repos/%s/%s/git/trees/%s?recursive=1" % (OWNER, repo, tag))["tree"]
    if any(t["path"].startswith("native/") for t in tree):  # native recode: ignore the legacy android/ tree
        tree = [t for t in tree if t["path"].startswith("native/")]
    paths = [t["path"] for t in tree if t["path"].endswith("src/main/res/drawable/ic_launcher.png")]
    if not paths:  # older apps: densities ladder, take the largest
        for d in ("xxxhdpi", "xxhdpi", "xhdpi", "hdpi", "mdpi"):
            paths = [t["path"] for t in tree if t["path"].endswith("src/main/res/mipmap-%s/ic_launcher.png" % d)]
            if paths:
                break
    if hint:
        paths = [p for p in paths if p.startswith(hint)] or paths
    if not paths:
        raise RuntimeError("no res/drawable/ic_launcher.png at " + tag)
    j = api("repos/%s/%s/contents/%s?ref=%s" % (OWNER, repo, paths[0], tag))
    return fetch(j["download_url"])


def main():
    from PIL import Image
    ap = argparse.ArgumentParser()
    ap.add_argument("--apply", action="store_true")
    ap.add_argument("--only", default="")
    a = ap.parse_args()
    path = os.path.join(ROOT, "index.html")
    src = open(path).read()
    pat = re.compile(r'(<g class="appicon"><title>([^<]+)</title><image href="data:image/png;base64,)([A-Za-z0-9+/=]*)')
    changed, problems = [], []

    def repl(m):
        app = m.group(2)
        if a.only and app not in a.only.split(","):
            return m.group(0)
        repo, mod = OVERRIDE.get(app, (app, "app"))
        try:
            tag = next(r["tag_name"] for r in api("repos/%s/%s/releases?per_page=10" % (OWNER, repo))
                       if not r.get("draft") and SEMVER.match(r["tag_name"]))
            png = launcher_icon(repo, tag, mod if app in OVERRIDE else None)
        except Exception as e:
            problems.append("%s: %s" % (app, e))
            return m.group(0)
        im = Image.open(io.BytesIO(png)).convert("RGBA").resize((96, 96), Image.LANCZOS)
        buf = io.BytesIO(); im.save(buf, "PNG", optimize=True)
        b64 = base64.b64encode(buf.getvalue()).decode()
        old = Image.open(io.BytesIO(base64.b64decode(m.group(3)))).convert("RGBA")
        if old.size == (96, 96) and old.tobytes() == im.tobytes():
            return m.group(0)
        changed.append("%s (%s)" % (app, tag))
        return m.group(1) + b64

    out = pat.sub(repl, src)
    print(("changed" if a.apply else "would change"), len(changed), "icon(s):", ", ".join(changed))
    for p in problems:
        print("PROBLEM", p)
    if a.apply and changed:
        open(path, "w").write(out)
        subprocess.check_call([sys.executable, os.path.join(ROOT, "android", "tools", "build_map_asset.py")], cwd=ROOT)
    return 0


if __name__ == "__main__":
    sys.exit(main())
