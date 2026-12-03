# Doble del BUZON (igual que scripts/ciclo_central_recorrido.py:otp_de_alta): HMAC-SHA256 con la pimienta LOCAL.
import hashlib, hmac, subprocess, sys
correo, vid = sys.argv[1], sys.argv[2]
h = subprocess.run(["docker","exec","aportaya-postgres","psql","-U","pasanaku","-d","pasanaku","-tAc",
    f"SELECT hash_token FROM identidad.token_verificacion WHERE id = '{vid}'"],capture_output=True,text=True).stdout.strip()
base = hmac.new(b"pimienta-local-no-es-la-de-produccion", b"codigo\0" + correo.strip().lower().encode() + b"\0", hashlib.sha256)
for n in range(1_000_000):
    m = base.copy(); m.update(f"{n:06d}".encode())
    if m.hexdigest() == h: print(f"{n:06d}"); break
else: sys.exit("sin coincidencia")
