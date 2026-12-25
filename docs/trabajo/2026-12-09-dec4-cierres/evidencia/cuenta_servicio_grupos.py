# Andamiaje de base descartable (regla 65): cuenta sintetica SERVICIO_GRUPOS para que grupos lea etapas de transparencia.
"""Cuenta de servicio SINTETICA de entregas (rol SERVICIO_GRUPOS) en la base local descartable. Secretos en scratchpad."""
import os
import base64, json, pathlib, secrets, subprocess
from argon2.low_level import hash_secret, Type
sys_path_hack=None
import sys; sys.path.insert(0,'/home/user/PasanakuBackend/docs/trabajo/2026-12-01-ejec4-portal-ciclo/ensayo')
import operadores
SP = pathlib.Path(os.environ.get('ENSAYO_DIR', '/tmp/ensayo-ejec4'))  # secretos y logs: FUERA del repo
SP.mkdir(parents=True, exist_ok=True)
clave = 'Servicio-' + secrets.token_hex(10)
sal = secrets.token_bytes(16)
h = hash_secret((clave + 'pimienta-local-no-es-la-de-produccion').encode(), sal, time_cost=3, memory_cost=65536, parallelism=2, hash_len=32, type=Type.ID).decode()
semilla = base64.b32encode(secrets.token_bytes(20)).decode().rstrip('=')
sql = f"""
INSERT INTO identidad.usuario (codigo_publico, nombres, apellidos, telefono_e164, estado, nivel_kyc, idioma, zona_horaria, fecha_registro, fecha_nacimiento)
VALUES ('USR000098','Servicio','Grupos (ensayo local, sintetico)','+59172100002','ACTIVO','COMPLETO','es-BO','America/La_Paz', now(), DATE '1990-01-01')
ON CONFLICT (codigo_publico) DO NOTHING;
INSERT INTO identidad.credencial_acceso (usuario_id, hash_contrasena, algoritmo, parametros_kdf, requiere_cambio, cambiada_en)
SELECT id, '{h}', 'argon2id', '{{"m":65536,"t":3,"p":2}}'::jsonb, false, now() FROM identidad.usuario WHERE codigo_publico='USR000098'
ON CONFLICT (usuario_id) DO UPDATE SET hash_contrasena = EXCLUDED.hash_contrasena, cambiada_en = now();
INSERT INTO identidad.asignacion_rol (usuario_id, rol_id, ambito, otorgada_por, otorgada_en)
SELECT u.id, r.id, 'GLOBAL', (SELECT id FROM identidad.usuario WHERE codigo_publico='USR000091'), now()
FROM identidad.usuario u, identidad.rol r WHERE u.codigo_publico='USR000098' AND r.codigo='SERVICIO_GRUPOS'
AND NOT EXISTS (SELECT 1 FROM identidad.asignacion_rol a WHERE a.usuario_id=u.id AND a.rol_id=r.id);
DELETE FROM identidad.factor_mfa f USING identidad.usuario u WHERE u.id=f.usuario_id AND u.codigo_publico='USR000098';
INSERT INTO identidad.factor_mfa (usuario_id, tipo, secreto_cifrado, version_llave, activo, es_principal, confirmado_en)
SELECT id, 'TOTP', '{operadores.cifrar(semilla)}', 1, true, true, now() FROM identidad.usuario WHERE codigo_publico='USR000098';
"""
r = subprocess.run(['docker','exec','-i','aportaya-postgres','psql','-U','pasanaku','-d','pasanaku','-v','ON_ERROR_STOP=1'], input=sql, text=True, capture_output=True)
print(r.stdout.strip(), r.stderr.strip()[:500])
(SP/'servicio_grupos.json').write_text(json.dumps({'telefono':'+59172100002','clave':clave,'semilla':semilla}))
