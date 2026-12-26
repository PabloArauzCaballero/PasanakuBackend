"""entrega.py <vieja|nueva> <n de periodo>: cuotas pagadas con saldo -> pozo completo -> pago automatico contra el banco SIMULADO."""
import sys, os, json
version, k = sys.argv[1], int(sys.argv[2])
from comun import *
from decimal import Decimal
F = S + '/pase/entrega.json'
if k == 1:
    e = mundo.armar_elenco(2)                       # dos participantes y el comprador: tres cupos
    mundo.con_billeteras(e, '1000.00')
    g = mundo.sembrar_grupo(e, '100.00', periodos=3, abiertos=1)
    gente = [*e.participantes, e.comprador]
    for i in range(3):                              # el sorteo, que publica grupos, va sembrado
        lib.psql("INSERT INTO entregas.turno_del_grupo (turno_id,grupo_id,periodo_id,cupo_id,titular_participante_id,titular_usuario_id,version) VALUES (%s,%s,%s,%s,%s,%s,1)",
                 g.turnos[i], g.id, g.periodos[i], g.cupos[i], g.participantes[i], gente[i].id)
        doc = f"9{secrets.randbelow(10**7):07d}"; mundo.documento_del_titular(gente[i].id, doc)
        cta = mundo.cuenta_destino_sembrada(gente[i].id, 'Persona Sintetica', doc)
        lib.psql("UPDATE entregas.cuenta_bancaria_beneficiario SET estado_verificacion='VERIFICADA', verificada_en=now()-interval '2 days', bloqueada_hasta=NULL, verificacion_ref='SINTETICA' WHERE id=%s", cta)
    json.dump({'grupo': g.id, 'periodos': g.periodos, 'turnos': g.turnos, 'gente': [c.id for c in gente], 'admin': e.admin.id, 'billeteras': [e.billeteras[c.codigo] for c in gente], 'bolsa': g.billetera}, open(F, 'w'))
d = json.load(open(F)); per, tur = d['periodos'][k-1], d['turnos'][k-1]
lib.psql("UPDATE grupos.periodo SET estado='ABIERTO', fecha_inicio=least(fecha_inicio,current_date), fecha_limite_pago=current_date+1, fecha_fin_gracia=current_date+4 WHERE id=%s", per)
adm = existente(d['admin'], 'ADMIN_PLATAFORMA')
r = adm.post(f'/aportes/periodos/{per}/obligaciones'); ok('cuotas del periodo', r.estado in (200, 201), r_(r))
antes_asiento = lib.numero("select coalesce(max(numero),0) from nucleo_financiero.asiento_contable")
for i, uid in enumerate(d['gente']):
    c = existente(uid); o = lib.uno("select o.id from aportes.obligacion_aporte o join grupos.participante p on p.id=o.participante_id where o.periodo_id=%s and p.usuario_id=%s", per, uid)
    key = lib.clave(); r = c.post(f'/aportes/obligaciones/{o}/pago-con-saldo', {}, key); ok(f'paga la cuota {i+1}', r.estado in (200, 201), r_(r))
    if i == 0:
        r2 = c.post(f'/aportes/obligaciones/{o}/pago-con-saldo', {}, key)
        n = lib.uno("select count(*) from aportes.pago where obligacion_id=%s", o); ok('misma clave otra vez: un solo pago', n == '1' and r2.estado in (200, 201), f'{r_(r2)}, pagos {n}')
def est(): return lib.uno("select estado from entregas.entrega_fondo where turno_id=%s", tur)
try: lib.esperar(lambda: est() == 'ENTREGADA', tope_s=100, cada_s=3, que='entrega pagada')
except Exception: pass
ok('la entrega llega a ENTREGADA', est() == 'ENTREGADA', est())
f = lib.psql("select e.estado, e.fecha_entrega is not null, e.monto_efectivamente_entregado, o.estado, o.monto, o.acreditada_en is not null, e.id, o.id, e.fecha_entrega is not distinct from o.acreditada_en from entregas.entrega_fondo e left join entregas.orden_desembolso o on o.entrega_id=e.id where e.turno_id=%s", tur)
for x in f: print('  entrega', x[0], '| tiene fecha', x[1], '| monto entregado', x[2], '| orden', x[3], x[4], '| acreditada', x[5], '| misma fecha que la orden', x[8])
if f:
    ok('una sola orden', len(f) == 1, len(f))
    if version == 'nueva': ok('con fecha y monto (304)', f[0][1] == 't' and Decimal(f[0][2]) == Decimal(f[0][4]) > 0)
    else: ok('version vieja: queda sin fecha ni monto (lo que arregla la 304)', f[0][1] == 'f' and Decimal(f[0][2]) == 0)
print('  asientos de este periodo:')
for a in lib.psql("select a.numero, a.origen_tipo, left(regexp_replace(a.glosa,'[0-9a-f-]{36}','<id>','g'),50), c.codigo, sum(m.debe), sum(m.haber) from nucleo_financiero.asiento_contable a join nucleo_financiero.movimiento_contable m on m.asiento_id=a.id join nucleo_financiero.cuenta_contable c on c.id=m.cuenta_id where a.numero>%s group by 1,2,3,4 order by 1,5 desc", antes_asiento, comprobar=False): print('   ', *a, sep=' | ')
print('  saldo de la bolsa del grupo', lib.saldo_del_libro(d['bolsa'])); libro(); fin('entrega ' + version)
