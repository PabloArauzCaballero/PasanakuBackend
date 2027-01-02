#!/usr/bin/env python3
"""Compra entregada: calificar (limite y errores) y, sobre esa compra, el reverso que no se puede."""
from base import c, ver, cierto, fin, preparar, persona, billetera, factor, evidencia, clave_para, a_la_vez, nueva

SOCIO, PUB = "5a5d0000-0000-4000-8000-0000000000a1", "5a5d0000-0000-4000-8000-000000000081"
MONTO = {"monto": "45.00", "moneda": "BOB"}

prep = preparar(c.OPERADORES)
sem = factor("USR000002", "cli-totp")
yo, otra = persona(prep, "USR000002"), persona(prep, "USR000003")
clave_para(prep, "SINT-SOC-VEN")
vende = c.ingresar("+59170009201", prep["clave"], prep["huella"], factor("SINT-SOC-VEN", "soc-totp"), etiqueta="ventas")[0]
cuenta, clave = billetera("USR000002"), nueva()

destino = ver("destino de la compra", c.http("POST", "/billetera/compras/destino", yo,
                                             {"publicacionId": PUB, "socioComercialId": SOCIO}), 200)
firma = evidencia(yo, sem, {"proposito": "COMPRA", "ligadura": {
    "cuentaBilleteraId": cuenta, "instrumentoDestinoId": destino["destinoDeConfirmacion"], "monto": "45.00",
    "moneda": "BOB", "claveIdempotencia": clave}})
compra = ver("comprar", c.http("POST", "/publicidad/compras", yo, {
    "publicacionId": PUB, "cuentaBilleteraId": cuenta, "montoEsperado": MONTO, "evidenciaMfa": firma}, idem=clave), 201)
cid = compra["compraId"]
resena = {"estrellasProducto": 5, "estrellasSocio": 4, "texto": "Llego bien, llamame al 71234567"}
ruta = f"/publicidad/compras/{cid}/resena"

ver("calificar antes de recibir", c.http("POST", ruta, yo, resena, idem=True), 409, "AP-CU141-01")
codigo = ver("codigo de entrega", c.http("POST", f"/publicidad/compras/{cid}/codigo-de-entrega", yo), 201)
ver("el negocio entrega", c.http("POST", f"/socios/{SOCIO}/ventas/{cid}/entrega", vende,
                                 {"codigo": codigo["codigo"]}, idem=True), 200)
c.esperar(f"SELECT estado FROM publicidad.compra_a_aliado WHERE id='{cid}'", lambda v: v == "PAGADA", 60)
ver("calificar la compra de otra persona", c.http("POST", ruta, otra, resena, idem=True), 404)
for mal in (0, 6):
    ver(f"{mal} estrellas", c.http("POST", ruta, yo, {**resena, "estrellasProducto": mal}, idem=True), 400)
ver("texto de 1001 letras", c.http("POST", ruta, yo, {**resena, "texto": "a" * 1001}, idem=True), 400)
una = nueva()
r = ver("calificar", c.http("POST", ruta, yo, resena, idem=una), 201)
cierto("el telefono no se publica", "71234567" not in str(r.cuerpo))
ver("la misma clave otra vez", c.http("POST", ruta, yo, resena, idem=una), 201)
ver("calificar de nuevo", c.http("POST", ruta, yo, resena, idem=True), 409, "AP-CU141-02")

tx = c.uno("SELECT id FROM nucleo_financiero.transaccion_billetera WHERE tipo='COMPRA_A_ALIADO' ORDER BY id LIMIT 1")
if cierto("el pago de la compra esta en la billetera", bool(tx)):
    op = prep["ops"]["tesoreria"]
    tes = c.ingresar(op[0], prep["clave"], prep["huella"], op[1], etiqueta="tesoreria")[0]
    pedido = {"transaccionOriginalId": tx, "tipo": "ERROR_OPERATIVO", "motivo": "Prueba con datos sinteticos de la pila"}
    ver("reversar una compra entregada", c.http("POST", "/billetera/reversos", tes, pedido, idem=True),
        422, "AP-CU14-11")
fin()
