#!/usr/bin/env python3
"""TOTP sintético para el socio de dev SINT-E2E-SOC (misma técnica que operadores.py del ensayo EJEC-4). Secretos en $ENSAYO_DIR."""
import json, os, pathlib, secrets, base64, subprocess, sys
sys.path.insert(0, '../../2026-12-01-ejec4-portal-ciclo/ensayo')
from operadores import cifrar, SP
semilla = base64.b32encode(secrets.token_bytes(20)).decode().rstrip('=')
sql = f"UPDATE identidad.factor_mfa f SET secreto_cifrado='{cifrar(semilla)}', version_llave=1, ultimo_uso_en=NULL FROM identidad.usuario u WHERE u.id=f.usuario_id AND u.codigo_publico='SINT-E2E-SOC' AND f.tipo='TOTP';"
subprocess.run(['docker','exec','-i','aportaya-postgres','psql','-U','pasanaku','-d','pasanaku','-v','ON_ERROR_STOP=1'], input=sql, text=True, check=True)
(SP/'socio-semilla.txt').write_text(semilla); os.chmod(SP/'socio-semilla.txt',0o600)
print('TOTP del socio sintetico listo (semilla en', SP/'socio-semilla.txt', ')')
