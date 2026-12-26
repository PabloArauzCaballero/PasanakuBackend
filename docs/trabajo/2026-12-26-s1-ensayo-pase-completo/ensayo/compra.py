"""Compra a un negocio, codigo de entrega, cobro del negocio y negativos."""
from comun import *
from decimal import Decimal
SOC = '5a5d0000-0000-4000-8000-0000000000a1'
mundo.tipo_de_cambio_sintetico()
a, x = mundo.persona('ICO', 'PARTICIPANTE', 'Compradora'), mundo.persona('ICX', 'PARTICIPANTE', 'Ajena'); armar(a, x)
cta = lib.abrir_billetera(a.id); lib.abrir_billetera(x.id); mundo.fondear_por_libro(cta, Decimal('1000.00'))
r = a.get('/publicidad/catalogo?limite=50'); items = (r.cuerpo or {}).get('items', []); ok('catalogo de la tienda', r.estado == 200 and items, f'{r_(r)}, {len(items)} ofertas')
mias = [i for i in items if (i['aliado'].get('socioId') or i['aliado'].get('id') or i['aliado'].get('socioComercialId')) == SOC and Decimal(i['precio']['monto']) <= 900]
if not mias: print('  aliado trae', sorted(items[0]['aliado'])); fin('compra: sin oferta del socio de prueba')
p = mias[0]; pub, precio = p['publicacionId'], p['precio']['monto']; print('  precio', precio)
foto = lambda: lib.psql("select (select count(*) from publicidad.compra_a_aliado where comprada_por=%s and estado<>'RECHAZADA'),(select count(*) from nucleo_financiero.retencion_saldo where cuenta_billetera_id=%s)", a.id, cta, comprobar=False)
d = a.post('/billetera/compras/destino', {'publicacionId': pub, 'socioComercialId': SOC}, ''); ok('a que se ata la confirmacion', d.estado == 200, r_(d)); dest = (d.cuerpo or {}).get('destinoDeConfirmacion')
base = {'publicacionId': pub, 'cuentaBilleteraId': cta, 'montoEsperado': {'monto': precio, 'moneda': 'BOB'}}
antes = lib.saldo_del_libro(cta); r = a.post('/publicidad/compras', base); ok('sin confirmar no compra ni aparta saldo', r.estado == 422 and r.codigo == 'AP-CU13-12' and lib.retenido_vigente(cta) == 0, r_(r))
key = lib.clave(); lig = dict(cuentaBilleteraId=cta, instrumentoDestinoId=dest, monto=precio, moneda='BOB', claveIdempotencia=key)
ev, v = evidencia(a, proposito='COMPRA', ligadura=lig)
if not ev: print('  ', r_(v))
ok('segundo factor de la compra', bool(ev), r_(v))
otra = a.post('/publicidad/compras', {**base, 'evidenciaMfa': ev}); ok('la confirmacion no sirve para otra operacion', otra.estado == 422, r_(otra))
r = a.post('/publicidad/compras', {**base, 'evidenciaMfa': ev}, key); ok('compra', r.estado == 201 and r.cuerpo.get('estado') == 'RETENIDA', f"{r_(r)} {(r.cuerpo or {}).get('estado')}")
if r.estado != 201: libro(); fin('compra')
c = r.cuerpo['compraId']; r2 = a.post('/publicidad/compras', {**base, 'evidenciaMfa': ev}, key); ok('misma clave: la misma compra', r2.cuerpo.get('compraId') == c, r_(r2))
ok('queda apartado una sola vez', lib.retenido_vigente(cta) == Decimal(precio), lib.retenido_vigente(cta))
r = x.post(f'/publicidad/compras/{c}/codigo-de-entrega', None, ''); ok('otra persona no saca el codigo', r.estado == 404, r_(r))
r = a.post(f'/publicidad/compras/{c}/codigo-de-entrega', None, ''); ok('codigo de entrega', r.estado == 201, r_(r)); cod = r.cuerpo.get('codigo', '00000000')
uid = lib.uno("select usuario_id from publicidad.representante_socio_comercial where socio_comercial_id=%s and rol='ADMIN' and estado='ACTIVO' limit 1", SOC); s = existente(uid)
ent = f'/socios/{SOC}/ventas/{c}/entrega'; malo = f'{(int(cod) + 1) % 10**8:08d}'
r = s.post(ent, {'codigo': malo}); ok('codigo equivocado', r.estado == 422 and r.codigo == 'AP-CU167-02', r_(r))
r = a.post(ent, {'codigo': cod}); ok('quien compro no puede cobrar por el negocio', r.estado in (403, 404), r_(r))
k2 = lib.clave(); r = s.post(ent, {'codigo': cod}, k2); ok('el negocio entrega y cobra', r.estado == 200, r_(r))
r = s.post(ent, {'codigo': cod}, k2); ok('repetido: la misma respuesta', r.estado == 200, r_(r))
e = lib.uno("select estado from publicidad.compra_a_aliado where id=%s", c); ok('la compra queda PAGADA', e == 'PAGADA', e)
ok('sale el precio exacto, una vez', antes - lib.saldo_del_libro(cta) == Decimal(precio) and lib.retenido_vigente(cta) == 0, f'saldo {antes} -> {lib.saldo_del_libro(cta)}')
for t in lib.psql("select t.tipo, m.sentido, m.monto from nucleo_financiero.movimiento_billetera m join nucleo_financiero.transaccion_billetera t on t.id=m.transaccion_id where t.id in (select transaccion_id from nucleo_financiero.movimiento_billetera where cuenta_billetera_id=%s) and t.tipo<>'RECARGA' order by t.ocurrida_en,m.orden", cta): print('   ', *t, sep=' | ')
libro(); fin('compra')
