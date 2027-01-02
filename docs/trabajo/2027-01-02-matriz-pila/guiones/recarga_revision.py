#!/usr/bin/env python3
"""Lo que la app lee cuando el banco cobro y la plata no entro sola: `cobroRecibido` en revision.
El registro pendiente se pone a mano en la base desechable (el proveedor de prueba no sabe cobrar sin acreditar)."""
from base import c, ver, cierto, fin, preparar, persona, billetera

prep = preparar({})
yo, cuenta = persona(prep, "USR000003"), billetera("USR000003")
orden = ver("recarga", c.http("POST", "/billetera/recargas", yo, {
    "cuentaBilleteraId": cuenta, "monto": {"monto": "25.00", "moneda": "BOB"}, "medio": "QR"}, idem=True), 201)
oid = orden.get("ordenId") or orden.get("ordenRecargaId")
cierto("sin cobro recibido mientras espera", ver("consultar", c.http("GET", f"/billetera/recargas/{oid}", yo), 200)
       .get("cobroRecibido") is None)
c.sql("INSERT INTO nucleo_financiero.recarga_sin_acreditar (id, orden_recarga_id, cuenta_billetera_id, "
      "transaccion_proveedor, monto, moneda, motivo, estado, pagada_en, recibida_en) VALUES "
      f"(gen_random_uuid(), '{oid}', '{cuenta}', 'sintetica-{oid[:8]}', 25.00, 'BOB', 'LIMITE_SUPERADO', "
      "'PENDIENTE', now(), now())")
r = ver("consultar en revision", c.http("GET", f"/billetera/recargas/{oid}", yo), 200)
recibido = r.get("cobroRecibido") or {}
cierto("dice EN_REVISION y cuanto", recibido.get("estado") == "EN_REVISION"
       and (recibido.get("monto") or {}).get("monto") == "25.00", str(recibido))
cierto("no ofrece el QR otra vez", r.get("cobroQr") is None)
fin()
