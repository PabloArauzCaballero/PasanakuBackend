#!/usr/bin/env python3
"""A1 · peor escenario y escenario límite del dinero, por HTTP (NGINX -> Kong -> servicios reales de `dev`). Datos sintéticos.
Reusa los ayudantes de scripts/ciclo_central_recorrido.py. La base solo se lee, salvo los operadores sintéticos que crea ese guion.

    ataques_dinero.py <TMP del stack> [caso ...]
"""
import concurrent.futures as cf, json, pathlib, subprocess, sys, time, uuid
from decimal import Decimal as De
RAIZ = pathlib.Path(__file__).resolve().parents[4]
sys.path.insert(0, str(RAIZ / "scripts"))
import ciclo_central_recorrido as c  # noqa: E402

TMP = pathlib.Path(sys.argv[1]); PEDIDOS = sys.argv[2:]
c.PYLIB, c.SECRETOS = TMP / "pylib", TMP / "secretos-a1"
c.OPERADORES = {k: (f"SINT-A1-{i}{k[:3].upper()}", f"+5917000971{i}", rol) for i, (k, rol) in enumerate({
    "cumplimiento": "OFICIAL_CUMPLIMIENTO", "contable": "CONTABILIDAD", "admin": "ADMIN_PLATAFORMA", "tesoreria": "TESORERIA"}.items())}
EST = TMP / "a1-estado.json"; E = json.loads(EST.read_text()) if EST.exists() else {}
class Bit:
    f = open(TMP / "a1-detalle.txt", "a")
    resultados, firmas = [], {}
    def linea(self, t=""): self.f.write(t[:900] + "\n"); self.f.flush()
    def veredicto(self, p, e, d, firma=None): self.linea(f"==> {p}: {e} {d}"); print(f"   prep {p}: {e}")
c.B = Bit()
PREP = c.preparar(); TOK = {}
def bob(m, mon="BOB"): return {"monto": m, "moneda": mon}
def cod(r): return f"{r.estado} {r.get('codigo') or r.get('estado') or ''}".strip()
def op(a):
    if a not in TOK: t, s = PREP["ops"][a]; TOK[a] = c.ingresar(t, PREP["clave"], PREP["huella"], s, a)[0]
    return TOK[a]
def tok(n):
    if n not in TOK or time.time() - TOK[n][1] > 600: TOK[n] = (c.ingresar(E[n]["tel"], PREP["clave"], PREP["huella"], None, n)[0], time.time())
    return TOK[n][0]
def preparar_grupo():
    if "ana" in E: return
    c.paso1_alta_y_kyc(PREP); c.paso2_organizador_y_grupo(PREP); c.paso3_participantes(PREP)
    gente = [c.CTX["nuevo"]] + [c.CTX["personas"][u] for _, (_, u) in c.CTX["participantes"].items()]
    for n, p in zip(("ana", "beto", "caro"), gente):
        E[n] = {k: p[k] for k in ("tel", "uid", "correo", "nombre", "doc")}
        E[n]["cta"] = c.esperar(f"SELECT id FROM nucleo_financiero.cuenta_billetera WHERE usuario_id='{p['uid']}' AND moneda='BOB'")
        E[n]["alias"] = c.uno(f"SELECT alias FROM grupos.participante WHERE usuario_id='{p['uid']}' LIMIT 1")
    E["grupo"] = c.CTX["grupo"]; EST.write_text(json.dumps(E)); EST.chmod(0o600)
def saldo(n): r = c.http("GET", f"/billetera/{E[n]['cta']}/saldo", tok(n)); return De(r["disponible"]["monto"])
def total(): return De(c.uno("SELECT sum(saldo_disponible + saldo_retenido) FROM nucleo_financiero.cuenta_billetera WHERE id IN ('%s','%s','%s')" % tuple(E[n]["cta"] for n in ("ana", "beto", "caro"))))
def recarga(n, monto, idem=True): return c.http("POST", "/billetera/recargas", tok(n), {"cuentaBilleteraId": E[n]["cta"], "monto": monto if isinstance(monto, dict) else bob(monto), "medio": "QR"}, idem=idem)
def cargar(n, monto):
    o = recarga(n, monto); assert o.estado in (200, 201), f"recarga {cod(o)} {o.cuerpo}"
    p = c.http("POST", f"/recargas-de-prueba/{o['ordenRecargaId']}/pago", tok(n), idem=True); assert p.estado in (200, 201), f"pago {cod(p)}"
def transferir(de, a, monto, idem=True, concepto="Prueba", token=None, cta=None, tipo="ALIAS", valor=None):
    return c.http("POST", "/billetera/transferencias", token or tok(de), {"cuentaOrigenId": cta or E[de]["cta"], "destino": {"tipo": tipo, "valor": valor or E[a]["alias"]}, "monto": monto if isinstance(monto, dict) else bob(monto), "concepto": concepto}, idem=idem)
def fijar(n, objetivo):
    s = saldo(n); o = De(objetivo)
    if s < o: cargar(n, f"{o - s:.2f}")
    elif s > o:
        r = transferir(n, "caro" if n != "caro" else "ana", f"{s - o:.2f}"); assert r.estado == 201, cod(r)
R = {}
def caso(f): R[f.__name__] = f; return f

@caso
def recarga_limites():
    malos = {"cero": bob("0.00"), "negativa": bob("-5.00"), "tres decimales": bob("1.005"), "sin decimales": bob("5"), "numero y no texto": {"monto": 5.0, "moneda": "BOB"}, "otra moneda": bob("5.00", "USD"), "moneda inventada": bob("5.00", "XXX"), "gigante": bob("999999999999.99"), "mas digitos que la base": bob("9999999999999999.99"), "texto": bob("cien")}
    s0 = saldo("ana"); d = {k: cod(recarga("ana", v)) for k, v in malos.items()}; minimo = cod(recarga("ana", "0.01"))
    mal = [k for k, v in d.items() if not v.startswith("4")]
    return not mal and saldo("ana") == s0, f"{d}; mínimo 0,01 -> {minimo}; aceptados o con 500: {mal}"
@caso
def recarga_doble_pago():
    o = recarga("ana", "10.00"); s0 = saldo("ana"); T = tok("ana")
    with cf.ThreadPoolExecutor(8) as x: rs = list(x.map(lambda _: c.http("POST", f"/recargas-de-prueba/{o['ordenRecargaId']}/pago", T, idem=True), range(8)))
    return saldo("ana") - s0 == 10 and all(r.estado < 500 for r in rs), f"8 pagos a la vez, claves distintas: {sorted(cod(r) for r in rs)}; acreditó {saldo('ana') - s0}"
@caso
def recarga_ajena():
    o = recarga("ana", "10.00"); i = o["ordenRecargaId"]
    d = {"ver": cod(c.http("GET", f"/billetera/recargas/{i}", tok("beto"))), "pagar": cod(c.http("POST", f"/recargas-de-prueba/{i}/pago", tok("beto"), idem=True)), "acreditar a mano": cod(c.http("POST", f"/billetera/recargas/{i}/acreditacion", tok("ana"), {}, idem=True)), "pedir en cuenta ajena": cod(c.http("POST", "/billetera/recargas", tok("beto"), {"cuentaBilleteraId": E["ana"]["cta"], "monto": bob("5.00"), "medio": "QR"}, idem=True))}
    return all(v.startswith("4") for v in d.values()), str(d)
@caso
def lectura_ajena():
    a = E["ana"]["cta"]; t = tok("beto"); d = {r: cod(c.http("GET", r.format(a), t)) for r in ("/billetera/{}/saldo", "/billetera/{}/movimientos", "/billetera/{}/extracto?desde=2026-12-01&hasta=2026-12-25", "/contabilidad/reversos", "/billetera/bloqueos", "/billetera/recargas", "/custodia/conciliaciones")}
    d["sin token"] = cod(c.http("GET", f"/billetera/{a}/saldo"))
    return all(v[:3] in ("401", "403", "404", "422") for v in d.values()), str(d)
@caso
def transferencia_limites():
    fijar("ana", "50.00"); t0 = total()
    malos = {"cero": "0.00", "negativa": "-10.00", "un centavo de más": "50.01", "tres decimales": "1.005", "USD": bob("1.00", "USD")}
    d = {k: cod(transferir("ana", "beto", v)) for k, v in malos.items()}
    d["a sí misma"] = cod(transferir("ana", "ana", "1.00")); d["alias inexistente"] = cod(transferir("ana", "beto", "1.00", valor="nadie-asi")); d["sin clave"] = cod(transferir("ana", "beto", "1.00", idem=None))
    s = saldo("ana"); ok1 = all(v.startswith("4") for v in d.values()) and s == 50
    minimo = transferir("ana", "beto", "0.01"); exacto = transferir("ana", "beto", "49.99")
    return ok1 and minimo.estado == exacto.estado == 201 and saldo("ana") == 0 and total() == t0, f"{d}; 0,01 -> {cod(minimo)}; saldo exacto -> {cod(exacto)}, queda {saldo('ana')}; total {t0} -> {total()}"
@caso
def transferencia_cuenta_ajena():
    fijar("ana", "50.00"); r = transferir("beto", "beto", "10.00", cta=E["ana"]["cta"]); r2 = transferir("beto", "caro", "10.00", cta=E["ana"]["cta"])
    return r.estado >= 400 and r2.estado >= 400 and saldo("ana") == 50, f"beto mueve la plata de ana: {cod(r)} / {cod(r2)}; saldo {saldo('ana')}"
@caso
def transferencia_sobregiro_simultaneo():
    fijar("ana", "50.00"); t0 = total(); T = tok("ana")
    with cf.ThreadPoolExecutor(10) as x: rs = list(x.map(lambda _: transferir("ana", "beto", "50.00", token=T), range(10)))
    n = sum(r.estado == 201 for r in rs)
    return n == 1 and saldo("ana") == 0 and total() == t0 and all(r.estado < 500 for r in rs), f"10 a la vez por todo el saldo: {n} pasan; {sorted(cod(r) for r in rs)}; queda {saldo('ana')}; total {t0} -> {total()}"
@caso
def transferencia_doble_toque():
    fijar("ana", "50.00"); T = tok("ana"); k = str(uuid.uuid4())
    with cf.ThreadPoolExecutor(8) as x: rs = list(x.map(lambda _: transferir("ana", "beto", "5.00", token=T, idem=k), range(8)))
    s = saldo("ana"); otro = transferir("ana", "beto", "6.00", idem=k); rep = transferir("ana", "beto", "5.00", idem=k)
    return s == 45 and otro.estado in (409, 422) and saldo("ana") == 45 and all(r.estado < 500 for r in rs), f"8 toques, misma clave: {sorted(cod(r) for r in rs)}; saldo 50 -> {s}; misma clave, otro importe: {cod(otro)}; repetida después: {cod(rep)}"
@caso
def transferencias_cruzadas():
    fijar("ana", "50.00"); fijar("beto", "50.00"); t0 = total(); TA, TB = tok("ana"), tok("beto"); i0 = time.time()
    def una(i): return transferir("ana", "beto", "1.00", token=TA) if i % 2 else transferir("beto", "ana", "1.00", token=TB)
    with cf.ThreadPoolExecutor(12) as x: rs = list(x.map(una, range(40)))
    return all(r.estado == 201 for r in rs) and total() == t0, f"40 cruzadas: { {e: [r.estado for r in rs].count(e) for e in sorted({r.estado for r in rs})} } en {time.time() - i0:.1f} s; total {t0} -> {total()}"
@caso
def transferencia_textos():
    fijar("ana", "50.00"); d = {}
    for k, v in {"emoji": "🎉👩‍👩‍👧", "140 letras": "ñ" * 140, "141 letras": "a" * 141, "vacío": "", "etiqueta html": "<script>alert(1)</script>", "nulo": "a\u0000b", "comilla": "'; DROP TABLE x;--"}.items(): d[k] = cod(transferir("ana", "beto", "1.00", concepto=v))
    return all(not v.startswith("5") for v in d.values()) and d["141 letras"].startswith("4"), str(d)
@caso
def nucleo_muere_a_mitad():
    fijar("caro", "50.00"); t0 = total(); T = tok("caro"); ks = [str(uuid.uuid4()) for _ in range(20)]
    def una(k):
        try: return transferir("caro", "beto", "1.00", token=T, idem=k).estado
        except Exception as e: return type(e).__name__
    with cf.ThreadPoolExecutor(4) as x:
        fs = [x.submit(una, k) for k in ks]; time.sleep(.35); subprocess.run(["docker", "kill", "aportaya-nucleo-financiero"], capture_output=True); antes = [f.result() for f in fs]
    subprocess.run(["docker", "start", "aportaya-nucleo-financiero"], capture_output=True); fin = time.time() + 120
    while time.time() < fin and subprocess.run(["docker", "inspect", "-f", "{{.State.Health.Status}}", "aportaya-nucleo-financiero"], capture_output=True, text=True).stdout.strip() != "healthy": time.sleep(1)
    sano = time.time(); malas = 0  # el contenedor ya dice estar sano: cuanto tarda la entrada publica en volver a encontrarlo
    while time.time() < sano + 150:
        if c.http("GET", f"/billetera/{E['caro']['cta']}/saldo", T).estado == 200: break
        malas += 1; time.sleep(.5)
    volvio = time.time() - sano; desp = [una(k) for k in ks]; s = saldo("caro"); cuenta = lambda l: {str(e): l.count(e) for e in dict.fromkeys(l)}
    return s == 30 and total() == t0, f"20 envíos con muerte a mitad: {cuenta(antes)}; repetidos con la misma clave: {cuenta(desp)}; saldo 50 -> {s} (esperado 30); total {t0} -> {total()}; con el servicio ya sano, la entrada siguio fallando {volvio:.0f} s ({malas} intentos)"
@caso
def dependencias_caidas():
    """Pausa cada dependido, intenta mover plata, lo devuelve y repite con la MISMA clave: cada operación tiene que ocurrir una vez."""
    fijar("caro", "50.00"); t0 = total(); T = tok("caro"); d, mal = {}, []
    for dep in ("aportaya-kafka", "aportaya-redis", "aportaya-tarifas", "aportaya-identidad", "aportaya-grupos", "aportaya-postgres"):
        k = str(uuid.uuid4()); s0 = saldo("caro"); subprocess.run(["docker", "pause", dep], capture_output=True); i0 = time.time()
        try:
            try: x = cod(transferir("caro", "beto", "1.00", token=T, idem=k))
            except Exception as e: x = type(e).__name__
        finally: seg = time.time() - i0; subprocess.run(["docker", "unpause", dep], capture_output=True)
        fin = time.time() + 60; y = None
        while time.time() < fin:
            try: y = transferir("caro", "beto", "1.00", token=T, idem=k)
            except Exception: y = None
            if y and y.estado == 201: break
            time.sleep(1)
        vuelta = time.time() - fin + 60; s1 = saldo("caro")
        d[dep[9:]] = f"caído: {x} en {seg:.1f} s; al volver: {cod(y) if y else 'sin respuesta'} a los {vuelta:.0f} s; movió {s0 - s1}"
        if s0 - s1 != 1 or seg > 20: mal.append(dep[9:])
    return not mal and total() == t0, f"{json.dumps(d, ensure_ascii=False)}; total {t0} -> {total()}; revisar: {mal}"
@caso
def funciones_de_operador():
    t = tok("ana"); a = E["beto"]["cta"]; tr = c.uno(f"SELECT transaccion_id FROM nucleo_financiero.movimiento_billetera WHERE cuenta_billetera_id='{a}' LIMIT 1") or str(uuid.uuid4())
    d = {"reverso": cod(c.http("POST", "/billetera/reversos", t, {"transaccionOriginalId": tr, "tipo": "ANULACION", "motivo": "motivo de prueba suficientemente largo"}, idem=True)),
         "bloqueo": cod(c.http("POST", "/billetera/bloqueos", t, {"cuentaBilleteraId": a, "autoridad": "ASFI", "tipoOrden": "EMBARGO", "numeroOficio": "X", "alcance": "TOTAL", "documentoUrl": "https://ejemplo.invalid/a", "hashDocumento": "a" * 64}, idem=True)),
         "cierre diario": cod(c.http("POST", "/contabilidad/cierres-diarios", t, {"fecha": "2026-12-24"}, idem=True)), "acreditar rescate": cod(c.http("POST", "/billetera/inversiones/acreditaciones", t, {"cuentaBilleteraId": E["ana"]["cta"], "monto": bob("100.00"), "referenciaId": str(uuid.uuid4())}, idem=True)),
         "pago a tercero": cod(c.http("POST", f"/billetera/retenciones/{uuid.uuid4()}/pago-a-tercero", t, {}, idem=True))}
    return all(v[:3] in ("401", "403", "404") for v in d.values()), str(d)
@caso
def sesion_cerrada():
    t = c.ingresar(E["caro"]["tel"], PREP["clave"], PREP["huella"], None, "caro")[0]; r = c.http("DELETE", "/sesion", t); time.sleep(3)
    x = transferir("caro", "ana", "0.01", token=t); alt = t[:-6] + ("AAAAAA" if t[-6:] != "AAAAAA" else "BBBBBB"); y = transferir("caro", "ana", "0.01", token=alt); TOK.pop("caro", None)
    return x.estado == y.estado == 401, f"cerrar {r.estado}; transferir después {cod(x)}; token alterado {cod(y)}"
@caso
def cuadre():
    des = c.uno("SELECT count(*) FROM (SELECT asiento_id FROM nucleo_financiero.movimiento_contable GROUP BY 1 HAVING sum(debe) <> sum(haber)) x")
    mal = c.uno("SELECT count(*) FROM nucleo_financiero.cuenta_billetera WHERE (saldo_disponible < 0 OR saldo_retenido < 0) AND NOT permite_saldo_negativo")
    return des == mal == "0", f"asientos descuadrados {des}; billeteras de personas en negativo {mal}"

if __name__ == "__main__":
    preparar_grupo(); fallas = 0
    for n in PEDIDOS or list(R):
        t0 = time.time()
        try: ok, d = R[n]()
        except Exception as x: ok, d = None, f"{type(x).__name__}: {str(x)[:400]}"
        fallas += ok is not True; print(f"[{ {True: 'PASS', False: 'FAIL', None: 'ERROR'}[ok] }] {n} ({time.time() - t0:.0f}s) {d}", flush=True)
    sys.exit(fallas > 0)
