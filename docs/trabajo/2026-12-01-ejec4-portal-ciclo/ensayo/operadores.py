#!/usr/bin/env python3
"""Operadores SINTETICOS para la base local descartable: clave (via scripts/clave_dev.py) + TOTP nuevo cifrado con la
llave local de MFA (`MFA_LLAVES` de despliegue/compose/servicios.yml). Secretos solo en este scratchpad; nunca en el repo.
"""
import base64, hashlib, json, os, pathlib, secrets, subprocess

SP = pathlib.Path(os.environ.get('ENSAYO_DIR', '/tmp/ensayo-ejec4'))  # secretos y logs: FUERA del repo
SP.mkdir(parents=True, exist_ok=True)
LLAVE_MFA = 'llave-local-mfa-no-es-la-de-produccion-0001'
CUENTAS = ['USR000007', 'USR000008', 'USR000009', 'USR000091']
from cryptography.hazmat.primitives.ciphers.aead import AESGCM


def cifrar(texto: str) -> str:
    iv = secrets.token_bytes(12)
    carga = AESGCM(hashlib.sha256(LLAVE_MFA.encode()).digest()).encrypt(iv, texto.encode(), None)
    return 'enc:v1:' + base64.urlsafe_b64encode(iv + carga).decode().rstrip('=')


def main():
    clave = 'Ensayo-' + secrets.token_hex(8)
    subprocess.run(['python3', 'scripts/clave_dev.py'], cwd=str(pathlib.Path(__file__).resolve().parents[4]), env={**os.environ, 'CLAVE_DEV': clave}, check=True)
    semillas = {}
    sql = []
    for c in CUENTAS:
        semilla = base64.b32encode(secrets.token_bytes(20)).decode().rstrip('=')
        semillas[c] = semilla
        sql.append(f"UPDATE identidad.factor_mfa f SET secreto_cifrado = '{cifrar(semilla)}', version_llave = 1, ultimo_uso_en = NULL "
                   f"FROM identidad.usuario u WHERE u.id = f.usuario_id AND u.codigo_publico = '{c}' AND f.tipo = 'TOTP';")
    r = subprocess.run(['docker', 'exec', '-i', 'aportaya-postgres', 'psql', '-U', 'pasanaku', '-d', 'pasanaku', '-v', 'ON_ERROR_STOP=1'],
                       input='\n'.join(sql), text=True, capture_output=True, check=True)
    print(r.stdout.strip())
    (SP / 'operadores.json').write_text(json.dumps({'clave': clave, 'semillas': semillas}))
    os.chmod(SP / 'operadores.json', 0o600)
    print('operadores listos:', ', '.join(CUENTAS), '(secretos en scratchpad/operadores.json)')


if __name__ == '__main__':
    main()
