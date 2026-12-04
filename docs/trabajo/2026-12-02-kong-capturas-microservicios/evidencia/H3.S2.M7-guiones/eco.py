import http.server, sys
class H(http.server.BaseHTTPRequestHandler):
    def _r(self):
        print("LLEGO", self.command, self.path, flush=True)
        b = b'{"eco":"llego"}'
        self.send_response(200); self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(b))); self.end_headers(); self.wfile.write(b)
    do_GET = do_POST = _r
    def log_message(self, *a): pass
http.server.HTTPServer(("0.0.0.0", int(sys.argv[1])), H).serve_forever()
