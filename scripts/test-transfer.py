"""Windows operator-script check with isolated HTTP fixtures; needs Python 3 and PowerShell."""
import json
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
import subprocess
from threading import Lock, Thread


class Fixture:
    def __init__(self, keys):
        self.keys = set(keys)
        self.lock = Lock()
        fixture = self

        class Handler(BaseHTTPRequestHandler):
            def log_message(self, *_):
                pass

            def do_GET(self):
                with fixture.lock:
                    body = json.dumps([{"type": kind, "id": number} for kind, number in sorted(fixture.keys)]).encode()
                self.send_response(200)
                self.send_header("Content-Type", "application/json")
                self.send_header("Content-Length", str(len(body)))
                self.end_headers()
                self.wfile.write(body)

            def mutate(self, add):
                parts = self.path.split("/")
                key = (parts[-2], int(parts[-1]))
                with fixture.lock:
                    if add:
                        fixture.keys.add(key)
                    else:
                        fixture.keys.discard(key)
                self.send_response(204)
                self.end_headers()

            def do_PUT(self):
                self.mutate(True)

            def do_DELETE(self):
                self.mutate(False)

        self.server = ThreadingHTTPServer(("127.0.0.1", 0), Handler)
        self.thread = Thread(target=self.server.serve_forever, daemon=True)
        self.thread.start()
        self.url = f"http://127.0.0.1:{self.server.server_port}"

    def close(self):
        self.server.shutdown()
        self.server.server_close()
        self.thread.join()


source = Fixture({("film", 2), ("person", 9223372036854775807)})
target = Fixture({("film", 1)})
script = Path(__file__).resolve().with_name("transfer-favorites.ps1")


def transfer(*options, success=True):
    result = subprocess.run([
        "powershell.exe", "-NoProfile", "-ExecutionPolicy", "Bypass", "-File", str(script),
        "-SourceBaseUrl", source.url, "-TargetBaseUrl", target.url, *options,
    ], capture_output=True, text=True, timeout=30)
    if (result.returncode == 0) != success:
        raise AssertionError(result.stdout + result.stderr)


try:
    transfer("-RequireEmptyTarget", success=False)
    assert target.keys == {("film", 1)}, "Nonempty-target guard must preserve data"
    transfer("-Reconcile")
    assert target.keys == source.keys, "Copy must preserve Long.MAX_VALUE and remove target-only keys"
    with source.lock:
        source.keys.remove(("film", 2))
        source.keys.add(("film", 2147483648))
    transfer("-Reconcile")
    assert target.keys == source.keys, "Final reconciliation must include removals since preliminary copy"
    with source.lock:
        source.keys.clear()
    transfer("-Reconcile")
    assert not target.keys, "An empty final source must produce an empty target"
    print("PASS: nonempty guard, Int64 limits, target-only deletion, changed source and empty set over HTTP.")
finally:
    source.close()
    target.close()
