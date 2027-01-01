#!/usr/bin/env python3
"""Tres operadores SINTÉTICOS para ver el aviso agotado: quien da de alta y dos destinatarios con correo confirmado.
El correo se deja como lo deja la confirmación (token consumido y sin publicar): identidad lo publica con su trabajo y
notificaciones lo registra como canal. Deja las credenciales en $CICLO_SECRETOS/cargos.json (fuera del repo, modo 600)."""
import hashlib
import hmac
import json
import os
import pathlib
import sys
import time

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parents[2] / "2026-12-31-final-recorridos" / "guiones"))
from comun import c, preparar  # noqa: E402

CARGOS = ["INTERNAL_IDENTITY_ADMIN", "SYSTEMS_ADMIN", "RESPONSABLE_SEGURIDAD"]
ops = {cargo: (f"OPA{n:03d}", f"+5910000{9300 + n}", cargo) for n, cargo in enumerate(CARGOS)}
prep = preparar(ops)
ruta = c.SECRETOS / "cargos.json"
ruta.write_text(json.dumps({a: {"telefono": t, "clave": prep["clave"], "semilla": s, "cargo": a} for a, (t, s) in prep["ops"].items()}))
os.chmod(ruta, 0o600)
usuarios = []
for n, cargo in enumerate(CARGOS[1:]):
    u = c.uno(f"SELECT id FROM identidad.usuario WHERE codigo_publico='{ops[cargo][0]}'")
    correo = f"aviso.{n}@ejemplo.invalid"
    huella = hmac.new(c.PIMIENTA_LOCAL.encode(), b"destino" + bytes(1) + correo.encode(), hashlib.sha256).hexdigest()
    c.sql(f"""UPDATE identidad.usuario SET correo='{correo}', correo_verificado_en=NULL WHERE id='{u}';
INSERT INTO identidad.token_verificacion (id,usuario_id,politica_id,tipo_token,proposito,hash_token,algoritmo_hash,canal_entrega,destino_enmascarado,estado,expira_en,max_intentos,reenvios,ip_origen,agente_usuario,correlation_id,clave_idempotencia,firma_hmac)
SELECT gen_random_uuid(),'{u}',p.id,'OTP','VERIFICACION_CORREO',gen_random_uuid()::text,'HMAC-SHA256','CORREO','***','CONSUMIDO',now()+interval '10 minutes',5,0,'127.0.0.1'::inet,'recorrido',gen_random_uuid(),'recorrido-'||gen_random_uuid(),'{huella}'
 FROM identidad.politica_token p WHERE p.proposito='VERIFICACION_CORREO' LIMIT 1""")
    usuarios.append(u)
lista = ",".join(f"'{u}'" for u in usuarios)
for _ in range(60):
    canales = c.uno(f"SELECT count(*) FROM notificaciones.canal_vinculado WHERE usuario_id IN ({lista}) AND canal='CORREO'")
    if str(canales) == "2":
        print("operadores listos; 2 canales de correo registrados por el evento de identidad")
        sys.exit(0)
    time.sleep(2)
sys.exit(f"notificaciones no registro los canales de correo (hay {canales})")
