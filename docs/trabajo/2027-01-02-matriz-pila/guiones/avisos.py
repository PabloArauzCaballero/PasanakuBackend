#!/usr/bin/env python3
"""Avisos de la app y preferencias de chat: el limite y los errores."""
from base import c, ver, cierto, fin, preparar, persona, nueva

prep = preparar({})
yo, otra = persona(prep, "USR000002"), persona(prep, "USR000003")

ver("bandeja", c.http("GET", "/bandeja", yo), 200)
ver("limite minimo (1)", c.http("GET", "/bandeja?limite=1", yo), 200)
ver("limite maximo (100)", c.http("GET", "/bandeja?limite=100", yo), 200)
ver("pasado del maximo (101)", c.http("GET", "/bandeja?limite=101", yo), 400)
ver("limite cero", c.http("GET", "/bandeja?limite=0", yo), 400)
ver("cursor a medias", c.http("GET", "/bandeja?antesDeId=" + nueva(), yo), 422, "AP-CU184-02")
ver("sin sesion", c.http("GET", "/bandeja"), 401)
ver("marcar uno que no existe", c.http("POST", f"/bandeja/{nueva()}/leido", yo), 404)
ver("marcar hasta: falta la fecha", c.http("POST", "/bandeja/leidos", yo, {}), 400)
for vez in (1, 2):
    ver(f"marcar todos hasta hoy, vez {vez}", c.http("POST", "/bandeja/leidos", yo, {"hasta": "2030-01-01T00:00:00Z"}), 204)

# Un aviso real de otra persona: ni se marca ni se distingue de uno que no existe.
ajeno = c.uno("SELECT n.id FROM notificaciones.notificacion n JOIN identidad.usuario u ON u.id = n.usuario_id "
              "WHERE u.codigo_publico <> 'USR000002' LIMIT 1")
if cierto("hay un aviso de otra persona sembrado", bool(ajeno)):
    ver("marcar el aviso de otra persona", c.http("POST", f"/bandeja/{ajeno}/leido", yo), 404)

antes = ver("preferencias de chat", c.http("GET", "/conversaciones/preferencias", yo), 200)
for vez in (1, 2):
    r = ver(f"apagar el visto, vez {vez}", c.http("PUT", "/conversaciones/preferencias", yo,
                                                   {"vistoDesactivadoGlobal": True}), 200)
    cierto(f"queda apagado, vez {vez}", r.get("vistoDesactivadoGlobal") is True)
cierto("no toca las de otra persona", c.http("GET", "/conversaciones/preferencias", otra).get("vistoDesactivadoGlobal") is False)
ver("preferencias sin el campo", c.http("PUT", "/conversaciones/preferencias", yo, {}), 400)
ver("preferencias de una conversacion ajena o inexistente",
    c.http("PUT", f"/conversaciones/{nueva()}/preferencias", yo, {"vistoDesactivado": True}), 404)
fin()
