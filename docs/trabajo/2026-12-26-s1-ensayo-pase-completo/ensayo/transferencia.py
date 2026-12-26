"""Transferencia por alias con su segundo factor (freno encendido) y sin el."""
from comun import *
from decimal import Decimal
mundo.tipo_de_cambio_sintetico(); a, b = mundo.persona('ITR', 'PARTICIPANTE', 'Origen'), mundo.persona('ITR', 'PARTICIPANTE', 'Destino'); armar(a, b)
o, d = lib.abrir_billetera(a.id), lib.abrir_billetera(b.id); mundo.fondear_por_libro(o, Decimal('500.00'))
g = mundo.grupo_de_admision(a, b); al = 'ensayo' + uuid.uuid4().hex[:6]; lib.psql("update grupos.participante set alias=%s where grupo_id=%s and usuario_id=%s", al, g, b.id)
des = {'tipo': 'ALIAS', 'valor': al}; body = {'cuentaOrigenId': o, 'destino': des, 'monto': {'monto': '50.00', 'moneda': 'BOB'}, 'concepto': 'Ensayo'}
r = a.post('/billetera/transferencias', body); ok('sin confirmar no transfiere', r.estado == 422 and lib.saldo_del_libro(o) == 500, r_(r))
q = a.post('/billetera/transferencias/destino', des, '')
ok('a que se ata', q.estado == 200, r_(q)); key = lib.clave()
ev, v = evidencia(a, proposito='TRANSFERENCIA', ligadura=dict(cuentaBilleteraId=o, instrumentoDestinoId=(q.cuerpo or {}).get('destinoDeConfirmacion'), monto='50.00', moneda='BOB', claveIdempotencia=key)); ok('segundo factor', bool(ev), r_(v))
r = a.post('/billetera/transferencias', {**body, 'evidenciaMfa': ev}, key); r2 = a.post('/billetera/transferencias', {**body, 'evidenciaMfa': ev}, key)
ok('transfiere', r.estado in (200, 201), r_(r)); ok('misma clave: una sola vez', r2.estado in (200, 201) and lib.saldo_del_libro(o) == 450 and lib.saldo_del_libro(d) == 50, f'{r_(r2)} {lib.saldo_del_libro(o)} {lib.saldo_del_libro(d)}')
libro(); fin('transferencia')
