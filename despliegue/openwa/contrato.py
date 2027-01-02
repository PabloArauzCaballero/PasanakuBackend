#!/usr/bin/env python3
"""Contrato de la pasarela REAL en DEV_MODE (no envía nada), tal como lo consume OpenWaOtpAdaptador (ADR-100).

No cubre la comprobación correcta: la pasarela genera el código y no lo entrega por ningún lado.

    ADMIN_PASSWORD=... python3 -I despliegue/openwa/contrato.py http://127.0.0.1:3000
"""

import json
import os
import sys
import time
import urllib.error
import urllib.request

BASE = sys.argv[1]
TELEFONO = "+59100000000"  # sintético: no es un celular boliviano (empiezan con 6 o 7)
OTRO = "+59100000001"


def pedir(ruta, cuerpo=None, cabeceras=None):
    datos = None if cuerpo is None else json.dumps(cuerpo).encode()
    pedido = urllib.request.Request(BASE + ruta, data=datos, headers={
        "Content-Type": "application/json", **(cabeceras or {})})
    try:
        with urllib.request.urlopen(pedido, timeout=10) as r:
            return r.status, json.load(r)
    except urllib.error.HTTPError as e:
        return e.code, json.load(e)


def exigir(nombre, condicion, visto):
    if not condicion:
        raise SystemExit(f"FALLA {nombre}: {visto}")
    print(f"ok  {nombre}")


for _ in range(60):
    try:
        estado, salud = pedir("/health")
        break
    except OSError:
        time.sleep(1)
else:
    raise SystemExit("la pasarela no respondió")
exigir("salud en modo de desarrollo", estado == 200 and salud["provider"] == "dev", salud)

estado, r = pedir("/api/admin/apps")
exigir("el panel exige sesión", estado == 401, estado)
estado, r = pedir("/api/admin/auth/login", {"password": os.environ["ADMIN_PASSWORD"]})
exigir("ingreso al panel", estado == 200 and r.get("token"), estado)
estado, r = pedir("/api/admin/apps", {"name": "AportaYa contrato", "otpLength": 6, "otpTtlSeconds": 600},
                  {"Authorization": f"Bearer {r['token']}"})
exigir("alta de la aplicación y su clave", estado == 201 and r.get("apiKey"), estado)
clave = {"x-api-key": r["apiKey"]}

for nombre, cabeceras in (("sin clave", {}), ("clave ajena", {"x-api-key": "no-es-la-clave"})):
    estado, r = pedir("/api/v1/send-otp", {"phone": TELEFONO}, cabeceras)
    exigir(f"401 {nombre}", estado == 401, estado)

estado, r = pedir("/api/v1/send-otp", {"phone": TELEFONO}, clave)
exigir("envío: ok y expiresIn", estado == 200 and r["ok"] is True and r["expiresIn"] == 600, r.get("error"))
estado, r = pedir("/api/v1/send-otp", {"phone": TELEFONO}, clave)
exigir("reenvío inmediato: 429 con retryAfter", estado == 429 and 0 < r["retryAfter"] <= 60, r)

estado, r = pedir("/api/v1/verify-otp", {"phone": OTRO, "otp": "000000"}, clave)
exigir("otro teléfono: no vale", estado == 400 and r["verified"] is False and "Invalid OTP" not in r["error"], r)
for intento in range(5):
    estado, r = pedir("/api/v1/verify-otp", {"phone": TELEFONO, "otp": "abcdef"}, clave)
    exigir(f"código incorrecto {intento + 1}",
           estado == 400 and r["verified"] is False and "Invalid OTP" in r["error"], r)
estado, r = pedir("/api/v1/verify-otp", {"phone": TELEFONO, "otp": "abcdef"}, clave)
exigir("sexto intento: 429 con `verified`", estado == 429 and r["verified"] is False, r)
print("contrato: en verde")
