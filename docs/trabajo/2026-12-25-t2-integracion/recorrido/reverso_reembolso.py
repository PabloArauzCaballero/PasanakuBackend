#!/usr/bin/env python3
"""T2 · la misma cuota devuelta por un reembolso (CU-19) y por un reverso del operador (CU-14): uno y despues el otro, al reves, y a la vez (E11, R-BIL-51).
    reverso_reembolso.py <TMP del stack> [casos, con comas]       sale 0 solo si cada cuota se devuelve UNA vez y el mayor cuadra"""
import concurrent.futures as cf, pathlib, sys, time
RAIZ = pathlib.Path(__file__).resolve().parents[4]; sys.path.insert(0, str(RAIZ / "scripts"))
import ciclo_central_recorrido as c  # noqa: E402
TMP = pathlib.Path(sys.argv[1]); c.PYLIB, c.SECRETOS = TMP / "pylib", TMP / "secretos"; SAL = TMP / "reverso"; SAL.mkdir(exist_ok=True)
B = c.B = c.Bitacora(SAL / f"reverso-{time.strftime('%H%M%S')}.txt"); MAL = []; prep = c.preparar()
for _, fn in c.PASOS[:5]: fn(prep)
gid = c.CTX["grupo"]; v = lambda r: f"{r.estado} {r.get('codigo') or ''}".strip()
op = lambda q: c.ingresar(prep["ops"][q][0], prep["clave"], prep["huella"], prep["ops"][q][1], etiqueta="sesion " + q)[0]
CASOS = sys.argv[2].split(",") if len(sys.argv) > 2 else ["reembolso y despues reverso", "pedido sin aprobar y reverso", "a la vez"]
R1, R2 = op("riesgos"), op("riesgos2")
saldo = lambda u: c.Decimal(c.uno(f"SELECT saldo_disponible FROM nucleo_financiero.cuenta_billetera WHERE usuario_id = '{u}' AND moneda = 'BOB' AND tipo <> 'GRUPO'"))
grupo = lambda: c.Decimal(c.uno(f"SELECT saldo_total FROM nucleo_financiero.cuenta_billetera WHERE grupo_id = '{gid}'"))
def pedir_reembolso(tk, pago): return c.http("POST", f"/pagos/{pago}/reembolsos", token=tk, idem=True, cuerpo={"monto": {"monto": "100.00", "moneda": "BOB"}, "motivo": "ERROR_MONTO"}, etiqueta="pedir reembolso")
def aprobar(x): return c.http("POST", f"/pagos/reembolsos/{x.get('reembolsoId')}/aprobacion", token=R2, idem=True, etiqueta="aprobar reembolso") if x.estado < 300 else x
def pedir_reverso(tx): return c.http("POST", "/billetera/reversos", token=R1, idem=True, cuerpo={"transaccionOriginalId": tx, "tipo": "ERROR_OPERATIVO", "motivo": "Prueba de la misma cuota devuelta dos veces (sintetica)"}, etiqueta="pedir reverso")
def autorizar(x): return c.http("POST", f"/billetera/reversos/{x.get('solicitudId')}/autorizacion", token=R2, idem=True, etiqueta="autorizar reverso") if x.estado < 300 else x
for caso, (n, tk, uid) in zip(CASOS, c.CTX["miembros"]):
    pago, ob = c.sql(f"SELECT g.id, o.id FROM aportes.pago g JOIN aportes.obligacion_aporte o ON o.id = g.obligacion_id JOIN grupos.participante p ON p.id = o.participante_id WHERE o.grupo_id = '{gid}' AND p.usuario_id = '{uid}' LIMIT 1")[0]
    tx = c.uno(f"SELECT origen_id FROM nucleo_financiero.asiento_contable WHERE glosa LIKE 'Aporte cobrado, pago {pago}%'"); s0, g0 = saldo(uid), grupo()
    if caso == "a la vez":
        x, y = pedir_reembolso(tk, pago), pedir_reverso(tx)
        with cf.ThreadPoolExecutor(2) as ex: a, b = ex.submit(aprobar, x), ex.submit(autorizar, y); a, b = a.result(), b.result()
    elif caso.startswith("pedido"): a = pedir_reembolso(tk, pago); b = autorizar(pedir_reverso(tx))
    elif caso.startswith("reembolso"): a = aprobar(pedir_reembolso(tk, pago)); time.sleep(12); b = autorizar(pedir_reverso(tx))
    else: b = autorizar(pedir_reverso(tx)); time.sleep(12); a = aprobar(pedir_reembolso(tk, pago))
    for _ in range(30):
        if saldo(uid) != s0: break
        time.sleep(1)
    time.sleep(20); ds, dg = saldo(uid) - s0, grupo() - g0; est = c.uno(f"SELECT estado FROM aportes.obligacion_aporte WHERE id = '{ob}'"); bien = ds == 100 and dg == -100 and est == "PENDIENTE"
    B.veredicto(caso, "PASS" if bien else "FAIL", f"reembolso {v(a)}, reverso {v(b)}; la persona +{ds}, el grupo {dg}; cuota {est}"); MAL += [] if bien else [caso]
des = c.sql("SELECT count(*) FROM (SELECT asiento_id FROM nucleo_financiero.movimiento_contable GROUP BY 1 HAVING sum(debe) <> sum(haber)) x")
print("asientos descuadrados", des); print("RESULTADO:", "FALLA " + str(MAL) if MAL else "PASA"); sys.exit(bool(MAL) or des != [["0"]])
