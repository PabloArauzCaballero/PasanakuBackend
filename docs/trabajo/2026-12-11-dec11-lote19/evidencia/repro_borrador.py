#!/usr/bin/env python3
"""Reproduce PUT /usuarios/verificaciones/correo/{id}/borrador (hallazgo 401 de H10.S2.M2) contra el stack local.
Pide OTP, lo confirma (doble del buzon) y guarda el borrador: por el proxy por ruta (8080) y directo a kyc (8094) e identidad (8081)."""
import json, pathlib, secrets, sys, urllib.request, urllib.error
RAIZ = pathlib.Path(__file__).resolve().parents[4]
sys.path.insert(0, str(RAIZ / "scripts"))
import ciclo_central_recorrido as C  # noqa: E402

C.B = C.Bitacora(pathlib.Path(__file__).resolve().parent / "repro_borrador.salida.txt")
correo = f"borrador.{secrets.token_hex(3)}@ejemplo.invalid"
r = C.http("POST", "/usuarios/verificaciones/correo", cuerpo={"correo": correo}, idem=True, etiqueta="pedir OTP")
vid = r["verificacionId"]
cod = C.otp_de_alta(correo, vid)
conf = C.http("POST", f"/usuarios/verificaciones/correo/{vid}/confirmacion", cuerpo={"correo": correo, "codigo": cod}, etiqueta="confirmar OTP")
cuerpo = {"correo": correo, "nombres": "Borrador", "apellidos": "Sintetico", "pasoPendiente": "datos"}
ENCABEZADOS = {}
for etiqueta, base in (("via proxy por ruta (:8080)", "http://127.0.0.1:8080/api/v1"), ("directo a kyc (:8094)", "http://127.0.0.1:8094"), ("directo a identidad (:8081)", "http://127.0.0.1:8081")):
    for variante, extra in (("sin Authorization", {}), ("Bearer inservible", {"Authorization": "Bearer inservible"})):
        req = urllib.request.Request(f"{base}/usuarios/verificaciones/correo/{vid}/borrador", data=json.dumps(cuerpo).encode(), method="PUT",
                                     headers={"Content-Type": "application/json", **extra})
        try:
            with urllib.request.urlopen(req, timeout=20) as x: est, cab, dat = x.status, x.headers, x.read()
        except urllib.error.HTTPError as e: est, cab, dat = e.code, e.headers, e.read()
        C.B.linea(f"PUT borrador {etiqueta} · {variante}: {est} www-authenticate={cab.get('WWW-Authenticate')} cuerpo={dat[:60]!r}")
