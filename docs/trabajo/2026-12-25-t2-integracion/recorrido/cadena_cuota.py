#!/usr/bin/env python3
"""T2 · la cadena del pago de una cuota con saldo (#1080 + #1052 + -h7 de E17 + -h22 de E1), por HTTP y con servicios reales.
    [DESDE8=1 | SOLO5=1] cadena_cuota.py <TMP del stack> <guion de docker compose que acepta EXTRA=archivo>        sale 0 solo si todo da lo esperado
DOBLES DECLARADOS: el reloj de los periodos, la fecha de ingreso al grupo en UN caso, los codigos del correo (se recuperan de su HMAC local) y
la billetera trabada con un candado de la base, para ver el pago «en proceso»."""
import concurrent.futures as cf, hashlib, hmac, os, pathlib, subprocess, sys, threading, time, uuid
RAIZ = pathlib.Path(__file__).resolve().parents[4]; sys.path.insert(0, str(RAIZ / "scripts"))
import ciclo_central_recorrido as c  # noqa: E402
TMP, DC = pathlib.Path(sys.argv[1]), sys.argv[2]; c.PYLIB, c.SECRETOS = TMP / "pylib", TMP / "secretos"; AQUI = pathlib.Path(__file__).resolve().parent / "stack"
SAL = TMP / "cuota"; SAL.mkdir(exist_ok=True); B = c.B = c.Bitacora(SAL / f"cuota-{time.strftime('%H%M%S')}.txt"); MAL = []
def ver(que, bien, detalle):
    B.veredicto(que, "PASS" if bien else "FAIL", detalle)
    if not bien: MAL.append(que)
def docker(*a): return subprocess.run(["docker", *a], check=True, capture_output=True, text=True).stdout
def sano(s):
    for _ in range(90):
        if docker("inspect", "-f", "{{.State.Health.Status}}", s).strip() == "healthy": return
        time.sleep(2)
    raise SystemExit(s + " no volvio")
def aportes_con(exigir):
    ex = SAL / "factor.yml"; ex.write_text(f"services:\n  aportes:\n    environment: {{ CUOTA_EXIGIR_SEGUNDO_FACTOR: '{exigir}' }}\n")
    subprocess.run([DC, "up", "-d", "--no-build", "--no-deps", "aportes"], check=True, capture_output=True, env={**os.environ, "EXTRA": str(ex)}); sano("aportaya-aportes"); time.sleep(3)
v = lambda r: f"{r.estado} {r.get('codigo') or r.get('estadoPago') or ''}".strip()
prep = c.preparar(); aportes_con("true")
for _, fn in c.PASOS[:4]: fn(prep)
gid = c.CTX["grupo"]; P = {}
def paso_libre(sem):
    m = c.SECRETOS / ("paso-" + hashlib.sha256(sem.encode()).hexdigest()[:12]); u = int(m.read_text()) if m.exists() else 0
    while int(time.time() // 30) <= u: time.sleep(.3)
    p = int(time.time() // 30); m.write_text(str(p)); return c.totp(sem, p)
for i, (n, tk, uid) in enumerate(c.CTX["miembros"]):
    f = c.http("POST", "/sesion/factores/totp", token=tk); c.http("POST", f"/sesion/factores/totp/{f['factorId']}/confirmacion", token=tk, cuerpo={"codigo": paso_libre(f["semilla"])})
    P["ABC"[i]] = {"n": n, "uid": uid, "tel": c.CTX["personas"][uid]["tel"], "correo": c.CTX["personas"][uid]["correo"], "sem": f["semilla"], "clave": prep["clave"], "tk": tk, "t": time.time(), "cta": c.http("GET", "/billetera/cuentas/propia?moneda=BOB", token=tk)["cuentaId"],
                   "part": c.uno(f"SELECT id FROM grupos.participante WHERE grupo_id = '{gid}' AND usuario_id = '{uid}'")}
def tok(a):
    p = P[a]
    if time.time() - p["t"] > 500: p["tk"] = c.ingresar(p["tel"], p["clave"], prep["huella"], p["sem"], a)[0]; p["t"] = time.time()
    return p["tk"]
PER = [t[3] for t in c.CTX["turnos"]] if c.CTX.get("turnos") else [x[0] for x in c.sql(f"SELECT id FROM grupos.periodo WHERE grupo_id = '{gid}' ORDER BY numero")]
def cuota(a, k): return c.esperar(f"SELECT id FROM aportes.obligacion_aporte WHERE periodo_id = '{PER[k - 1]}' AND participante_id = '{P[a]['part']}' AND tipo = 'APORTE_PERIODICO'", tope_s=150)
def est(o): return c.uno(f"SELECT estado FROM aportes.obligacion_aporte WHERE id = '{o}'")
def pagos(o): return [x[0] for x in c.sql(f"SELECT coalesce((SELECT h.estado_nuevo FROM aportes.historial_estado_pago h WHERE h.pago_id = p.id ORDER BY h.fecha_hora DESC LIMIT 1), p.estado) FROM aportes.pago p WHERE p.obligacion_id = '{o}' ORDER BY p.fecha_hora_pago")]
def debitos(o): return int(c.uno(f"SELECT count(*) FROM nucleo_financiero.movimiento_billetera m JOIN aportes.pago p ON m.glosa LIKE '%' || p.id || '%' WHERE p.obligacion_id = '{o}' AND m.cuenta_billetera_id IN (SELECT id FROM nucleo_financiero.cuenta_billetera WHERE usuario_id IS NOT NULL AND tipo <> 'GRUPO')"))
def saldo(a): return c.uno(f"SELECT saldo_disponible FROM nucleo_financiero.cuenta_billetera WHERE id = '{P[a]['cta']}'")
SIN_DEBITO = f"""SELECT count(*) FROM aportes.obligacion_aporte o WHERE o.grupo_id = '{gid}' AND o.estado = 'PAGADO' AND NOT EXISTS (SELECT 1 FROM aportes.pago p JOIN nucleo_financiero.movimiento_billetera m
  ON m.glosa LIKE '%' || p.id || '%' WHERE p.obligacion_id = o.id)"""
VISTO = {"vueltas": 0, "sin_debito": 0}; FIN = threading.Event()
def vigila():
    while not FIN.is_set():
        try: VISTO["sin_debito"] += int(c.uno(SIN_DEBITO)); VISTO["vueltas"] += 1
        except Exception: pass
        time.sleep(.15)
threading.Thread(target=vigila, daemon=True).start()
def cargar(a, m):
    k = str(uuid.uuid4()); r = c.http("POST", "/billetera/recargas", token=tok(a), idem=k, cuerpo={"cuentaBilleteraId": P[a]["cta"], "monto": {"monto": m, "moneda": "BOB"}, "medio": "QR"}, etiqueta="cargar " + m)
    z = c.http("POST", f"/recargas-de-prueba/{r.get('ordenRecargaId')}/pago", token=tok(a), idem=True); 
    if z.estado not in (200, 201): raise RuntimeError(f"recarga {m}: {v(r)} {v(z)}")
def desafio(a, o, clave, monto="100.00", prop="PAGO_CUOTA"): return c.http("POST", "/sesiones/desafios", token=tok(a), idem=True, cuerpo={"proposito": prop, "ligadura": {"cuentaBilleteraId": P[a]["cta"], "instrumentoDestinoId": o, "monto": monto, "moneda": "BOB", "claveIdempotencia": clave}}, etiqueta="desafio")
def verificar(a, d, cod): return c.http("POST", f"/sesiones/desafios/{d.get('desafioId')}/verificacion", token=tok(a), cuerpo={"factor": {"tipo": "TOTP", "valor": cod}}, etiqueta="verificar desafio")
def evid(a, o, clave, **k):
    d = desafio(a, o, clave, **k); r = verificar(a, d, paso_libre(P[a]["sem"])) if d.estado < 300 else d
    return r
def pagar(a, o, clave, ev=None): return c.http("POST", f"/aportes/obligaciones/{o}/pago-con-saldo", token=tok(a), idem=clave, cuerpo={"cuentaBilleteraId": P[a]["cta"], "evidenciaMfa": ev} if ev else {}, etiqueta="pagar cuota")
def pagada(o, tope=60): return c.esperar(f"SELECT estado FROM aportes.obligacion_aporte WHERE id = '{o}'", lambda x: x == "PAGADO", tope, .5)
def limpia(o): return est(o) not in ("PAGADO",) and debitos(o) == 0 and not [x for x in pagos(o) if x not in ("RECHAZADO",)]
K = lambda: str(uuid.uuid4())

def abrir(k): c.sql(f"""UPDATE grupos.periodo p SET fecha_inicio = p.fecha_inicio - d.n, fecha_limite_pago = p.fecha_limite_pago - d.n, fecha_fin_gracia = p.fecha_fin_gracia - d.n, fecha_entrega_prevista = p.fecha_entrega_prevista - d.n
      FROM (SELECT fecha_inicio - (now() AT TIME ZONE 'America/La_Paz')::date AS n FROM grupos.periodo WHERE id = '{PER[k - 1]}') d WHERE p.grupo_id = '{gid}'""")
if os.environ.get("SOLO5"):          # nueve vueltas de seis toques iguales, con el saldo justo
    abrir(2); [cuota(x, 2) for x in "ABC"]; abrir(3); vueltas = []
    for x in "ABC":
        for n in (1, 2, 3):
            o = cuota(x, n); cargar(x, "100.00"); k = K(); e = evid(x, o, k).get("evidencia"); tok(x)
            with cf.ThreadPoolExecutor(6) as ex: z = list(ex.map(lambda _: pagar(x, o, k, e), range(6)))
            f5 = pagada(o); time.sleep(1); ids = {q.get("pagoId") for q in z}; vueltas.append((sorted(v(q) for q in z), f5, debitos(o), saldo(x), len(ids)))
    bien = all(f == "PAGADO" and d == 1 and s == "0.00" and i == 1 and all(q.startswith("20") for q in r) for r, f, d, s, i in vueltas)
    ver("5 seis toques, nueve vueltas", bien, "; ".join(f"{dict((q, r.count(q)) for q in sorted(set(r)))} -> {f}, {d} debito, saldo {s}, {i} pago" for r, f, d, s, i in vueltas))
    FIN.set(); print("RESULTADO:", "FALLA" if MAL else "PASA"); sys.exit(bool(MAL))
if os.environ.get("DESDE8"): abrir(2); b2 = cuota("B", 2); abrir(3); b3 = cuota("B", 3); a2 = cuota("A", 2); cargar("A", "300.00")
else:
    # 1 · sin confirmar, sin saldo, casi, justo
    a1 = cuota("A", 1); s = pagar("A", a1, K()); k0 = K(); z0 = pagar("A", a1, k0, evid("A", a1, k0).get("evidencia")); cargar("A", "99.99"); k1 = K(); z1 = pagar("A", a1, k1, evid("A", a1, k1).get("evidencia"))
    ver("1 sin confirmar y sin saldo", v(s).startswith("422 AP-CU21-") and v(z0) == v(z1) == "422 AP-CU21-03" and limpia(a1) and saldo("A") == "99.99", f"sin confirmar {v(s)}; saldo 0,00 {v(z0)}; saldo 99,99 {v(z1)}; cuota {est(a1)}, pagos {pagos(a1)}, saldo {saldo('A')}")
    cargar("A", "400.01"); s = pagar("A", a1, K()); ver("1b sin confirmar, con saldo", v(s) == "422 AP-CU21-13" and limpia(a1), v(s))
    # 2 · la confirmacion era para otra cosa
    b1 = cuota("B", 1); kv = K(); vieja = evid("A", a1, kv).get("evidencia"); t_vieja = time.time(); r2 = {}
    k = K(); r2["otra cuota"] = pagar("A", a1, k, evid("A", b1, k).get("evidencia")); k = K(); r2["otra clave"] = pagar("A", a1, K(), evid("A", a1, k).get("evidencia"))
    k = K(); r2["otro importe"] = pagar("A", a1, k, evid("A", a1, k, monto="99.00").get("evidencia")); k = K(); r2["de un retiro"] = pagar("A", a1, k, evid("A", a1, k, prop="RETIRO").get("evidencia"))
    k = K(); eb = evid("B", a1, k).get("evidencia"); r2["de otra persona"] = pagar("A", a1, k, eb); k = K(); r2["la cuota de otra persona"] = pagar("A", b1, k, evid("A", b1, k).get("evidencia")); k = K(); r2["alterada"] = pagar("A", a1, k, "x.y.z")
    ver("2 confirmacion para otra cosa", all(x.estado in (403, 404, 422) for x in r2.values()) and limpia(a1) and limpia(b1) and saldo("A") == "500.00", f"{({q: v(x) for q, x in r2.items()})}; cuota {est(a1)}, saldo {saldo('A')}")
    # 3 · codigo errado, usado dos veces, y desafio gastado
    k = K(); d = desafio("A", a1, k); mala = verificar("A", d, "000000"); de_nuevo = verificar("A", d, paso_libre(P["A"]["sem"])); cod = paso_libre(P["A"]["sem"]); k3 = K(); u1 = verificar("A", desafio("A", a1, k3), cod); u2 = verificar("A", desafio("A", a1, K()), cod); atras = verificar("A", desafio("A", a1, K()), c.totp(P["A"]["sem"], int(time.time() // 30) - 10))
    ver("3 codigos", mala.estado >= 400 and de_nuevo.estado >= 400 and u1.estado == 200 and u2.estado >= 400 and atras.estado >= 400, f"errado {v(mala)}; el mismo desafio con el bueno {v(de_nuevo)}; bueno {u1.estado}; el mismo codigo otra vez {v(u2)}; de hace 5 minutos {v(atras)}")
    # 4 · en proceso: la billetera trabada, reintentos, otra clave, nucleo muere en el medio
    lock = subprocess.Popen(["docker", "exec", "aportaya-postgres", "psql", "-U", "pasanaku", "-d", "pasanaku", "-qc", "BEGIN; LOCK TABLE nucleo_financiero.movimiento_billetera IN SHARE ROW EXCLUSIVE MODE; SELECT pg_sleep(45); COMMIT;"], stdout=subprocess.DEVNULL); time.sleep(1); t0 = time.time()
    p1 = pagar("A", a1, k3, u1.get("evidencia")); p2 = pagar("A", a1, k3, u1.get("evidencia")); k = K(); p3 = pagar("A", a1, k, evid("A", a1, k).get("evidencia")); ob = c.http("GET", f"/aportes/obligaciones/{a1}", token=tok("A")); e4 = (est(a1), pagos(a1), debitos(a1), saldo("A"))
    docker("kill", "aportaya-nucleo-financiero"); docker("start", "aportaya-nucleo-financiero"); lock.wait(); sano("aportaya-nucleo-financiero"); fin = pagada(a1, 120); t4 = time.time() - t0; time.sleep(3); p4 = pagar("A", a1, k3, u1.get("evidencia")); k = K(); p5 = pagar("A", a1, k, evid("A", a1, k).get("evidencia"))
    ver("4 en proceso y reintento", p1.estado == 201 and p1.get("estadoPago") == "EN_PROCESO" and p2.estado == 200 and p2.get("pagoId") == p1.get("pagoId") and v(p3) == "422 AP-CU21-18" and e4[0] != "PAGADO" and e4[2] == 0 and fin == "PAGADO" and debitos(a1) == 1 and p4.estado == 200 and p4.get("pagoId") == p1.get("pagoId") and p5.estado == 422 and saldo("A") == "400.00",
        f"pagar {v(p1)}; reintento {v(p2)}, mismo pago {p2.get('pagoId') == p1.get('pagoId')}; otra clave {v(p3)}; mientras tanto cuota, pagos, debitos, saldo {e4}, pagoEnProceso {bool(ob.get('pagoEnProceso'))}; nucleo muere y vuelve: {fin} a los {t4:.0f} s, {debitos(a1)} debito, saldo {saldo('A')}; reintento despues {v(p4)} {p4.get('estadoPago')}; con otra clave {v(p5)}")
    # 5 · seis a la vez con la misma clave; y dos cuotas con plata para una
    cargar("B", "100.00"); k = K(); e = evid("B", b1, k).get("evidencia"); tk = tok("B")
    with cf.ThreadPoolExecutor(6) as ex: z = list(ex.map(lambda _: pagar("B", b1, k, e), range(6)))
    f5 = pagada(b1); time.sleep(2)
    ver("5 seis toques", f5 == "PAGADO" and debitos(b1) == 1 and saldo("B") == "0.00" and all(x.estado in (200, 201, 409) for x in z), f"{sorted(v(x) for x in z)} -> {f5}, {debitos(b1)} debito, saldo {saldo('B')}")
    abrir(2); b2 = cuota("B", 2); abrir(3); b3 = cuota("B", 3); a2 = cuota("A", 2); cargar("B", "100.00"); kk = [K(), K()]; ee = [evid("B", o, q).get("evidencia") for o, q in zip((b2, b3), kk)]; tok("B")
    with cf.ThreadPoolExecutor(2) as ex: z = list(ex.map(lambda i: pagar("B", (b2, b3)[i], kk[i], ee[i]), range(2)))
    for _ in range(60):
        es = sorted([est(b2), est(b3)])
        if "PAGADO" in es and "EN_PROCESO" not in pagos(b2) + pagos(b3): break
        time.sleep(1)
    ver("6 dos cuotas y plata para una", es.count("PAGADO") == 1 and debitos(b2) + debitos(b3) == 1 and saldo("B") == "0.00", f"{[v(x) for x in z]} -> {[est(b2), est(b3)]}, pagos {pagos(b2)} {pagos(b3)}, debitos {debitos(b2) + debitos(b3)}, saldo {saldo('B')}")
    # 7 · la confirmacion vencida: dura cinco minutos, se espera de verdad
    time.sleep(max(0, 330 - (time.time() - t_vieja))); z = pagar("A", a2, kv, vieja); kv2 = K(); 
    ver("7 confirmacion vencida", z.estado == 422 and limpia(a2), f"a los {time.time() - t_vieja:.0f} s {v(z)}; cuota {est(a2)}")
# 8 · recupero la clave hace un rato
def recuperar(a):
    p = P[a]; pid = K(); r = c.http("POST", "/cuenta/clave-olvidada", cuerpo={"pedidoId": pid, "correo": p["correo"], "huellaDispositivo": prep["huella"]}, etiqueta="clave olvidada"); h = c.esperar(f"SELECT hash_token FROM identidad.token_verificacion WHERE id = '{pid}'", tope_s=20); sec = c.CTX["inv"]
    # Ocho digitos: buscarlo tarda minutos. DOBLE: se cambia la huella por la de un codigo conocido, calculada igual que el servicio.
    n = "48151623"; c.sql(f"UPDATE identidad.token_verificacion SET hash_token = '{hmac.new(sec, f'clave-olvidada:{pid}:{p['uid']}:{n}'.encode(), hashlib.sha256).hexdigest()}' WHERE id = '{pid}'")
    nueva = "Sintetica-" + uuid.uuid4().hex[:12] + "9A"; z = c.http("POST", "/cuenta/clave-olvidada/confirmacion", cuerpo={"pedidoId": pid, "codigo": n, "claveNueva": nueva}, etiqueta="confirmar clave olvidada")
    if z.estado == 200: p["clave"] = nueva; p["t"] = 0
    return r, z
c.CTX["inv"] = docker("exec", "aportaya-identidad", "printenv", "INVITACIONES_CLAVE").strip().encode()
c1, c2, c3 = cuota("C", 1), cuota("C", 2), cuota("C", 3); cargar("C", "300.00"); pre = tok("C"); r, z = recuperar("C"); vieja_s = c.http("GET", f"/aportes/obligaciones/{c1}", token=pre); k = K(); e = evid("C", c1, k); g1 = pagar("C", c1, k, e.get("evidencia")); f = pagada(c1)
ret = desafio("C", str(uuid.uuid4()), K(), prop="RETIRO"); sinv = pagar("C", c2, K())
c.sql(f"CREATE TABLE IF NOT EXISTS public.t2_ingreso AS SELECT id, fecha_ingreso FROM grupos.participante WHERE id = '{P['C']['part']}'"); c.sql(f"UPDATE grupos.participante SET fecha_ingreso = now() + interval '1 minute' WHERE id = '{P['C']['part']}'")
k = K(); e2 = evid("C", c2, k); g2 = pagar("C", c2, k, e2.get("evidencia")); c.sql(f"UPDATE grupos.participante p SET fecha_ingreso = t.fecha_ingreso FROM public.t2_ingreso t WHERE t.id = p.id"); c.sql("DROP TABLE public.t2_ingreso")
ver("8 dentro de las 24 horas", r.estado == 202 and z.estado == 200 and vieja_s.estado == 401 and g1.estado == 201 and f == "PAGADO" and ret.estado >= 400 and v(sinv) == "422 AP-CU21-13" and v(g2) == "422 AP-CU21-17" and limpia(c2),
    f"recuperar {r.estado}/{z.estado}; la sesion anterior {vieja_s.estado}; cuota de un grupo de antes {v(g1)} -> {f}; confirmar un retiro {v(ret)}; sin confirmar {v(sinv)}; si hubiera entrado al grupo despues {v(g2)}, cuota {est(c2)}")
# 9 · con el interruptor apagado, como TEST hoy
aportes_con("false"); s0 = saldo("C"); g3 = pagar("C", c2, K()); f3 = pagada(c2); k = K(); g4 = pagar("A", a2, k, "x.y.z"); g5 = pagar("B", b3 if est(b3) != "PAGADO" else b2, K())
ver("9 con el factor apagado", g3.estado == 201 and f3 == "PAGADO" and debitos(c2) == 1 and v(g4) == "422 AP-CU21-14" and v(g5) == "422 AP-CU21-03", f"sin confirmar y dentro de las 24 horas {v(g3)} -> {f3}, saldo {s0} -> {saldo('C')}; una confirmacion que no vale {v(g4)}; sin saldo {v(g5)}")
aportes_con("true"); FIN.set(); time.sleep(1); tot = c.sql(f"SELECT count(*) FILTER (WHERE estado = 'PAGADO'), count(*) FROM aportes.obligacion_aporte WHERE grupo_id = '{gid}'")[0]; gr = c.uno(f"SELECT saldo_total FROM nucleo_financiero.cuenta_billetera WHERE grupo_id = '{gid}'")
ver("10 nunca pagada sin el debito", VISTO["sin_debito"] == 0 and VISTO["vueltas"] > 200 and c.Decimal(gr) == 100 * int(tot[0]), f"{VISTO['vueltas']} miradas durante todo el recorrido, {VISTO['sin_debito']} con una cuota pagada sin debito; {tot[0]} de {tot[1]} cuotas pagadas y {gr} en el grupo")
print("RESULTADO:", "FALLA " + str(MAL) if MAL else "PASA"); sys.exit(bool(MAL))
