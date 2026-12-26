from comun import *
d = json.load(open(S + '/pase/ticket.json')); ids = [x[0] for x in lib.psql("select id from notificaciones.aviso_interno where rol_destinatario='TICKET_ATENDER'")]
ok('sigue habiendo un solo aviso', len(ids) == 1, len(ids))
for u, rol, debe in ((d['sop'], 'SOPORTE', True), (d['tes'], 'TESORERIA', False)):
    t = existente(u, rol).get('/notificaciones/avisos-internos').texto; ok(f'{rol}: el aviso exacto {"esta" if debe else "no esta"}', any(i in t for i in ids) == debe)
fin('aviso exacto')
