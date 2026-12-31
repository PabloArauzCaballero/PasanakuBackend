#!/usr/bin/env python3
"""Precondicion por API (datos sinteticos): otra persona (OFICIAL_CUMPLIMIENTO#2) registra un bloqueo por autoridad."""
import json, uuid
from comun import c, ver, fin

o = json.loads((c.SECRETOS / "cargos.json").read_text())["OFICIAL_CUMPLIMIENTO#2"]
tk = c.ingresar(o["telefono"], o["clave"], "huella-recorrido-oficial2", semilla=o["semilla"], etiqueta="oficial2")[0]
cid = c.uno("""SELECT b.id FROM nucleo_financiero.cuenta_billetera b JOIN identidad.usuario u ON u.id=b.usuario_id
 WHERE u.codigo_publico='USR000002' AND b.estado='ACTIVA' LIMIT 1""")
n = uuid.uuid4().hex[:8]
r = ver("bloqueo registrado", c.http("POST", "/billetera/bloqueos", tk, {"cuentaBilleteraId": cid, "autoridad": "INTERNO",
        "tipoOrden": "INFORMATIVO", "numeroOficio": f"SINT-{n}", "alcance": "TOTAL",
        "documentoUrl": "https://ejemplo.invalid/oficio-sintetico.pdf", "hashDocumento": "0" * 64}, idem=True), 201)
print("oficio", f"SINT-{n}")
fin()
