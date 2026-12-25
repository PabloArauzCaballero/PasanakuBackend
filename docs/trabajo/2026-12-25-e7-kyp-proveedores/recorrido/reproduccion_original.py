#!/usr/bin/env python3
"""E7 · H1.S1.M1 — recorre el alta de un socio por HTTP contra los servicios REALES con el codigo ORIGINAL y anota donde
se corta. Reusa los ayudantes de scripts/ciclo_central_recorrido.py. Datos sinteticos. Uso: reproduccion_original.py <TMP del stack>"""
import json, os, pathlib, sys, uuid

RAIZ = pathlib.Path(__file__).resolve().parents[4]
sys.path.insert(0, str(RAIZ / "scripts"))
import ciclo_central_recorrido as c  # noqa: E402

TMP = pathlib.Path(sys.argv[1])
c.PYLIB, c.SECRETOS = TMP / "pylib", TMP / "secretos-e7"
c.OPERADORES = {"carga": ("SINT-E7-CAR", "+59170009701", "OPERADOR_PUBLICIDAD"),
                "aprueba": ("SINT-E7-APR", "+59170009702", "OPERADOR_PUBLICIDAD")}


class Bit:
    def linea(self, t): print(t[:420])


c.B = Bit()
prep = c.preparar()
tok = {a: c.ingresar(t, prep["clave"], prep["huella"], s, a)[0] for a, (t, s) in prep["ops"].items()}
n = uuid.uuid4().int % 10**8
print("\n== 1. abrir el expediente (la API existe; el backoffice no la llama: C1)")
e = c.http("POST", "/socios/expedientes", tok["carga"], {"razonSocial": f"Negocio Sintetico {n}", "nit": str(10**8 + n),
           "matriculaSeprec": f"SEP-{n}", "domicilioLegal": "Calle Ficticia 123", "emailContacto": f"n{n}@ejemplo.invalid"}, idem=True)
sid = e["socioId"]
print("\n== 2. documentos")
for t in ("NIT", "MATRICULA_SEPREC", "PODER_REPRESENTANTE"):
    c.http("POST", f"/socios/expedientes/{sid}/documentos", tok["carga"], idem=True, multipart=({"tipo": t}, ("d.png", c.png_sintetico(1), "image/png")))
print("\n== 3. representante legal: hay que conocer su UUID (C2). Se toma de la base")
rep = c.uno("SELECT id FROM identidad.usuario WHERE nivel_kyc='COMPLETO' AND codigo_publico='SINT-SOC-ADM'")
c.http("PUT", f"/socios/expedientes/{sid}/representante-legal", tok["carga"], {"usuarioId": rep}, idem=True)
print("\n== 4. cribado (C3)")
c.http("POST", f"/socios/expedientes/{sid}/cribado", tok["carga"], {}, idem=True)
print("\n== 5. cuenta del negocio y su verificacion")
c.http("PUT", f"/billeteras-de-socio/{sid}/cuenta-bancaria", tok["carga"], {"entidadFinanciera": "Banco Sintetico",
       "numeroCuenta": str(10**9 + n), "titularNombre": f"Negocio Sintetico {n}", "titularDocumento": str(10**8 + n)}, idem=True)
c.http("POST", f"/billeteras-de-socio/{sid}/cuenta-bancaria/verificacion", tok["aprueba"], {"decision": "VERIFICAR"}, idem=True)
print("\n== 6. aprobar")
c.http("POST", f"/socios/expedientes/{sid}/decision", tok["aprueba"], {"decision": "APROBAR"}, idem=True)
print("\n== 7. credenciales en un socio ya ACTIVO de la semilla (se saltea el corte anterior): correo SIN cuenta (C6)")
demo = "5a5d0000-0000-4000-8000-0000000000a1"
c.http("POST", f"/socios/{demo}/usuarios", tok["carga"], {"correo": f"nuevo{n}@ejemplo.invalid", "nombre": "Persona Nueva", "rol": "ADMIN"}, idem=True)
