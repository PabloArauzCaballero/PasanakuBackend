"""
Segundo factor de los usuarios SINTETICOS del ensayo. La biblioteca de integracion entraba con el codigo fijo 000000, que
identidad ya no acepta (IDCU-SEG-004): aca se les enrola un TOTP real, cifrado con la llave MFA del entorno del ensayo, y
se presenta el codigo del paso vigente.
"""
from __future__ import annotations

import base64
import hashlib
import hmac
import os
import struct
import time
import uuid

from cryptography.hazmat.primitives.ciphers.aead import AESGCM


def codigo(semilla: str, paso: int) -> str:
    h = hmac.new(base64.b32decode(semilla), struct.pack(">Q", paso), hashlib.sha1).digest()
    d = h[-1] & 0x0F
    return "%06d" % ((struct.unpack(">I", h[d:d + 4])[0] & 0x7FFFFFFF) % 1_000_000)


def cifrar(texto: str, secreto: str) -> str:
    """Mismo formato que CifradorSimetrico: enc:v1:base64url(iv || AES-256-GCM(texto)), clave = SHA-256(secreto)."""
    iv = os.urandom(12)
    carga = iv + AESGCM(hashlib.sha256(secreto.encode()).digest()).encrypt(iv, texto.encode(), None)
    return "enc:v1:" + base64.urlsafe_b64encode(carga).rstrip(b"=").decode()


def instalar(lib, mundo) -> None:
    original = mundo.sembrar_usuarios

    def sembrar(cuentas):
        original(cuentas)
        version, llave = lib.E["MFA_LLAVES"].split(",")[0].split(":", 1)
        for c in cuentas:
            c.semilla = base64.b32encode(os.urandom(20)).decode()
            lib.psql("UPDATE identidad.factor_mfa SET tipo = 'TOTP', secreto_cifrado = %s, version_llave = %s WHERE usuario_id = %s",
                     cifrar(c.semilla, llave), int(version), c.id)

    def token(self, forzar: bool = False) -> str:
        with self._cerrojo:
            if self._token and not forzar and time.time() < self._vence:
                return self._token
            base = {"telefonoE164": self.telefono, "credencial": self.clave, "plataforma": "WEB",
                    "huellaDispositivo": "int-" + uuid.uuid4().hex[:8]}
            r = None
            for _ in range(2):  # un codigo sirve una vez: si el paso ya se uso, se espera al siguiente
                base["factor"] = {"tipo": "TOTP", "valor": codigo(self.semilla, int(time.time()) // 30)}
                r = lib.http("POST", "/sesiones", base)
                if r.estado == 200:
                    break
                time.sleep(30 - time.time() % 30 + 1)
            if r.estado != 200 or "tokenAcceso" not in r.cuerpo:
                raise RuntimeError(f"no pude abrir sesion de {self.codigo} ({r.estado}): {r.texto[:200]}")
            self._token = r.cuerpo["tokenAcceso"]
            self._vence = time.time() + 600
            return self._token

    mundo.sembrar_usuarios = sembrar
    lib.Cuenta.token = token
