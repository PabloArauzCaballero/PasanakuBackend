#!/usr/bin/env python3
"""Backoffice en su limite: reverso de dos personas repetido a la vez, y quitar un acceso una sola vez."""
from base import c, ver, cierto, fin, preparar, persona, billetera, a_la_vez, nueva

c.OPERADORES = {**c.OPERADORES, "analista": ("OPMATANA", "+59100009107", "OPERATIONS_ANALYST")}
prep = preparar(c.OPERADORES)
entrar = lambda a: c.ingresar(prep["ops"][a][0], prep["clave"], prep["huella"], prep["ops"][a][1], etiqueta=a)
yo, cuenta = persona(prep, "USR000003"), billetera("USR000003")

orden = ver("recarga", c.http("POST", "/billetera/recargas", yo, {
    "cuentaBilleteraId": cuenta, "monto": {"monto": "30.00", "moneda": "BOB"}, "medio": "QR"}, idem=True), 201)
oid = orden.get("ordenId") or orden.get("ordenRecargaId")
ver("pago de prueba", c.http("POST", f"/recargas-de-prueba/{oid}/pago", yo, idem=True), 200)
tx = c.esperar(f"SELECT id FROM nucleo_financiero.transaccion_billetera WHERE tipo='RECARGA' AND origen_id='{oid}'")
tes, rie = entrar("tesoreria")[0], entrar("riesgos2")[0]
pedido = {"transaccionOriginalId": tx, "tipo": "ERROR_OPERATIVO", "motivo": "Prueba con datos sinteticos de la pila"}
dos = a_la_vez(*[lambda: c.http("POST", "/billetera/reversos", tes, pedido, idem=True)] * 2)
cierto("pedir el mismo reverso dos veces a la vez: entra uno", sorted(x.estado for x in dos) == [201, 422],
       str([(x.estado, x.get("codigo")) for x in dos]))
sid = next((x.get("solicitudId") for x in dos if x.estado == 201), None)
ver("quien lo pidio no lo autoriza", c.http("POST", f"/billetera/reversos/{sid}/autorizacion", tes), 403)
aut = a_la_vez(*[lambda: c.http("POST", f"/billetera/reversos/{sid}/autorizacion", rie)] * 2)
cierto("autorizar dos veces a la vez: entra una", sorted(x.estado for x in aut)[0] in (200, 201)
       and sorted(x.estado for x in aut)[1] >= 400, str([(x.estado, x.get("codigo")) for x in aut]))
cierto("un solo reverso escrito", c.uno("SELECT count(*) FROM nucleo_financiero.reverso_transaccion "
                                        f"WHERE transaccion_original_id='{tx}'") == "1")

adm, otro = entrar("admin")[0], entrar("analista")[1]
asig = c.uno(f"SELECT id FROM identidad.asignacion_rol WHERE usuario_id='{otro}' AND revocada_en IS NULL LIMIT 1")


def firma():
    d = c.http("POST", "/sesiones/desafios", adm, {"proposito": "ADMIN", "audiencia": "aportaya-identidad",
                                                   "acto": "REVOCAR_ASIGNACION", "recurso": asig}, idem=True)
    v = c.http("POST", f"/sesiones/desafios/{d['desafioId']}/verificacion", adm,
               {"factor": {"tipo": "TOTP", "valor": c.totp_sin_usar(prep["ops"]["admin"][1])}}, idem=True)
    return v["evidencia"]


ruta = f"/usuarios-internos/asignaciones/{asig}/revocacion"
firmas = [firma(), firma()]
rev = a_la_vez(*[lambda f=f: c.http("POST", ruta, adm, {"motivoRevocacion": "Cambio de funcion (sintetico)",
                                                        "evidenciaMfa": f}, idem=True) for f in firmas])
cierto("quitar el mismo acceso dos veces a la vez: las dos contestan 200", [x.estado for x in rev] == [200, 200],
       str([(x.estado, x.get("codigo")) for x in rev]))
cierto("solo una lo quita", sorted(bool(x.get("yaEstabaRevocada")) for x in rev) == [False, True])
fin()
