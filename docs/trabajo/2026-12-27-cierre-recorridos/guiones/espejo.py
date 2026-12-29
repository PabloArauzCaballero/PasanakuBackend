# Sirve build/web y pasa /api/ al gateway: mismo origen, sin tocar Kong.
import http.server, sys, urllib.request, urllib.error
RAIZ, PUERTO, GW = sys.argv[1], int(sys.argv[2]), sys.argv[3]
class H(http.server.SimpleHTTPRequestHandler):
    def __init__(s,*a,**k): super().__init__(*a, directory=RAIZ, **k)
    def log_message(s,*a): pass
    def _pasar(s):
        n=int(s.headers.get('content-length') or 0)
        h={k:v for k,v in s.headers.items() if k.lower() not in ('host','origin','referer','content-length','connection','accept-encoding')}
        r=urllib.request.Request(GW+s.path, data=s.rfile.read(n) if n else None, headers=h, method=s.command)
        try: x=urllib.request.urlopen(r, timeout=30)
        except urllib.error.HTTPError as e: x=e
        b=x.read(); s.send_response(x.status if hasattr(x,'status') else x.code)
        for k,v in x.headers.items():
            if k.lower() not in ('transfer-encoding','connection','content-length','server','date'): s.send_header(k,v)
        s.send_header('content-length',str(len(b))); s.end_headers(); s.wfile.write(b)
        if s.command!='GET' or x.status>=400: print(s.command, s.path.split('?')[0], x.status, flush=True)
    def do_GET(s): s._pasar() if s.path.startswith('/api/') else super().do_GET()
    do_POST=do_PUT=do_PATCH=do_DELETE=_pasar
http.server.ThreadingHTTPServer(('127.0.0.1',PUERTO),H).serve_forever()
