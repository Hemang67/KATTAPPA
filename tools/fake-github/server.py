"""Fake GitHub "latest release" endpoint for testing KATTAPPA's in-app updater end to end.

Debug builds only. Run on the PC, forward the port to the phone, and point a debug build at it:

    python tools/fake-github/server.py --repo test/kattappa --apk path/to/app-debug-0.1.1.apk --version 0.1.1
    adb reverse tcp:8080 tcp:8080
    ./gradlew :app:assembleDebug -Pkattappa.versionName=0.1.0 \
        -Pkattappa.updateRepo=test/kattappa -Pkattappa.updateApiBase=http://localhost:8080

--tamper serves the APK with one extra byte but the checksum of the original,
so the app must refuse it ("Downloaded file is corrupted. Nothing was installed.").
Standard library only.
"""

import argparse
import hashlib
import json
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path


def build_handler(repo: str, version: str, apk_bytes: bytes, checksum: str, port: int):
    apk_name = f"kattappa-{version}.apk"
    base = f"http://localhost:{port}/download"
    release = {
        "tag_name": f"v{version}",
        "name": f"KATTAPPA {version}",
        "body": f"Local test release {version}.",
        "draft": False,
        "prerelease": False,
        "assets": [
            {"name": apk_name, "browser_download_url": f"{base}/{apk_name}", "size": len(apk_bytes)},
            {"name": f"{apk_name}.sha256", "browser_download_url": f"{base}/{apk_name}.sha256", "size": 90},
        ],
    }
    routes = {
        f"/repos/{repo}/releases/latest": ("application/json", json.dumps(release).encode()),
        f"/download/{apk_name}": ("application/vnd.android.package-archive", apk_bytes),
        f"/download/{apk_name}.sha256": ("text/plain", f"{checksum}  {apk_name}\n".encode()),
    }

    class Handler(BaseHTTPRequestHandler):
        def do_GET(self):  # noqa: N802 (http.server naming)
            route = routes.get(self.path.split("?")[0])
            if route is None:
                self.send_error(404)
                return
            content_type, body = route
            self.send_response(200)
            self.send_header("Content-Type", content_type)
            self.send_header("Content-Length", str(len(body)))
            self.end_headers()
            self.wfile.write(body)

    return Handler


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--port", type=int, default=8080)
    parser.add_argument("--repo", required=True, help="owner/repo the debug build was configured with")
    parser.add_argument("--apk", required=True, type=Path)
    parser.add_argument("--version", required=True, help="X.Y.Z of the APK being served")
    parser.add_argument("--tamper", action="store_true", help="serve a corrupted APK with the original checksum")
    args = parser.parse_args()

    original = args.apk.read_bytes()
    checksum = hashlib.sha256(original).hexdigest()
    served = original + b"\0" if args.tamper else original

    handler = build_handler(args.repo, args.version, served, checksum, args.port)
    server = ThreadingHTTPServer(("127.0.0.1", args.port), handler)
    mode = "TAMPERED" if args.tamper else "genuine"
    print(f"Serving {mode} kattappa-{args.version}.apk for {args.repo} on http://localhost:{args.port}")
    server.serve_forever()


if __name__ == "__main__":
    main()
