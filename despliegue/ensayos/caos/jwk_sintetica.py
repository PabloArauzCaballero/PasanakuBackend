#!/usr/bin/env python3
"""Imprime una clave RSA SINTETICA en formato JWK (privada) para el ensayo de caos. Usa openssl; no necesita librerias."""
import base64
import json
import re
import subprocess
import uuid

pem = subprocess.run(["openssl", "genrsa", "2048"], capture_output=True, check=True).stdout
texto = subprocess.run(["openssl", "rsa", "-text", "-noout"], input=pem, capture_output=True, check=True).stdout.decode()


def campo(nombre: str) -> str:
    bloque = re.search(rf"^{nombre}:\n((?:\s+[0-9a-f:]+\n)+)", texto, re.M).group(1)
    crudo = bytes.fromhex(re.sub(r"[\s:]", "", bloque)).lstrip(b"\x00")
    return base64.urlsafe_b64encode(crudo).rstrip(b"=").decode()


e = int(re.search(r"publicExponent: (\d+)", texto).group(1))
print(json.dumps({
    "kty": "RSA", "kid": "caos-" + uuid.uuid4().hex[:8], "use": "sig", "alg": "RS256",
    "n": campo("modulus"), "e": base64.urlsafe_b64encode(e.to_bytes(3, "big")).rstrip(b"=").decode(),
    "d": campo("privateExponent"), "p": campo("prime1"), "q": campo("prime2"),
    "dp": campo("exponent1"), "dq": campo("exponent2"), "qi": campo("coefficient"),
}, separators=(",", ":")))
