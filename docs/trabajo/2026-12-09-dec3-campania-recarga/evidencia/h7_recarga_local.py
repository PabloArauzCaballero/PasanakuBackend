#!/usr/bin/env python3
"""H7.S2.M4 (recarga simulada) contra el STACK LOCAL: pedir recarga -> pago de prueba -> idempotencia -> mayor cuadrado.
Cuenta SINTETICA sembrada (USR000003). CLAVE_DEV=... CICLO_URL=http://127.0.0.1:8080 python3 h7_recarga_local.py
Escribe h7-local-recarga.txt. Solo lectura sobre la base para comprobar el mayor (regla 91.6)."""
import os, pathlib, sys, uuid
RAIZ = pathlib.Path(__file__).resolve().parents[4]
sys.path.insert(0, str(RAIZ / "scripts"))
import ciclo_central_recorrido as C
clave, huella = os.environ["CLAVE_DEV"], "c4a1c4a1c4a1c4a1c4a1c4a1c4a1c4a1"
C.B = C.Bitacora(pathlib.Path(__file__).resolve().parent / "h7-local-recarga.txt")
L = C.B.linea
tok, uid = C.ingresar("+59171000003", clave, huella, etiqueta="sesion titular sintetica")
cu = C.http("GET", "/billetera/cuentas/propia?moneda=BOB", token=tok, etiqueta="cuenta propia")
cuenta = cu["cuentaId"]
saldo = lambda: C.uno(f"SELECT COALESCE(SUM(CASE sentido WHEN 'CREDITO' THEN monto ELSE -monto END),0) FROM nucleo_financiero.movimiento_billetera WHERE cuenta_billetera_id = '{cuenta}'")
antes = saldo(); L(f"SALDO ANTES (suma de movimientos) = {antes} BOB")
k1 = str(uuid.uuid4())
cuerpo = {"cuentaBilleteraId": cuenta, "monto": {"monto": "25.00", "moneda": "BOB"}, "medio": "QR"}
r1 = C.http("POST", "/billetera/recargas", token=tok, cuerpo=cuerpo, idem=k1, etiqueta="pedir recarga 25,00 BOB")
r2 = C.http("POST", "/billetera/recargas", token=tok, cuerpo=cuerpo, idem=k1, etiqueta="IDEMPOTENCIA: pedir otra vez con la MISMA clave")
orden = r1["ordenRecargaId"]
L(f"  pedir x2 misma clave: {r1.estado}/{r2.estado}  mismo id={r1['ordenRecargaId'] == r2['ordenRecargaId']}  estado={r1['estado']}  con QR={bool(r1.get('cobroQr'))}")
# INVALIDO: pagar una orden inexistente.
inv = C.http("POST", f"/recargas-de-prueba/{uuid.uuid4()}/pago", token=tok, idem=True, etiqueta="INVALIDO pagar orden inexistente")
# INVALIDO: pagar sin sesion.
sin = C.http("POST", f"/recargas-de-prueba/{orden}/pago", idem=True, etiqueta="INVALIDO pagar sin sesion")
p1k = str(uuid.uuid4())
p1 = C.http("POST", f"/recargas-de-prueba/{orden}/pago", token=tok, idem=p1k, etiqueta="pago de prueba")
p2 = C.http("POST", f"/recargas-de-prueba/{orden}/pago", token=tok, idem=p1k, etiqueta="IDEMPOTENCIA: mismo pago, misma clave")
p3 = C.http("POST", f"/recargas-de-prueba/{orden}/pago", token=tok, idem=True, etiqueta="IDEMPOTENCIA: segundo pago, OTRA clave")
L(f"  pagos: {p1.estado}/{p2.estado}/{p3.estado} tx iguales={p1.get('transaccionId') == p2.get('transaccionId') == p3.get('transaccionId')}  invalidos: inexistente={inv.estado} sin sesion={sin.estado}")
despues = saldo(); L(f"SALDO DESPUES = {despues} BOB (esperado antes + 25.00, una sola vez)")
L("\n-- orden"); L(str(C.sql(f"SELECT estado, monto_bruto, monto_acreditado, moneda, transaccion_id IS NOT NULL FROM nucleo_financiero.orden_recarga WHERE id = '{orden}'")))
L("-- transacciones de billetera de la orden (debe ser 1)"); L(str(C.sql(f"SELECT count(*) FROM nucleo_financiero.transaccion_billetera WHERE origen_id = '{orden}'")))
L("-- movimientos de billetera"); L(str(C.sql(f"SELECT m.orden, m.sentido, m.monto, m.saldo_disponible_posterior FROM nucleo_financiero.movimiento_billetera m JOIN nucleo_financiero.transaccion_billetera t ON t.id = m.transaccion_id WHERE t.origen_id = '{orden}' ORDER BY m.orden")))
J = f"nucleo_financiero.transaccion_billetera t JOIN nucleo_financiero.asiento_contable a ON a.id = t.asiento_contable_id JOIN nucleo_financiero.movimiento_contable mc ON mc.asiento_id = a.id JOIN nucleo_financiero.cuenta_contable c ON c.id = mc.cuenta_id WHERE t.origen_id = '{orden}'"
L("-- ASIENTO del mayor (por transaccion_billetera.asiento_contable_id): lineas")
L(str(C.sql(f"SELECT a.numero, a.estado, a.origen_tipo, c.codigo, mc.debe, mc.haber, mc.moneda FROM {J} ORDER BY mc.debe DESC")))
cuadre = C.sql(f"SELECT count(DISTINCT a.id), sum(mc.debe), sum(mc.haber), sum(mc.debe) = sum(mc.haber) FROM {J}")
L("-- CUADRE D=H y total del mayor vs libro de billetera (consulta pegada arriba)"); L(str(cuadre))
cuadra = bool(cuadre and cuadre[0][3] == "t" and cuadre[0][0] == "1" and cuadre[0][1] == "25.00")
ok = (r1.estado == 201 and r2["ordenRecargaId"] == orden and p1.estado == p2.estado == p3.estado == 200 and p1.get("transaccionId") == p3.get("transaccionId")
      and inv.estado in (404, 422) and sin.estado == 401 and cuadra and float(despues) - float(antes) == 25.0)
L(f"\nVEREDICTO: {'PASS' if ok else 'FAIL'}")
