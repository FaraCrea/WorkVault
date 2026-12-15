"""Terbitkan rilis WorkVault ke GitHub (repo publik FaraCrea/WorkVault_Release) supaya aplikasi bisa memperbarui dirinya.
Pemakaian:  python tools/publish_release.py <versi> <berkas-catatan.txt>
Token dibaca dari tools/.github_token (jangan dimasukkan ke aplikasi atau dibagikan)."""
import hashlib, json, os, re, sys, urllib.request, urllib.error

REPO = "FaraCrea/WorkVault_Release"
root = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ver = sys.argv[1]; notes = open(sys.argv[2], encoding="utf-8").read().strip()
token = os.environ.get("GITHUB_TOKEN") or open(os.path.join(root, "tools", ".github_token")).read().strip()
gradle = open(os.path.join(root, "app", "build.gradle.kts"), encoding="utf-8").read()
if f'versionName = "{ver}"' not in gradle: sys.exit(f"versionName di build.gradle.kts bukan {ver}")
files = [os.path.join(root, "release", f"WorkVault-{ver}-{k}.apk") for k in ("arm64", "universal")]
for f in files:
    if not os.path.exists(f): sys.exit("tidak ada: " + f)
def sha(f): h = hashlib.sha256(); h.update(open(f, "rb").read()); return h.hexdigest()
body = notes + "\n\n" + "\n".join(f"sha256 {os.path.basename(f)} = {sha(f)}" for f in files)
def api(method, url, data=None, ctype="application/json", raw=False):
    req = urllib.request.Request(url, data=data, method=method, headers={"Authorization": "Bearer " + token, "Accept": "application/vnd.github+json", "User-Agent": "WorkVault-Publisher", "Content-Type": ctype})
    try:
        with urllib.request.urlopen(req, timeout=600) as r: return json.loads(r.read().decode())
    except urllib.error.HTTPError as e: sys.exit(f"HTTP {e.code}: {e.read().decode()[:300]}")
rel = api("POST", f"https://api.github.com/repos/{REPO}/releases", json.dumps({"tag_name": "v" + ver, "name": f"WorkVault {ver}", "body": body, "draft": False, "prerelease": False}).encode())
print("rilis dibuat:", rel["html_url"])
import subprocess
for f in files:
    n = os.path.basename(f)
    # curl lebih tahan untuk berkas besar (urllib kadang putus di tengah unggahan)
    out = subprocess.run(["curl", "-s", "-m", "900", "-X", "POST", "-H", "Authorization: Bearer " + token, "-H", "Content-Type: application/vnd.android.package-archive",
                          "--data-binary", "@" + f, f"https://uploads.github.com/repos/{REPO}/releases/{rel['id']}/assets?name={n}"], capture_output=True, text=True).stdout
    try: a = json.loads(out); print("diunggah:", a["name"], a["size"])
    except Exception: sys.exit("unggah gagal: " + out[:200])
