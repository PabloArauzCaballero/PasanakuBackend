#!/usr/bin/env python3
"""T2 · retirarse con una cuota vencida, pagarla, irse y cobrar al cierre (E11, #1089 y siguientes). Independiente de `--con-retiro`.
Hasta la primera entrega usa los pasos de scripts/ciclo_central_recorrido.py; de ahi en adelante es propio.

    retiro_vencida.py <TMP del stack> [grupo ya terminado] [usuario que se retiro]     con esos dos, solo el reparto; sale 0 solo si todo da lo esperado

IDA_Y_VUELTA=1: antes de iniciar el grupo, los dos invitados se van y vuelven a entrar (dos participaciones cada uno). ANTES=1: quien tiene el turno 3 se va con
la cuota 1 pagada, antes de la fecha de inicio del grupo y sin cuota vencida de por medio.
GANA_REEMBOLSO=1: el reembolso llega primero. REEMBOLSOS=<guion que llama a docker compose con sus archivos, y acepta EXTRA=otro archivo>: ademas, a quien se fue le devuelven una cuota ANTES del
cierre, la otra A LA VEZ que el reparto (los dos avisos esperan con el libro apagado) y la pide otra vez DESPUES; y el grupo termina con el reparto
apagado, que se enciende luego. En total tiene que recibir sus 200 una sola vez.

DOBLES DECLARADOS: el reloj (fechas de los periodos y vencimiento de UNA cuota), y la repeticion del aviso del cierre, que se hace
sobre la bandeja de salida de `grupos` (la misma fila otra vez, y una copia con otro identificador)."""
import os, pathlib, subprocess, sys, time
RAIZ = pathlib.Path(__file__).resolve().parents[4]; sys.path.insert(0, str(RAIZ / "scripts"))
import ciclo_central_recorrido as c  # noqa: E402
TMP = pathlib.Path(sys.argv[1]); c.PYLIB, c.SECRETOS = TMP / "pylib", TMP / "secretos"
SAL = TMP / "retiro"; SAL.mkdir(exist_ok=True); B = c.B = c.Bitacora(SAL / f"retiro-{time.strftime('%H%M%S')}.txt")
MAL = []
def ver(que, bien, detalle):
    B.veredicto(que, "PASS" if bien else "FAIL", detalle)
    if not bien: MAL.append(que)
def docker(*a): subprocess.run(["docker", *a], check=True, capture_output=True)
def sano(s):
    for _ in range(90):
        if subprocess.run(["docker", "inspect", "-f", "{{.State.Health.Status}}", s], capture_output=True, text=True).stdout.strip() == "healthy": return
        time.sleep(2)
    raise SystemExit(s + " no volvio")
def abrir(gid, per, hasta="fecha_inicio", mas=0):
    c.sql(f"""UPDATE grupos.periodo p SET fecha_inicio = p.fecha_inicio - d.n, fecha_limite_pago = p.fecha_limite_pago - d.n, fecha_fin_gracia = p.fecha_fin_gracia - d.n,
      fecha_entrega_prevista = p.fecha_entrega_prevista - d.n FROM (SELECT {hasta} - (now() AT TIME ZONE 'America/La_Paz')::date + {mas} AS n FROM grupos.periodo WHERE id = '{per}') d WHERE p.grupo_id = '{gid}'""")
DC = os.environ.get("REEMBOLSOS"); AQUI = pathlib.Path(__file__).resolve().parent / "stack"
def grupos_con(extra=""): subprocess.run([DC, "up", "-d", "--no-build", "--no-deps", "grupos"], check=True, capture_output=True, env={**os.environ, "EXTRA": extra}); sano("aportaya-grupos")
def pago_de(per, part): return c.uno(f"SELECT g.id FROM aportes.pago g JOIN aportes.obligacion_aporte o ON o.id = g.obligacion_id WHERE o.periodo_id = '{per}' AND o.participante_id = '{part}' AND o.tipo = 'APORTE_PERIODICO' ORDER BY g.fecha_hora_pago DESC LIMIT 1")
def pedir(pago, q): return c.http("POST", f"/pagos/{pago}/reembolsos", token=c.ingresar(c.CTX["personas"][uid3]["tel"], prep["clave"], prep["huella"], etiqueta="sesion para pedir")[0], idem=True, cuerpo={"monto": {"monto": "100.00", "moneda": "BOB"}, "motivo": "ERROR_MONTO"}, etiqueta="pedir reembolso " + q)
def aprobar(rid, q):
    for quien in ("admin", "tesoreria", "riesgos", "cumplimiento"):
        tel, sem = prep["ops"][quien]
        z = c.http("POST", f"/pagos/reembolsos/{rid}/aprobacion", token=c.ingresar(tel, prep["clave"], prep["huella"], sem, etiqueta="sesion " + quien)[0], idem=True, etiqueta="aprobar reembolso " + q)
        if z.estado != 403: return z
    return z
def saldo(uid): return c.uno(f"SELECT saldo_disponible FROM nucleo_financiero.cuenta_billetera WHERE usuario_id = '{uid}' AND moneda = 'BOB' AND tipo <> 'GRUPO'")
def del_grupo(gid): return c.uno(f"SELECT saldo_total FROM nucleo_financiero.cuenta_billetera WHERE grupo_id = '{gid}'")

prep = c.preparar(); prev = []; ANTES = os.environ.get("ANTES")
_sql = c.sql
def sin_retirados(q, *a, **k):      # los pasos comunes buscan la participacion por persona; con ida y vuelta hay dos
    return _sql(q.replace("FROM grupos.participante WHERE grupo_id = ", "FROM grupos.participante WHERE estado <> 'RETIRADO' AND grupo_id = ") if q.lstrip().startswith("SELECT usuario_id, id") else q, *a, **k)
c.sql = sin_retirados
def ida_y_vuelta():
    gid, org, res = c.CTX["grupo"], c.CTX["tok_org"], []
    for tel, (tk, uid) in c.CTX["participantes"].items():
        x = c.http("POST", f"/grupos/{gid}/retiros", token=tk, idem=True, cuerpo={"motivo": "cambio de planes"}, etiqueta="irse antes de iniciar")
        en = c.http("POST", f"/grupos/{gid}/enlace-del-grupo", token=org, etiqueta="enlace otra vez"); so = c.http("POST", "/grupos/enlace-del-grupo/solicitudes", token=tk, cuerpo={"codigo": en.get("codigo"), "mensaje": "Vuelvo"}, etiqueta="volver a pedir")
        sol = so.get("solicitudId") or next((s["solicitudId"] for s in (c.http("GET", f"/grupos/{gid}/solicitudes", token=org).cuerpo or []) if s.get("usuarioId") == uid), None)
        ac = c.http("POST", f"/grupos/solicitudes/{sol}/decision", token=org, idem=True, cuerpo={"decision": "ACEPTAR"}, etiqueta="aceptar otra vez")
        d = c.http("GET", f"/grupos/{gid}/detalle", token=tk); c.http("POST", f"/grupos/{gid}/reglamento/firma", token=tk, cuerpo={"hashReglamento": (d.get("reglamento") or {}).get("hash"), "aceptaReglamento": True}, etiqueta="firmar otra vez")
        res.append((x.estado, x.get("posicion") or x.get("codigo"), so.estado, ac.estado, sorted(f[0] for f in _sql(f"SELECT estado FROM grupos.participante WHERE grupo_id = '{gid}' AND usuario_id = '{uid}'"))))
    ver("0 irse y volver antes de iniciar", all(r_[0] == 201 and r_[3] in (200, 201) and r_[4].count("RETIRADO") == 1 and len(r_[4]) == 2 for r_ in res), f"(irse, posicion, pedir, aceptar, participaciones) {res}")
def salir_antes():
    global antes3
    c.esperar_cuotas_confirmadas(c.CTX["grupo"])
    gid = c.CTX["grupo"]; t3 = c.sql(f"SELECT t.cupo_id FROM grupos.turno t WHERE t.grupo_id = '{gid}' AND t.orden_asignado = 3")[0][0]; uid = c.uno(f"SELECT p.usuario_id FROM grupos.cupo k JOIN grupos.participante p ON p.id = k.participante_id WHERE k.id = '{t3}'")
    tk = next(tk for _, tk, u in c.CTX["miembros"] if u == uid); antes3 = saldo(uid); ini = c.uno(f"SELECT min(fecha_inicio) > (now() AT TIME ZONE 'America/La_Paz')::date FROM grupos.periodo WHERE grupo_id = '{gid}'"); pre = c.http("GET", f"/grupos/{gid}/retiros/previa", token=tk)
    z = c.http("POST", f"/grupos/{gid}/retiros", token=tk, idem=True, cuerpo={"motivo": "cambio de planes"}, etiqueta="irse con la cuota 1 pagada, antes de la fecha de inicio"); c.CTX["se_fue"] = (uid, t3)
    ver("1 se va antes de empezar, cuota pagada", z.estado == 201 and pre.estado == 200 and pre["montoADevolver"]["monto"] == "100.00", f"todavia no empezo {ini}; previa {pre.estado} {pre.get('montoADevolver')} {pre.get('momento')}; irse {z.estado} {z.get('posicion') or z.get('codigo')}")
AVISO = lambda: f"FROM grupos.evento_dominio WHERE tipo = 'grupos.reparto_del_cierre' AND payload->>'grupoId' = '{gid}'"
filas = lambda: c.sql(f"SELECT tipo, usuario_id = '{uid3}', monto, estado FROM nucleo_financiero.reparto_del_cierre WHERE grupo_id = '{gid}' ORDER BY orden")
if len(sys.argv) > 3:
    gid, uid3 = sys.argv[2:4]; antes3, queda0 = saldo(uid3), del_grupo(gid)
    e2, bolsa = c.sql(f"SELECT e.estado, e.monto_bolsa_bruto FROM entregas.entrega_fondo e JOIN grupos.turno t ON t.id = e.turno_id WHERE t.grupo_id = '{gid}' AND t.orden_asignado = 2")[0]
    docker("stop", "aportaya-nucleo-financiero"); fin = c.uno(f"SELECT estado FROM grupos.grupo WHERE id = '{gid}'")
else:
    for _, fn in c.PASOS[:3]: fn(prep)
    if os.environ.get("IDA_Y_VUELTA"): ida_y_vuelta()
    for _, fn in c.PASOS[3:6]: fn(prep)
    if ANTES: salir_antes()
    for _, fn in c.PASOS[6:8]: fn(prep)
    prev = [f"{p} {e}: {d[:160]}" for p, e, d in B.resultados if e != "PASS"]
    if prev: print("ANTES del retiro no dio PASS:", *prev, sep="\n  ")
    gid = c.CTX["grupo"]; c.renovar_sesiones(prep)
    per2, (t3, _, cupo3, per3) = c.CTX["turnos"][1][3], c.CTX["turnos"][2]
    if ANTES: uid3 = c.CTX["se_fue"][0]; part3 = c.uno(f"SELECT id FROM grupos.participante WHERE grupo_id = '{gid}' AND usuario_id = '{uid3}'")
    else: part3, uid3 = c.sql(f"SELECT p.id, p.usuario_id FROM grupos.cupo k JOIN grupos.participante p ON p.id = k.participante_id WHERE k.id = '{cupo3}'")[0]
    nom3, tk3 = next((n, t) for n, t, u in c.CTX["miembros"] if u == uid3)
    abrir(gid, per2); c.esperar(f"SELECT count(*) FROM aportes.obligacion_aporte WHERE periodo_id = '{per2}'", lambda v: v and int(v) >= (2 if ANTES else 3), 150); c.esperar_cuotas_confirmadas(gid)
    r = lambda x: (x.estado, x.get("codigo"), (x.get("detalle") or {}).get("monto"))
    if not ANTES:
        previa = lambda q: c.http("GET", f"/grupos/{gid}/retiros/previa", token=tk3, etiqueta="previa " + q)
        irse = lambda q, k=True: c.http("POST", f"/grupos/{gid}/retiros", token=tk3, idem=k, cuerpo={"motivo": "me mudo de ciudad"}, etiqueta="irse " + q)
        al_dia = previa("al dia")
        suya = c.uno(f"SELECT id FROM aportes.obligacion_aporte WHERE periodo_id = '{per2}' AND participante_id = '{part3}' AND tipo = 'APORTE_PERIODICO'")
        vence = lambda d: c.sql(f"UPDATE aportes.obligacion_aporte SET fecha_vencimiento = (now() AT TIME ZONE 'America/La_Paz')::date - {d} WHERE id = '{suya}'")
        vence(0); hoy = previa("vence hoy")                     # limite: el dia del vencimiento todavia no esta vencida
        vence(1); v1, i1 = previa("vencida ayer"), irse("vencida ayer")
        sigue = c.uno(f"SELECT estado FROM grupos.participante WHERE id = '{part3}'"); sol0 = c.uno(f"SELECT count(*) FROM grupos.solicitud_retiro WHERE participante_id = '{part3}'")
        ver("1 vencida no sale", r(v1)[:2] == r(i1)[:2] == (422, "AP-CU65-06") and r(i1)[2] == "100.00" and sigue == "ACTIVO" and sol0 == "0" and al_dia.estado == 200 and hoy.estado == 200,
            f"al dia {al_dia.estado} {al_dia.get('montoADevolver')} desde {al_dia.get('desde')}; vence hoy {hoy.estado}; vencida ayer: previa {r(v1)}, irse {r(i1)}; sigue {sigue}, solicitudes {sol0}")
        pago = c.pagar_cuota(nom3, tk3, suya)
        c.esperar(f"SELECT estado FROM aportes.obligacion_aporte WHERE id = '{suya}'", lambda v: v == "PAGADO", 90, 2); t0 = time.time(); p2 = previa("ya pago")
        while p2.estado != 200 and time.time() - t0 < 120: time.sleep(5); p2 = previa("ya pago")
        antes3 = saldo(uid3); k = str(c.uuid.uuid4()); i2, i2b, i3 = irse("ya pago", k), irse("la misma clave", k), irse("otra clave")
        sols = c.uno(f"SELECT count(*) FROM grupos.solicitud_retiro WHERE participante_id = '{part3}'")
        ver("2 la paga y se va", pago and p2.estado == 200 and p2["montoADevolver"]["monto"] == "200.00" and i2.estado == 201 and i2.get("posicion") == "ACREEDORA" and i2b.estado in (200, 201) and i2b.get("solicitudId") == i2.get("solicitudId") and i3.estado in (403, 409, 422) and sols == "1",
            f"previa {p2.estado} {p2.get('montoADevolver')} {p2.get('momento')} desde {p2.get('desde')} ({time.time() - t0:.0f} s); irse {i2.estado} {i2.get('posicion')}; misma clave {i2b.estado}; otra clave {r(i3)}; solicitudes {sols}")
    c.CTX["miembros"] = [m for m in c.CTX["miembros"] if m[2] != uid3]
    def pagan(per):
        for n, tk, u in c.CTX["miembros"]:
            o = c.uno(f"SELECT o.id FROM aportes.obligacion_aporte o JOIN grupos.participante p ON p.id = o.participante_id WHERE o.periodo_id = '{per}' AND o.tipo = 'APORTE_PERIODICO' AND p.usuario_id = '{u}'")
            if not c.pagar_cuota(n, tk, o): MAL.append("cuota de " + n)
    pagan(per2); t2, _, cupo2, _ = c.CTX["turnos"][1]; uid2 = c.uno(f"SELECT p.usuario_id FROM grupos.cupo k JOIN grupos.participante p ON p.id = k.participante_id WHERE k.id = '{cupo2}'")
    c.cuenta_de_destino(uid2, next(t for _, t, u in c.CTX["miembros"] if u == uid2))
    e2 = c.esperar(f"SELECT estado FROM entregas.entrega_fondo WHERE turno_id = '{t2}'", lambda v: v == "ENTREGADA", 600, 5); bolsa = c.uno(f"SELECT monto_bolsa_bruto FROM entregas.entrega_fondo WHERE turno_id = '{t2}'")
    abrir(gid, per3); c.esperar(f"SELECT count(*) FROM aportes.obligacion_aporte WHERE periodo_id = '{per3}'", lambda v: v and int(v) >= 2, 150); c.renovar_sesiones(prep); pagan(per3)
    c.esperar(f"SELECT datos->>'retenida' FROM entregas.estado_saga WHERE clave_negocio = '{per3}'", tope_s=180, cada=3); queda0 = del_grupo(gid)
    if DC:
        g1, g2 = pago_de(c.CTX["turnos"][0][3], part3), pago_de(per2, part3); grupos_con(str(AQUI / "sin-reparto.yml"))
        x1 = pedir(g1, "antes"); y1 = aprobar(x1.get("reembolsoId"), "antes"); c.esperar(f"SELECT saldo_disponible FROM nucleo_financiero.cuenta_billetera WHERE usuario_id = '{uid3}' AND moneda = 'BOB' AND tipo <> 'GRUPO'", lambda v: v != antes3, 90, 2)
        m1 = saldo(uid3); x2 = pedir(g2, "a la vez"); ver("3a reembolso antes del cierre", y1.estado == 200 and c.Decimal(m1) - c.Decimal(antes3) == 100 and x1.estado in (200, 201) and x2.estado in (200, 201), f"pedir {r(x1)[:2]}, aprobar {r(y1)[:2]}; su saldo {antes3} -> {m1}; el grupo {queda0} -> {del_grupo(gid)}; el segundo queda pedido {r(x2)[:2]}")
    docker("stop", "aportaya-nucleo-financiero")        # a proposito: el aviso del reparto sale con el libro apagado
    abrir(gid, per3, "fecha_entrega_prevista", 1); fin = c.esperar(f"SELECT estado FROM grupos.grupo WHERE id = '{gid}'", lambda v: v == "FINALIZADO", 240, 5)
if DC:
    time.sleep(70); sin = c.uno(f"SELECT count(*) {AVISO()}")
    if os.environ.get("GANA_REEMBOLSO"):       # terminado el grupo, el reembolso llega al libro antes que el reparto
        y2 = aprobar(x2.get("reembolsoId"), "gana"); docker("start", "aportaya-nucleo-financiero"); sano("aportaya-nucleo-financiero"); time.sleep(15); docker("stop", "aportaya-nucleo-financiero")
    grupos_con()      # termino con el reparto apagado; recien ahora se enciende
c.esperar(f"SELECT count(*) {AVISO()} AND estado = 'PUBLICADO'", lambda v: v == "1", 660, 3); sin_libro = (antes3, del_grupo(gid)); time.sleep(5)
if DC and not os.environ.get("GANA_REEMBOLSO"): y2 = aprobar(x2.get("reembolsoId"), "a la vez"); time.sleep(8)
docker("start", "aportaya-nucleo-financiero"); sano("aportaya-nucleo-financiero"); t0 = time.time()
c.esperar(f"SELECT count(*) FROM nucleo_financiero.reparto_del_cierre WHERE grupo_id = '{gid}' AND estado = 'PAGADO'", lambda v: v and int(v) >= 1, 300, 3); tardo = time.time() - t0
f1, q1, s1 = filas(), del_grupo(gid), saldo(uid3)
if DC:
    while time.time() - t0 < 90 and not (del_grupo(gid) == "0.00" and c.Decimal(saldo(uid3)) - c.Decimal(antes3) == 200): time.sleep(3)
    time.sleep(20); f1, q1, s1 = filas(), del_grupo(gid), saldo(uid3); x3, x4 = pedir(g1, "despues"), pedir(g2, "despues"); time.sleep(5)
    cuotas = [x[0] for x in c.sql(f"SELECT o.estado FROM aportes.obligacion_aporte o JOIN aportes.pago g ON g.obligacion_id = o.id WHERE g.id IN ('{g1}', '{g2}') ORDER BY g.id = '{g2}'")]
    ver("3c la cuota reembolsada de quien se fue", cuotas[0] == "ANULADO", f"la devuelta antes del cierre: {cuotas[0]}; la otra: {cuotas[1]}")
    est = c.sql(f"SELECT g.id = '{g1}', e.estado, e.monto FROM aportes.reembolso e JOIN aportes.pago g ON g.id = e.pago_id WHERE g.id IN ('{g1}', '{g2}') ORDER BY e.fecha_solicitud")
    ver("3b a la vez y despues: 200 una sola vez", sin == "0" and fin == "FINALIZADO" and q1 == "0.00" and c.Decimal(s1) - c.Decimal(antes3) == 200 and x3.estado >= 400 and x4.estado >= 400 and saldo(uid3) == s1,
        f"termino con el reparto apagado (avisos {sin}); aprobar con el libro apagado {r(y2)[:2]}; al volver el libro: reparto {f1}, reembolsos {est}; su saldo {antes3} -> {s1}; grupo {q1}; pedir despues {r(x3)[:2]} y {r(x4)[:2]}")
else: ver("3 cobra al cierre y el grupo queda en 0", e2 == "ENTREGADA" and bolsa == ("200.00" if ANTES else "300.00") and fin == "FINALIZADO" and f1 == ([["COMPLETA_BOLSA", "f", "100.00", "PAGADO"], ["DEVOLUCION", "t", "100.00", "PAGADO"]] if ANTES else [["DEVOLUCION", "t", "200.00", "PAGADO"]]) and q1 == "0.00" and c.Decimal(s1) - c.Decimal(antes3) == (100 if ANTES else 200),
    f"turno 2 {e2} bolsa {bolsa}; grupo {fin} con el libro apagado y {sin_libro[1]} adentro (antes {queda0}); al volver, {tardo:.0f} s: {f1}; grupo {q1}; su saldo {antes3} -> {s1}")
n0 = c.uno("SELECT max(numero) FROM nucleo_financiero.asiento_contable"); ev = c.uno(f"SELECT id FROM grupos.evento_dominio WHERE tipo = 'grupos.reparto_del_cierre' AND payload->>'grupoId' = '{gid}'")
c.sql(f"UPDATE grupos.evento_dominio SET estado = 'PENDIENTE', publicado_en = NULL WHERE id = '{ev}'")
c.sql(f"INSERT INTO grupos.evento_dominio (tipo, version, agregado, agregado_id, payload, metadatos, correlation_id) SELECT tipo, version, agregado, agregado_id, payload, metadatos, correlation_id FROM grupos.evento_dominio WHERE id = '{ev}'")
c.esperar(f"SELECT count(*) FROM grupos.evento_dominio WHERE tipo = 'grupos.reparto_del_cierre' AND payload->>'grupoId' = '{gid}' AND estado = 'PUBLICADO'", lambda v: v == "2", 90, 2)
reg = ""
for _ in range(30):
    reg = subprocess.run(["docker", "logs", "--since", "15m", "aportaya-nucleo-financiero"], capture_output=True, text=True).stdout
    if sum(gid in x and "CU-215" in x for x in reg.splitlines()) >= 3: break
    time.sleep(2)
vistos = [x.split("CU-215")[1][len(gid) + 9:] for x in reg.splitlines() if gid in x and "CU-215" in x]
ver("4 el aviso repetido no paga dos veces", len(vistos) >= 3 and filas() == f1 and del_grupo(gid) == q1 and saldo(uid3) == s1 and c.uno("SELECT max(numero) FROM nucleo_financiero.asiento_contable") == n0, f"el mismo y una copia con otro id: {vistos}; saldos y asientos iguales")
lin = c.sql(f"SELECT a.numero, k.codigo, m.debe, m.haber FROM nucleo_financiero.reparto_del_cierre r JOIN nucleo_financiero.transaccion_billetera t ON t.id = r.transaccion_id JOIN nucleo_financiero.asiento_contable a ON a.id = t.asiento_contable_id JOIN nucleo_financiero.movimiento_contable m ON m.asiento_id = a.id JOIN nucleo_financiero.cuenta_contable k ON k.id = m.cuenta_id WHERE r.grupo_id = '{gid}'")
tel3 = c.CTX["personas"][uid3]["tel"] if "personas" in c.CTX and uid3 in c.CTX["personas"] else c.uno(f"SELECT telefono_e164 FROM identidad.usuario WHERE id = '{uid3}'"); tk3 = c.ingresar(tel3, prep["clave"], prep["huella"], etiqueta="quien se fue vuelve a entrar")[0]
t9 = time.time()                                        # Kong tarda en volver a ver un servicio que se reinicio (E10): se mide, no se tapa
while c.http("GET", "/billetera/cuentas/propia?moneda=BOB", token=c.ingresar(c.uno(f"SELECT telefono_e164 FROM identidad.usuario WHERE id = '{uid3}'"), prep["clave"], prep["huella"], etiqueta="puerta")[0]).estado == 503 and time.time() - t9 < 120: time.sleep(3)
print(f"la puerta de entrada volvio a ver a nucleo-financiero a los {time.time() - t9:.0f} s de este punto")
mio = [m.get("monto") for m in c.http("GET", "/billetera/repartos", token=tk3, etiqueta="lo que recibi").get("items") or [] if m.get("grupoId") == gid]; otro = c.http("GET", "/contabilidad/repartos", token=tk3, etiqueta="INVALIDO lista de Tesoreria")
des = c.sql("SELECT count(*) FROM (SELECT asiento_id FROM nucleo_financiero.movimiento_contable GROUP BY 1 HAVING sum(debe) <> sum(haber)) x")
ver("5 asiento y lo que ve", (DC or ANTES and len(lin) == 4 or len(lin) == 2 and mio and mio[0]["monto"] == "200.00") and otro.estado == 403 and des == [["0"]], f"asiento {lin}; ve {mio}; lista de Tesoreria {otro.estado}; asientos descuadrados {des}")
print("RESULTADO:", "FALLA " + str(MAL) if MAL or prev else "PASA"); sys.exit(bool(MAL or prev))
