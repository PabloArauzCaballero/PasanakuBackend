"""Manda UN correo de prueba con la credencial de Gmail que va a usar identidad. Lee NOMBRE=base64 por la entrada estandar y el
destino de DESTINO. No muestra credenciales ni el destino. Mismos dos pedidos que GmailApiCorreoDeVerificacion."""
import base64, json, os, sys, urllib.error, urllib.parse, urllib.request
v = {}
for l in sys.stdin:
    k, s, x = l.strip().partition('=')
    if s and k.startswith(('GMAIL_', 'NOTIFICATION_EMAIL_PROVIDER')): v[k] = base64.b64decode(x).decode().strip()
def parar(m): print('PARAR:', m); sys.exit(1)
if v.get('NOTIFICATION_EMAIL_PROVIDER') != 'gmail_api': parar('NOTIFICATION_EMAIL_PROVIDER no es gmail_api en Coolify')
falta = [k for k in ('GMAIL_CLIENT_ID', 'GMAIL_CLIENT_SECRET', 'GMAIL_REFRESH_TOKEN', 'GMAIL_FROM_EMAIL') if not v.get(k)]
if falta: parar('faltan en Coolify: ' + ', '.join(falta))
destino = os.environ.get('DESTINO', '').strip()
if '@' not in destino or any(c in destino for c in '\r\n'): parar('falta el destino')
def pedir(paso, url, datos, cab):
    try:
        with urllib.request.urlopen(urllib.request.Request(url, datos, cab), timeout=20) as r: return json.load(r)
    except urllib.error.HTTPError as e: parar(f'Gmail rechazo {paso}: HTTP {e.code}. Si es 400 o 401 al pedir el permiso, la credencial vencio')
    except Exception as e: parar(f'no se pudo {paso}: {type(e).__name__}')
P = os.environ.get('SOLO_PARA_ENSAYO_URL')
t = pedir('pedir el permiso', (P or 'https://oauth2.googleapis.com') + '/token', urllib.parse.urlencode({'client_id': v['GMAIL_CLIENT_ID'], 'client_secret': v['GMAIL_CLIENT_SECRET'],
    'refresh_token': v['GMAIL_REFRESH_TOKEN'], 'grant_type': 'refresh_token'}).encode(), {'Content-Type': 'application/x-www-form-urlencoded'}).get('access_token')
if not t: parar('Gmail no devolvio un permiso')
asunto = base64.b64encode('Prueba de correo de AportaYa'.encode()).decode()
mime = (f"From: AportaYa <{v['GMAIL_FROM_EMAIL']}>\r\nTo: {destino}\r\nSubject: =?UTF-8?B?{asunto}?=\r\nMIME-Version: 1.0\r\n"
        "Content-Type: text/plain; charset=UTF-8\r\n\r\nSi lees esto, el correo de AportaYa funciona. No hay que hacer nada.\r\n")
pedir('mandar el correo', (P or 'https://gmail.googleapis.com') + '/gmail/v1/users/me/messages/send', json.dumps({'raw': base64.urlsafe_b64encode(mime.encode()).decode().rstrip('=')}).encode(),
      {'Authorization': 'Bearer ' + t, 'Content-Type': 'application/json'})
print('MANDADO. Falta que quien lo espera confirme que llego.')
