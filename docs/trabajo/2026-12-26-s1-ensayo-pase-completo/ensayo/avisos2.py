"""Segunda parte: el aviso al equipo (el trabajo corre cada 5 minutos) y una bandeja con avisos reales."""
from comun import *
d = json.load(open(S + '/pase/ticket.json'))
cu = lambda: int(lib.uno("select count(*) from notificaciones.aviso_interno where rol_destinatario='TICKET_ATENDER'"))
ok('nace un solo aviso para TICKET_ATENDER', cu() == d['n0'] + 1, f"{d['n0']} -> {cu()}")
s, t, b = existente(d['sop'], 'SOPORTE'), existente(d['tes'], 'TESORERIA'), existente(d['b'])
def ve(c): r = c.get('/notificaciones/avisos-internos'); return r, d['tk'] in r.texto or 'TICKET' in r.texto.upper()
r, v = ve(s); ok('soporte lo ve', r.estado == 200 and v, r_(r)); r, v = ve(t); ok('tesoreria no lo ve', r.estado in (200, 403) and not v, r_(r)); r, v = ve(b); ok('una participante no entra', r.estado == 403, r_(r))
u = lib.uno("select usuario_id from notificaciones.notificacion where usuario_id is not null and usuario_id in (select usuario_id from nucleo_financiero.cuenta_billetera) group by 1 order by count(*) desc limit 1", ) or d['b']
p = existente(u); r = p.get('/bandeja'); its = r.cuerpo.get('items', []); n = r.cuerpo.get('sinLeerDeCuenta'); ok('bandeja con avisos', r.estado == 200 and its, f'{r_(r)}, {len(its)} avisos, sin leer {n}')
if its:
    sl = [i for i in its if not (i.get('leido') or i.get('leidoEn'))]; print('  trae', sorted(its[0])); q = (sl or its)[0]['avisoId']
    r = b.post(f'/bandeja/{q}/leido', None, ''); ok('otra persona no lo marca', r.estado == 404, r_(r))
    r = p.post(f'/bandeja/{q}/leido', None, ''); r2 = p.post(f'/bandeja/{q}/leido', None, ''); ok('lo marca leido, dos veces', r.estado == r2.estado == 204, r_(r2))
    r = p.post('/bandeja/leidos', {'hasta': time.strftime('%Y-%m-%dT%H:%M:%SZ', time.gmtime())}, ''); z = p.get('/bandeja'); ok('todo leido', r.estado in (200, 204) and z.cuerpo.get('sinLeerDeCuenta') == 0, f"{r_(r)}, quedan {z.cuerpo.get('sinLeerDeCuenta')}")
fin('avisos, segunda parte')
