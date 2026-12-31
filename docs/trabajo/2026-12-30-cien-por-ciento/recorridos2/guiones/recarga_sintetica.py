#!/usr/bin/env python3
"""Precondicion por API: una recarga pagada (proveedor de prueba) de una persona sembrada, para tener una operacion reversible.
Imprime el id del asiento."""
import uuid
from comun import c, ver, preparar, clave_para

prep = preparar({})
clave_para(prep, "USR000003")
tk, _ = c.ingresar("+59171000003", prep["clave"], prep["huella"], etiqueta="persona")
cid = c.uno("SELECT id FROM nucleo_financiero.cuenta_billetera WHERE usuario_id=(SELECT id FROM identidad.usuario WHERE codigo_publico='USR000003') AND estado='ACTIVA' LIMIT 1")
r = ver("recarga", c.http("POST", "/billetera/recargas", tk, {"cuentaBilleteraId": cid, "monto": {"monto": "30.00", "moneda": "BOB"}, "medio": "QR"}, idem=str(uuid.uuid4())), 201)
oid = r.get("ordenId") or r.get("ordenRecargaId")
ver("pago de prueba", c.http("POST", f"/recargas-de-prueba/{oid}/pago", tk, idem=True), 200)
a = c.esperar(f"""SELECT a.id FROM nucleo_financiero.asiento_contable a JOIN nucleo_financiero.transaccion_billetera t ON t.id=a.origen_id
 WHERE t.tipo LIKE 'RECARGA%' ORDER BY a.numero DESC LIMIT 1""", tope_s=60)
print("asiento", a)
