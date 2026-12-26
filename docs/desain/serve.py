"""Menayangkan halaman pemilih desain di http://127.0.0.1:4173 dan menyimpan pilihan ke pilihan.json."""
import json
import sys
from functools import partial
from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

ROOT = Path(__file__).resolve().parent
PORT = int(sys.argv[1]) if len(sys.argv) > 1 else 4173
DESIGNS = {"rapi", "rak", "rute", "spanduk", "luwes", "kapsul", "lebar", "garis"}


class Handler(SimpleHTTPRequestHandler):
    def end_headers(self):
        self.send_header("Cache-Control", "no-store")
        super().end_headers()

    def do_POST(self):
        # A JSON content type cannot be sent cross-origin without a preflight, which this server never grants.
        if self.path != "/pilih" or self.headers.get("Content-Type") != "application/json":
            return self.send_error(404)
        try:
            length = int(self.headers.get("Content-Length", 0))
            if length > 10_000:
                return self.send_error(413)
            data = json.loads(self.rfile.read(length))
            choice = {
                "desain": data["desain"],
                "mode": str(data.get("mode", ""))[:10],
                "catatan": str(data.get("catatan", ""))[:4000],
            }
            if choice["desain"] not in DESIGNS:
                raise ValueError
        except (ValueError, KeyError, TypeError, AttributeError):
            return self.send_error(400)
        (ROOT / "pilihan.json").write_text(json.dumps(choice, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
        self.send_response(204)
        self.end_headers()


if __name__ == "__main__":
    print(f"Buka http://127.0.0.1:{PORT}")
    ThreadingHTTPServer(("127.0.0.1", PORT), partial(Handler, directory=ROOT)).serve_forever()
