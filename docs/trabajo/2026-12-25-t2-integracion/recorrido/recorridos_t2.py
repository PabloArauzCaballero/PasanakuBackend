#!/usr/bin/env python3
"""T2 · recorridos de punta a punta por HTTP (Kong -> servicios reales). Datos sinteticos. Reusa los ayudantes de
scripts/ciclo_central_recorrido.py. La base solo se LEE, salvo las precondiciones declaradas: operadores sinteticos y la
clave + TOTP de un subusuario invitado (el correo no sale del servicio en local).

    recorridos_t2.py <TMP del stack> [d a b c e f g r3 r4 ...]     estado entre corridas: <TMP>/t2-estado.json
"""
import base64, concurrent.futures as cf, hashlib, json, os, pathlib, secrets, sys, time, uuid
RAIZ = pathlib.Path(__file__).resolve().parents[4]
sys.path.insert(0, str(RAIZ / "scripts"))
import ciclo_central_recorrido as c  # noqa: E402

TMP = pathlib.Path(sys.argv[1]); PEDIDOS = sys.argv[2:] or list("dabcefg") + ["r3", "r4"]
c.PYLIB, c.SECRETOS = TMP / "pylib", TMP / "secretos-t2"
c.OPERADORES = {k: (f"SINT-T2-{i}{k[:3].upper()}", f"+5917000981{i}", rol) for i, (k, rol) in enumerate({
    "cumplimiento": "OFICIAL_CUMPLIMIENTO", "contable": "CONTABILIDAD", "carga": "OPERADOR_PUBLICIDAD",
    "aprueba": "OPERADOR_PUBLICIDAD", "modera": "MODERADOR_CONTENIDO", "soporte": "SOPORTE", "tesoreria": "TESORERIA",
    "admin1": "ADMIN_PLATAFORMA", "admin2": "ADMIN_PLATAFORMA"}.items())}
c.OPERADORES |= {"riesgo1": ("SINT-T2-RI1", "+59170009831", "RESPONSABLE_RIESGOS"), "contable2": ("SINT-T2-CO2", "+59170009833", "CONTABILIDAD"), "riesgo2": ("SINT-T2-RI2", "+59170009832", "RESPONSABLE_RIESGOS")}
EST = TMP / "t2-estado.json"; E = json.loads(EST.read_text()) if EST.exists() else {}
RES, LAT = {}, {}

class Bit:
    f = open(TMP / "t2-detalle.txt", "a")
    def linea(self, t=""): self.f.write(t[:900] + "\n"); self.f.flush()
c.B = Bit()
_http = c.http
def http(m, ruta, *a, **k):
    if m == "POST" and ruta.startswith("/publicidad/piezas-creativas/") and ruta.endswith("/revision") and "versionLeida" not in a[1]:   # #1109: se modera la version que se tuvo en pantalla
        z = _http("GET", "/publicidad/piezas-creativas?estadoModeracion=PENDIENTE&limite=100", a[0]); pz = ruta.split("/")[3]
        ver_ = next((x.get("version") for x in (z.get("items") or []) if pz in (x.get("id"), x.get("piezaId"), x.get("piezaCreativaId"))), None)
        if ver_: a = (a[0], {**a[1], "versionLeida": ver_}, *a[2:])
    t = time.time(); r = _http(m, ruta, *a, **k)
    import re
    LAT.setdefault(m + " " + re.sub(r"[0-9a-f]{8}-[0-9a-f-]{27}", "{id}", ruta).split("?")[0], []).append((time.time() - t) * 1000)
    return r
c.http = http

class Corte(Exception): pass
def ok(r, que, *esperado):
    esperado = esperado or (200, 201)
    if r.estado not in esperado:
        raise Corte(f"{que}: HTTP {r.estado} {json.dumps(c.enmascarar(r.cuerpo), ensure_ascii=False)[:330]} (X-Request-Id {r.traza})")
    return r
def bob(m): return {"monto": m, "moneda": "BOB"}

PREP = c.preparar(); TOK = {}
def op(a):
    if a not in TOK or time.time() - TOK[a][1] > 600:
        tel, s = PREP["ops"][a]; TOK[a] = (c.ingresar(tel, PREP["clave"], PREP["huella"], s, a)[0], time.time())
    return TOK[a][0]
def paso_libre(sem):
    m = c.SECRETOS / ("paso-" + hashlib.sha256(sem.encode()).hexdigest()[:12]); u = int(m.read_text()) if m.exists() else 0
    while int(time.time() // 30) <= u: time.sleep(.3)
    p = int(time.time() // 30); m.write_text(str(p)); return c.totp(sem, p)

def persona(n):
    """Alta + KYC aprobado + TOTP propio enrolado por la API."""
    if n not in E:
        c.CTX["tok_cum"] = op("cumplimiento"); p = c.alta(PREP, n); c.subir_fotos(p); ok(c.aprobar(p), "aprobar KYC")
        t, _ = c.ingresar(p["tel"], PREP["clave"], PREP["huella"], None, n)
        r = ok(http("POST", "/sesion/factores/totp", t), "iniciar TOTP"); ok(http("POST", f"/sesion/factores/totp/{r['factorId']}/confirmacion", t, {"codigo": paso_libre(r["semilla"])}), "confirmar TOTP")
        cta = None
        for _ in range(40):
            x = http("GET", "/billetera/cuentas/propia?moneda=BOB", t)
            if x.estado == 200: cta = x["cuentaId"]; break
            time.sleep(1)
        if not cta: raise Corte(f"la billetera no nacio en 40 s: {x.estado} {x.cuerpo}")
        E[n] = {"tel": p["tel"], "uid": p["uid"], "nombre": p["nombre"], "doc": p["doc"], "correo": p["correo"], "sem": r["semilla"], "cta": cta}; TOK[n] = (t, time.time()); guardar()
    return E[n]
def guardar(): EST.write_text(json.dumps(E)); os.chmod(EST, 0o600)
def tok(n):
    p = persona(n)
    if n not in TOK or time.time() - TOK[n][1] > 600: TOK[n] = (c.ingresar(p["tel"], PREP["clave"], PREP["huella"], p["sem"], n)[0], time.time())
    return TOK[n][0]
def evidencia(n, destino, monto, clave, proposito="RETIRO"):
    p = persona(n); t = tok(n)
    d = ok(http("POST", "/sesiones/desafios", t, {"proposito": proposito, "ligadura": {"cuentaBilleteraId": p["cta"], "instrumentoDestinoId": destino, "monto": monto, "moneda": "BOB", "claveIdempotencia": clave}}, idem=True), "abrir desafio")
    if d.get("tipoDeFactor") not in (None, "TOTP"): raise Corte(f"desafio pide {d.get('tipoDeFactor')} con TOTP enrolado")
    return ok(http("POST", f"/sesiones/desafios/{d['desafioId']}/verificacion", t, {"factor": {"tipo": "TOTP", "valor": paso_libre(p["sem"])}}), "verificar desafio")["evidencia"]
def saldo(n):
    p = persona(n); s = ok(http("GET", f"/billetera/{p['cta']}/saldo", tok(n)), "saldo"); return s["disponible"]["monto"], s["retenido"]["monto"]
def asiento(origen, que, tope=45):
    """Por la API del mayor, como lo veria contabilidad; reintenta porque puede llegar por evento."""
    fin = time.time() + tope
    while True:
        r = ok(http("GET", f"/contabilidad/asientos?origenId={origen}", op("contable")), "listar asientos")
        if r["items"]:
            for a in r["items"]:
                if a["totalDebe"] != a["totalHaber"]: raise Corte(f"{que}: asiento {a['numero']} no cuadra")
            return "; ".join(f"n.º {a['numero']} {a['origenTipo']} debe {a['totalDebe']} = haber {a['totalHaber']}" for a in r["items"])
        if time.time() > fin: return None
        time.sleep(1.5)
def por_glosa(ref, que):
    """La API filtra por el origen (la transaccion); de la operacion a su asiento solo se llega por la glosa."""
    o = c.esperar(f"SELECT origen_id FROM nucleo_financiero.asiento_contable WHERE glosa LIKE '%{ref}%' ORDER BY numero DESC LIMIT 1", tope_s=40)
    return asiento(o, que, 5) if o else None
def recargar(n, monto):
    p = persona(n); o = ok(http("POST", "/billetera/recargas", tok(n), {"cuentaBilleteraId": p["cta"], "monto": bob(monto), "medio": "QR"}, idem=True), "pedir recarga")
    k = str(uuid.uuid4()); r = ok(http("POST", f"/recargas-de-prueba/{o['ordenRecargaId']}/pago", tok(n), idem=k), "simular el pago"); r2 = http("POST", f"/recargas-de-prueba/{o['ordenRecargaId']}/pago", tok(n), idem=k)
    if r2.get("transaccionId") != r["transaccionId"]: raise Corte(f"repetir la recarga no devuelve la misma transaccion: {r2.estado} {r2.cuerpo}")
    return o["ordenRecargaId"], r["transaccionId"]

def a():
    antes = saldo("ana"); o, t = recargar("ana", "500.00"); d = saldo("ana")
    if float(d[0]) - float(antes[0]) != 500: raise Corte(f"saldo {antes} -> {d}")
    s = asiento(t, "recarga", 20) or asiento(o, "recarga", 20)
    if not s: raise Corte("la recarga acredito y no hay asiento en 40 s")
    return f"saldo {antes[0]} -> {d[0]}; repetida no duplica; {s}"

def b():
    ana = persona("ana")
    if float(saldo("ana")[0]) < 50: recargar("ana", "200.00")
    demo = "5a5d0000-0000-4000-8000-0000000000a1"
    q = ok(http("POST", "/pagos-de-prueba/qr-de-negocio", tok("ana"), {"monto": bob("35.50"), "concepto": "Almuerzo"}), "QR del negocio")
    l = ok(http("POST", "/billetera/qr/lecturas", tok("ana"), {"contenido": q["contenido"]}), "leer QR")
    if not l.get("negocio"): raise Corte(f"la lectura no dice que es un negocio: {l.cuerpo}")
    k = str(uuid.uuid4()); cuerpo = {"contenido": q["contenido"], "cuentaOrigenId": ana["cta"], "monto": bob("35.50")}
    sin = http("POST", "/billetera/qr/pagos", tok("ana"), cuerpo, idem=str(uuid.uuid4()))
    if sin.estado < 400: raise Corte("pago sin segunda confirmacion")
    antes = saldo("ana"); ev = evidencia("ana", l["destinoDeConfirmacion"], "35.50", k, "PAGO_QR")
    p = ok(http("POST", "/billetera/qr/pagos", tok("ana"), {**cuerpo, "evidenciaMfa": ev}, idem=k), "pagar"); d = saldo("ana")
    if round(float(antes[0]) - float(d[0]), 2) != 35.5: raise Corte(f"saldo {antes} -> {d}")
    s = asiento(p["transaccionId"], "pago QR")
    ve = c.uno(f"SELECT count(*) FROM nucleo_financiero.movimiento_billetera WHERE transaccion_id='{p['transaccionId']}'")
    if not s: raise Corte(f"cobro al negocio {l['negocio']['nombre']} y no hay asiento en 45 s (movimientos: {ve})")
    return f"sin confirmar -> {sin.estado} {sin.get('codigo')}; saldo {antes[0]} -> {d[0]}; {s}; destino {l['negocio']['socioId'] == demo}"

def enfriamiento_sintetico():
    """Precondicion SINTETICA, por la API y con dos personas: el parametro no tiene valor de negocio cargado (97.5.4)."""
    import datetime as dt
    p = ok(http("POST", "/tarifas/parametros/ENFRIAMIENTO_DE_CUENTA_DESTINO/versiones", op("admin1"), {"valor": "0.00001", "vigenteDesde": (dt.datetime.now(dt.timezone.utc) - dt.timedelta(minutes=5)).strftime("%Y-%m-%dT%H:%M:%SZ"), "procedencia": {"fuente": "SINTETICO: ensayo local de T2", "referencia": "recorridos_t2.py", "fecha": dt.date.today().isoformat()}}, idem=True), "proponer enfriamiento")
    ok(http("POST", f"/tarifas/parametros/versiones/{p.get('versionId') or p.get('id')}/aprobacion", op("admin2"), idem=True), "aprobar enfriamiento")

def guardar_cuenta(n, cu):
    """entregas 6.0.0: decir donde cobro pide mi segundo factor, atado a esa cuenta. Antes de 6.0.0 no hay /confirmacion (404)."""
    t = tok(n); p = http("POST", "/cuentas-bancarias/confirmacion", t, cu)
    if p.estado == 200 and p["hayQueConfirmar"]:
        sin = http("POST", "/cuentas-bancarias", t, cu, idem=True)
        if sin.get("codigo") != "AP-CU18-17": raise Corte(f"guardar la cuenta sin confirmar: {sin.estado} {sin.get('codigo')}")
        d = ok(http("POST", "/sesiones/desafios", t, {"proposito": p["proposito"], "ligadura": p["ligadura"]}, idem=True), "desafio de la cuenta")
        cu = {**cu, "evidenciaMfa": ok(http("POST", f"/sesiones/desafios/{d['desafioId']}/verificacion", t, {"factor": {"tipo": "TOTP", "valor": paso_libre(persona(n)["sem"])}}), "verificar desafio")["evidencia"]}
    return ok(http("POST", "/cuentas-bancarias", t, cu, idem=True), "guardar cuenta de retiro")
def cc_():
    ana = persona("ana")
    if float(saldo("ana")[0]) < 120: recargar("ana", "300.00")
    if "destino" not in ana:
        cu = {"tipoCuenta": "AHORRO", "entidadFinanciera": "Banco Sintetico", "numeroCuenta": str(10**9 + secrets.randbelow(10**8)), "titularNombre": ana["nombre"], "titularDocumento": ana["doc"], "moneda": "BOB"}; r = guardar_cuenta("ana", cu)
        ana["destino"] = r["cuentaId"]; guardar()
    if "destino_ok" not in ana:
        enfriamiento_sintetico()
        ok(http("POST", f"/cuentas-bancarias/{ana['destino']}/verificacion-de-prueba", tok("ana"), idem=True), "verificar la cuenta"); time.sleep(3)
        ana["destino_ok"] = True; guardar()
    cuerpo = {"cuentaBilleteraId": ana["cta"], "monto": bob("100.00"), "instrumentoDestinoId": ana["destino"]}
    sin = http("POST", "/billetera/retiros", tok("ana"), cuerpo, idem=True)
    if sin.estado < 400: raise Corte("retiro sin segunda confirmacion")
    antes = saldo("ana"); k = str(uuid.uuid4())
    q = http("POST", "/billetera/cotizaciones", tok("ana"), {"operacion": "RETIRO", "cuentaBilleteraId": ana["cta"], "monto": bob("100.00")}, idem=k)
    if q.estado in (200, 201) and q.get("cotizacionId"): cuerpo["cotizacionId"] = q["cotizacionId"]
    ev = evidencia("ana", ana["destino"], "100.00", k)
    o = ok(http("POST", "/billetera/retiros", tok("ana"), {**cuerpo, "evidenciaMfa": ev}, idem=k), "retirar")
    d = ok(http("POST", f"/pagos-de-prueba/retiros/{o['ordenRetiroId']}/desembolso", tok("ana"), {"resultado": "PAGADO"}, idem=True), "simular el desembolso")
    f = saldo("ana"); s = por_glosa(o["ordenRetiroId"], "retiro")
    if not s: raise Corte(f"retiro {d['estado']}, saldo {antes} -> {f}, sin asiento en 45 s")
    return f"sin confirmar -> {sin.estado} {sin.get('codigo')}; {d['estado']}; saldo {antes} -> {f}; {s}"

DU, CJ = "dueno", "cajero"
def d():
    """Alta completa de un proveedor + paquete + dueno + sucursales + subusuario limitado."""
    dueno = persona(DU); n = secrets.randbelow(10**7); ca, ap = op("carga"), op("aprueba")
    e = ok(http("POST", "/socios/expedientes", ca, {"razonSocial": f"Negocio Sintetico {n}", "nit": str(10**8 + n), "matriculaSeprec": f"SEP-{n}", "domicilioLegal": "Calle Ficticia 123", "emailContacto": f"n{n}@ejemplo.invalid", "categoriaPrincipal": "HOGAR"}, idem=True), "abrir expediente")
    s = e["socioId"]; x = f"/socios/expedientes/{s}"
    for t in ("NIT", "MATRICULA_SEPREC", "PODER_REPRESENTANTE"):
        ok(http("POST", x + "/documentos", ca, idem=True, multipart=({"tipo": t}, ("d.png", c.png_sintetico(1), "image/png"))), "documento " + t)
    v = lambda: ok(http("GET", x, ca), "ver expediente").get("version", 0)
    rl = http("PUT", x + "/representante-legal", ca, {"version": v(), "correo": dueno["correo"]}, idem=True)  # hay puntas cuyo contrato no lleva `version` ahi
    ok(rl if rl.estado != 400 else http("PUT", x + "/representante-legal", ca, {"correo": dueno["correo"]}, idem=True), "representante por correo")
    if not os.environ.get("SIN_BENEFICIARIO"): ok(http("PUT", x + "/beneficiarios", ca, {"version": v(), "beneficiarios": [{"nombre": "Persona Sintetica", "documento": "7654321", "criterio": "PARTICIPACION", "porcentaje": "60.00", "expuestoPoliticamente": False}]}, idem=True), "beneficiarios")
    ok(http("POST", x + "/cribado", ca, {}, idem=True), "cribado")
    ok(http("PUT", f"/billeteras-de-socio/{s}/cuenta-bancaria", ca, {"entidadFinanciera": "Banco Sintetico", "numeroCuenta": str(10**9 + n), "titularNombre": f"Negocio Sintetico {n}", "titularDocumento": str(10**8 + n)}, idem=True), "cuenta del negocio")
    ok(http("POST", f"/billeteras-de-socio/{s}/cuenta-bancaria/verificacion", ap, {"decision": "VERIFICAR"}, idem=True), "verificar cuenta")
    ok(http("POST", x + "/revision", ca, {"version": v()}, idem=True), "enviar a revision")
    propio = http("POST", x + "/decision", ca, {"decision": "APROBAR", "version": v()}, idem=True)
    if propio.estado < 400: raise Corte("quien cargo el expediente lo pudo aprobar")
    ok(http("POST", x + "/decision", ap, {"decision": "APROBAR", "version": v()}, idem=True), "aprobar")
    pq = ok(http("POST", "/socios/paquetes", ca, {"codigo": f"T2_{n}", "nombre": "Paquete T2", "descripcion": "Sintetico", "maxProductos": 5, "maxSucursales": 2, "maxUsuarios": 3, "incluyeChat": True, "incluyePublicidad": False, "incluyeImportacion": False, "todasLasCategorias": True, "categorias": []}, idem=True), "crear paquete")
    ok(http("PUT", f"/socios/{s}/paquete", ca, {"paqueteId": pq["paqueteId"]}, idem=True), "habilitar paquete")
    r = http("POST", f"/socios/{s}/usuarios", ca, {"correo": dueno["correo"], "nombre": dueno["nombre"], "rol": "ADMIN"}, idem=True)
    if r.estado not in (200, 201, 409): ok(r, "vincular al dueno")
    TOK.pop(DU, None); td = tok(DU)
    if not any(i["socioId"] == s for i in (lambda j: j if isinstance(j, list) else j.get("items", j.get("socios", [])))(ok(http("GET", "/socios/mios", td), "mis socios").cuerpo)): raise Corte("el dueno no ve su negocio en /socios/mios")
    suc = [ok(http("POST", f"/socios/{s}/sucursales", td, {"nombre": f"Sucursal {l}", "direccion": f"Avenida {l}", "ciudad": "Santa Cruz", "latitud": "-17.783300", "longitud": "-63.182100", "horario": [{"dia": 1, "abre": "09:00", "cierra": "18:00"}]}, idem=True), "crear sucursal " + l)["sucursalId"] for l in "AB"]
    tercera = http("POST", f"/socios/{s}/sucursales", td, {"nombre": "Sucursal C", "direccion": "Avenida C", "ciudad": "Santa Cruz", "latitud": "-17.783300", "longitud": "-63.182100", "horario": [{"dia": 1, "abre": "09:00", "cierra": "18:00"}]}, idem=True)
    E["socio" if DU == "dueno" else "socio2"] = {"id": s, "suc": suc}; DU == "dueno" and E.pop("prod", None); guardar()
    cajero = persona(CJ)
    u = ok(http("POST", f"/socios/{s}/usuarios", td, {"correo": cajero["correo"], "nombre": cajero["nombre"], "rol": "A_MEDIDA", "permisos": ["VENTAS_ENTREGAR"], "todasLasSucursales": False, "sucursales": [suc[0]]}, idem=True), "invitar subusuario")
    TOK.pop(CJ, None); tc = tok(CJ); neg = {}
    for q, m, ruta, cu in (("crear producto", "POST", f"/socios/{s}/productos", {"titulo": "Producto ajeno", "texto": "De prueba", "stock": 1, "precio": "1.00", "entregaEstimadaDias": 1, "categoria": "HOGAR"}), ("ver billetera", "GET", f"/billeteras-de-socio/{s}", None), ("crear sucursal", "POST", f"/socios/{s}/sucursales", {"nombre": "Sucursal Zeta", "direccion": "Avenida Zeta 1", "ciudad": "Santa Cruz", "latitud": "-17.783300", "longitud": "-63.182100", "horario": [{"dia": 1, "abre": "09:00", "cierra": "18:00"}]}), ("invitar", "POST", f"/socios/{s}/usuarios", {"correo": "z@ejemplo.invalid", "nombre": "Zeta", "rol": "ADMIN"})):
        neg[q] = http(m, ruta, tc, cu, idem=m == "POST").estado
    lista = ok(http("GET", f"/socios/{s}/usuarios", td), "el dueno lista a sus usuarios")
    malos = [k for k, z in neg.items() if z not in (403, 404)]
    if malos: raise Corte(f"el subusuario limitado pudo o dio otro error: {neg}")
    aviso = "" if tercera.estado >= 400 else " · OJO: el tope de 2 sucursales del paquete NO se aplica (la tercera dio 201)"
    return f"tercera sucursal {tercera.estado} {tercera.get('codigo')}; quien cargo no aprueba ({propio.estado} {propio.get('codigo')}); negocio activo, 2 sucursales; subusuario {neg}{aviso}"

def comprar(suc, monto="80.00", clave=None, ev="nueva", prod=None):
    """Con segunda confirmacion (E1 3.0.0 + E3 4.0.0). ev: 'nueva' la pide; None no manda; otro valor va tal cual."""
    clave = clave or str(uuid.uuid4()); prod = prod or E["prod"]
    if ev == "nueva":
        d = ok(http("POST", "/billetera/compras/destino", tok("ana"), {"publicacionId": prod, "socioComercialId": E["socio"]["id"]}), "destino de la compra")
        ev = evidencia("ana", d["destinoDeConfirmacion"], monto, clave, "COMPRA")
    cu = {"publicacionId": prod, "cuentaBilleteraId": E["ana"]["cta"], "montoEsperado": bob(monto), "sucursalId": suc}
    if ev: cu["evidenciaMfa"] = ev
    return http("POST", "/publicidad/compras", tok("ana"), cu, idem=clave)
def confirmacion():
    """Compra sin evidencia, con la de otra clave, y con la buena repetida."""
    suc = E["socio"]["suc"][0]; a0 = saldo("ana"); sin = comprar(suc, ev=None)
    k = str(uuid.uuid4()); d = ok(http("POST", "/billetera/compras/destino", tok("ana"), {"publicacionId": E["prod"], "socioComercialId": E["socio"]["id"]}), "destino"); ev = evidencia("ana", d["destinoDeConfirmacion"], "80.00", k, "COMPRA")
    otra = comprar(suc, ev=ev); a1 = saldo("ana"); buena = comprar(suc, clave=k, ev=ev); rep = comprar(suc, clave=k, ev=ev); a2 = saldo("ana")
    d = f"sin evidencia {sin.estado} {sin.get('codigo')}; de otra compra {otra.estado} {otra.get('codigo')}; buena {buena.estado} {buena.get('codigo') or buena.get('estado')}; repetida {rep.estado}; saldo {a0} -> {a1} -> {a2}"
    if sin.estado < 400 or otra.estado < 400 or a0 != a1 or buena.estado != 201 or round(float(a1[0]) - float(a2[0]), 2) != 80: raise Corte(d)
    return d

def e():
    if "socio" not in E: raise Corte("sin negocio (fallo d)")
    s, suc = E["socio"]["id"], E["socio"]["suc"]; td = tok("dueno"); persona("ana"); notas = []
    if E.get("prod") is None:
        p = ok(http("POST", f"/socios/{s}/productos", td, {"titulo": "Lampara sintetica", "texto": "De prueba", "precio": "80.00", "stock": 20, "entregaEstimadaDias": 2, "categoria": "HOGAR"}, idem=True), "crear producto")["publicacionId"]
        ok(http("POST", f"/socios/{s}/productos/{p}/imagen", td, idem=True, multipart=({}, ("f.png", c.png_sintetico(3), "image/png"))), "foto")
        pz = c.uno(f"SELECT pieza_creativa_id FROM publicidad.publicacion_comercial WHERE id='{p}'")
        ok(http("POST", f"/publicidad/piezas-creativas/{pz}/revision", op("modera"), {"decision": "APROBADA"}, idem=True), "moderar")
        ok(http("POST", f"/socios/{s}/productos/{p}/estado", td, {"accion": "PUBLICAR"}, idem=True), "publicar"); E["prod"] = p; guardar()
    cat = ok(http("GET", "/publicidad/catalogo?q=lampara", tok("ana")), "buscar en la tienda")
    if not any(i["publicacionId"] == E["prod"] for i in cat["items"]): raise Corte("el producto publicado no sale en la busqueda")
    if float(saldo("ana")[0]) < 170: recargar("ana", "400.00")
    ch = ok(http("POST", "/conversaciones", tok("ana"), {"socioId": s, "publicacionId": E["prod"]}), "abrir chat")["conversacionId"]
    ok(http("POST", f"/conversaciones/{ch}/mensajes", tok("ana"), {"idCliente": str(uuid.uuid4()), "tipo": "TEXTO", "texto": "Hola, ¿tienen stock?"}), "escribir al negocio")
    t0 = time.time()
    while (bj := http("GET", f"/conversaciones/socios/{s}/bandeja", tok("dueno"))).estado == 404 and time.time() - t0 < 8: time.sleep(1)
    if bj.estado == 404: notas.append("CHAT DEL NEGOCIO: 404 en su bandeja (falta el aviso de miembros)")
    else:
        if not any(i["conversacionId"] == ch for i in ok(bj, "bandeja")["elementos"]): raise Corte("el mensaje no llega a la bandeja del negocio")
        ok(http("POST", f"/conversaciones/{ch}/mensajes", tok("dueno"), {"idCliente": str(uuid.uuid4()), "tipo": "TEXTO", "texto": "Si, pasa cuando quieras"}), "responder")
    antes = saldo("ana"); co = ok(comprar(suc[1]), "comprar en la sucursal B")
    notas.append(f"compra confirmada -> {co['estado']}")
    cod = ok(http("POST", f"/publicidad/compras/{co['compraId']}/codigo-de-entrega", tok("ana")), "codigo de entrega")["codigo"]
    lv = http("GET", f"/socios/{s}/ventas", tok("cajero")); ve = lv.estado == 200 and any(i["compraId"] == co["compraId"] for i in lv["items"])
    mal = http("POST", f"/socios/{s}/ventas/{co['compraId']}/entrega", tok("cajero"), {"codigo": cod}, idem=True)
    notas.append(f"cajero de la sucursal A sobre compra de la B: la ve={ve}, confirmar -> {mal.estado} {mal.get('codigo')}")
    if mal.estado >= 300: ok(http("POST", f"/socios/{s}/ventas/{co['compraId']}/entrega", tok("dueno"), {"codigo": cod}, idem=True), "confirmar la entrega")
    est = c.esperar(f"SELECT estado FROM publicidad.compra_a_aliado WHERE id='{co['compraId']}'", lambda z: z == "PAGADA", 45)
    d_ = saldo("ana"); bi = ok(http("GET", f"/billeteras-de-socio/{s}", tok("dueno")), "billetera del negocio")
    notas.append(f"compra {est}; ana {antes} -> {d_}; negocio disponible {bi['disponible']['monto']}")
    a1 = asiento_del_pago(co["compraId"]); notas.append("asiento: " + (a1 or "NO APARECE por compraId en 30 s"))
    E["compra"] = co["compraId"]; guardar()
    if est != "PAGADA" or mal.estado < 300 or ve or not a1: raise Corte(" · ".join(notas))
    return " · ".join(notas)

def f():
    t = ok(http("POST", "/conversaciones/soporte/tickets", tok("ana"), {"idCliente": str(uuid.uuid4()), "categoria": "PAGOS", "asunto": "No veo mi pago", "descripcion": "Texto sintetico"}), "abrir ticket")["ticketId"]; so = op("soporte"); at = f"/conversaciones/soporte/atencion/tickets/{t}"
    ok(http("PUT", "/conversaciones/soporte/atencion/operadores/yo", so, {"alias": "Sofi"}), "presentarse")
    if t not in json.dumps(ok(http("GET", "/conversaciones/soporte/atencion/tickets", so), "bandeja").cuerpo): raise Corte("el ticket no sale en la bandeja")
    ok(http("POST", at + "/toma", so), "tomar"); ok(http("POST", at + "/mensajes", so, {"idCliente": str(uuid.uuid4()), "texto": "Hola, lo reviso"}), "responder")
    ok(http("POST", at + "/notas", so, {"idCliente": str(uuid.uuid4()), "texto": "nota interna reservada"}), "nota interna", 200, 201)
    m = ok(http("GET", f"/conversaciones/soporte/tickets/{t}/mensajes", tok("ana")), "la persona lee")
    if "reservada" in json.dumps(m.cuerpo): raise Corte("la persona ve la nota interna")
    if "lo reviso" not in json.dumps(m.cuerpo, ensure_ascii=False): raise Corte("la respuesta no le llega a la persona")
    aj = http("GET", f"/conversaciones/soporte/tickets/{t}", tok("dueno")).estado
    if aj != 404: raise Corte(f"otra persona ve el ticket: {aj}")
    ok(http("POST", at + "/estado", so, {"estado": "RESUELTO", "mensaje": "Listo"}), "resolver"); z = ok(http("POST", f"/conversaciones/soporte/tickets/{t}/cierre", tok("ana")), "cerrar")
    return f"{z['estado']}; ticket ajeno {aj}; la nota interna no se filtra"

def g():
    tel, sem = PREP["ops"]["contable"]; base = {"telefonoE164": tel, "credencial": PREP["clave"], "huellaDispositivo": secrets.token_hex(16), "plataforma": "WEB"}
    sin = http("POST", "/sesiones", cuerpo=base); mal = http("POST", "/sesiones", cuerpo={**base, "factor": {"tipo": "TOTP", "valor": "000000"}}); TOK.pop("contable", None); t = op("contable")
    if sin.get("tokenAcceso") or mal.get("tokenAcceso"): raise Corte("entro sin autenticador valido")
    ok(http("GET", "/contabilidad/asientos?limite=1", t), "usar el backoffice")
    return f"sin codigo {sin.estado} {sin.get('codigo')}; codigo malo {mal.estado} {mal.get('codigo')}; con codigo entra"

def r3():
    """Doble toque: 6 pedidos simultaneos con la misma clave, en compra y en pago QR."""
    if float(saldo("ana")[0]) < 170: recargar("ana", "300.00")
    k = str(uuid.uuid4()); a0 = saldo("ana"); T = tok("ana")
    dd = ok(http("POST", "/billetera/compras/destino", T, {"publicacionId": E["prod"], "socioComercialId": E["socio"]["id"]}), "destino"); evc = evidencia("ana", dd["destinoDeConfirmacion"], "80.00", k, "COMPRA")
    with cf.ThreadPoolExecutor(6) as x: rs = list(x.map(lambda _: comprar(E["socio"]["suc"][0], clave=k, ev=evc), range(6)))
    a1 = saldo("ana"); ids = {r.get("compraId") for r in rs if r.estado in (200, 201)}; baja = round(float(a0[0]) - float(a1[0]), 2)
    if baja != 80 or len(ids) != 1: raise Corte(f"compra x6: estados {[r.estado for r in rs]}, compras {len(ids)}, bajo {baja}")
    l = ok(http("POST", "/pagos-de-prueba/qr-de-negocio", T, {"monto": bob("10.00")}), "QR"); q = ok(http("POST", "/billetera/qr/lecturas", T, {"contenido": l["contenido"]}), "leer"); k = str(uuid.uuid4()); ev = evidencia("ana", q["destinoDeConfirmacion"], "10.00", k, "PAGO_QR"); b0 = saldo("ana"); T = tok("ana")
    cu = {"contenido": l["contenido"], "cuentaOrigenId": E["ana"]["cta"], "monto": bob("10.00"), "evidenciaMfa": ev}
    with cf.ThreadPoolExecutor(6) as x: qs = list(x.map(lambda _: http("POST", "/billetera/qr/pagos", T, cu, idem=k), range(6)))
    b1 = saldo("ana"); baja2 = round(float(b0[0]) - float(b1[0]), 2)
    if baja2 != 10: raise Corte(f"QR x6: estados {[r.estado for r in qs]}, bajo {baja2}")
    return f"compra x6 {sorted(r.estado for r in rs)} -> 1 cobro; QR x6 {sorted(r.estado for r in qs)} -> 1 cobro"

def r4():
    a0 = saldo("ana"); h, p, f_ = tok("ana").split("."); j = json.loads(base64.urlsafe_b64decode(p + "==")); j["exp"] = int(time.time()) - 60
    alterado = ".".join([h, base64.urlsafe_b64encode(json.dumps(j).encode()).decode().rstrip("="), f_])
    cu = {"publicacionId": E["prod"], "cuentaBilleteraId": E["ana"]["cta"], "montoEsperado": bob("80.00")}
    r = http("POST", "/publicidad/compras", alterado, cu, idem=True); t = TOK["ana"][0]; ok(http("DELETE", "/sesion", t), "cerrar sesion", 200, 204); time.sleep(3)
    r2 = http("POST", "/publicidad/compras", t, cu, idem=True); TOK.pop("ana"); a1 = saldo("ana")
    if r.estado != 401 or r2.estado != 401 or a0 != a1: raise Corte(f"token vencido {r.estado}, sesion cerrada {r2.estado}, saldo {a0} -> {a1}")
    return f"token vencido {r.estado}; sesion cerrada {r2.estado}; saldo intacto"

def asiento_del_pago(compra):
    """El asiento de la compra lleva la transaccion del pago; se llega por la retencion."""
    for _ in range(20):  # llega por evento, un instante despues de PAGADA
        f = c.sql(f"SELECT a.numero, sum(m.debe), sum(m.haber) FROM nucleo_financiero.asiento_contable a JOIN nucleo_financiero.movimiento_contable m ON m.asiento_id = a.id WHERE a.glosa LIKE 'Pago al socio%' AND a.fecha >= (SELECT creada_en FROM publicidad.compra_a_aliado WHERE id='{compra}') GROUP BY 1 ORDER BY 1 DESC LIMIT 1")
        if f: break
        time.sleep(1)
    return f"n.º {f[0][0]} debe {f[0][1]} = haber {f[0][2]}" if f and f[0][1] == f[0][2] else None
import subprocess
def docker(*x): return subprocess.run(["docker", *x], capture_output=True, text=True).stdout
def sano(n, tope=70):
    fin = time.time() + tope
    while time.time() < fin:
        if docker("inspect", "-f", "{{.State.Health.Status}}", n).strip() == "healthy": return
        time.sleep(1)
    raise Corte(n + " no volvio")
def r1():
    """Nucleo caido (docker pause) en medio: al comprar y al confirmar la entrega."""
    if float(saldo("ana")[0]) < 250: recargar("ana", "300.00")
    suc = E["socio"]["suc"][1]; s = E["socio"]["id"]; td = tok("dueno"); a0 = saldo("ana")
    co = ok(comprar(suc), "comprar con nucleo sano"); cod = ok(http("POST", f"/publicidad/compras/{co['compraId']}/codigo-de-entrega", tok("ana")), "codigo")["codigo"]
    k = str(uuid.uuid4()); dd = ok(http("POST", "/billetera/compras/destino", tok("ana"), {"publicacionId": E["prod"], "socioComercialId": E["socio"]["id"]}), "destino"); evk = evidencia("ana", dd["destinoDeConfirmacion"], "80.00", k, "COMPRA"); docker("pause", "aportaya-nucleo-financiero")
    try:
        x = comprar(suc, clave=k, ev=evk); y = http("POST", f"/socios/{s}/ventas/{co['compraId']}/entrega", td, {"codigo": cod}, idem=True)
    finally: docker("unpause", "aportaya-nucleo-financiero")
    sano("aportaya-nucleo-financiero"); time.sleep(12)
    z = comprar(suc, clave=k, ev=evk)
    est = c.esperar(f"SELECT estado FROM publicidad.compra_a_aliado WHERE id='{co['compraId']}'", lambda v: v == "PAGADA", 100)
    a1 = saldo("ana"); total = round(float(a0[0]) - float(a1[0]), 2); hechas = 1 + (z.estado in (200, 201) and z.get("estado") in ("RETENIDA", "PAGADA"))
    d = f"caido: comprar {x.estado} {x.get('codigo')}, entregar {y.estado} {y.get('codigo') or y.get('estado')}; al volver: misma clave {z.estado} {z.get('codigo') or z.get('estado')}, entrega {est}; bajo {total} por {hechas} compra(s)"
    if total != 80.0 * hechas or est != "PAGADA": raise Corte(d)
    return d
def r2():
    """El mismo mensaje de Kafka dos veces: la retencion liberada devuelve el stock una sola vez."""
    if float(saldo("ana")[0]) < 170: recargar("ana", "300.00")
    st = lambda: c.sql(f"SELECT * FROM (SELECT count(*) FROM publicidad.movimiento_stock) x")[0][0] if c.uno("SELECT to_regclass('publicidad.movimiento_stock')") else c.uno(f"SELECT coalesce(stock_reservado, 0) || '/' || stock_total FROM publicidad.publicacion_comercial WHERE id='{E['prod']}'")
    s0 = st(); co = ok(comprar(E["socio"]["suc"][0]), "comprar"); s1 = st(); a0 = saldo("ana")
    ok(http("POST", f"/publicidad/compras/{co['compraId']}/cancelacion", tok("ana"), {}, idem=True), "cancelar")
    c.esperar(f"SELECT estado FROM publicidad.compra_a_aliado WHERE id='{co['compraId']}'", lambda v: v == "LIBERADA", 30); time.sleep(4); s2 = st(); a1 = saldo("ana")
    T = "aportaya.nucleo_financiero.retencion_liberada"; K = "--bootstrap-server kafka:9092"
    sh = f"kafka-console-consumer {K} --topic {T} --from-beginning --timeout-ms 5000 --property print.key=true --property print.headers=true --property key.separator='~~' --property headers.delimiter='~~' 2>/dev/null | tail -1 > /tmp/m; kafka-console-producer {K} --topic {T} --property parse.key=true --property parse.headers=true --property key.separator='~~' --property headers.delimiter='~~' < /tmp/m; kafka-run-class kafka.tools.GetOffsetShell {K} --topic {T} 2>/dev/null || kafka-get-offsets {K} --topic {T}"
    of = docker("exec", "aportaya-kafka", "sh", "-c", sh).strip().splitlines()[-1:]; time.sleep(8); s3 = st(); a2 = saldo("ana")
    d = f"stock {s0} -> compra {s1} -> cancelada {s2} -> duplicado {s3}; saldo {a0} -> {a1} -> {a2}; fin del topico {of}"
    if s2 != s3 or a1[0] != a2[0]: raise Corte(d)  # lo retenido puede bajar por otra entrega que se paga sola
    return d
def k():
    """Foto de KYC vista por un operador desde afuera de la red del compose."""
    v = c.uno(f"SELECT id FROM kyc.verificacion_kyc WHERE usuario_id='{persona('ana')['uid']}' ORDER BY 1 LIMIT 1")
    import urllib.request
    def ver(t):
        try: r = urllib.request.urlopen(urllib.request.Request(c.BASE_URL + f"/identidad/verificaciones/{v}/fotos/ANVERSO/contenido", headers={"Authorization": "Bearer " + t})); return r.status, r.read()[:4]
        except urllib.error.HTTPError as e: return e.code, b""
    o, p = ver(op("cumplimiento")), ver(tok("dueno"))
    if o != (200, b"\x89PNG") or p[0] != 403: raise Corte(f"operador {o}, otra persona {p[0]}")
    return f"operador 200 con la imagen por el servicio; otra persona {p[0]}"


def aliado(ruta, cuerpo):
    """Control del aliado SIMULADO de herramientas/ (comparte red con inversiones)."""
    py = f"import json,os,urllib.request as u;print(u.urlopen(u.Request('http://127.0.0.1:4030{ruta}',data=json.dumps({cuerpo!r}).encode(),headers={{'Authorization':'Bearer '+os.environ['ALIADO_CONTROL_KEY'],'Content-Type':'application/json'}})).read().decode())"
    return docker("exec", "t2-aliado", "python", "-c", py).strip()
def inv():
    """Dos invierten; una rescata con ganancia y despues la otra. Saldo de la custodia comun en cada paso."""
    cus = lambda: c.uno("SELECT saldo_disponible FROM nucleo_financiero.cuenta_billetera WHERE tipo='CUSTODIA_INVERSION' AND moneda='BOB'")
    pasos = [f"custodia {cus()}"]; pos = {}
    ok(http("POST", "/inversiones/productos/sincronizacion", op("admin1"), idem=True), "sincronizar catalogo")
    pr = next(x for x in ok(http("GET", "/inversiones/productos", tok("ana")), "productos")["productos"] if "ANTICIPABLE" in x["codigo"]); cond = pr["condiciones"]
    h = cond.get("textoHash") or pr.get("textoHash")
    for n in ("ana", "dueno"):
        p = persona(n)
        if float(saldo(n)[0]) < 1000: recargar(n, "1000.00")
        o = ok(http("POST", "/inversiones/ordenes", tok(n), {"productoCodigo": pr["codigo"], "versionCondicionesId": cond["versionId"], "textoHash": h, "cuentaBilleteraId": p["cta"], "monto": bob("1000.00")}, idem=True), "invertir " + n)
        for _ in range(12):
            if o["estado"] in ("CONFIRMADA", "RECHAZADA"): break
            time.sleep(1); o = ok(http("POST", f"/inversiones/ordenes/{o['ordenId']}/sincronizacion", tok(n), idem=True), "sincronizar orden")
        if o["estado"] != "CONFIRMADA": raise Corte(f"orden de {n}: {o.cuerpo}")
        pos[n] = o["posicionId"]
    c.esperar("SELECT saldo_disponible FROM nucleo_financiero.cuenta_billetera WHERE tipo='CUSTODIA_INVERSION' AND moneda='BOB'", lambda v: float(v) >= 2000, 40)
    pasos.append(f"invierten 1000 cada una: custodia {cus()}"); aliado("/control/reloj", {"segundos": 100 * 86400})
    for n in ("ana", "dueno"):
        a0 = saldo(n)[0]; r = http("POST", f"/inversiones/posiciones/{pos[n]}/rescates", tok(n), {}, idem=True)
        if r.estado not in (200, 201): pasos.append(f"rescata {n}: HTTP {r.estado} {r.get('codigo')} {r.get('mensaje')}"); continue
        for _ in range(15):
            if r["estado"] in ("LIQUIDADO", "RECHAZADO"): break
            time.sleep(1); x = http("POST", f"/inversiones/rescates/{r['rescateId']}/sincronizacion", tok(n), idem=True); r = x if x.estado == 200 else r
        pasos.append(f"rescata {n}: {r['estado']} neto {(r.get('netoAcreditar') or {}).get('monto')} saldo {a0} -> {saldo(n)[0]}, custodia {cus()}")
    pasos.append(str(c.sql("SELECT origen_tipo, left(glosa,60), numero FROM nucleo_financiero.asiento_contable ORDER BY numero DESC LIMIT 4")))
    return " · ".join(pasos)

# --- vuelta 5: caidas entre el pedido y el reintento ---
import threading
NF, PU = "aportaya-nucleo-financiero", "aportaya-publicidad"
def arriba(n):
    """Levanta el servicio y espera a que Kong lo vuelva a encontrar; guarda cuanto tardo cada cosa."""
    t = tok("ana"); docker("start", n); sano(n); t0 = time.time(); ruta = "/billetera/" + E["ana"]["cta"] + "/saldo" if n == NF else "/socios/mios"
    bien, fin = 0, 0.0
    while bien < 3 and time.time() - t0 < 150:  # cada proceso de Kong tiene su cache: se exige que respondan todos
        if any(http("GET", ruta, t).estado >= 500 for _ in range(10)): bien, fin = 0, time.time() - t0
        else: bien += 1
        time.sleep(1)
    KONG.append(f"{n.split('-', 1)[1]}: ultimo 503 a los {fin:.0f} s de estar sano")
KONG = []
def pedido_de_compra(suc):
    k = str(uuid.uuid4()); dd = ok(http("POST", "/billetera/compras/destino", tok("ana"), {"publicacionId": E["prod"], "socioComercialId": E["socio"]["id"]}), "destino")
    return k, evidencia("ana", dd["destinoDeConfirmacion"], "80.00", k, "COMPRA")
def cuentas_de(k):
    """compras con la clave, retenciones de esas compras (todas/vigentes) y lo retenido de la persona."""
    q = f"SELECT count(*), coalesce(string_agg(estado, ','), '-') FROM publicidad.compra_a_aliado WHERE clave_idempotencia='{k}'"
    n, est = c.sql(q)[0]
    r = c.sql(f"SELECT count(*), count(*) FILTER (WHERE r.estado='VIGENTE') FROM nucleo_financiero.retencion_saldo r WHERE r.referencia_id IN (SELECT id FROM publicidad.compra_a_aliado WHERE clave_idempotencia='{k}')")[0]
    return {"compras": int(n), "estado": est, "retenciones": int(r[0]), "vigentes": int(r[1])}
def stock(): return c.uno(f"SELECT coalesce(stock_reservado, 0) || '/' || stock_total FROM publicidad.publicacion_comercial WHERE id='{E['prod']}'")
def en_hilo(fn):
    res = {}; h = threading.Thread(target=lambda: res.update(r=fn())); h.start(); return h, res
def una_sola(titulo, k, ev, suc, a0, s0, primero):
    z = comprar(suc, clave=k, ev=ev); n = 0
    while z.estado >= 500 and n < 30: time.sleep(5); z = comprar(suc, clave=k, ev=ev); n += 1
    time.sleep(3); otra = comprar(suc, clave=k, ev=ev); m = cuentas_de(k); a1 = saldo("ana"); s1 = stock()
    baja = round(float(a0[0]) - float(a1[0]), 2); sube = round(float(a1[1]) - float(a0[1]), 2)
    d = f"{titulo}: primero {primero}; reintento {z.estado} {z.get('codigo') or z.get('estado')} (esperas {n}); otra vez {otra.estado} {otra.get('codigo') or otra.get('estado')}; {m}; disponible -{baja}, retenido +{sube}; stock {s0} -> {s1}"
    if m["compras"] != 1 or m["retenciones"] != 1 or m["vigentes"] != 1 or m["estado"] != "RETENIDA" or baja != 80 or sube != 80: raise Corte(d)
    return d
def listo(min_=250):
    if float(saldo("ana")[0]) < min_: recargar("ana", "600.00")
    return E["socio"]["suc"][0]
def dicho(r): return "sin respuesta" if not r else f"{r['r'].estado} {r['r'].get('codigo') or r['r'].get('estado')}"
def intento(fn):
    try: return fn()
    except Exception as x: nom = type(x).__name__; return type("X", (), {"estado": 0, "get": lambda self, q, d=None: nom, "cuerpo": str(x)})()

def r5():
    """Publicidad muere despues de pedir la retencion y antes de saber la respuesta."""
    suc = listo(); k, ev = pedido_de_compra(suc); a0, s0 = saldo("ana"), stock(); tok("ana")
    docker("pause", NF); h, r = en_hilo(lambda: intento(lambda: comprar(suc, clave=k, ev=ev))); time.sleep(1.5); docker("kill", PU); docker("unpause", NF); h.join(40); time.sleep(4)
    medio = cuentas_de(k); arriba(PU)
    return una_sola("publicidad muere", k, ev, suc, a0, s0, dicho(r) + f" {medio}")
def r6():
    """Nucleo muere con la retencion a medias (bloqueada en la base) y vuelve."""
    suc = listo(); k, ev = pedido_de_compra(suc); a0, s0 = saldo("ana"), stock()
    b = subprocess.Popen(["docker", "exec", "aportaya-postgres", "psql", "-U", "pasanaku", "-d", "pasanaku", "-c", f"BEGIN; SELECT 1 FROM nucleo_financiero.cuenta_billetera WHERE id='{E['ana']['cta']}' FOR NO KEY UPDATE; SELECT pg_sleep(6); ROLLBACK"], stdout=subprocess.DEVNULL)
    time.sleep(1); h, r = en_hilo(lambda: intento(lambda: comprar(suc, clave=k, ev=ev))); time.sleep(1.5); docker("kill", NF); b.wait(); h.join(40); medio = cuentas_de(k); arriba(NF)
    return una_sola("nucleo muere", k, ev, suc, a0, s0, dicho(r) + f" {medio}")
def r7():
    """Sin reiniciar nada: nucleo hace la retencion pero publicidad ya se canso de esperar; se repite segundos despues."""
    suc = listo(); k, ev = pedido_de_compra(suc); a0, s0 = saldo("ana"), stock()
    docker("pause", NF); r = intento(lambda: comprar(suc, clave=k, ev=ev)); docker("unpause", NF); time.sleep(6)
    return una_sola("respuesta perdida", k, ev, suc, a0, s0, f"{r.estado} {r.get('codigo')} {cuentas_de(k)}")
def r8():
    """El cobro al negocio cotiza, nucleo muere antes de pagar, y el trabajo programado lo termina. Un asiento, un pago."""
    suc = listo(); s = E["socio"]["id"]; co = ok(comprar(suc), "comprar"); i = co["compraId"]; cod = ok(http("POST", f"/publicidad/compras/{i}/codigo-de-entrega", tok("ana")), "codigo")["codigo"]; td = tok("dueno")
    bi = lambda: float(ok(http("GET", f"/billeteras-de-socio/{s}", tok("dueno")), "billetera del negocio")["disponible"]["monto"])
    b0 = bi(); q = "SELECT count(*) FROM tarifas.respuesta_idempotente"; t0 = int(c.uno(q))
    b = subprocess.Popen(["docker", "exec", "aportaya-postgres", "psql", "-U", "pasanaku", "-d", "pasanaku", "-c", f"BEGIN; SELECT 1 FROM nucleo_financiero.cuenta_billetera WHERE socio_comercial_id='{s}' OR id='{E['ana']['cta']}' FOR NO KEY UPDATE; SELECT pg_sleep(8); ROLLBACK"], stdout=subprocess.DEVNULL)
    time.sleep(1); h, r = en_hilo(lambda: intento(lambda: http("POST", f"/socios/{s}/ventas/{i}/entrega", td, {"codigo": cod}, idem=True))); time.sleep(3); cotizo = int(c.uno(q)) - t0; docker("kill", NF); b.wait(); h.join(40)
    medio = c.uno(f"SELECT estado FROM publicidad.compra_a_aliado WHERE id='{i}'"); arriba(NF); t = time.time()
    est = c.esperar(f"SELECT estado FROM publicidad.compra_a_aliado WHERE id='{i}'", lambda v: v == "PAGADA", 200); t = time.time() - t
    n = c.uno(f"SELECT count(*) FROM nucleo_financiero.transaccion_billetera t JOIN nucleo_financiero.retencion_saldo r ON r.id = t.origen_id OR t.origen_id = r.referencia_id WHERE r.referencia_id='{i}'"); b1 = bi()
    d = f"cotizaciones antes de morir {cotizo}; primero {dicho(r)}, compra {medio}; al volver {est} en {t:.0f} s; transacciones {n}; negocio {b0} -> {b1}; {asiento_del_pago(i)}"
    if est != "PAGADA" or n != "1" or b1 <= b0: raise Corte(d)
    return d
def r9():
    """Repetir una compra hecha con OTRA evidencia devuelve la original; y una evidencia vencida no compra."""
    suc = listo(); k, ev = pedido_de_compra(suc); a0 = saldo("ana"); x = comprar(suc, clave=k, ev=ev)
    dd = ok(http("POST", "/billetera/compras/destino", tok("ana"), {"publicacionId": E["prod"], "socioComercialId": E["socio"]["id"]}), "destino"); ev2 = evidencia("ana", dd["destinoDeConfirmacion"], "80.00", k, "COMPRA")
    y = comprar(suc, clave=k, ev=ev2); a1 = saldo("ana"); k3, ev3 = pedido_de_compra(suc)
    import base64 as b64; exp = json.loads(b64.urlsafe_b64decode(ev3.split(".")[1] + "=="))["exp"]; falta = exp - time.time(); time.sleep(max(0, falta) + 35)
    v = comprar(suc, clave=k3, ev=ev3); a2 = saldo("ana"); m = cuentas_de(k3)
    d = f"original {x.estado}, con otra evidencia {y.estado} misma={y.get('compraId') == x.get('compraId')}; saldo {a0} -> {a1}; vencida (duraba {falta:.0f} s) {v.estado} {v.get('codigo')}, saldo {a2}, {m}"
    if y.get("compraId") != x.get("compraId") or round(float(a0[0]) - float(a1[0]), 2) != 80 or v.estado < 400 or a1 != a2: raise Corte(d)
    return d

def r10():
    """Reversa (cuatro ojos) de una compra YA PAGADA con comision: contra-asiento, saldos de las tres partes."""
    suc = listo(); s = E["socio"]["id"]; co = ok(comprar(suc), "comprar"); i = co["compraId"]; cod = ok(http("POST", f"/publicidad/compras/{i}/codigo-de-entrega", tok("ana")), "codigo")["codigo"]
    ok(http("POST", f"/socios/{s}/ventas/{i}/entrega", tok("dueno"), {"codigo": cod}, idem=True), "entregar")
    tx = c.esperar(f"SELECT coalesce(transaccion_pago_id::text,'') FROM publicidad.compra_a_aliado WHERE id='{i}'", lambda v: bool(v), 40)
    neg = lambda: c.uno(f"SELECT saldo_disponible FROM nucleo_financiero.cuenta_billetera WHERE socio_comercial_id='{s}'")
    mov = lambda t: c.sql(f"SELECT coalesce(b.tipo,'?'), m.sentido, m.monto FROM nucleo_financiero.movimiento_billetera m JOIN nucleo_financiero.cuenta_billetera b ON b.id=m.cuenta_billetera_id WHERE m.transaccion_id='{t}' ORDER BY m.orden")
    may = lambda t: c.sql(f"SELECT cc.codigo, m.debe, m.haber FROM nucleo_financiero.asiento_contable a JOIN nucleo_financiero.movimiento_contable m ON m.asiento_id=a.id JOIN nucleo_financiero.cuenta_contable cc ON cc.id=m.cuenta_id WHERE a.origen_id='{t}' ORDER BY m.debe DESC, 1")
    a0, n0 = saldo("ana")[0], neg(); r = http("POST", "/billetera/reversos", op("riesgo1"), {"transaccionOriginalId": tx, "tipo": "ERROR_OPERATIVO", "motivo": "Prueba de reversa de una compra (datos sinteticos)"}, idem=True)
    if r.estado != 201: raise Corte(f"solicitar reverso: {r.estado} {r.get('codigo')} {r.get('mensaje')}")
    misma = http("POST", f"/billetera/reversos/{r['solicitudId']}/autorizacion", op("riesgo1"), idem=True); aut = http("POST", f"/billetera/reversos/{r['solicitudId']}/autorizacion", op("riesgo2"), idem=True); otra = http("POST", f"/billetera/reversos/{r['solicitudId']}/autorizacion", op("riesgo2"), idem=True); time.sleep(5)
    rx = c.uno(f"SELECT coalesce(max(transaccion_reverso_id::text),'') FROM nucleo_financiero.reverso_transaccion WHERE transaccion_original_id='{tx}'"); a1, n1 = saldo("ana")[0], neg(); est = c.uno(f"SELECT estado FROM publicidad.compra_a_aliado WHERE id='{i}'")
    d = f"misma persona {misma.estado} {misma.get('codigo')}; otra {aut.estado} {aut.get('codigo') or aut.get('estado')}; otra vez {otra.estado} {otra.get('codigo')}; ana {a0} -> {a1}; negocio {n0} -> {n1}; original {mov(tx)} mayor {may(tx)}; reverso {mov(rx) if rx else None} mayor {may(rx) if rx else None}; compra queda {est}"
    if aut.estado not in (200, 201) or round(float(a1) - float(a0), 2) != 80 or round(float(n0) - float(n1), 2) != 78.4: raise Corte(d)
    return d
def publicar_kafka(tema, clave, cuerpo, eid=None):
    h = f"event_id:{eid or uuid.uuid4()},correlation_id:{uuid.uuid4()},type:{tema.split('.', 1)[1]}"
    subprocess.run(["docker", "exec", "-i", "aportaya-kafka", "kafka-console-producer", "--bootstrap-server", "kafka:9092", "--topic", tema, "--property", "parse.key=true", "--property", "parse.headers=true", "--property", "key.separator=~", "--property", "headers.delimiter=~"], input=f"{h}~{clave}~{json.dumps(cuerpo)}\n", text=True, capture_output=True)
def r11():
    """Recargo por mora y su reverso por Kafka, en los dos ordenes y repetidos: el fondo queda igual. Mensajes sinteticos."""
    g, f_ = c.sql("SELECT grupo_id, id FROM garantia.fondo_garantia WHERE estado='ACTIVO' LIMIT 1")[0]; A, R = "aportaya.nucleo_financiero.aporte_aplicado", "aportaya.nucleo_financiero.transaccion_reversada"
    s_ = lambda: c.uno(f"SELECT saldo_disponible FROM garantia.fondo_garantia WHERE id='{f_}'"); m_ = lambda: c.uno(f"SELECT count(*) FROM garantia.movimiento_fondo WHERE fondo_id='{f_}'"); out = [f"saldo {s_()}"]; ini = s_()
    for nombre, orden in (("recargo y reverso", "AR"), ("reverso y recargo", "RA"), ("reverso y recargo, todo dos veces", "RRAA")):
        t, t2, ea, er = (str(uuid.uuid4()) for _ in range(4)); n = int(m_())
        for x in orden:
            publicar_kafka(A, t, {"transaccionId": t, "grupoId": g, "monto": "25.00", "moneda": "BOB", "destino": "FONDO_GARANTIA"}, ea) if x == "A" else publicar_kafka(R, t, {"transaccionOriginalId": t, "transaccionReversoId": t2, "origenTipo": "OBLIGACION_APORTE"}, er); time.sleep(3)
        time.sleep(2); out.append(f"{nombre}: saldo {s_()}, movimientos +{int(m_()) - n}")
        if s_() != ini or int(m_()) - n != 2: raise Corte(" · ".join(out))
    return " · ".join(out)

# --- que pasa en cada operacion de dinero si el servicio muere a mitad (encargo de la orquestadora) ---
RUTA_VIVA = {"nucleo-financiero": lambda: "/billetera/" + E["ana"]["cta"] + "/saldo", "publicidad": lambda: "/socios/mios", "tarifas": lambda: "/tarifas/mia", "aportes": lambda: "/aportes/mios", "inversiones": lambda: "/inversiones/productos", "erp": lambda: "/erp/facturas-de-proveedor"}
def levantar(serv, t):
    n = "aportaya-" + serv; docker("start", n); sano(n); t0 = time.time(); bien, fin = 0, 0.0
    while bien < 3 and time.time() - t0 < 150:
        if any(http("GET", RUTA_VIVA[serv](), t).estado in (502, 503, 504) for _ in range(10)): bien, fin = 0, time.time() - t0
        else: bien += 1
        time.sleep(1)
def morir(nombre, serv, tabla, cuerpo_fn, t, cuenta=None):
    """Traba la tabla que la operacion escribe, manda el pedido, mata el servicio, lo levanta y repite IGUAL. Devuelve que ve la persona."""
    cuenta = cuenta or (lambda: int(c.uno(f"SELECT count(*) FROM {tabla}"))); ruta, cuerpo, k = cuerpo_fn(); antes = cuenta(); s0 = saldo("ana")
    b = subprocess.Popen(["docker", "exec", "aportaya-postgres", "psql", "-U", "pasanaku", "-d", "pasanaku", "-c", f"BEGIN; LOCK TABLE {tabla} IN SHARE ROW EXCLUSIVE MODE; SELECT pg_sleep(7); ROLLBACK"], stdout=subprocess.DEVNULL)
    time.sleep(1); h, r = en_hilo(lambda: intento(lambda: http("POST", ruta, t, cuerpo, idem=k))); time.sleep(2.5)
    trabado = c.uno("SELECT count(*) FROM pg_stat_activity WHERE wait_event_type='Lock' AND usename LIKE 'svc%'"); docker("kill", "aportaya-" + serv); b.wait(); h.join(60); levantar(serv, t); medio = cuenta() - antes
    z = http("POST", ruta, t, cuerpo, idem=k); n = 0
    while z.estado in (502, 503, 504) and n < 6: time.sleep(5); z = http("POST", ruta, t, cuerpo, idem=k); n += 1
    y = http("POST", ruta, t, cuerpo, idem=k); time.sleep(2); hechas = cuenta() - antes
    fin = "TRABADA" if z.estado == 409 or hechas == 0 else ("UNA SOLA VEZ" if hechas == 1 else f"DUPLICADA x{hechas}")
    return f"{nombre}: {fin} · al morir {dicho(r)} (esperando el candado: {trabado}, filas {medio}); reintento {z.estado} {z.get('codigo') or z.get('estado') or ''}; otra vez {y.estado} {y.get('codigo') or ''}; saldo {s0} -> {saldo('ana')}"
def op_transferir():
    al = c.uno(f"SELECT 1"); v = E["dueno"]["tel"]; d = ok(http("POST", "/billetera/transferencias/destino", tok("ana"), {"tipo": "ALIAS", "valor": v}), "destino de la transferencia"); k = str(uuid.uuid4())
    return "/billetera/transferencias", {"cuentaOrigenId": E["ana"]["cta"], "destino": {"tipo": "ALIAS", "valor": v}, "monto": bob("10.00"), "concepto": "Prueba", "evidenciaMfa": evidencia("ana", d["destinoDeConfirmacion"], "10.00", k, "TRANSFERENCIA")}, k
def op_retirar():
    k = str(uuid.uuid4()); cu = {"cuentaBilleteraId": E["ana"]["cta"], "monto": bob("20.00"), "instrumentoDestinoId": E["ana"]["destino"]}
    q = http("POST", "/billetera/cotizaciones", tok("ana"), {"operacion": "RETIRO", "cuentaBilleteraId": E["ana"]["cta"], "monto": bob("20.00")}, idem=k)
    if q.get("cotizacionId"): cu["cotizacionId"] = q["cotizacionId"]
    return "/billetera/retiros", {**cu, "evidenciaMfa": evidencia("ana", E["ana"]["destino"], "20.00", k)}, k
def op_cotizar(): return "/billetera/cotizaciones", {"operacion": "RETIRO", "cuentaBilleteraId": E["ana"]["cta"], "monto": bob("20.00")}, str(uuid.uuid4())
def op_qr():
    q = ok(http("POST", "/pagos-de-prueba/qr-de-negocio", tok("ana"), {"monto": bob("12.00"), "concepto": "Cafe"}), "QR"); l = ok(http("POST", "/billetera/qr/lecturas", tok("ana"), {"contenido": q["contenido"]}), "leer"); k = str(uuid.uuid4())
    return "/billetera/qr/pagos", {"contenido": q["contenido"], "cuentaOrigenId": E["ana"]["cta"], "monto": bob("12.00"), "evidenciaMfa": evidencia("ana", l["destinoDeConfirmacion"], "12.00", k, "PAGO_QR")}, k
def op_recargar(): return "/billetera/recargas", {"cuentaBilleteraId": E["ana"]["cta"], "monto": bob("50.00"), "medio": "QR"}, str(uuid.uuid4())
def op_invertir():
    pr = next(x for x in ok(http("GET", "/inversiones/productos", tok("ana")), "productos")["productos"] if "ANTICIPABLE" in x["codigo"]); cond = pr["condiciones"]
    return "/inversiones/ordenes", {"productoCodigo": pr["codigo"], "versionCondicionesId": cond["versionId"], "textoHash": cond.get("textoHash") or pr.get("textoHash"), "cuentaBilleteraId": E["ana"]["cta"], "monto": bob("1000.00")}, str(uuid.uuid4())
def muertes():
    while float(saldo("ana")[0]) < 1500: recargar("ana", "900.00")
    T = "nucleo_financiero.transaccion_billetera"; o = []
    for a in (("transferir / nucleo", "nucleo-financiero", T, op_transferir), ("retirar / nucleo", "nucleo-financiero", "nucleo_financiero.orden_retiro", op_retirar), ("pagar QR / nucleo", "nucleo-financiero", T, op_qr),
              ("recargar / nucleo", "nucleo-financiero", "nucleo_financiero.orden_recarga", op_recargar), ("invertir / inversiones", "inversiones", "inversiones.orden_inversion", op_invertir)):
        try: o.append(morir(*a, tok("ana")))
        except Exception as x: o.append(f"{a[0]}: NO SE PUDO PROBAR {type(x).__name__} {str(x)[:200]}")
        print("   ", o[-1], flush=True)
    return f"{len(o)} operaciones"
def muerte_tarifas():
    """Muere TARIFAS mientras la persona pide el costo de un retiro: se repite el mismo pedido, y despues uno nuevo."""
    d = morir("cotizar un retiro / tarifas", "tarifas", "tarifas.cotizacion_comision", op_cotizar, tok("ana")); r, cu, k = op_cotizar(); n = http("POST", r, tok("ana"), cu, idem=k); return d + f"; con clave nueva {n.estado} {n.get('codigo') or ''}"
def muerte_tarifas_entrega():
    """Muere TARIFAS mientras nucleo cotiza el pago de una compra ENTREGADA: la clave es fija por compra. Lo termina el trabajo programado?"""
    suc = listo(); s = E["socio"]["id"]; i = ok(comprar(suc), "comprar")["compraId"]; cod = ok(http("POST", f"/publicidad/compras/{i}/codigo-de-entrega", tok("ana")), "codigo")["codigo"]; td = tok("dueno")
    b = subprocess.Popen(["docker", "exec", "aportaya-postgres", "psql", "-U", "pasanaku", "-d", "pasanaku", "-c", "BEGIN; LOCK TABLE tarifas.cotizacion_comision IN SHARE ROW EXCLUSIVE MODE; SELECT pg_sleep(7); ROLLBACK"], stdout=subprocess.DEVNULL)
    time.sleep(1); h, r = en_hilo(lambda: intento(lambda: http("POST", f"/socios/{s}/ventas/{i}/entrega", td, {"codigo": cod}, idem=True))); time.sleep(1.2); docker("kill", "aportaya-tarifas"); b.wait(); h.join(60); levantar("tarifas", tok("ana")); t0 = time.time()
    est = c.esperar(f"SELECT estado FROM publicidad.compra_a_aliado WHERE id='{i}'", lambda v: v == "PAGADA", 240); fila = c.sql(f"SELECT intentos_de_cierre, motivo_cierre FROM publicidad.compra_a_aliado WHERE id='{i}'")
    d = f"entrega primero {dicho(r)}; {time.time() - t0:.0f} s despues de volver tarifas: {est}, intentos {fila}"
    if est != "PAGADA": raise Corte(d)
    return d

def muertes_2():
    """Cuota con saldo (aportes) y las del backoffice con dinero (erp). La cuota usa a una persona del ciclo completo."""
    o = []; cic = TMP / "secretos-ciclo"; fila = c.sql("SELECT o.id, u.telefono_e164 FROM aportes.obligacion_aporte o JOIN grupos.participante p ON p.id=o.participante_id JOIN identidad.usuario u ON u.id=p.usuario_id JOIN nucleo_financiero.cuenta_billetera b ON b.usuario_id=u.id AND b.moneda='BOB' WHERE o.estado='PENDIENTE' AND u.telefono_e164 LIKE '+591001%' ORDER BY b.saldo_disponible DESC LIMIT 1")
    def probar(*a):
        try: o.append(morir(*a))
        except Exception as x: o.append(f"{a[0]}: NO SE PUDO PROBAR {type(x).__name__} {str(x)[:260]}")
        print("   ", o[-1], flush=True)
    if fila:
        ob, tel = fila[0]; t = c.ingresar(tel, (cic / "clave_dev").read_text().strip(), (cic / "huella").read_text().strip(), None, "persona del ciclo")[0]; RUTA_VIVA["aportes"] = lambda: f"/aportes/obligaciones/{ob}"
        cta = http("GET", "/billetera/cuentas/propia?moneda=BOB", t)["cuentaId"]; r = ok(http("POST", "/billetera/recargas", t, {"cuentaBilleteraId": cta, "monto": bob("200.00"), "medio": "QR"}, idem=True), "recargar a la persona del ciclo"); ok(http("POST", f"/recargas-de-prueba/{r['ordenRecargaId']}/pago", t, idem=True), "pagar la recarga")
        probar("pagar cuota con saldo / aportes", "aportes", "aportes.pago", lambda: (f"/aportes/obligaciones/{ob}/pago-con-saldo", {}, str(uuid.uuid4())), t)
        o.append("cuota al final: " + str(c.sql(f"SELECT estado, monto_pagado, saldo_pendiente FROM aportes.obligacion_aporte WHERE id='{ob}'"))); print("   ", o[-1], flush=True)
    else: print("    pagar cuota: sin una cuota pendiente", flush=True)
    n = secrets.randbelow(10**8); hoy = time.strftime("%Y-%m-%d"); ter = ok(http("POST", "/erp/terceros", op("contable"), {"tipo": "AMBOS", "razonSocial": f"Tercero Sintetico {n}", "numeroDocumento": str(10**8 + n)}, idem=True), "tercero")["terceroComercialId"]
    fa = ok(http("POST", "/erp/facturas-de-proveedor", op("contable"), {"terceroComercialId": ter, "numeroFactura": f"F-{n}", "fechaEmision": hoy, "fechaVencimiento": "2027-01-31", "monto": "100.00", "moneda": "BOB"}, idem=True), "factura de proveedor")["facturaProveedorId"]
    propia = http("POST", f"/erp/facturas-de-proveedor/{fa}/aprobacion", op("contable"), idem=True); ok(http("POST", f"/erp/facturas-de-proveedor/{fa}/aprobacion", op("contable2"), idem=True), "aprobar la factura"); o.append(f"quien carga no aprueba: {propia.estado} {propia.get('codigo')}"); print("   ", o[-1], flush=True)
    probar("pagar a un proveedor / erp", "erp", "erp.pago_a_proveedor", lambda: (f"/erp/facturas-de-proveedor/{fa}/pagos", {"monto": "40.00", "moneda": "BOB", "formaPago": "TRANSFERENCIA", "numeroComprobante": f"T2-{n}"}, str(uuid.uuid4())), op("tesoreria"))
    cc = ok(http("POST", "/erp/cuentas-por-cobrar", op("tesoreria"), {"origenTipo": "VENTA_SERVICIO", "origenId": str(uuid.uuid4()), "terceroComercialId": ter, "monto": "100.00", "moneda": "BOB", "fechaVencimiento": "2027-01-31"}, idem=True), "cuenta por cobrar")["cuentaPorCobrarId"]
    probar("registrar un cobro / erp", "erp", "erp.cobro_cuenta_por_cobrar", lambda: (f"/erp/cuentas-por-cobrar/{cc}/cobros", {"monto": "30.00", "formaCobro": "TRANSFERENCIA"}, str(uuid.uuid4())), op("tesoreria"))
    return f"{len(o)} resultados"

def r12():
    """El corte de r5 con el arreglo de E3: tras el minuto, DOS reintentos a la vez con la misma clave. Una compra, una retencion, una unidad."""
    suc = listo(); k, ev = pedido_de_compra(suc); a0, s0 = saldo("ana"), stock(); tok("ana"); t0 = time.time()
    docker("pause", NF); h, r = en_hilo(lambda: intento(lambda: comprar(suc, clave=k, ev=ev))); time.sleep(1.5); docker("kill", PU); docker("unpause", NF); h.join(40); time.sleep(4); medio = cuentas_de(k); arriba(PU)
    pasos = [f"{time.time() - t0:.0f} s: {dicho({'r': comprar(suc, clave=k, ev=ev)})}"] if time.time() - t0 < 55 else ["el primer reintento ya son los dos a la vez"]
    while time.time() - t0 < 62: time.sleep(1)
    dos = [en_hilo(lambda: intento(lambda: comprar(suc, clave=k, ev=ev))) for _ in range(2)]; [x[0].join(60) for x in dos]; pasos.append(f"dos a la vez, terminaron a los {time.time() - t0:.0f} s: " + ", ".join(dicho(x[1]) for x in dos))
    return una_sola("publicidad muere", k, ev, suc, a0, s0, dicho(r) + f" {medio}; " + "; ".join(pasos))
def r13():
    """Cancelar una compra y publicidad muere en el medio: vuelve el dinero y el stock una sola vez."""
    suc = listo(); a0, s0 = saldo("ana"), stock(); i = ok(comprar(suc), "comprar")["compraId"]; k = str(uuid.uuid4()); ruta = f"/publicidad/compras/{i}/cancelacion"; t0 = time.time()
    docker("pause", NF); h, r = en_hilo(lambda: intento(lambda: http("POST", ruta, tok("ana"), {}, idem=k))); time.sleep(1.5); docker("kill", PU); docker("unpause", NF); h.join(40); time.sleep(3); arriba(PU)
    z = http("POST", ruta, tok("ana"), {}, idem=k); est = c.esperar(f"SELECT estado FROM publicidad.compra_a_aliado WHERE id='{i}'", lambda v: v == "LIBERADA", 200); t = time.time() - t0; time.sleep(3); a1, s1 = saldo("ana"), stock()
    d = f"al morir {dicho(r)}; reintento {z.estado} {z.get('codigo') or z.get('estado')}; compra {est} a los {t:.0f} s; saldo {a0} -> {a1}; stock {s0} -> {s1}"
    if est != "LIBERADA" or a0 != a1 or s0 != s1: raise Corte(d)
    return d
def muertes_3():
    """Nucleo muere al autorizar un reverso; tarifas muere al aceptar la cotizacion de un retiro."""
    o = []; suc = listo(); s = E["socio"]["id"]; i = ok(comprar(suc), "comprar")["compraId"]; cod = ok(http("POST", f"/publicidad/compras/{i}/codigo-de-entrega", tok("ana")), "codigo")["codigo"]
    ok(http("POST", f"/socios/{s}/ventas/{i}/entrega", tok("dueno"), {"codigo": cod}, idem=True), "entregar"); tx = c.esperar(f"SELECT coalesce(transaccion_pago_id::text,'') FROM publicidad.compra_a_aliado WHERE id='{i}'", lambda v: bool(v), 40)
    so = ok(http("POST", "/billetera/reversos", op("riesgo1"), {"transaccionOriginalId": tx, "tipo": "ERROR_OPERATIVO", "motivo": "Prueba de reversa con caida (sintetica)"}, idem=True), "solicitar reverso")["solicitudId"]
    rev = lambda: int(c.uno(f"SELECT count(*) FROM nucleo_financiero.reverso_transaccion WHERE transaccion_original_id='{tx}'"))
    for a in (("autorizar un reverso / nucleo", "nucleo-financiero", "nucleo_financiero.transaccion_billetera", lambda: (f"/billetera/reversos/{so}/autorizacion", None, str(uuid.uuid4())), op("riesgo2"), rev),
              ("aceptar la cotizacion de un retiro / tarifas", "tarifas", "tarifas.cotizacion_comision", op_retirar, tok("ana"), lambda: int(c.uno("SELECT count(*) FROM nucleo_financiero.orden_retiro")))):
        try: o.append(morir(*a))
        except Exception as x: o.append(f"{a[0]}: NO SE PUDO PROBAR {type(x).__name__} {str(x)[:260]}")
        print("   ", o[-1], flush=True)
    return f"{len(o)} resultados"
def evidencia_suelta(n):
    """Como el portal: el desafio de RETIRO sin ligadura (el contrato del retiro del negocio no la pide)."""
    p = persona(n); t = tok(n); d = ok(http("POST", "/sesiones/desafios", t, {"proposito": "RETIRO"}, idem=True), "desafio del negocio")
    return ok(http("POST", f"/sesiones/desafios/{d['desafioId']}/verificacion", t, {"factor": {"tipo": "TOTP", "valor": paso_libre(p["sem"])}}), "verificar desafio")["evidencia"]
def rn():
    """Retiro del negocio: el feliz, y nucleo muere a mitad (tabla trabada). Repetir igual, y con otro codigo y la misma clave. Pide SOCIOS_RETIROS_HABILITADOS."""
    s = E["socio"]["id"]; td = tok("dueno"); R = f"/billeteras-de-socio/{s}/retiros"; ver = lambda: ok(http("GET", f"/billeteras-de-socio/{s}", td), "billetera del negocio")
    m = lambda: tuple(ver()[x]["monto"] for x in ("disponible", "enRetiro")); filas = lambda: int(c.uno(f"SELECT count(*) FROM nucleo_financiero.orden_retiro o JOIN nucleo_financiero.cuenta_billetera b ON b.id=o.cuenta_billetera_id WHERE b.socio_comercial_id='{s}'"))
    v = ver(); q = [f"antes {m()}, cuenta {(v.get('cuentaBancaria') or {}).get('estadoVerificacion')}"]
    n = str(10**9 + secrets.randbelow(10**8)); fila = c.sql(f"SELECT razon_social, 1 FROM publicidad.socio_comercial WHERE id='{s}'")[0]; B = f"/billeteras-de-socio/{s}/cuenta-bancaria"  # la cuenta de d() nacio con la espera de 72 h
    ok(http("PUT", B, op("carga"), {"entidadFinanciera": "Banco Sintetico", "numeroCuenta": n, "titularNombre": fila[0], "titularDocumento": str(10**8 + int(fila[0].split()[-1]))}, idem=True), "cuenta nueva"); ok(http("POST", B + "/verificacion", op("aprueba"), {"decision": "VERIFICAR"}, idem=True), "verificar cuenta")
    pr = http("POST", R, td, {"monto": bob("10.00"), "evidenciaMfa": evidencia_suelta("dueno")}, idem=True); q.append(f"dentro de la espera {pr.estado} {pr.get('codigo')}"); time.sleep(22)
    sin = http("POST", R, td, {"monto": bob("10.00"), "evidenciaMfa": "x" * 24}, idem=True); q.append(f"codigo inventado {sin.estado} {sin.get('codigo')}")
    k = str(uuid.uuid4()); f0 = filas(); bu = ok(http("POST", R, td, {"monto": bob("10.00"), "evidenciaMfa": evidencia_suelta("dueno")}, idem=k), "retiro del negocio"); q.append(f"feliz {bu['estado']} {m()} filas +{filas() - f0}")
    f0 = filas(); m0 = m(); k = str(uuid.uuid4()); ev = evidencia_suelta("dueno"); cu = {"monto": bob("15.00"), "evidenciaMfa": ev}
    b = subprocess.Popen(["docker", "exec", "aportaya-postgres", "psql", "-U", "pasanaku", "-d", "pasanaku", "-c", "BEGIN; LOCK TABLE nucleo_financiero.orden_retiro IN SHARE ROW EXCLUSIVE MODE; SELECT pg_sleep(7); ROLLBACK"], stdout=subprocess.DEVNULL)
    time.sleep(1); h, r = en_hilo(lambda: intento(lambda: http("POST", R, td, cu, idem=k))); time.sleep(2.5); trab = c.uno("SELECT count(*) FROM pg_stat_activity WHERE wait_event_type='Lock' AND usename LIKE 'svc%'")
    docker("kill", NF); b.wait(); h.join(60); levantar("nucleo-financiero", tok("ana")); medio = filas() - f0
    z = http("POST", R, td, cu, idem=k); q.append(f"al morir {dicho(r)} (en el candado {trab}, filas {medio}); repetir igual {z.estado} {z.get('codigo') or z.get('estado')}")
    y = http("POST", R, td, {**cu, "evidenciaMfa": evidencia_suelta("dueno")}, idem=k); w = http("POST", R, td, {**cu, "evidenciaMfa": evidencia_suelta("dueno")}, idem=k)
    q.append(f"misma clave y codigo nuevo {y.estado} {y.get('codigo') or y.get('estado')}; otra vez {w.estado} misma={w.get('ordenRetiroId') == y.get('ordenRetiroId')}; filas +{filas() - f0}; saldo {m0} -> {m()}")
    d = " · ".join(q)
    if filas() - f0 != 1 or y.estado not in (200, 201): raise Corte(d)
    return d
def rp():
    """Repetir un retiro cuya orden ya avanzo: EN_PROCESO, y despues PAGADA. Misma orden, sin tocar el saldo."""
    ana = persona("ana"); k = str(uuid.uuid4()); q = http("POST", "/billetera/cotizaciones", tok("ana"), {"operacion": "RETIRO", "cuentaBilleteraId": ana["cta"], "monto": bob("20.00")}, idem=k)
    cu = {"cuentaBilleteraId": ana["cta"], "monto": bob("20.00"), "instrumentoDestinoId": ana["destino"], "evidenciaMfa": evidencia("ana", ana["destino"], "20.00", k)}
    if q.get("cotizacionId"): cu["cotizacionId"] = q["cotizacionId"]
    o = ok(http("POST", "/billetera/retiros", tok("ana"), cu, idem=k), "retirar"); a = saldo("ana"); est = c.esperar(f"SELECT estado FROM nucleo_financiero.orden_retiro WHERE id='{o['ordenRetiroId']}'", lambda v: v == "EN_PROCESO", 70)
    r = http("POST", "/billetera/retiros", tok("ana"), cu, idem=k); b = saldo("ana"); p = http("POST", f"/pagos-de-prueba/retiros/{o['ordenRetiroId']}/desembolso", tok("ana"), {"resultado": "PAGADO"}, idem=True); e = http("POST", "/billetera/retiros", tok("ana"), cu, idem=k)
    d = f"costo {q.get('costoTotal')}; orden {est}: repetir {r.estado} {r.get('codigo') or r.get('estado')} misma={r.get('ordenRetiroId') == o['ordenRetiroId']}, saldo {a} -> {b}; desembolso {p.estado}; repetir despues {e.estado} {e.get('codigo') or e.get('estado')}"
    if r.estado != 201 or e.estado != 201 or a != b: raise Corte(d)
    return d
def rn2():
    """Retiro del negocio: repetir identico tras el exito (respuesta perdida), seis toques a la vez, y el codigo pedido para un monto usado con otro."""
    s = E["socio"]["id"]; td = tok("dueno"); R = f"/billeteras-de-socio/{s}/retiros"; q = []; filas = lambda: int(c.uno(f"SELECT count(*) FROM nucleo_financiero.orden_retiro o JOIN nucleo_financiero.cuenta_billetera b ON b.id=o.cuenta_billetera_id WHERE b.socio_comercial_id='{s}'"))
    q.append("cuenta en la billetera: " + str(http("GET", f"/billeteras-de-socio/{s}", td).get("cuentaBancaria"))[:60] + "; por su ruta " + str(http("GET", f"/billeteras-de-socio/{s}/cuenta-bancaria", td).get("estadoVerificacion")))
    k = str(uuid.uuid4()); cu = {"monto": bob("5.00"), "evidenciaMfa": evidencia_suelta("dueno")}; f0 = filas(); x = http("POST", R, td, cu, idem=k); y = http("POST", R, td, cu, idem=k)
    q.append(f"primero {x.estado}, identico {y.estado} {y.get('codigo')} misma={x.get('ordenRetiroId') == y.get('ordenRetiroId')} filas +{filas() - f0}")
    k = str(uuid.uuid4()); cu = {"monto": bob("6.00"), "evidenciaMfa": evidencia_suelta("dueno")}; f0 = filas(); hs = [en_hilo(lambda: intento(lambda: http("POST", R, td, cu, idem=k))) for _ in range(6)]; [h.join(60) for h, _ in hs]; q.append(f"seis a la vez {[dicho(r) for _, r in hs]} filas +{filas() - f0}")
    b = http("GET", f"/billeteras-de-socio/{s}", td)["disponible"]["monto"]; d = http("POST", "/sesiones/desafios", td, {"proposito": "RETIRO", "ligadura": {"cuentaBilleteraId": E["dueno"]["cta"], "instrumentoDestinoId": str(uuid.uuid4()), "monto": "1.00", "moneda": "BOB", "claveIdempotencia": str(uuid.uuid4())}}, idem=True)
    if d.estado < 300:
        ev = ok(http("POST", f"/sesiones/desafios/{d['desafioId']}/verificacion", td, {"factor": {"tipo": "TOTP", "valor": paso_libre(persona("dueno")["sem"])}}), "verificar")["evidencia"]; z = http("POST", R, td, {"monto": bob("7.00"), "evidenciaMfa": ev}, idem=True); q.append(f"codigo atado a 1.00 usado para 7.00: {z.estado} {z.get('codigo') or z.get('estado')}")
    q.append(f"disponible {b}"); return " · ".join(q)
def adj():
    """Adjuntos del chat: foto enviada y leida por las dos partes, ajena 404, tipo no admitido, almacen caido y servicio muerto entre la foto y el mensaje."""
    s = E["socio"]["id"]; ch = ok(http("POST", "/conversaciones", tok("ana"), {"socioId": s}), "abrir chat")["conversacionId"]; C = f"/conversaciones/{ch}"; q = []; foto = c.png_sintetico(7)
    sube = lambda b=foto, nom="f.png", t="image/png": http("POST", C + "/adjuntos", tok("ana"), multipart=({}, (nom, b, t)))
    a = ok(sube(), "subir foto")["adjuntoId"]; m = ok(http("POST", C + "/mensajes", tok("ana"), {"idCliente": str(uuid.uuid4()), "tipo": "IMAGEN", "adjuntoId": a, "texto": "Mira"}), "enviar foto"); r = "/adjuntos/" + a + "/contenido"
    ve = lambda n: http("GET", C + r, tok(n)); q.append(f"foto {len(foto)} bytes: la ve quien la mando {ve('ana').estado}, el negocio {ve('dueno').estado}, el cajero sin permiso de chat {ve('cajero').estado}, otra persona {ve('otra').estado}, sin sesion {http('GET', C + r).estado}")
    q.append(f"la misma foto en otro mensaje {(lambda z: f'{z.estado} {z.get(chr(99)+chr(111)+chr(100)+chr(105)+chr(103)+chr(111))}')(http('POST', C + '/mensajes', tok('ana'), {'idCliente': str(uuid.uuid4()), 'tipo': 'IMAGEN', 'adjuntoId': a}))}")
    z = sube(b"<html><script>1</script></html>", "f.png"); q.append(f"HTML disfrazado de PNG {z.estado} {z.get('codigo')}")
    docker("pause", "aportaya-s3-doble"); z = intento(sube); v = intento(lambda: ve("ana")); q.append(f"almacen colgado: subir {z.estado} {z.get('codigo')}, ver {v.estado} {v.get('codigo')}"); docker("unpause", "aportaya-s3-doble"); time.sleep(2); z = sube(); n = 0
    while z.estado >= 400 and n < 10: time.sleep(3); z = sube(); n += 1
    q.append(f"vuelve: subir {z.estado}"); a2 = z.get("adjuntoId"); k = str(uuid.uuid4()); cu = {"idCliente": k, "tipo": "IMAGEN", "adjuntoId": a2}; RUTA_VIVA["conversaciones"] = lambda: C; docker("kill", "aportaya-conversaciones"); x = intento(lambda: http("POST", C + "/mensajes", tok("ana"), cu)); levantar("conversaciones", tok("ana"))
    y = http("POST", C + "/mensajes", tok("ana"), cu); w = http("POST", C + "/mensajes", tok("ana"), cu); cu_ = c.uno(f"SELECT count(*) FROM conversaciones.mensaje_chat WHERE id_cliente='{k}'"); q.append(f"servicio muerto entre la foto y el mensaje: ve {x.estado}, reintento {y.estado}, otra vez {w.estado}, mensajes guardados {cu_}")
    d = " · ".join(q)
    if [ve("ana").estado, ve("dueno").estado] != [200, 200] or ve("otra").estado < 400 or cu_ != "1": raise Corte(d)
    return d
def sub():
    """Subir archivos como negocio con Idempotency-Key: identico, otro archivo con la misma clave, sin clave, y seis a la vez."""
    s = E["socio"]["id"]; td = tok("dueno"); R = f"/socios/{s}/productos/{E['prod']}"; q = []; A, B = c.png_sintetico(11), c.png_sintetico(12)
    sube = lambda ruta, b, k: http("POST", R + ruta, td, idem=k, multipart=({}, ("f.png", b, "image/png"))); v = lambda z: f"{z.estado} {z.get('codigo') or ''}".strip()
    for ruta, que in (("/imagen", "imagen"), ("/fotos", "foto")):
        k = str(uuid.uuid4()); x = sube(ruta, A, k); y = sube(ruta, A, k); z = sube(ruta, B, k); w = sube(ruta, A, None); n = lambda: int(c.uno(f"SELECT count(*) FROM publicidad.foto_publicacion WHERE publicacion_id='{E['prod']}'")) if c.uno("SELECT to_regclass('publicidad.foto_publicacion')") else -1
        a = n(); k2 = str(uuid.uuid4()); hs = [en_hilo(lambda: intento(lambda: sube(ruta, B, k2))) for _ in range(6)]; [h.join(60) for h, _ in hs]
        q.append(f"{que}: {v(x)}, identica {v(y)} igual={x.cuerpo == y.cuerpo}, otro archivo con la misma clave {v(z)}, sin clave {v(w)}; seis a la vez {sorted(dicho(r) for _, r in hs)} filas +{n() - a}")
        if x.estado not in (200, 201) or y.estado != x.estado or z.estado < 400: raise Corte(" · ".join(q))
    pz = c.uno(f"SELECT pieza_creativa_id FROM publicidad.publicacion_comercial WHERE id='{E['prod']}'")  # cambiar la imagen la manda de nuevo a moderar
    m = http("POST", f"/publicidad/piezas-creativas/{pz}/revision", op("modera"), {"decision": "APROBADA"}, idem=True); pu = http("POST", R + "/estado", td, {"accion": "PUBLICAR"}, idem=True); q.append(f"cambiar la imagen la pausa: moderar {v(m)}, publicar {v(pu)}")
    return " · ".join(q)
def corr():
    """Corregir un producto aprobado (condicion 118, #1101): sale de la tienda, se modera otra vez y vuelve a venderse. Las compras ya hechas siguen."""
    s = E["socio"]["id"]; td, ta = tok("dueno"), tok("ana"); suc = E["socio"]["suc"][0]; q = []; v = lambda z: f"{z.estado} {z.get('codigo') or z.get('estado') or ''}".strip(); tit = f"Mesa sintetica {secrets.randbelow(10**5)}"
    p = ok(http("POST", f"/socios/{s}/productos", td, {"titulo": tit, "texto": "De prueba", "precio": "80.00", "stock": 5, "entregaEstimadaDias": 2, "categoria": "HOGAR"}, idem=True), "crear producto")["publicacionId"]; R = f"/socios/{s}/productos/{p}"
    pieza = lambda: c.uno(f"SELECT pieza_creativa_id FROM publicidad.publicacion_comercial WHERE id='{p}'"); img = lambda n: http("POST", R + "/imagen", td, idem=True, multipart=({}, ("f.png", c.png_sintetico(n), "image/png")))
    moderar = lambda d, **k: http("POST", f"/publicidad/piezas-creativas/{pieza()}/revision", op("modera"), {"decision": d, **k}, idem=True); est = lambda a: http("POST", R + "/estado", td, {"accion": a}, idem=True)
    def ver():
        x = next(i for i in ok(http("GET", f"/socios/{s}/productos?limite=50", td), "mis productos")["items"] if i["publicacionId"] == p); return x["estado"], x["estadoModeracion"], x.get("motivoRechazo")
    tienda = lambda: any(i["publicacionId"] == p for i in ok(http("GET", "/publicidad/catalogo?q=sintetica", ta), "tienda")["items"])
    ok(img(5), "imagen"); ok(moderar("APROBADA"), "moderar"); ok(est("PUBLICAR"), "publicar")
    if float(saldo("ana")[0]) < 200: recargar("ana", "300.00")
    i = ok(comprar(suc, prod=p), "comprar")["compraId"]; q.append(f"1 compra RETENIDA, en la tienda {tienda()}")
    z = http("PATCH", R, td, {"titulo": tit + " corregida"}, idem=True); q.append(f"2 cambia el titulo {v(z)}: {ver()[:2]}, en la tienda {tienda()}")
    a0 = saldo("ana"); d3 = http("POST", "/billetera/compras/destino", ta, {"publicacionId": p, "socioComercialId": s}); z = comprar(suc, prod=p); q.append(f"3 comprar desde una pantalla vieja {v(z)}, saldo igual {saldo('ana') == a0}"); malo3 = z.estado < 400 or saldo("ana") != a0
    cod = ok(http("POST", f"/publicidad/compras/{i}/codigo-de-entrega", ta), "codigo")["codigo"]; e4 = http("POST", f"/socios/{s}/ventas/{i}/entrega", td, {"codigo": cod}, idem=True); paga = c.esperar(f"SELECT estado FROM publicidad.compra_a_aliado WHERE id='{i}'", lambda x: x == "PAGADA", 45); q.append(f"4 entregar la compra anterior {v(e4)} -> {paga}")
    r5_ = moderar("RECHAZADA", motivo="Falta la medida (prueba sintetica)"); q.append(f"5 moderacion rechaza {v(r5_)}: el negocio ve {ver()}")
    e6 = http("PATCH", R, td, {"texto": "Mide un metro"}, idem=True); f6 = img(6); cola = [x for x in ok(http("GET", "/publicidad/piezas-creativas?estado=PENDIENTE&limite=100", op("modera")), "cola")["items"] if tit in json.dumps(x, ensure_ascii=False)]; q.append(f"6 corrige texto {v(e6)} e imagen {v(f6)}: {len(cola)} pieza en la cola")
    m7 = moderar("APROBADA"); re_ = est("REANUDAR"); q.append(f"7 aprobar {v(m7)}, reanudar {v(re_)}: {ver()[:2]}, en la tienda {tienda()}"); c7 = comprar(suc, prod=p); q.append(f"y se vuelve a comprar {v(c7)}"); d = " · ".join(q)
    if malo3 or paga != "PAGADA" or len(cola) != 1 or re_.estado >= 300 or c7.estado != 201: raise Corte(d)
    return d
def kyb():
    """El beneficiario final no es el representante: limpio, con pasaporte en letras, y tres que estan en la lista (por documento, por nombre, y tapado por un limpio).
    Pide CRIBADO_DOBLE_REGISTROS con «Persona Inventada en Lista|AB1234567»."""
    dueno = persona("dueno"); ca, ap = op("carga"), op("aprueba"); q = []; mal = []
    def uno_(que, benef, pasa):
        n = secrets.randbelow(10**7); e = ok(http("POST", "/socios/expedientes", ca, {"razonSocial": f"Negocio Sintetico K{n}", "nit": str(3 * 10**8 + n), "matriculaSeprec": f"SEPK-{n}", "domicilioLegal": "Calle Ficticia 123", "emailContacto": f"k{n}@ejemplo.invalid", "categoriaPrincipal": "HOGAR"}, idem=True), "abrir expediente"); s = e["socioId"]; x = f"/socios/expedientes/{s}"; v = lambda: ok(http("GET", x, ca), "ver").get("version", 0)
        for tp in ("NIT", "MATRICULA_SEPREC", "PODER_REPRESENTANTE"): ok(http("POST", x + "/documentos", ca, idem=True, multipart=({"tipo": tp}, ("d.png", c.png_sintetico(1), "image/png"))), "documento " + tp)
        r = http("PUT", x + "/representante-legal", ca, {"version": v(), "correo": dueno["correo"]}, idem=True); ok(r if r.estado != 400 else http("PUT", x + "/representante-legal", ca, {"correo": dueno["correo"]}, idem=True), "representante")
        ok(http("PUT", x + "/beneficiarios", ca, {"version": v(), "beneficiarios": [{"nombre": nb, "documento": d, "criterio": "PARTICIPACION", "porcentaje": pc, "expuestoPoliticamente": False} for nb, d, pc in benef]}, idem=True), "beneficiarios")
        cr = http("POST", x + "/cribado", ca, {}, idem=True); ok(http("PUT", f"/billeteras-de-socio/{s}/cuenta-bancaria", ca, {"entidadFinanciera": "Banco Sintetico", "numeroCuenta": str(3 * 10**9 + n), "titularNombre": f"Negocio Sintetico K{n}", "titularDocumento": str(3 * 10**8 + n)}, idem=True), "cuenta"); ok(http("POST", f"/billeteras-de-socio/{s}/cuenta-bancaria/verificacion", ap, {"decision": "VERIFICAR"}, idem=True), "verificar cuenta")
        rv = http("POST", x + "/revision", ca, {"version": v()}, idem=True); d = http("POST", x + "/decision", ap, {"decision": "APROBAR", "version": v()}, idem=True); est = c.uno(f"SELECT estado FROM publicidad.socio_comercial WHERE id='{s}'")
        q.append(f"{que}: control {cr.estado}, revision {rv.estado} {rv.get('codigo') or ''}, aprobar {d.estado} {d.get('codigo') or ''} {json.dumps((d.get('detalle') or {}), ensure_ascii=False)[:90] if d.estado >= 400 else ''}, queda {est}")
        if (d.estado < 300) != pasa or cr.estado >= 500: mal.append(que)
    LIMPIO = ("Persona Limpia Distinta", "7654321", "60.00")
    uno_("limpio, CI", [LIMPIO], True); uno_("limpio, pasaporte", [("Persona Limpia Viajera", "CD-1234567", "60.00")], True)
    uno_("en lista por documento, minuscula y guion", [("Otro Nombre Cualquiera", "ab-1234567", "60.00")], False); uno_("en lista por nombre", [("Persona Inventada en Lista", "5551234", "60.00")], False); uno_("limpio mas uno en lista", [LIMPIO, ("Otro Nombre Cualquiera", "AB1234567", "30.00")], False)
    if mal: raise Corte(f"DISTINTO DE LO ESPERADO en {mal} · " + " · ".join(q))
    return " · ".join(q)

def otro():
    """Otro negocio, tambien real y activo, con su propia sesion: no ve ni toca nada del primero, ni por la ruta ajena ni metiendo un id ajeno en la suya."""
    global DU, CJ
    if "socio2" not in E:
        DU, CJ = "dueno2", "cajero2"
        try: d()
        finally: DU, CJ = "dueno", "cajero"
    s, z = E["socio"]["id"], E["socio2"]["id"]; suc = listo(); t = tok("dueno2"); p = E["prod"]; co = ok(comprar(suc), "comprar")["compraId"]
    cod = ok(http("POST", f"/publicidad/compras/{co}/codigo-de-entrega", tok("ana")), "codigo")["codigo"]; us = ok(http("GET", f"/socios/{s}/usuarios", tok("dueno")), "usuarios").cuerpo
    rp = (us if isinstance(us, list) else us.get("items") or us.get("usuarios"))[0]; rp = rp.get("representanteId") or rp.get("id")
    foto = lambda q: ({}, ("f.png", c.png_sintetico(9), "image/png")); H = [{"dia": 1, "abre": "09:00", "cierra": "18:00"}]; SU = {"nombre": "Sucursal Zeta", "direccion": "Avenida Zeta 1", "ciudad": "Santa Cruz", "latitud": "-17.783300", "longitud": "-63.182100", "horario": H, "estado": "ACTIVA"}
    antes = c.sql(f"SELECT md5(string_agg(x::text, '|' ORDER BY x.id)) FROM publicidad.publicacion_comercial x WHERE x.id = '{p}'"), c.sql(f"SELECT md5(string_agg(x::text, '|' ORDER BY x.id)) FROM publicidad.compra_a_aliado x WHERE x.id = '{co}'")
    evd = evidencia("ana", E["ana"].get("destino") or str(uuid.uuid4()), "5.00", str(uuid.uuid4()))   # real, pero de otra persona
    casos = [("GET", f"/socios/{s}/{r}", None) for r in ("perfil", "usuarios", "productos", "ventas", "sucursales", "paquete", "analitica", "resenas", "sugerencias", f"productos/{p}/fotos")]
    casos += [("GET", f"/billeteras-de-socio/{s}{r}", None) for r in ("", "/movimientos", "/cuenta-bancaria", "/retiros")] + [("GET", f"/conversaciones/socios/{s}/bandeja", None), ("GET", f"/socios/expedientes/{s}", None)]
    casos += [("PATCH", f"/socios/{x}/productos/{p}", {"titulo": "Cambiado por otro"}) for x in (s, z)] + [("POST", f"/socios/{x}/productos/{p}/estado", {"accion": "PAUSAR"}) for x in (s, z)] + [("POST", f"/socios/{x}/ventas/{co}/entrega", {"codigo": cod}) for x in (s, z)]
    casos += [("PUT", f"/socios/{x}/sucursales/{suc}", SU) for x in (s, z)] + [("POST", f"/socios/{x}/usuarios/{rp}/revocacion", {}) for x in (s, z)] + [("POST", f"/socios/{x}/productos/{p}/imagen", "foto") for x in (s, z)]
    casos += [("POST", f"/socios/{s}/usuarios", {"correo": "z@ejemplo.invalid", "nombre": "Zeta", "rol": "ADMIN"}), ("POST", f"/billeteras-de-socio/{s}/qr", {"modalidad": "DINAMICO", "monto": bob("5.00")}), ("POST", f"/billeteras-de-socio/{s}/retiros", {"monto": bob("5.00"), "evidenciaMfa": evd}), ("PUT", f"/billeteras-de-socio/{s}/cuenta-bancaria", {"entidadFinanciera": "Banco Zeta", "numeroCuenta": "3999999999", "titularNombre": "Zeta", "titularDocumento": "399999999"})]
    q, mal = {}, []
    for m, ruta, cu in casos:
        r = http(m, ruta, t, None if cu == "foto" else cu, idem=m != "GET", **({"multipart": foto(0)} if cu == "foto" else {})); corto = ruta.replace(s, "{A}").replace(z, "{B}").replace(p, "{prod}").replace(co, "{compra}").replace(suc, "{suc}").replace(rp, "{rep}")
        q.setdefault(f"{r.estado} {r.get('codigo') or ''}".strip(), []).append(m + " " + corto)
        if r.estado not in (403, 404): mal.append(f"{m} {corto} -> {r.estado} {r.get('codigo') or ''}")
    despues = c.sql(f"SELECT md5(string_agg(x::text, '|' ORDER BY x.id)) FROM publicidad.publicacion_comercial x WHERE x.id = '{p}'"), c.sql(f"SELECT md5(string_agg(x::text, '|' ORDER BY x.id)) FROM publicidad.compra_a_aliado x WHERE x.id = '{co}'")
    fila = "producto y compra IGUALES" if antes == despues else "OJO: CAMBIO la fila del producto o de la compra"; propia = http("GET", f"/billeteras-de-socio/{z}", t).estado
    det = f"{len(casos)} pedidos con la sesion del otro negocio; {({k: len(v) for k, v in q.items()})}; la suya {propia}; {fila}"
    if mal or antes != despues or propia != 200: raise Corte(det + " · NO dieron 403/404: " + " | ".join(mal))
    return det
def desh():
    """Deshacer una compra: la cancela quien compro. Repetida, por otra persona, por el negocio, entregada despues, y cancelar lo ya entregado."""
    suc = listo(); s = E["socio"]["id"]; persona("beto"); a0, s0 = saldo("ana"), stock(); i = ok(comprar(suc), "comprar")["compraId"]; a1, s1 = saldo("ana"), stock(); R = f"/publicidad/compras/{i}/cancelacion"; v = lambda z: f"{z.estado} {z.get('codigo') or z.get('estado') or ''}".strip()
    cod = ok(http("POST", f"/publicidad/compras/{i}/codigo-de-entrega", tok("ana")), "codigo")["codigo"]; k = str(uuid.uuid4()); aj, ne = http("POST", R, tok("beto"), {}, idem=True), http("POST", R, tok("dueno"), {}, idem=True); q = [f"otra persona {v(aj)}, el negocio {v(ne)}"]
    with cf.ThreadPoolExecutor(6) as ex: z = list(ex.map(lambda n: http("POST", R, tok("ana"), {}, idem=k if n < 3 else str(uuid.uuid4())), range(6)))
    est = c.esperar(f"SELECT estado FROM publicidad.compra_a_aliado WHERE id='{i}'", lambda x: x == "LIBERADA", 60); time.sleep(2); a2, s2 = saldo("ana"), stock(); en = http("POST", f"/socios/{s}/ventas/{i}/entrega", tok("dueno"), {"codigo": cod}, idem=True)
    q.append(f"seis cancelaciones a la vez {sorted(v(x) for x in z)} -> {est}; saldo {a0} -> {a1} -> {a2}; stock {s0} -> {s1} -> {s2}; entregarla despues {v(en)}")
    j = ok(comprar(suc), "comprar otra")["compraId"]; cod = ok(http("POST", f"/publicidad/compras/{j}/codigo-de-entrega", tok("ana")), "codigo")["codigo"]; ok(http("POST", f"/socios/{s}/ventas/{j}/entrega", tok("dueno"), {"codigo": cod}, idem=True), "entregar"); c.esperar(f"SELECT estado FROM publicidad.compra_a_aliado WHERE id='{j}'", lambda x: x == "PAGADA", 60)
    b0 = saldo("ana"); ta = http("POST", f"/publicidad/compras/{j}/cancelacion", tok("ana"), {}, idem=True); time.sleep(1); b1 = saldo("ana"); q.append(f"cancelar lo ya entregado {v(ta)}, saldo igual {b0 == b1}")
    # A la vez: el negocio entrega y quien compro cancela. Gana una sola.
    g = []
    for _ in range(4):
        c0, x = saldo("ana"), ok(comprar(suc), "comprar para la carrera")["compraId"]; cod = ok(http("POST", f"/publicidad/compras/{x}/codigo-de-entrega", tok("ana")), "codigo")["codigo"]; td, ta_ = tok("dueno"), tok("ana")
        with cf.ThreadPoolExecutor(2) as ex: f1, f2 = ex.submit(http, "POST", f"/socios/{s}/ventas/{x}/entrega", td, {"codigo": cod}, idem=str(uuid.uuid4())), ex.submit(http, "POST", f"/publicidad/compras/{x}/cancelacion", ta_, {}, idem=str(uuid.uuid4())); f1, f2 = f1.result(), f2.result()
        fin = c.esperar(f"SELECT estado FROM publicidad.compra_a_aliado WHERE id='{x}'", lambda y: y in ("PAGADA", "LIBERADA"), 90); time.sleep(1); c1 = saldo("ana"); dif = round(float(c0[0]) - float(c1[0]), 2); g.append((fin, dif, v(f1), v(f2)))
    q.append(f"entregar y cancelar a la vez: {g}")
    if not (aj.estado == 404 and ne.estado in (403, 404) and est == "LIBERADA" and a0 == a2 and s0 == s2 and en.estado >= 400 and ta.estado >= 400 and b0 == b1 and all((f, x) in (("PAGADA", 80.0), ("LIBERADA", 0.0)) for f, x, _, _ in g)): raise Corte(" · ".join(q))
    return " · ".join(q)

def mtv():
    """La compra trabada por TARIFAS: donde queda la plata, y si al vencer la marca «en proceso» se paga UNA vez. DOBLE: se adelanta el reloj de esa marca y el del reintento. Despues, tarifas apagada sin mas."""
    suc = listo(); s = E["socio"]["id"]; td = tok("dueno"); q = []; neg = lambda: ok(http("GET", f"/billeteras-de-socio/{s}", tok("dueno")), "billetera del negocio")["disponible"]["monto"]
    fila = lambda i: c.sql(f"SELECT estado, intentos_de_cierre FROM publicidad.compra_a_aliado WHERE id='{i}'")[0]; nueva = lambda: (lambda i: (i, ok(http("POST", f"/publicidad/compras/{i}/codigo-de-entrega", tok("ana")), "codigo")["codigo"]))(ok(comprar(suc), "comprar")["compraId"])
    a0, n0 = saldo("ana"), neg(); i, cod = nueva(); marca = c.uno("SELECT clock_timestamp()")
    b = subprocess.Popen(["docker", "exec", "aportaya-postgres", "psql", "-U", "pasanaku", "-d", "pasanaku", "-c", "BEGIN; LOCK TABLE tarifas.cotizacion_comision IN SHARE ROW EXCLUSIVE MODE; SELECT pg_sleep(7); ROLLBACK"], stdout=subprocess.DEVNULL); time.sleep(1)
    h, r = en_hilo(lambda: intento(lambda: http("POST", f"/socios/{s}/ventas/{i}/entrega", td, {"codigo": cod}, idem=True))); time.sleep(1.2); docker("kill", "aportaya-tarifas"); b.wait(); h.join(60); levantar("tarifas", tok("ana")); time.sleep(130)
    a1, n1, f1 = saldo("ana"), neg(), fila(i); an = http("POST", f"/publicidad/compras/{i}/cancelacion", tok("ana"), {}, idem=True); rep = http("POST", f"/socios/{s}/ventas/{i}/entrega", td, {"codigo": cod}, idem=True)
    q.append(f"trabada {f1}: comprador (disponible, apartado) {a0} -> {a1}; negocio {n0} -> {n1}; el comprador cancela {an.estado} {an.get('codigo')}; el negocio repite {rep.estado} {rep.get('codigo')}")
    m = c.sql(f"SELECT codigo_http, (expira_en - registrada_en)::text, count(*) FROM tarifas.respuesta_idempotente WHERE registrada_en >= '{marca}'::timestamptz GROUP BY 1, 2"); q.append(f"marca en tarifas (codigo, dura, filas) {m}")
    c.sql(f"UPDATE tarifas.respuesta_idempotente SET registrada_en = registrada_en - interval '25 hours', expira_en = expira_en - interval '25 hours' WHERE registrada_en >= '{marca}'::timestamptz"); c.sql(f"UPDATE publicidad.compra_a_aliado SET proximo_intento_en = now() WHERE id='{i}'"); t0 = time.time()
    e = c.esperar(f"SELECT estado FROM publicidad.compra_a_aliado WHERE id='{i}'", lambda v: v == "PAGADA", 240); t = time.time() - t0; time.sleep(70); a2, n2 = saldo("ana"), neg(); q.append(f"vencida la marca: {e} a los {t:.0f} s; comprador {a2}; negocio {n2}; {asiento_del_pago(i)}")
    j, cod = nueva(); docker("stop", "aportaya-tarifas"); x = http("POST", f"/socios/{s}/ventas/{j}/entrega", td, {"codigo": cod}, idem=True); levantar("tarifas", tok("ana")); t0 = time.time()
    e2 = c.esperar(f"SELECT estado FROM publicidad.compra_a_aliado WHERE id='{j}'", lambda v: v == "PAGADA", 400); t2 = time.time() - t0; a3, n3 = saldo("ana"), neg(); q.append(f"tarifas apagada sin mas: entregar {x.estado} {x.get('codigo')}; al volver {e2} a los {t2:.0f} s; comprador {a3}; negocio {n3}")
    F_ = float
    if not (F_(a1[1]) - F_(a0[1]) == 80 and n1 == n0 and e == "PAGADA" and F_(a2[1]) == F_(a0[1]) and round(F_(a0[0]) - F_(a2[0]), 2) == 80 and round(F_(n2) - F_(n0), 2) == 78.4 and e2 == "PAGADA" and round(F_(n3) - F_(n2), 2) == 78.4): raise Corte(" · ".join(q))
    return " · ".join(q)

F = {"mtv": mtv, "otro": otro, "desh": desh, "kyb": kyb, "corr": corr, "sub": sub, "adj": adj, "rp": rp, "rn2": rn2, "rn": rn, "r12b": r12, "r12": r12, "r13": r13, "m3": muertes_3, "m2": muertes_2, "mte": muerte_tarifas_entrega, "m": muertes, "mt": muerte_tarifas, "r10": r10, "r11": r11, "r5": r5, "r6": r6, "r7": r7, "r8": r8, "r9": r9, "inv": inv, "conf": confirmacion, "r1": r1, "r2": r2, "k": k, "a": a, "b": b, "c": cc_, "d": d, "e": e, "f": f, "g": g, "r3": r3, "r4": r4}
for n in PEDIDOS:
    t0 = time.time()
    try: RES[n] = ("ANDA", F[n]())
    except Corte as x: RES[n] = ("FALLA", str(x))
    except Exception as x: RES[n] = ("FALLA", f"{type(x).__name__}: {str(x)[:300]}")
    print(f"[{n}] {RES[n][0]} ({time.time() - t0:.0f}s) {RES[n][1]}", flush=True)
print("\nlatencia por operacion, las 8 mas lentas (ms, mediana / maximo / n):")
for k, v in sorted(LAT.items(), key=lambda z: -sorted(z[1])[len(z[1]) // 2])[:8]:
    v = sorted(v); print(f"  {k}: {v[len(v) // 2]:.0f} / {v[-1]:.0f} / {len(v)}")
desc = c.sql("SELECT count(*) FROM (SELECT asiento_id FROM nucleo_financiero.movimiento_contable GROUP BY 1 HAVING sum(debe) <> sum(haber)) x") if c.uno("SELECT to_regclass('nucleo_financiero.movimiento_contable')") else "tabla en otro esquema"
print("asientos descuadrados:", desc)
if "KONG" in globals() and KONG: print("gateway:", KONG)
