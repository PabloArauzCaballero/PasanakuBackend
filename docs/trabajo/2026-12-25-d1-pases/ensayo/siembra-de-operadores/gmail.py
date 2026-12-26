import http.server,ssl,json,base64,sys,threading,email
from email import policy
class H(http.server.BaseHTTPRequestHandler):
    protocol_version='HTTP/1.1'
    def do_POST(s):
        b=b''
        if 'chunked' in (s.headers.get('transfer-encoding') or ''):
            while (n:=int(s.rfile.readline().split(b';')[0],16)): b+=s.rfile.read(n);s.rfile.readline()
            s.rfile.readline()
        else: b=s.rfile.read(int(s.headers.get('content-length',0)))
        if s.path.startswith('/token'): r={"access_token":"falso","expires_in":3600}
        else:
            raw=json.loads(b)['raw'];m=email.message_from_bytes(base64.urlsafe_b64decode(raw+'='*(-len(raw)%4)),policy=policy.default)
            t='\n'.join(p.get_content() for p in m.walk() if p.get_content_type().startswith('text/'))
            open('correos.jsonl','a').write(json.dumps({"para":m['To'],"asunto":m['Subject'],"texto":t})+'\n'); r={"id":"x"}
        o=json.dumps(r).encode();s.send_response(200);s.send_header('Content-Type','application/json');s.send_header('Content-Length',str(len(o)));s.end_headers();s.wfile.write(o)
    def log_message(s,*a): pass
h=http.server.ThreadingHTTPServer((sys.argv[1],443),H);c=ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER);c.load_cert_chain('c.pem','k.pem');h.socket=c.wrap_socket(h.socket,server_side=True);h.serve_forever()
