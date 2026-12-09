#!/usr/bin/env python3
"""H7.S1.M3 / H7.S2.M1 (campania-cu-principales): alta -> 5 fotos sinteticas -> aprobacion por backoffice -> LOGIN de la cuenta aprobada.

Reusa las funciones del recorrido central (scripts/ciclo_central_recorrido.py) contra el stack local sin gateway
(proxy_local.py). Todo sintetico; secretos solo en /tmp (fuera del repo); telefonos y tokens enmascarados.
  CLAVE_DEV=... CICLO_URL=http://127.0.0.1:8080 python3 h7_flujo_aprobada.py [--dejar-pendiente]
Con --dejar-pendiente no aprueba (queda un expediente EN_REVISION para la captura de la cola del backoffice, H7.S2.M1).
"""
import json, os, pathlib, sys
RAIZ = pathlib.Path(__file__).resolve().parents[4]
sys.path.insert(0, str(RAIZ / "scripts"))
import ciclo_central_recorrido as C  # noqa: E402

ENS = pathlib.Path("/tmp/ensayo-ejec4")
semillas = json.load(open(ENS / "operadores.json"))["semillas"]
clave, huella = os.environ["CLAVE_DEV"], "c4a1c4a1c4a1c4a1c4a1c4a1c4a1c4a1"
pendiente = "--dejar-pendiente" in sys.argv
C.SECRETOS.mkdir(parents=True, exist_ok=True)
C.B = C.Bitacora(pathlib.Path(sys.argv[0]).resolve().parent / ("h7s2m1-salida.txt" if pendiente else "h7s1m3-salida.txt"))
prep = {"clave": clave, "huella": huella}

n = C.alta(prep, "cuenta a aprobar")
C.subir_fotos(n)
estado0 = C.uno(f"SELECT estado || '/' || nivel_kyc FROM identidad.usuario WHERE id = '{n['uid']}'")
C.B.linea(f"ANTES de decidir: usuario={estado0}  verificacion={C.uno(chr(83)+'ELECT estado FROM kyc.verificacion_kyc WHERE id = '+repr(n['ver']))}")
if pendiente:
    C.B.linea(f"expediente EN_REVISION dejado a proposito para la cola del backoffice: verificacion={n['ver']}")
    sys.exit(0)
tok, _ = C.ingresar("+59171000007", clave, huella, semillas["USR000007"], etiqueta="sesion OFICIAL_CUMPLIMIENTO (USR000007)")
C.CTX["tok_cum"] = tok
dec = C.aprobar(n)
import time
t0 = time.time()
while time.time() - t0 < 60 and not (C.uno(f"SELECT estado FROM identidad.usuario WHERE id = '{n['uid']}'") or "").startswith("ACTIVO"):
    time.sleep(1)
C.B.linea(f"consistencia eventual: identidad aplico la resolucion de kyc {round(time.time() - t0, 1)} s despues de la decision (evento kyc.verificacion_resuelta)")
C.B.linea(f"DESPUES de aprobar: decision={dec.estado} usuario={C.uno(chr(83)+'ELECT estado || chr(47) || nivel_kyc FROM identidad.usuario WHERE id = '+repr(n['uid']))}")
# La cuenta aprobada entra: dispositivo NUEVO (huella distinta a la de confianza), el caso que B32 dejaba sin salida.
for etiqueta, h in (("LOGIN cuenta aprobada, dispositivo nuevo", "a1b2c3d4" * 4),):
    r = C.http("POST", "/sesiones", cuerpo={"telefonoE164": n["tel"], "credencial": clave, "huellaDispositivo": h, "plataforma": "ANDROID"}, etiqueta=etiqueta)
    C.B.linea(f"  -> {r.estado} requiereFactorAdicional={r.get('requiereFactorAdicional')} token={'si' if r.get('tokenAcceso') else 'no'} codigo={r.get('codigo')}")
    if r.get("tokenAcceso"):
        me = C.http("GET", "/billetera/cuentas/propia?moneda=BOB", token=r["tokenAcceso"], etiqueta="uso de la sesion: GET cuenta propia")
        C.B.linea(f"  -> sesion usable: {me.estado}")
# INVALIDO: credencial equivocada no abre sesion.
bad = C.http("POST", "/sesiones", cuerpo={"telefonoE164": n["tel"], "credencial": clave + "x", "huellaDispositivo": huella, "plataforma": "ANDROID"}, etiqueta="INVALIDO credencial equivocada")
C.B.linea(f"  -> {bad.estado} {bad.get('codigo')} token={'si' if bad.get('tokenAcceso') else 'no'}")
