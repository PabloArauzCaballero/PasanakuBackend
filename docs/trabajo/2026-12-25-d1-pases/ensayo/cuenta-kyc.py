#!/usr/bin/env python3
"""Banco de ensayo: crea la cuenta de servicio sintetica de kyc y agrega sus tres variables al entorno del banco. No imprime valores.

  D3_DIR=<carpeta>/d3 <carpeta>/venv/bin/python cuenta-kyc.py <carpeta>/w-nuevo      (despues, recrear kyc)
"""
import base64, os, secrets, sys

sys.path.insert(0, os.path.join(sys.argv[1], "despliegue/ensayos/integracion"))
import lib
import ejercicio as e

if lib.E.get("KYC_SERVICIO_TELEFONO"):
    sys.exit("ya estaba")
c = lib.Cuenta("D1SVCKYC", "SERVICIO_KYC", "Kyc", "+59100009005")
lib.sembrar_usuarios([c])
semilla = base64.b32encode(secrets.token_bytes(20)).decode()
lib.psql("UPDATE identidad.factor_mfa SET secreto_cifrado = %s, version_llave = %s WHERE usuario_id = %s", e.cifrar(semilla), e.VERSION, c.id)
with open(os.path.join(os.environ["D3_DIR"], "entorno.env"), "a") as f:
    f.write(f"\nKYC_SERVICIO_TELEFONO={c.telefono}\nKYC_SERVICIO_CLAVE={c.clave}\nKYC_SERVICIO_TOTP_SEMILLA={semilla}\n")
print("cuenta de kyc lista")
