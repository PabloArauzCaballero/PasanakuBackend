#!/usr/bin/env python3
"""Credencial SINTETICA (Argon2id + pimienta local) para el socio de dev SINT-E2E-SOC, en la base LOCAL descartable.
Misma técnica que cuenta_servicio_publicidad.py. La clave queda en $ENSAYO_DIR/socio-clave.txt (fuera del repo, 0600)."""
import os, pathlib, secrets, subprocess
from argon2.low_level import hash_secret, Type
SP = pathlib.Path(os.environ.get('ENSAYO_DIR', '/tmp/ensayo-ejec4'))
SP.mkdir(parents=True, exist_ok=True)
clave = 'Socio-' + secrets.token_hex(10)
h = hash_secret((clave + 'pimienta-local-no-es-la-de-produccion').encode(), secrets.token_bytes(16), time_cost=3,
                memory_cost=65536, parallelism=2, hash_len=32, type=Type.ID).decode()
sql = f"""
INSERT INTO identidad.credencial_acceso (usuario_id, hash_contrasena, algoritmo, parametros_kdf, requiere_cambio, cambiada_en)
SELECT id, '{h}', 'argon2id', '{{"m":65536,"t":3,"p":2}}'::jsonb, false, now() FROM identidad.usuario WHERE codigo_publico='SINT-E2E-SOC'
ON CONFLICT (usuario_id) DO UPDATE SET hash_contrasena = EXCLUDED.hash_contrasena, cambiada_en = now();
"""
r = subprocess.run(['docker', 'exec', '-i', 'aportaya-postgres', 'psql', '-U', 'pasanaku', '-d', 'pasanaku', '-v', 'ON_ERROR_STOP=1'],
                   input=sql, text=True, capture_output=True, check=True)
print(r.stdout.strip())
(SP / 'socio-clave.txt').write_text(clave); os.chmod(SP / 'socio-clave.txt', 0o600)
print('credencial del socio sintetico lista (clave en', SP / 'socio-clave.txt', ')')
