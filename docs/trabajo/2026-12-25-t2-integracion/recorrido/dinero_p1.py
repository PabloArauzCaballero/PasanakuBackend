#!/usr/bin/env python3
"""T2 · cargar, transferir y pagar QR en tres escenarios (feliz, peor, limite), por HTTP contra los servicios reales. Datos sinteticos.

    dinero_p1.py <TMP del stack> [personas cargar-feliz cargar-peor cargar-limite transferir-... qr-... kafka]
Cada celda termina con `cuadre`: billetera = suma de sus movimientos, un solo asiento por transaccion y ningun saldo negativo.
"""
import pathlib, sys
PEDIDAS = sys.argv[2:]; sys.argv = sys.argv[:2] + ["nada"]
_f = pathlib.Path(__file__).with_name("recorridos_t2.py"); _t = _f.read_text(); _t = _t[:_t.index("\nfor n in PEDIDOS:")]
exec(compile(_t.replace("__file__", repr(str(_f))), str(_f), "exec"), globals())
from decimal import Decimal as D
BORDE = []  # lecturas que el borde rechazo mientras reencontraba a un servicio reiniciado: se esperan (hasta 60 s) y se cuentan
_h = http
def http(m, ruta, *a, **k):
    r = _h(m, ruta, *a, **k); t0 = time.time()
    while r.estado == 503 and r.get("codigo") == "AP-BOR-02" and (m == "GET" or ruta.startswith(("/sesiones", "/billetera/qr/lecturas", "/billetera/transferencias/destino", "/pagos-de-prueba/qr", "/billetera/cotizaciones"))) and time.time() - t0 < 60: BORDE.append(1); time.sleep(1); r = _h(m, ruta, *a, **k)
    return r
CTA = lambda n: persona(n)["cta"]; S = lambda n: D(saldo(n)[0]); nueva = lambda: str(uuid.uuid4())
def ver(r): return f"{r.estado} {r.get('codigo') or r.get('estado') or ''}".strip()
def exigir(cond, d):
    if not cond: raise Corte(d)
def juntos(*fs):
    hs = [en_hilo(lambda f=f: intento(f)) for f in fs]; [h.join(90) for h, _ in hs]; return [r["r"] for _, r in hs]
def cuadre(desde):
    """Todas las billeteras contra sus movimientos; cada transaccion nueva con UN asiento cuadrado y del mismo importe."""
    fin = time.time() + 60
    while True:
        mal = c.uno("SELECT count(*) FROM nucleo_financiero.cuenta_billetera b LEFT JOIN (SELECT cuenta_billetera_id c, sum(CASE sentido WHEN 'CREDITO' THEN monto ELSE -monto END) s FROM nucleo_financiero.movimiento_billetera GROUP BY 1) m ON m.c=b.id WHERE b.saldo_total<>coalesce(m.s,0) OR (b.saldo_disponible<0 AND NOT b.permite_saldo_negativo) OR b.saldo_retenido<0 OR b.saldo_total<>b.saldo_disponible+b.saldo_retenido")
        f = c.sql(f"SELECT t.id, t.tipo, t.monto_total, count(DISTINCT a.id), coalesce(sum(m.debe),0), coalesce(sum(m.haber),0) FROM nucleo_financiero.transaccion_billetera t LEFT JOIN nucleo_financiero.asiento_contable a ON a.origen_id=t.id LEFT JOIN nucleo_financiero.movimiento_contable m ON m.asiento_id=a.id WHERE t.registrada_en > to_timestamp({desde}) GROUP BY 1,2,3")
        p2p = [x for x in f if x[1] == "TRANSFERENCIA_P2P"]; feo = [x[1:] for x in f if x not in p2p and not (int(x[3]) == 1 and D(x[4]) == D(x[5]) == D(x[2]))]
        if mal == "0" and not feo: return f"CUADRA: billeteras = movimientos, {len(f) - len(p2p)} transacciones con un asiento cada una" + (f", {len(p2p)} entre personas sin asiento (misma cuenta 2.1.01)" if p2p else "")
        if time.time() > fin: raise Corte(f"NO CUADRA: {mal} billeteras distintas de su libro; transacciones sin su asiento exacto {feo[:4]}")
        time.sleep(2)
ALIAS = {"x1": "T2 Uno", "x2": "T2 Dos"}  # precondicion SINTETICA (SQL): dos companeras del grupo de demostracion, con su alias
def pedir_carga(n, m, k=None): return http("POST", "/billetera/recargas", tok(n), {"cuentaBilleteraId": CTA(n), "monto": bob(m), "medio": "QR"}, idem=k or nueva())
def pagar_carga(n, o, k=None): return http("POST", f"/recargas-de-prueba/{o}/pago", tok(n), idem=k or nueva())
def cargado(n, m): ok(pagar_carga(n, ok(pedir_carga(n, m), "pedir carga")["ordenRecargaId"]), "pagar carga")
def fondear(n, m):
    while S(n) < D(m): cargado(n, str(min(D("1000.00"), D(m) - S(n))))
def armar_transferencia(de, a, m, k=None):
    k = k or nueva(); v = ALIAS[a]; d = ok(http("POST", "/billetera/transferencias/destino", tok(de), {"tipo": "ALIAS", "valor": v}), "destino")
    return {"cuentaOrigenId": CTA(de), "destino": {"tipo": "ALIAS", "valor": v}, "monto": bob(m), "concepto": "Prueba", "evidenciaMfa": evidencia(de, d["destinoDeConfirmacion"], m, k, "TRANSFERENCIA")}, k
def transferir(de, cu, k): return http("POST", "/billetera/transferencias", tok(de), cu, idem=k)
def qr_persona(n, m=None): return ok(http("POST", "/billetera/qr", tok(n), {"cuentaBilleteraId": CTA(n), "modalidad": "DINAMICO" if m else "ESTATICO", **({"monto": bob(m)} if m else {}), "concepto": "Prueba"}, idem=True), "emitir QR")["contenido"]
def qr_negocio(n, m): return ok(http("POST", "/pagos-de-prueba/qr-de-negocio", tok(n), {"monto": bob(m), "concepto": "Prueba"}), "QR de negocio")["contenido"]
def armar_qr(n, cont, m, k=None):
    k = k or nueva(); l = ok(http("POST", "/billetera/qr/lecturas", tok(n), {"contenido": cont}), "leer QR")
    return {"contenido": cont, "cuentaOrigenId": CTA(n), "monto": bob(m), "evidenciaMfa": evidencia(n, l["destinoDeConfirmacion"], m, k, "PAGO_QR")}, k
def pagar_qr(n, cu, k): return http("POST", "/billetera/qr/pagos", tok(n), cu, idem=k)
TX = "nucleo_financiero.transaccion_billetera"
def con_muerte(fn, tabla=TX, serv="nucleo-financiero", quien="q1"):
    """Traba la tabla, manda fn, mata el servicio con el pedido adentro y lo levanta. Devuelve lo que vio la persona."""
    b = subprocess.Popen(["docker", "exec", "aportaya-postgres", "psql", "-U", "pasanaku", "-d", "pasanaku", "-c", f"BEGIN; LOCK TABLE {tabla} IN SHARE ROW EXCLUSIVE MODE; SELECT pg_sleep(7); ROLLBACK"], stdout=subprocess.DEVNULL)
    time.sleep(1); h, r = en_hilo(lambda: intento(fn)); time.sleep(2.5); t = c.uno("SELECT count(*) FROM pg_stat_activity WHERE wait_event_type='Lock' AND usename LIKE 'svc%'")
    docker("kill", "aportaya-" + serv); b.wait(); h.join(60); E.setdefault("ana", E.get(quien)); levantar(serv, tok(quien)); exigir(t != "0", "el pedido no llego a esperar el candado: la muerte no fue a mitad"); return ver(r["r"])
def insistir(fn):
    z = fn()
    for _ in range(8):
        if z.estado not in (0, 502, 503, 504): break
        time.sleep(4); z = intento(fn)
    return z

def personas():
    """Las nueve personas, y la precondicion SINTETICA por SQL: x1 y x2 en un mismo grupo de demostracion, con su alias."""
    l = [n for n in ("c1", "c2", "c3", "x1", "x2", "q1", "q2", "r1", "r2") if persona(n)]
    for n, a in ALIAS.items():
        if c.uno(f"SELECT count(*) FROM grupos.participante WHERE alias='{a}'") == "0":
            docker("exec", "aportaya-postgres", "psql", "-U", "pasanaku", "-d", "pasanaku", "-c", f"INSERT INTO grupos.participante(grupo_id,usuario_id,alias,estado,reputacion_al_ingresar,aportes_realizados,aportes_en_mora) SELECT grupo_id,'{E[n]['uid']}','{a}','ACTIVO',0,0,0 FROM grupos.participante WHERE alias='Juan' AND estado='ACTIVO' LIMIT 1")
    return ", ".join(l)
def cargar_feliz():
    a = S("c1"); o = ok(pedir_carga("c1", "250.00"), "pedir"); m = S("c1"); p = ok(pagar_carga("c1", o["ordenRecargaId"]), "pagar"); b = S("c1")
    exigir(m == a and b - a == 250 and D(p["saldoDespues"]["monto"]) == b, f"{a} -> {m} -> {b}, dice {p['saldoDespues']}"); return f"pedir no acredita ({a}); pagada {a} -> {b}, y es lo que dice la respuesta"
def cargar_peor():
    a = S("c2"); n0 = int(c.uno("SELECT count(*) FROM nucleo_financiero.orden_recarga")); k = nueva(); v = con_muerte(lambda: pedir_carga("c2", "100.00", k), "nucleo_financiero.orden_recarga", quien="c2"); z = insistir(lambda: pedir_carga("c2", "100.00", k)); o = ok(z, "reintento")["ordenRecargaId"]; mas = int(c.uno("SELECT count(*) FROM nucleo_financiero.orden_recarga")) - n0
    k2 = nueva(); w = con_muerte(lambda: pagar_carga("c2", o, k2), quien="c2"); m = S("c2"); y = insistir(lambda: pagar_carga("c2", o, k2)); otra = pagar_carga("c2", o); b = S("c2")
    d = f"muere al pedir: ve {v}, reintento {ver(z)}, ordenes +{mas}; muere al acreditar: ve {w}, saldo {a} -> {m}; el aviso se repite: {ver(y)}, y otro con clave distinta {ver(otra)}: saldo {b}"; exigir(mas == 1 and b - a == 100, d); return d
def cargar_limite():
    q = []; q.append("0.00: " + ver(pedir_carga("c3", "0.00"))); q.append("1000.01 (tope 1000): " + ver(pedir_carga("c3", "1000.01"))); a = S("c3"); cargado("c3", "0.01"); exigir(S("c3") - a == D("0.01"), "0.01"); q.append("0.01: acreditado")
    o = ok(pedir_carga("c3", "10.00"), "p")["ordenRecargaId"]; a = S("c3"); r = juntos(*[lambda: pagar_carga("c3", o) for _ in range(6)]); b = S("c3"); q.append(f"seis avisos a la vez de una orden de 10: {[ver(x) for x in r]} saldo +{b - a}"); exigir(b - a == 10, " · ".join(q))
    falta = D("3000.00") - S("c3")  # SALDO_MAXIMO_BILLETERA_BOB=3000.00 en este stack
    while falta > 1000: cargado("c3", "500.00"); falta = D("3000.00") - S("c3")
    if falta > 0:
        r = juntos(*[lambda: pedir_carga("c3", str(falta)) for _ in range(4)]); bien = [x for x in r if x.estado == 201]; q.append(f"cuatro pedidos a la vez de lo ultimo que entra ({falta}): {[ver(x) for x in r]}")
        for x in bien: pagar_carga("c3", x["ordenRecargaId"])
        q.append(f"saldo {S('c3')}"); exigir(len(bien) == 1 and S("c3") == 3000, " · ".join(q))
    z = pedir_carga("c3", "0.01"); q.append("lleno, pedir 0.01: " + ver(z)); exigir(z.estado == 422, " · ".join(q)); return " · ".join(q)
def transferir_feliz():
    fondear("x1", "300.00"); a, b = S("x1"), S("x2"); cu, k = armar_transferencia("x1", "x2", "120.50"); sin = transferir("x1", {x: y for x, y in cu.items() if x != "evidenciaMfa"}, nueva()); r = ok(transferir("x1", cu, k), "transferir"); a2, b2 = S("x1"), S("x2")
    d = f"sin confirmar {ver(sin)}; origen {a} -> {a2}; destino {b} -> {b2}"; exigir(sin.estado == 422 and a - a2 == b2 - b == D("120.50"), d); return d
def transferir_peor():
    fondear("x1", "200.00"); a, b = S("x1"), S("x2"); cu, k = armar_transferencia("x1", "x2", "40.00"); v = con_muerte(lambda: transferir("x1", cu, k), quien="x1"); m = (S("x1"), S("x2")); z = insistir(lambda: transferir("x1", cu, k)); y = transferir("x1", cu, k); f = (S("x1"), S("x2"))
    cu2, k2 = armar_transferencia("x1", "x2", "15.00"); docker("pause", "aportaya-postgres"); h, r = en_hilo(lambda: intento(lambda: transferir("x1", cu2, k2))); time.sleep(8); docker("unpause", "aportaya-postgres"); h.join(60); z2 = insistir(lambda: transferir("x1", cu2, k2)); g = (S("x1"), S("x2"))
    d = f"nucleo muere a mitad: ve {v}, saldos {(a, b)} -> {m}; reintento {ver(z)}, otra vez {ver(y)}: {f}; la base se cuelga 8 s: ve {ver(r['r'])}, reintento {ver(z2)}: {g}"; exigir(a - f[0] == f[1] - b == 40 and f[0] - g[0] == g[1] - f[1] == 15, d); return d
def transferir_limite():
    q = []; fondear("x1", "100.00"); cu, k = armar_transferencia("x1", "x2", "10.00"); r = juntos(*[lambda: transferir("x1", cu, k) for _ in range(6)]); q.append(f"seis toques: {sorted(set(ver(x) for x in r))}"); z = transferir("x1", {**cu, "monto": bob("11.00")}, k); q.append(f"misma clave con otro importe: {ver(z)}")
    t = str(S("x1")); de_mas = str(S("x1") + D("0.01")); cu, k = armar_transferencia("x1", "x2", de_mas); q.append(f"un centavo de mas ({de_mas}): {ver(transferir('x1', cu, k))}")
    p1, p2 = armar_transferencia("x1", "x2", t), armar_transferencia("x1", "x2", t); a, b = S("x1"), S("x2"); r = juntos(lambda: transferir("x1", *p1), lambda: transferir("x1", *p2)); a2, b2 = S("x1"), S("x2"); q.append(f"dos a la vez por TODO el saldo ({t}): {[ver(x) for x in r]} {a} -> {a2}, {b} -> {b2}"); exigir(a2 == 0 and b2 - b == a, " · ".join(q))
    fondear("x1", "50.00"); p1, p2 = armar_transferencia("x1", "x2", "20.00"), armar_transferencia("x2", "x1", "20.00"); a, b = S("x1"), S("x2"); r = juntos(lambda: transferir("x1", *p1), lambda: transferir("x2", *p2)); q.append(f"cruzadas a la vez: {[ver(x) for x in r]}"); exigir((S("x1"), S("x2")) == (a, b), "cruzadas: " + " · ".join(q))
    cu, k = armar_transferencia("x1", "x2", "0.01"); a = S("x1"); r = transferir("x1", cu, k); q.append(f"0.01: {ver(r)} baja {a - S('x1')}")
    fondear("x2", "2995.00"); cu, k = armar_transferencia("x1", "x2", "10.00"); a, b = S("x1"), S("x2"); r = transferir("x1", cu, k); q.append(f"a quien quedaria sobre el saldo maximo ({b} + 10): {ver(r)}, saldos {S('x1')} y {S('x2')}"); exigir(S("x1") + S("x2") == a + b, " · ".join(q)); return " · ".join(q)
def qr_feliz():
    fondear("q1", "300.00"); a, b = S("q1"), S("q2"); cont = qr_persona("q2", "33.30"); cu, k = armar_qr("q1", cont, "33.30"); ok(pagar_qr("q1", cu, k), "pagar a persona"); a2, b2 = S("q1"), S("q2"); cu, k = armar_qr("q1", qr_negocio("q1", "21.00"), "21.00"); ok(pagar_qr("q1", cu, k), "pagar a negocio"); a3 = S("q1")
    d = f"QR de una persona: {a} -> {a2}, cobra {b} -> {b2}; QR de un negocio: {a2} -> {a3}"; exigir(a - a2 == b2 - b == D("33.30") and a2 - a3 == 21, d); return d
def qr_peor():
    fondear("q1", "200.00"); a = S("q1"); cu, k = armar_qr("q1", qr_negocio("q1", "25.00"), "25.00"); v = con_muerte(lambda: pagar_qr("q1", cu, k), quien="q1"); m = S("q1"); z = insistir(lambda: pagar_qr("q1", cu, k)); y = pagar_qr("q1", cu, k); b = S("q1")
    cu2, k2 = armar_qr("q1", qr_negocio("q1", "17.00"), "17.00"); docker("stop", "-t", "2", "aportaya-publicidad"); w = intento(lambda: pagar_qr("q1", cu2, k2)); mm = S("q1"); docker("start", "aportaya-publicidad"); sano("aportaya-publicidad"); time.sleep(5); z2 = insistir(lambda: pagar_qr("q1", cu2, k2)); n = 0
    while z2.estado >= 400 and n < 12 and z2.get("codigo") == "AP-CU12-12": time.sleep(5); z2 = pagar_qr("q1", cu2, k2); n += 1
    e = S("q1"); d = f"nucleo muere a mitad: ve {v}, saldo {a} -> {m}; reintento {ver(z)}, otra vez {ver(y)}: {b}; publicidad apagada: ve {ver(w)}, saldo {mm}; al volver, el mismo pedido {ver(z2)}: {e}"; exigir(a - b == 25 and mm == b and b - e in (0, 17), d); exigir(b - e == 17, "NO SE PUDO RETOMAR: " + d); return d
def qr_limite():
    q = []; fondear("q1", "120.00"); fondear("q2", "120.00"); cont = qr_negocio("q1", "30.00"); p1, p2 = armar_qr("q1", cont, "30.00"), armar_qr("q2", cont, "30.00"); a, b = S("q1"), S("q2"); r = juntos(lambda: pagar_qr("q1", *p1), lambda: pagar_qr("q2", *p2)); g = (a - S("q1")) + (b - S("q2")); q.append(f"dos personas pagan el mismo QR a la vez: {[ver(x) for x in r]} cobrado {g}"); exigir(g == 30, " · ".join(q))
    q.append(f"leer el QR ya usado: {ver(http('POST', '/billetera/qr/lecturas', tok('q1'), {'contenido': cont}))}"); cont = qr_negocio("q1", "12.00"); al = cont[:-2] + ("AA" if cont[-2:] != "AA" else "BB"); q.append(f"QR alterado: {ver(http('POST', '/billetera/qr/lecturas', tok('q1'), {'contenido': al}))}")
    cu, k = armar_qr("q1", cont, "12.00"); a = S("q1"); q.append(f"otro importe que el del QR: {ver(pagar_qr('q1', {**cu, 'monto': bob('1.00')}, k))}"); r = juntos(*[lambda: pagar_qr("q1", cu, k) for _ in range(6)]); q.append(f"seis toques: {sorted(set(ver(x) for x in r))} cobrado {a - S('q1')}"); exigir(a - S("q1") == 12, " · ".join(q))
    est = qr_persona("q2"); t = str(S("q1")); mas = str(S("q1") + D("0.01")); p = armar_qr("q1", est, mas); q.append(f"un centavo de mas: {ver(pagar_qr('q1', *p))}"); p1, p2 = armar_qr("q1", est, t), armar_qr("q1", est, t); r = juntos(lambda: pagar_qr("q1", *p1), lambda: pagar_qr("q1", *p2)); q.append(f"QR sin importe, dos a la vez por todo el saldo ({t}): {[ver(x) for x in r]} queda {S('q1')}"); exigir(S("q1") == 0, " · ".join(q))
    return " · ".join(q)
def kafka():
    """Kafka apagado durante las tres: la persona no lo nota, y al volver cada una tiene UN asiento."""
    fondear("x1", "60.00"); fondear("q1", "60.00"); t = armar_transferencia("x1", "x2", "7.00"); q = armar_qr("q1", qr_negocio("q1", "8.00"), "8.00"); t0 = time.time(); docker("stop", "-t", "5", "aportaya-kafka"); r = [intento(lambda: transferir("x1", *t)), intento(lambda: pagar_qr("q1", *q))]; o = pedir_carga("q2", "9.00"); r.append(o); r.append(pagar_carga("q2", o["ordenRecargaId"]))
    sin = c.uno(f"SELECT count(*) FROM {TX} t WHERE registrada_en > to_timestamp({t0}) AND tipo<>'TRANSFERENCIA_P2P' AND NOT EXISTS (SELECT 1 FROM nucleo_financiero.asiento_contable a WHERE a.origen_id=t.id)"); docker("start", "aportaya-kafka"); sano("aportaya-kafka"); t1 = time.time()
    fin = c.esperar(f"SELECT count(*) FROM {TX} t WHERE registrada_en > to_timestamp({t0}) AND tipo<>'TRANSFERENCIA_P2P' AND NOT EXISTS (SELECT 1 FROM nucleo_financiero.asiento_contable a WHERE a.origen_id=t.id)", lambda v: v == "0", 180); d = f"con Kafka apagado: {[ver(x) for x in r]}, {sin} sin asiento; {time.time() - t1:.0f} s despues de volver quedan {fin}"; exigir(fin == "0", d); return d
def armar_retiro(n, m, k=None):
    """Cotiza, confirma el costo y pide el segundo factor atado a la cuenta, el importe y la clave."""
    p = persona(n); k = k or nueva()
    if "destino" not in p:
        cu = {"tipoCuenta": "AHORRO", "entidadFinanciera": "Banco Sintetico", "numeroCuenta": str(10**9 + secrets.randbelow(10**8)), "titularNombre": p["nombre"], "titularDocumento": p["doc"], "moneda": "BOB"}
        p["destino"] = guardar_cuenta(n, cu)["cuentaId"]; ok(http("POST", f"/cuentas-bancarias/{p['destino']}/verificacion-de-prueba", tok(n), idem=True), "verificar la cuenta"); time.sleep(3); guardar()
    q = http("POST", "/billetera/cotizaciones", tok(n), {"operacion": "RETIRO", "cuentaBilleteraId": p["cta"], "monto": bob(m)}, idem=k); cu = {"cuentaBilleteraId": p["cta"], "monto": bob(m), "instrumentoDestinoId": p["destino"]}
    if q.get("cotizacionId"): cu["cotizacionId"] = q["cotizacionId"]
    return {**cu, "evidenciaMfa": evidencia(n, p["destino"], m, k)}, k, (q.get("costoTotal") or {}).get("monto", ver(q))
def retirar(n, cu, k): return http("POST", "/billetera/retiros", tok(n), cu, idem=k)
def desembolsar(n, o, como="PAGADO"): return http("POST", f"/pagos-de-prueba/retiros/{o}/desembolso", tok(n), {"resultado": como}, idem=True)
def retiros_de(n): return int(c.uno(f"SELECT count(*) FROM nucleo_financiero.orden_retiro WHERE cuenta_billetera_id='{CTA(n)}'"))
def retirar_feliz():
    fondear("r1", "600.00"); a = saldo("r1"); cu, k, costo = armar_retiro("r1", "100.00"); o = ok(retirar("r1", cu, k), "retirar"); m = saldo("r1"); ok(desembolsar("r1", o["ordenRetiroId"]), "desembolso"); b = saldo("r1"); cu, k, _ = armar_retiro("r1", "50.00"); o = ok(retirar("r1", cu, k), "otro"); ok(desembolsar("r1", o["ordenRetiroId"], "RECHAZADO"), "banco rechaza"); e = saldo("r1")
    d = f"costo {costo}; saldo (disponible, apartado) {a} -> pedido {m} -> pagado {b}; otro que el banco rechaza: {e}"; exigir(D(a[0]) - D(b[0]) == 100 and b[1] == a[1] and e == b, d); return d
def retirar_peor():
    fondear("r1", "400.00"); a = saldo("r1"); n0 = retiros_de("r1"); cu, k, _ = armar_retiro("r1", "60.00"); v = con_muerte(lambda: retirar("r1", cu, k), "nucleo_financiero.orden_retiro", quien="r1"); m = saldo("r1"); z = insistir(lambda: retirar("r1", cu, k)); extra = ""
    if z.estado >= 400: cu, _, _ = armar_retiro("r1", "60.00", k); extra = f", con otro codigo y la misma clave {{}}"; z2 = insistir(lambda: retirar("r1", cu, k)); extra = extra.format(ver(z2)); primero = ver(z); z = z2
    else: primero = ver(z)
    o = ok(z, "reintento")["ordenRetiroId"]; y = retirar("r1", cu, k); s1 = saldo("r1"); w = con_muerte(lambda: desembolsar("r1", o), quien="r1"); x = insistir(lambda: desembolsar("r1", o)); dos = desembolsar("r1", o); f = saldo("r1"); d = f"muere al pedir: ve {v}, saldo {a} -> {m}; mismo pedido {primero}{extra}; otra vez {ver(y)}; ordenes +{retiros_de('r1') - n0}; {s1}; muere al avisar el banco: ve {w}, el aviso repetido {ver(x)} y {ver(dos)}: {f}"
    exigir(retiros_de("r1") - n0 == 1 and D(a[0]) - D(f[0]) == 60 and f[1] == a[1], d); return d
def retirar_limite():
    q = []; fondear("r2", "300.00"); t = str(S("r2")); mas = str(S("r2") + D("0.01")); cu, k, _ = armar_retiro("r2", mas); q.append(f"un centavo de mas ({mas}): {ver(retirar('r2', cu, k))}"); cu, k, _ = armar_retiro("r2", "1000.01"); q.append(f"1000.01 (tope 1000): {ver(retirar('r2', cu, k))}")
    cu, k, _ = armar_retiro("r2", "10.00"); q.append(f"el codigo de 10.00 usado para 11.00: {ver(retirar('r2', {**cu, 'monto': bob('11.00')}, k))}"); n0 = retiros_de("r2"); r = juntos(*[lambda: retirar("r2", cu, k) for _ in range(6)]); q.append(f"seis toques: {sorted(set(ver(x) for x in r))} ordenes +{retiros_de('r2') - n0}"); exigir(retiros_de("r2") - n0 == 1, " · ".join(q))
    t = str(S("r2")); p1, p2 = armar_retiro("r2", t), armar_retiro("r2", t); n0 = retiros_de("r2"); r = juntos(lambda: retirar("r2", *p1[:2]), lambda: retirar("r2", *p2[:2])); q.append(f"dos a la vez por todo ({t}): {[ver(x) for x in r]} queda {saldo('r2')}"); exigir(retiros_de("r2") - n0 == 1 and S("r2") == 0, " · ".join(q))
    fondear("r2", "100.00"); cu, k, _ = armar_retiro("r2", "5.00"); q.append(f"tercero del dia: {ver(retirar('r2', cu, k))}"); cu, k, _ = armar_retiro("r2", "5.00"); z = retirar("r2", cu, k); q.append(f"cuarto (tope 3 por dia): {ver(z)}"); exigir(z.estado == 422, " · ".join(q)); return " · ".join(q)
def compra_feliz():
    suc = E["socio"]["suc"][0]; fondear("ana", "400.00"); s = E["socio"]["id"]; a = saldo("ana"); neg = lambda: D(c.uno(f"SELECT saldo_disponible FROM nucleo_financiero.cuenta_billetera WHERE socio_comercial_id='{s}'")); n0 = neg(); i = ok(comprar(suc), "comprar")["compraId"]; m = saldo("ana"); cod = ok(http("POST", f"/publicidad/compras/{i}/codigo-de-entrega", tok("ana")), "codigo")["codigo"]
    malo = http("POST", f"/socios/{s}/ventas/{i}/entrega", tok("dueno"), {"codigo": "000000" if cod != "000000" else "111111"}, idem=True); ok(http("POST", f"/socios/{s}/ventas/{i}/entrega", tok("dueno"), {"codigo": cod}, idem=True), "entregar"); c.esperar(f"SELECT estado FROM publicidad.compra_a_aliado WHERE id='{i}'", lambda v: v == "PAGADA", 40); b = saldo("ana"); n1 = neg()
    d = f"compra de 80: {a} -> apartado {m}; codigo equivocado {ver(malo)}; entregada: {b}, el negocio +{n1 - n0}, comision {80 - (n1 - n0)}"; exigir(malo.estado >= 400 and D(a[0]) - D(b[0]) == 80 and a[1] == b[1] and n1 - n0 == D("78.40"), d); return d
def compra_limite():
    q = []; suc = E["socio"]["suc"][0]; fondear("ana", "100.00"); q.append(f"otro precio que el publicado: {ver(comprar(suc, monto='79.99'))}"); st = int(c.uno(f"SELECT count(*) FROM publicidad.compra_a_aliado"))
    exceso = S("ana") - 80
    while exceso > 0:  # deja a ana con exactamente 80.00
        x = min(exceso, D("1000.00")); cu, k = armar_qr("ana", qr_negocio("ana", str(x)), str(x)); ok(pagar_qr("ana", cu, k), "bajar saldo"); exceso = S("ana") - 80
    k1, e1 = pedido_de_compra(suc); k2, e2 = pedido_de_compra(suc); a = saldo("ana"); r = juntos(lambda: comprar(suc, clave=k1, ev=e1), lambda: comprar(suc, clave=k2, ev=e2)); b = saldo("ana"); q.append(f"dos compras a la vez con saldo para una (80.00): {[ver(x) for x in r]} {a} -> {b}"); exigir(D(b[0]) == 0 and D(b[1]) - D(a[1]) == 80, " · ".join(q)); q.append(f"sin saldo: {ver(comprar(suc))}"); return " · ".join(q)
def a_si_misma():
    fondear("x1", "10.00"); cu, k = armar_transferencia("x1", "x1", "1.00"); a = S("x1"); r = transferir("x1", cu, k); q = f"transferirse: {ver(r)}, {a} -> {S('x1')}"; p = qr_persona("x1", "5.00"); cu, k = armar_qr("x1", p, "5.00"); a = S("x1"); r = pagar_qr("x1", cu, k); q += f"; pagar su propio QR: {ver(r)}, {a} -> {S('x1')}"; return q
C = {k.replace("_", "-"): v for k, v in {f.__name__: f for f in (personas, cargar_feliz, cargar_peor, cargar_limite, transferir_feliz, transferir_peor, transferir_limite, qr_feliz, qr_peor, qr_limite, kafka, a_si_misma, retirar_feliz, retirar_peor, retirar_limite, compra_feliz, compra_limite)}.items()}
for n in PEDIDAS:
    t0 = time.time(); desde = c.uno("SELECT extract(epoch FROM now())")
    try: d = C[n](); print(f"[{n}] PASA ({time.time() - t0:.0f}s) {d} · {cuadre(desde)}" + (f" · {len(BORDE)} lecturas con 503 del borde, esperadas" if BORDE else ""), flush=True); BORDE.clear()
    except Corte as x: print(f"[{n}] FALLA ({time.time() - t0:.0f}s) {x}", flush=True)
    except Exception as x: print(f"[{n}] FALLA ({time.time() - t0:.0f}s) {type(x).__name__}: {str(x)[:300]} en {x.__traceback__.tb_next and x.__traceback__.tb_next.tb_lineno}", flush=True)
