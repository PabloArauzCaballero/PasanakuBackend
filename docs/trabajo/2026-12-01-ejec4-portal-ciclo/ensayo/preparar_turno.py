#!/usr/bin/env python3
"""Deja el grupo demo de las semillas de dev (GRP-DEMO-01, SINTÉTICO) listo para la mesa de entrega. Idempotente.

- Fondea por API real los periodos 2 (pozo completo) y 3 (con pendiente): repetir devuelve el mismo fondeo (200).
- Verifica la cuenta de destino del beneficiario del periodo 2 (CU-18, como su titular USR000002); repetir no cambia nada.
- Con `--para-reejecutar`: además Riesgos (USR000009) autoriza la entrega del periodo 2 y Tesorería emite su orden, el
  estado que dejan A y B. Es lo que necesitan C y D cuando se corren solos (sin A y B antes).
Imprime solo códigos de estado e identificadores. Requiere levantar.sh corrido antes.
"""
import hashlib
import sys
import api
from entorno import ids

I = ids()
t = api.token('USR000008')
for n in ('2', '3'):
    c = {**I[f'fondeo{n}'], 'metodoDesembolso': 'TRANSFERENCIA_BANCARIA', 'fechaProgramada': '2026-12-15'}
    s, r = api.llamar('entregas', 'POST', '/entregas/pozo-completo', c, t, {'Idempotency-Key': api.nueva_clave()})
    print(f'fondeo periodo {n}:', s, {k: r.get(k) for k in ('entregaId', 'estado', 'esNuevo', 'codigo') if isinstance(r, dict)})
base = {'telefonoE164': '+59171000002', 'credencial': api.SEC['clave'], 'huellaDispositivo': hashlib.md5(b'USR000002').hexdigest(), 'plataforma': 'ANDROID'}
s, r = api.llamar('identidad', 'POST', '/sesiones', base)
s, r = api.llamar('entregas', 'POST', f"/cuentas-bancarias/{I['cuenta']}/verificacion", {'metodo': 'MICRODEPOSITO'}, r['tokenAcceso'])
print('verificar cuenta del beneficiario:', s)

if '--para-reejecutar' in sys.argv:
    entrega = ids()['entregas']['2']
    s, r = api.llamar('entregas', 'POST', f'/entregas/{entrega}/autorizacion', None, api.token('USR000009'))
    print('autorizar (Riesgos):', s, r.get('codigo') if isinstance(r, dict) else '')
    orden = {'entregaId': entrega, 'proveedorId': I['proveedor'], 'cuentaDestinoId': I['cuenta'], 'glosa': 'Entrega del turno (ensayo local)', 'saldoRetenido': True}
    s, r = api.llamar('entregas', 'POST', '/desembolsos', orden, t, {'Idempotency-Key': api.nueva_clave()})
    print('emitir orden (Tesorería):', s, r.get('codigo') or r.get('estado') if isinstance(r, dict) else '')
