"""Umbral de reporte por HTTP: las operaciones que lo cruzan se completan y quedan registradas. Datos sinteticos.

    umbral_uif.py <TMP del stack>      (reusa los ayudantes de dinero_p1.py de T2, que se indica en T2_RECORRIDO)
"""
import os, pathlib, secrets, time
_f = pathlib.Path(os.environ["T2_RECORRIDO"]) / "dinero_p1.py"; _t = _f.read_text(); _t = _t[:_t.index("\nC = {k.replace")]
exec(compile(_t.replace("__file__", repr(str(_f))), str(_f), "exec"), globals())


def registros(n):
    return c.uno("SELECT coalesce(string_agg(formulario||' '||concepto_operacion||' monto='||monto||' acumulado='||monto_acumulado_ventana, ' ; ' ORDER BY registrada_en),'ninguno') "
                 f"FROM cumplimiento.registro_operacion_relevante WHERE usuario_id=(SELECT usuario_id FROM nucleo_financiero.cuenta_billetera WHERE id='{CTA(n)}')")


def evaluadas(n):
    time.sleep(20)  # el aviso viaja por outbox y Kafka; no hay condicion que esperar cuando lo esperado es que no haya registro
    return registros(n)


def paso(que, n, r):
    global mal
    bien = r.estado in (200, 201); mal += not bien
    print(f"{'BIEN' if bien else 'MAL '} {que}: HTTP {ver(r)}; saldo {saldo(n)}")
    return r


def transferencia(n, a, m):
    r = armar_qr(n, qr_persona(a, m), m); cu, k = r[0], r[1]
    paso(f"{n} paga {m} al QR de {a}", n, pagar_qr(n, cu, k))


mal = 0
for n in ("x1", "x2", "c1", "c2"):  # precondicion SINTETICA: cuentas de nivel alto (la diligencia reforzada no se recorre aca)
    c.sql(f"UPDATE nucleo_financiero.cuenta_billetera SET nivel_debida_diligencia='REFORZADA' WHERE id='{CTA(n)}'")
print("# debajo del umbral: carga 6900 + transferencia 6900 (limite acumulado 6960 BOB = 1000 USD a 0,143678)")
cargado("x1", "6900.00"); transferencia("x1", "x2", "6900.00")
print("x1 registros:", a := evaluadas("x1"))
print("# cruzando: carga 14000, dos transferencias de 4000 que solo sumadas cruzan, y retiro")
cargado("c1", "7000.00"); cargado("c1", "7000.00"); print("BIEN c1 dos cargas de 7000.00; saldo", saldo("c1"))
transferencia("c1", "c2", "4000.00"); print("c1 registros tras una:", evaluadas("c1"))
transferencia("c1", "c2", "4000.00"); print("c1 registros tras dos:", evaluadas("c1"))
p = persona("c1")
datos = {"tipoCuenta": "AHORRO", "entidadFinanciera": "Banco Sintetico", "numeroCuenta": str(10**9 + secrets.randbelow(10**8)),
         "titularNombre": p["nombre"], "titularDocumento": p["doc"], "moneda": "BOB"}
alta = http("POST", "/cuentas-bancarias", tok("c1"), datos)
destino = (alta if alta.estado in (200, 201) else guardar_cuenta("c1", datos))["cuentaId"]
ok(http("POST", f"/cuentas-bancarias/{destino}/verificacion-de-prueba", tok("c1"), idem=True), "verificar")
k = nueva(); q = http("POST", "/billetera/cotizaciones", tok("c1"), {"operacion": "RETIRO", "cuentaBilleteraId": p["cta"], "monto": bob("1000.00")}, idem=k)
cu = {"cuentaBilleteraId": p["cta"], "monto": bob("1000.00"), "instrumentoDestinoId": destino, "evidenciaMfa": evidencia("c1", destino, "1000.00", k)}
if q.get("cotizacionId"): cu["cotizacionId"] = q["cotizacionId"]
paso("c1 retira 1000.00 despues de cruzar", "c1", retirar("c1", cu, k))
print("c1 registros finales:", evaluadas("c1"))
print("transferencias de c1 en el libro:", c.uno(f"SELECT count(*) FROM nucleo_financiero.transaccion_billetera t JOIN nucleo_financiero.movimiento_billetera m ON m.transaccion_id=t.id WHERE m.cuenta_billetera_id='{CTA('c1')}' AND t.tipo<>'RECARGA'"))
print(f"MAL: {mal}")
