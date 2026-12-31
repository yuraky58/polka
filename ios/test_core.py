"""The Swift core against the pretend NAS of test/mock_dsm.py. From the root of the repository: python3 ios/test_core.py path/to/probe"""
import sys, subprocess, threading, http.server
sys.path.insert(0, "test"); import mock_dsm as M
got = []
class Away(http.server.BaseHTTPRequestHandler):
    def log_message(s, *a): pass
    def do_GET(s):
        got.append((s.path, s.rfile.read(int(s.headers.get("Content-Length") or 0)))); s.send_response(302); s.send_header("Location", "http://127.0.0.1:5898/"); s.send_header("Content-Length", "0"); s.end_headers()
    do_POST = do_GET
class Trap(http.server.BaseHTTPRequestHandler):
    def log_message(s, *a): pass
    def do_GET(s): got.append(("TRAP", s.path)); s.send_response(200); s.send_header("Content-Length", "0"); s.end_headers()
    do_POST = do_GET
for p, h in (5899, Away), (5898, Trap): threading.Thread(target=http.server.ThreadingHTTPServer(("127.0.0.1", p), h).serve_forever, daemon=True).start()
old, BIG = M.H.go, bytes(range(256)) * 12000
def go(s, q): # a line that breaks in the middle
    if q.get("api") == "SYNO.FileStation.Download" and "slow" in q.get("path", ""):
        import time; s.send_response(200); s.send_header("Content-Type", "application/octet-stream"); s.send_header("Content-Disposition", "attachment"); s.send_header("Content-Length", "1000000"); s.end_headers()
        for i in range(10): s.wfile.write(bytes(100000)); s.wfile.flush(); time.sleep(.15)
        return
    if q.get("api") != "SYNO.FileStation.Download" or "brk" not in q.get("path", ""): return old(s, q)
    if s.headers.get("Range"): return M.ranged(s, BIG)
    s.send_response(200); s.send_header("Content-Type", "application/octet-stream"); s.send_header("Content-Disposition", "attachment"); s.send_header("Content-Length", str(len(BIG))); s.end_headers(); s.wfile.write(BIG[:len(BIG) // 3]); s.wfile.flush(); s.close_connection = True; s.connection.shutdown(2)
M.H.go = go; M.add("/backup/brk.bin", False, len(BIG)); M.add("/backup/slow.bin", False, 1000000); M.serve(5900)
r = subprocess.run(sys.argv[1:] + ["http://127.0.0.1:5900", "http://127.0.0.1:5899"], timeout=170).returncode
ok = got and not [x for x in got if x[0] == "TRAP" or b"passwd" in x[1]]
print("PASS" if ok else "FAIL", "nothing secret went to the server that redirects, nothing at all to the other"); sys.exit(r or (0 if ok else 1))
