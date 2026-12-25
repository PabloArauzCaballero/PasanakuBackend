#!/usr/bin/env python3
"""Imprime los `export` de OP_* (operadores con TOTP, secretos de $ENSAYO_DIR) y MESA_* (ids derivados de la base por
claves naturales: GRP-DEMO-01, número de periodo, código de usuario y de proveedor). Las semillas generan ids al sembrar.

    eval "$(python3 entorno.py)"
"""
import json, subprocess
from lanzar import SP

SQL = """
WITH g AS (SELECT id FROM grupos.grupo WHERE codigo_publico = 'GRP-DEMO-01'),
t AS (SELECT p.numero, p.id periodo, t.id turno, c.id cupo, c.participante_id benef FROM grupos.periodo p
      JOIN grupos.turno t ON t.periodo_id = p.id JOIN grupos.cupo c ON c.id = t.cupo_id WHERE p.grupo_id = (SELECT id FROM g))
SELECT json_build_object(
  'grupo', (SELECT id FROM g),
  'turnos', (SELECT json_object_agg(numero, json_build_object('periodoId', periodo, 'turnoId', turno, 'cupoId', cupo, 'beneficiarioId', benef)) FROM t),
  'entregas', (SELECT json_object_agg(t.numero, e.id) FROM t JOIN entregas.entrega_fondo e ON e.turno_id = t.turno),
  'cuenta', (SELECT cb.id FROM entregas.cuenta_bancaria_beneficiario cb JOIN identidad.usuario u ON u.id = cb.usuario_id WHERE u.codigo_publico = 'USR000002' LIMIT 1),
  'proveedor', (SELECT id FROM aportes.proveedor_pago WHERE codigo = 'ACH_INTERBANCARIA'))
"""


def ids() -> dict:
    out = subprocess.run(['docker', 'exec', '-i', 'aportaya-postgres', 'psql', '-U', 'pasanaku', '-d', 'pasanaku', '-At', '-c', SQL],
                         capture_output=True, text=True, check=True).stdout.strip()
    d = json.loads(out)
    f = lambda n: {'grupoId': d['grupo'], **d['turnos'][n]}
    return {'fondeo2': f('2'), 'fondeo3': f('3'), 'fondeo4': f('4'), 'entregas': d['entregas'] or {}, 'cuenta': d['cuenta'], 'proveedor': d['proveedor']}


if __name__ == '__main__':
    I = ids()
    sec = json.loads((SP / 'operadores.json').read_text())
    for c, pre in (('07', 'OP_CUM'), ('08', 'OP_TES'), ('09', 'OP_RIE'), ('91', 'OP_ADM')):
        (SP / f'semilla-{c}.txt').write_text(sec['semillas'][f'USR0000{c}'])
        print(f"export {pre}_CORREO='+591710000{c}' {pre}_CLAVE='{sec['clave']}' {pre}_SEMILLA_ARCHIVO='{SP}/semilla-{c}.txt'")
    j = lambda o: json.dumps(o, separators=(',', ':'))
    print(f"export MESA_FONDEO_JSON='{j(I['fondeo2'])}' MESA_FONDEO_CON_PENDIENTE_JSON='{j(I['fondeo3'])}' MESA_FONDEO_SIN_RECAUDO_JSON='{j(I['fondeo4'])}'")
    print(f"export MESA_ENTREGA='{I['entregas'].get('2', '')}' MESA_ENTREGA_BLOQUEADA='{I['entregas'].get('3', '')}'")
    print(f"export MESA_CUENTA='{I['cuenta']}' MESA_CUENTA_INEXISTENTE='00000000-0000-4000-8000-00000000dead' MESA_PROVEEDOR='{I['proveedor']}'")
