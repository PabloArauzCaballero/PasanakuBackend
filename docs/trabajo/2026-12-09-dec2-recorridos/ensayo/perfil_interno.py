#!/usr/bin/env python3
"""Ensayo LOCAL descartable (dec3): da perfil interno (identidad.usuario_interno) a operadores SINTETICOS que ya existen
con clave y TOTP (operadores.py), para que la API real de asignacion de roles (AP-CU08-10) los acepte.
    python3 perfil_interno.py USR000008 [USR000009 ...]
Es andamiaje del ensayo, no un arreglo de datos: la base es descartable y el alta real de operadores (POST /usuarios-internos)
no enrola TOTP (DECISION_REQUIRED de recorrido-real-local). Nada de esto va a dev/test/produccion."""
import subprocess, sys

for c in sys.argv[1:]:
    q = (f"insert into identidad.usuario_interno(usuario_id, departamento, cargo) select id, 'Ensayo local', 'Operador sintetico' "
         f"from identidad.usuario where codigo_publico='{c}' and not exists (select 1 from identidad.usuario_interno i where i.usuario_id=identidad.usuario.id)")
    print(c, subprocess.run(['docker', 'exec', 'aportaya-postgres', 'psql', '-U', 'pasanaku', '-d', 'pasanaku', '-At', '-c', q],
                            capture_output=True, text=True, check=True).stdout.strip())
