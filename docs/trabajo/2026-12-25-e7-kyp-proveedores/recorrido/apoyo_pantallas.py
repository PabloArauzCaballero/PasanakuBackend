#!/usr/bin/env python3
"""E7 · apoyo de pantallas-reales.cjs. `preparar` deja dos operadores y una persona verificada por kyc; `enlace <correo-hash>` abre
el buzon simulado (igual que recorrido_nuevo.py). Datos sinteticos; la salida va a un archivo local fuera del repositorio."""
import hashlib
import hmac
import json
import os
import pathlib
import secrets
import sys

RAIZ = pathlib.Path(__file__).resolve().parents[4]
sys.path.insert(0, str(RAIZ / "scripts"))
import ciclo_central_recorrido as c  # noqa: E402

orden, TMP = sys.argv[1], pathlib.Path(sys.argv[2])
c.PYLIB, c.SECRETOS = TMP / "pylib", TMP / "secretos-e7"


class Mudo:
    def linea(self, *_):
        pass

    def veredicto(self, *_):
        pass


c.B = Mudo()
if orden == "preparar":
    c.OPERADORES = {"carga": ("SINT-E7-CAR", "+59170009701", "OPERADOR_PUBLICIDAD"),
                    "aprueba": ("SINT-E7-APR", "+59170009702", "OPERADOR_PUBLICIDAD"),
                    "cumplimiento": ("SINT-E7-CUM", "+59170009703", "OFICIAL_CUMPLIMIENTO")}
    prep = c.preparar()
    t, s = prep["ops"]["cumplimiento"]
    c.CTX["tok_cum"], _ = c.ingresar(t, prep["clave"], prep["huella"], s, "cumplimiento")
    p = c.alta(prep, "representante legal")
    c.subir_fotos(p)
    c.aprobar(p)
    destino = TMP / "pantallas.json"
    destino.touch(mode=0o600, exist_ok=True)
    destino.write_text(json.dumps({"clave": prep["clave"], "ops": prep["ops"], "representante": p["correo"]}))
    os.chmod(destino, 0o600)
elif orden == "enlace":
    # El correo mas reciente: el guion acaba de pedir la invitacion y es el unico que las manda.
    token = secrets.token_urlsafe(32)
    firma = hmac.new(b"invitaciones-local-no-es-la-de-produccion-0001", f"cuenta-token:{token}".encode(), hashlib.sha256).hexdigest()
    c.sql(f"""UPDATE identidad.token_verificacion SET hash_token='{firma}' WHERE id = (
        SELECT id FROM identidad.token_verificacion WHERE proposito='INVITACION_SOCIO' AND estado IN ('EMITIDO','ENVIADO')
         ORDER BY emitido_en DESC LIMIT 1)""")
    print(token)
