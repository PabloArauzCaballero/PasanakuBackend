#!/usr/bin/env python3
"""Asigna un rol a un operador SINTÉTICO por la API real de identidad (step-up ADMIN v2 con TOTP real).
    python3 asignar_rol.py USR000008 COMERCIAL     (actúa USR000091). Reusa el cliente del ensayo EJEC-4."""
import json, subprocess, sys
sys.path.insert(0, '../../2026-12-01-ejec4-portal-ciclo/ensayo')
import api

def psql(q):
    return subprocess.run(['docker', 'exec', 'aportaya-postgres', 'psql', '-U', 'pasanaku', '-d', 'pasanaku', '-At', '-c', q], capture_output=True, text=True, check=True).stdout.strip()

destino, rol = sys.argv[1], sys.argv[2]
uid = psql(f"select id from identidad.usuario where codigo_publico='{destino}'")
rid = psql(f"select id from identidad.rol where codigo='{rol}'")
t = api.token('USR000091')
s, d = api.llamar('identidad', 'POST', '/sesiones/desafios', {'proposito': 'ADMIN', 'audiencia': 'aportaya-identidad', 'acto': 'ASIGNAR_ROL', 'recurso': uid}, t, {'Idempotency-Key': api.nueva_clave()})
print('desafio', s, d.get('codigo') if isinstance(d, dict) else d)
s, e = api.llamar('identidad', 'POST', f"/sesiones/desafios/{d['desafioId']}/verificacion", {'factor': {'tipo': 'TOTP', 'valor': api.codigo('USR000091')}}, t)
print('verificacion', s, e.get('codigo') if isinstance(e, dict) else e)
ev = e.get('evidencia') or e.get('evidenciaMfa') or e.get('token')
s, r = api.llamar('identidad', 'POST', f'/usuarios-internos/{uid}/asignaciones', {'rolId': rid, 'ambito': 'GLOBAL', 'justificacion': 'Prueba E2E real de tableros (sintético)', 'evidenciaMfa': ev}, t, {'Idempotency-Key': api.nueva_clave()})
print('asignacion', s, {k: r.get(k) for k in ('yaExistia', 'requiereMfa', 'codigo', 'mensaje')} if isinstance(r, dict) else r)
