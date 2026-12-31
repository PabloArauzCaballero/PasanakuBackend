#!/usr/bin/env python3
"""Un operador SINTETICO por cargo de personal (y un segundo de algunos, para las tareas entre dos).
Deja telefono, clave y semilla en $CICLO_SECRETOS/cargos.json (fuera del repo, modo 600)."""
import json
import os
from comun import c, preparar

CARGOS = [f for (f,) in c.sql("""SELECT codigo FROM identidad.rol WHERE codigo NOT LIKE 'SERVICIO%'
 AND codigo NOT IN ('ORGANIZADOR','PARTICIPANTE','ANUNCIANTE') ORDER BY codigo""")]
DOBLES = ["ADMIN_PLATAFORMA", "TESORERIA", "CONTABILIDAD", "RESPONSABLE_RIESGOS", "OFICIAL_CUMPLIMIENTO", "FINANCE_MANAGER"]
pedidos = [(cargo, cargo) for cargo in CARGOS] + [(f"{cargo}#2", cargo) for cargo in DOBLES]
ops = {alias: (f"OPC{n:03d}", f"+5910000{9400 + n}", cargo) for n, (alias, cargo) in enumerate(pedidos)}
prep = preparar(ops)
salida = {alias: {"telefono": tel, "clave": prep["clave"], "semilla": semilla, "cargo": ops[alias][2], "codigo": ops[alias][0]}
          for alias, (tel, semilla) in prep["ops"].items()}
ruta = c.SECRETOS / "cargos.json"
ruta.write_text(json.dumps(salida))
os.chmod(ruta, 0o600)
print(f"{len(CARGOS)} cargos, {len(salida)} operadores")
