#!/usr/bin/env bash
# La app contra TEST desplegado, en un simulador de iOS ya iniciado (H7.S2.M4 de recarga-simulada).
#   bash scripts/recarga_en_test_vivo.sh <udid-del-simulador> <carpeta-de-capturas>
# Las credenciales de la cuenta SINTETICA A se leen por ssh a la memoria del puente; no se escriben ni se imprimen.
# Las capturas quedan FUERA del repo (regla 40).
set -euo pipefail
udid="${1:?udid}"; capturas="${2:?carpeta}"; host="${TEST_HOST:-161.97.85.216}"; mkdir -p "$capturas"
cuenta="$(ssh -o BatchMode=yes "root@$host" '. /opt/aportaya/cuentas-test.txt; printf "%s\n%s\n%s" "$CUENTA_A_TELEFONO" "$CUENTA_A_CLAVE" "$CUENTA_A_TOTP"')"
CUENTA="$cuenta" UDID="$udid" CAPTURAS="$capturas" python3 -c '
import base64,hashlib,hmac,http.server,json,os,re,struct,subprocess,time
tel,cla,sem=os.environ.pop("CUENTA").split("\n"); k=base64.b32decode(sem+"="*((8-len(sem)%8)%8))
def totp():
    d=hmac.new(k,struct.pack(">Q",int(time.time())//30),hashlib.sha1).digest(); o=d[-1]&15
    return "%06d"%((struct.unpack(">I",d[o:o+4])[0]&0x7fffffff)%1000000)
class P(http.server.BaseHTTPRequestHandler):
    def log_message(self,*a): pass
    def do_GET(self):
        m=re.fullmatch(r"/foto/([a-z0-9-]+)",self.path); c=b"ok"
        if self.path=="/cuenta": c=json.dumps({"telefono":tel,"clave":cla}).encode()
        elif self.path=="/totp": c=totp().encode()
        elif m: subprocess.run(["xcrun","simctl","io",os.environ["UDID"],"screenshot",os.path.join(os.environ["CAPTURAS"],m[1]+".png")],capture_output=True)
        self.send_response(200); self.end_headers(); self.wfile.write(c)
http.server.HTTPServer(("127.0.0.1",5099),P).serve_forever()' &
puente=$!; unset cuenta; trap 'kill $puente 2>/dev/null || true' EXIT
# App limpia: sin la sesion que el llavero del simulador guarda de una corrida anterior.
xcrun simctl uninstall "$udid" bo.aportaya.aportayaMovil || true
xcrun simctl keychain "$udid" reset
flutter test integration_test/recarga_en_test_vivo.dart -d "$udid" \
  --dart-define=API="https://api.aportaya.$host.sslip.io/api/v1" \
  --dart-define=HOSTS_PERMITIDOS="api.aportaya.$host.sslip.io" --dart-define=PAGOS_DE_PRUEBA=true
