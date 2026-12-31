#!/usr/bin/env python3
"""SUPER_ADMIN pide correo comprobado y un codigo por correo. En la pila, sin buzon:
  correo_superadmin.py preparar   -> correo sintetico comprobado
  correo_superadmin.py codigo     -> imprime el codigo pendiente (se recupera del HMAC con la pimienta LOCAL)"""
import hashlib, hmac, json, subprocess, sys
from comun import c

if c.uno("SELECT current_setting('app.entorno', true)") != "dev":
    sys.exit("solo contra una base con app.entorno='dev'")
tel = json.loads((c.SECRETOS / "cargos.json").read_text())["SUPER_ADMIN"]["telefono"]
u = c.uno(f"SELECT id FROM identidad.usuario WHERE telefono_e164='{tel}'")
if sys.argv[1] == "preparar":
    correo = "super.recorrido@ejemplo.invalid"
    huella = hmac.new(c.PIMIENTA_LOCAL.encode(), b"destino" + bytes(1) + correo.encode(), hashlib.sha256).hexdigest()
    c.sql(f"""UPDATE identidad.usuario SET correo='{correo}', correo_verificado_en=now() WHERE id='{u}';
INSERT INTO identidad.token_verificacion (id,usuario_id,politica_id,tipo_token,proposito,hash_token,algoritmo_hash,canal_entrega,destino_enmascarado,estado,expira_en,max_intentos,reenvios,ip_origen,agente_usuario,correlation_id,clave_idempotencia,firma_hmac)
SELECT gen_random_uuid(),'{u}',p.id,'OTP','VERIFICACION_CORREO',gen_random_uuid()::text,'HMAC-SHA256','CORREO','***','CONSUMIDO',now()+interval '10 minutes',5,0,'127.0.0.1'::inet,'recorrido',gen_random_uuid(),'recorrido-'||gen_random_uuid(),'{huella}'
 FROM identidad.politica_token p WHERE p.proposito='VERIFICACION_CORREO' LIMIT 1""")
    print("listo")
else:
    clave = subprocess.run(["docker", "exec", "aportaya-identidad", "printenv", "INVITACIONES_CLAVE"], capture_output=True, text=True).stdout.strip().encode()
    h = c.uno(f"SELECT hash_token FROM identidad.token_verificacion WHERE usuario_id='{u}' AND proposito='SEGUNDO_FACTOR' ORDER BY emitido_en DESC LIMIT 1")
    ingreso = hashlib.sha256(b"7:INGRESO").hexdigest()  # OperacionAConfirmar.INGRESO
    print(next(f"{n:06d}" for n in range(10**6) if hmac.new(clave, f"desafio-factor:{u}:INGRESO:{ingreso}:{n:06d}".encode(), hashlib.sha256).hexdigest() == h))
