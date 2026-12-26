"""Bandeja de la app, aviso de ticket vencido por permiso, invitar por numero y anular."""
from comun import *
a, b, x = [mundo.persona('IAV', 'PARTICIPANTE', n) for n in ('Una', 'Dos', 'Tres')]
sop, tes = mundo.persona('ISO', 'SOPORTE', 'Soporte'), mundo.persona('ITE', 'TESORERIA', 'Tesoreria'); armar(a, b, x, sop, tes)
print('--- invitar por numero y anular'); g = mundo.grupo_de_admision(a, x)
inv = {'telefonoInvitado': b.telefono, 'nombreSugerido': 'Ensayo', 'canal': 'ENLACE'}
r = b.post(f'/grupos/{g}/invitaciones', inv); ok('quien no administra no invita', r.estado in (403, 404, 422), r_(r))
r = a.post(f'/grupos/{g}/invitaciones', inv); ok('invita por numero', r.estado == 201, r_(r)); q = r.cuerpo or {}; i = q.get('invitacionId') or q.get('id'); print('  trae', sorted(q))
tid = q.get('tokenId') or (lib.uno("select token_id from grupos.invitacion where id=%s", i) if i else None); en = {'tokenId': tid, 'token': q.get('token')}
if q.get('token'): r = b.post('/grupos/invitaciones/enlace/consultar', en, ''); ok('la invitada ve la invitacion', r.estado == 200, r_(r))
r = b.post(f'/grupos/{g}/invitaciones/{i}/revocacion'); ok('otra persona no la anula', r.estado in (403, 404, 422), r_(r))
r = a.post(f'/grupos/{g}/invitaciones/{i}/revocacion'); ok('la anula', r.estado == 204, r_(r))
r = a.post(f'/grupos/{g}/invitaciones/{i}/revocacion'); ok('anular de nuevo no falla', r.estado == 204, r_(r))
if q.get('token'): r = b.post('/grupos/invitaciones/enlace/consultar', en, ''); ok('el enlace anulado ya no sirve', r.estado >= 400, r_(r))
print('  estado', lib.psql("select estado from grupos.invitacion where id=%s", i))
print('--- ticket vencido')
t = {'idCliente': str(uuid.uuid4()), 'categoria': 'OTRO', 'asunto': 'Ensayo', 'descripcion': 'Ticket sintetico del ensayo'}
r = b.post('/conversaciones/soporte/tickets', t); ok('abre un ticket', r.estado == 201, r_(r))
r2 = b.post('/conversaciones/soporte/tickets', t); ok('repetido: el mismo', r2.estado == 200, r_(r2))
tk = lib.uno("select id from conversaciones.ticket_atencion where persona_id=%s", b.id)
n0 = int(lib.uno("select count(*) from notificaciones.aviso_interno where rol_destinatario='TICKET_ATENDER'"))
lib.psql("update conversaciones.ticket_atencion set vence_primera_respuesta_en=now()-interval '1 hour', proximo_vencimiento_en=now()-interval '1 hour' where id=%s", tk)
json.dump({'b': b.id, 'sop': sop.id, 'tes': tes.id, 'n0': n0, 'tk': tk}, open(S + '/pase/ticket.json', 'w'))
print('--- bandeja'); r = b.get('/bandeja'); its = (r.cuerpo or {}).get('items', []); ok('abre la bandeja', r.estado == 200, f"{r_(r)}, {len(its)} avisos, sin leer {(r.cuerpo or {}).get('sinLeerDeCuenta')}"); print('  trae', sorted(r.cuerpo or {}))
r = tes.get('/bandeja'); ok('personal interno no tiene bandeja de la app', r.estado == 403, r_(r))
r = b.post('/bandeja/' + str(uuid.uuid4()) + '/leido', None, ''); ok('un aviso que no es suyo', r.estado == 404, r_(r))
fin('avisos, primera parte')
