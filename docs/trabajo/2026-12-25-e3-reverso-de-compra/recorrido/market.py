"""Recorrido del marketplace contra servicios reales, sobre las piezas de T2. Personas y negocio SINTETICOS.

Uso, con el entorno de docs/trabajo/2026-12-25-t2-integracion/recorrido/stack/levantar.sh arriba (<TMP> es su carpeta):
  python3 market.py <TMP> d e                    # de T2: negocio, publicacion y primera compra
  python3 market.py <TMP> compra entrega catalogo locales chat congelado reembolso rn cancelar planilla
DOBLE_MIEMBROS=1 carga a mano los miembros del chat (doble declarado) mientras nadie los publique.
Solo para una base descartable: adelanta vencimientos y cambia topes del paquete con SQL.
"""
import pathlib,sys
O=pathlib.Path(__file__).resolve().parents[2]/"2026-12-25-t2-integracion/recorrido/recorridos_t2.py"
src=O.read_text().replace('"riesgo2": (','"supcum": ("SINT-T2-SUP", "+59170009841", "SUPERVISOR_CUMPLIMIENTO"), "riesgo2": (').replace('{"decision": "APROBADA"}','{"versionLeida": vp(pz), "decision": "APROBADA"}'); corte=src.index("\nF = {")
N=r'''
def vp(pz):
    for i in ok(http("GET", "/publicidad/piezas-creativas?estadoModeracion=PENDIENTE&limite=100", op("modera")), "piezas")["items"]:
        if i.get("piezaCreativaId", i.get("id")) == pz: return i["version"]
    raise Corte("la pieza no esta pendiente")
S_ = lambda: E["socio"]["id"]
A_ = lambda: E["socio"]["suc"][0]
def cuadre(que):
    r = subprocess.run([sys.executable, "-B", str(pathlib.Path(__file__).with_name("control.py")), "cuadre"], capture_output=True, text=True); t = (r.stdout + r.stderr).strip().splitlines()
    malos = c.uno("SELECT count(*) FROM (SELECT asiento_id FROM nucleo_financiero.movimiento_contable GROUP BY 1 HAVING sum(debe) <> sum(haber)) x")
    if r.returncode or malos != "0": raise Corte(f"DESPUES DE {que}: libro {t[-3:]} descuadrados {malos}")
def neg(): return tuple(ok(http("GET", f"/billeteras-de-socio/{S_()}", tok("dueno")), "billetera del negocio")[k]["monto"] for k in ("disponible", "porLiberar", "enRetiro") if k in ok(http("GET", f"/billeteras-de-socio/{S_()}", tok("dueno")), "billetera").cuerpo)
def v(r): return f"{r.estado} {r.get('codigo') or r.get('estado') or ''}".strip()
def producto(clave, precio, stock):
    P = E.setdefault("mk", {})
    if clave not in P:
        td = tok("dueno"); s = S_(); p = ok(http("POST", f"/socios/{s}/productos", td, {"titulo": f"Mueble sintetico {clave}", "texto": "De prueba", "precio": precio, "stock": stock, "entregaEstimadaDias": 2, "categoria": "HOGAR"}, idem=True), "crear producto")["publicacionId"]
        ok(http("POST", f"/socios/{s}/productos/{p}/imagen", td, idem=True, multipart=({}, ("f.png", c.png_sintetico(len(P) + 20), "image/png"))), "foto")
        pz = c.uno(f"SELECT pieza_creativa_id FROM publicidad.publicacion_comercial WHERE id='{p}'")
        ok(http("POST", f"/publicidad/piezas-creativas/{pz}/revision", op("modera"), {"versionLeida": vp(pz), "decision": "APROBADA"}, idem=True), "moderar")
        ok(http("POST", f"/socios/{s}/productos/{p}/estado", td, {"accion": "PUBLICAR"}, idem=True), "publicar"); P[clave] = p; guardar()
    return P[clave]
def listo_para(n, monto):
    persona(n)
    if float(saldo(n)[0]) < monto: recargar(n, "300.00")
def boleto(n, prod, monto, clave):
    d = ok(http("POST", "/billetera/compras/destino", tok(n), {"publicacionId": prod, "socioComercialId": S_()}), "destino de la compra"); return evidencia(n, d["destinoDeConfirmacion"], monto, clave, "COMPRA")
def compra_de(n, prod, monto, suc=None, clave=None, ev=None):
    clave = clave or str(uuid.uuid4()); ev = ev or boleto(n, prod, monto, clave)
    return http("POST", "/publicidad/compras", tok(n), {"publicacionId": prod, "cuentaBilleteraId": E[n]["cta"], "montoEsperado": bob(monto), "sucursalId": suc or A_(), "evidenciaMfa": ev}, idem=clave)
def estado(i): return c.uno(f"SELECT estado || coalesce('/' || motivo_cierre, '') FROM publicidad.compra_a_aliado WHERE id='{i}'")
def reservado(p): return int(c.uno(f"SELECT coalesce(stock_reservado,0) FROM publicidad.publicacion_comercial WHERE id='{p}'"))
def codigo(n, i): return ok(http("POST", f"/publicidad/compras/{i}/codigo-de-entrega", tok(n)), "codigo de entrega")["codigo"]
def entregar(i, cod, quien="dueno", clave=True): return http("POST", f"/socios/{S_()}/ventas/{i}/entrega", tok(quien), {"codigo": cod}, idem=clave)
def base(q): return subprocess.run(["docker", "exec", "aportaya-postgres", "psql", "-U", "pasanaku", "-d", "pasanaku", "-Atqc", q], capture_output=True, text=True)
def exigir(malas, notas):
    d = " · ".join(notas)
    if malas: raise Corte("FALLAS: " + "; ".join(malas) + " || " + d)
    return d

def compra():
    """M1: ideal, ultimo en stock, precio que cambia, saldo justo, un centavo, sin stock."""
    m, q = [], []; p = E["prod"]; listo_para("ana", 170); listo_para("beto", 170); a0 = saldo("ana"); r0 = reservado(p); r = ok(compra_de("ana", p, "80.00"), "comprar"); a1 = saldo("ana")
    mias = ok(http("GET", "/publicidad/compras/mias", tok("ana")), "mis compras"); ven = ok(http("GET", f"/socios/{S_()}/ventas", tok("dueno")), "ventas")
    q.append(f"ideal {v(r)}, saldo {a0} -> {a1}, reservado {r0} -> {reservado(p)}")
    if round(float(a1[1]) - float(a0[1]), 2) != 80 or not any(x["compraId"] == r["compraId"] for x in mias["items"]) or not any(x["compraId"] == r["compraId"] for x in ven["items"]): m.append("la compra no aparta 80 o no se ve de los dos lados")
    E["mk_compra"] = r["compraId"]; guardar(); cuadre("comprar")
    u = producto("ultimo", "15.00", 1); ks = {n: str(uuid.uuid4()) for n in ("ana", "beto")}; evs = {n: boleto(n, u, "15.00", ks[n]) for n in ks}; s0 = {n: saldo(n) for n in ks}
    if reservado(u) == 0:
        hs = [en_hilo(lambda n=n: intento(lambda: compra_de(n, u, "15.00", clave=ks[n], ev=evs[n]))) for n in ks]; [h.join(60) for h, _ in hs]; e_ = sorted(dicho(x) for _, x in hs); baja = sum(round(float(s0[n][0]) - float(saldo(n)[0]), 2) for n in ks); q.append(f"ultimo por dos a la vez {e_}, bajo en total {baja}")
        if sum(x["r"].estado == 201 for _, x in hs) != 1 or baja != 15: m.append("ultimo en stock: no gano exactamente uno")
    x = intento(lambda: compra_de("ana", u, "15.00")); q.append(f"sin stock {v(x)}")
    if x.estado not in (404, 409, 422): m.append("sin stock no se rechaza bien")
    cp = producto("cambia", "20.00", 5); k = str(uuid.uuid4()); ev = boleto("ana", cp, "20.00", k); ed = http("PATCH", f"/socios/{S_()}/productos/{cp}", tok("dueno"), {"precio": "35.00"}, idem=True); b0 = saldo("ana"); x = compra_de("ana", cp, "20.00", clave=k, ev=ev); q.append(f"editar el precio {v(ed)}; comprar con el precio viejo {v(x)}, saldo {b0} -> {saldo('ana')}")
    if ed.estado == 200 and (x.estado < 400 or saldo("ana") != b0): m.append("se cobro con un precio que ya no es")
    http("PATCH", f"/socios/{S_()}/productos/{cp}", tok("dueno"), {"precio": "20.00"}, idem=True)
    ce = producto("centavo", "0.01", 5); x = compra_de("beto", ce, "0.01"); q.append(f"precio 0,01 {v(x)}")
    if x.estado != 201: m.append("0,01 no se puede comprar")
    if "justo" not in E: persona("justo"); recargar("justo", "80.00")
    j0 = saldo("justo"); x = compra_de("justo", p, "80.00") if j0[0] == "80.00" else None
    if x: q.append(f"saldo justo {v(x)}, {j0} -> {saldo('justo')}")
    if x and x.estado != 201: m.append("con el saldo justo no compra")
    y = compra_de("justo", ce, "0.01"); q.append(f"sin un centavo {v(y)}, saldo {saldo('justo')}")
    if y.estado < 400: m.append("compro sin saldo")
    z = http("POST", "/publicidad/compras", tok("ana"), {"publicacionId": p, "cuentaBilleteraId": E["beto"]["cta"], "montoEsperado": bob("80.00"), "sucursalId": A_(), "evidenciaMfa": evs["ana"]}, idem=True); q.append(f"con la billetera de otra persona {v(z)}")
    if z.estado < 400: m.append("GRAVE: compro con la billetera de otra persona")
    cuadre("compras limite"); return exigir(m, q)

def entrega():
    """M2: codigo mal, ajeno, repetido, dos a la vez, con separadores."""
    m, q = [], []; p = E["prod"]; listo_para("ana", 260); n0 = neg(); r = ok(compra_de("ana", p, "80.00"), "comprar"); i = r["compraId"]; cod = codigo("ana", i); mal = "00000000" if cod != "00000000" else "11111111"
    x = entregar(i, mal); q.append(f"codigo mal {v(x)} quedan {(x.get('detalle') or {}).get('intentosRestantes')}"); aj = http("POST", f"/publicidad/compras/{i}/codigo-de-entrega", tok("beto")); q.append(f"codigo pedido por otra persona {v(aj)}")
    if x.estado < 400 or aj.estado not in (403, 404): m.append("codigo mal o ajeno aceptado")
    hs = [en_hilo(lambda: intento(lambda: entregar(i, cod))) for _ in range(3)]; [h.join(60) for h, _ in hs]; est = c.esperar(f"SELECT estado FROM publicidad.compra_a_aliado WHERE id='{i}'", lambda z: z == "PAGADA", 60); n1 = neg(); pagos = c.uno(f"SELECT count(*) FROM nucleo_financiero.transaccion_billetera t JOIN nucleo_financiero.retencion_saldo r ON r.id = t.origen_id WHERE r.referencia_id='{i}'")
    q.append(f"tres a la vez {sorted(dicho(z) for _, z in hs)} -> {est}, pagos {pagos}, negocio {n0} -> {n1}; {asiento_del_pago(i)}")
    if est != "PAGADA" or round(float(n1[0]) - float(n0[0]), 2) != 78.4: m.append("la entrega no paga 78,40 una vez")
    x = entregar(i, cod); q.append(f"repetir despues {v(x)}")
    r = ok(compra_de("ana", p, "80.00"), "comprar"); j = r["compraId"]; cod = codigo("ana", j); mal = "00000000" if cod != "00000000" else "11111111"; vs = [entregar(j, mal) for _ in range(6)]; b = entregar(j, cod); nuevo = codigo("ana", j); f = entregar(j, nuevo); q.append(f"seis codigos malos {[v(z) for z in vs][-2:]}, el bueno despues {v(b)}, con uno nuevo {v(f)}")
    if b.estado < 400: m.append("tras agotar los intentos el codigo sigue sirviendo")
    if f.estado != 200: m.append("con un codigo nuevo no se puede entregar")
    cuadre("entregas"); return exigir(m, q)

def cancelar():
    """M3: cancelar, cancelar contra entregar, vencer el dia 7 y el aviso repetido."""
    m, q = [], []; p = E["prod"]; listo_para("ana", 260); a0, r0 = saldo("ana"), reservado(p); r = ok(compra_de("ana", p, "80.00"), "comprar"); i = r["compraId"]; aj = http("POST", f"/publicidad/compras/{i}/cancelacion", tok("beto"), {}, idem=True); k = str(uuid.uuid4()); x = http("POST", f"/publicidad/compras/{i}/cancelacion", tok("ana"), {}, idem=k); y = http("POST", f"/publicidad/compras/{i}/cancelacion", tok("ana"), {}, idem=True); time.sleep(3); q.append(f"otra persona {v(aj)}; cancelar {v(x)}, de nuevo {v(y)}; saldo {a0} -> {saldo('ana')}, reservado {r0} -> {reservado(p)}")
    if aj.estado not in (403, 404) or x.estado != 200 or saldo("ana") != a0 or reservado(p) != r0: m.append("cancelar no devuelve todo una vez")
    gan = []
    for _ in range(3):
        listo_para("ana", 100); a0, r0, n0 = saldo("ana"), reservado(p), neg(); i = ok(compra_de("ana", p, "80.00"), "comprar")["compraId"]; cod = codigo("ana", i); hs = [en_hilo(lambda: intento(lambda: entregar(i, cod))), en_hilo(lambda: intento(lambda: http("POST", f"/publicidad/compras/{i}/cancelacion", tok("ana"), {}, idem=True)))]; [h.join(60) for h, _ in hs]
        est = c.esperar(f"SELECT estado FROM publicidad.compra_a_aliado WHERE id='{i}'", lambda z: z in ("PAGADA", "LIBERADA"), 90); time.sleep(3); a1, n1 = saldo("ana"), neg(); da, dn = round(float(a1[0]) - float(a0[0]), 2), round(float(n1[0]) - float(n0[0]), 2); gan.append((est, da, dn, reservado(p) - r0))
        if (est, da, dn) not in (("PAGADA", -80.0, 78.4), ("LIBERADA", 0.0, 0.0)): m.append(f"entregar y cancelar a la vez: {gan[-1]}")
    q.append(f"entregar contra cancelar {gan}")
    listo_para("ana", 100); a0, r0 = saldo("ana"), reservado(p); i = ok(compra_de("ana", p, "80.00"), "comprar")["compraId"]; ret = c.uno(f"SELECT retencion_id FROM publicidad.compra_a_aliado WHERE id='{i}'"); base(f"UPDATE nucleo_financiero.retencion_saldo SET expira_en = now() - interval '25 hours' WHERE id='{ret}'"); base(f"UPDATE publicidad.compra_a_aliado SET expira_en = now() - interval '25 hours' WHERE id='{i}'")
    z = http("POST", f"/publicidad/compras/{i}/codigo-de-entrega", tok("ana")); x = entregar(i, z["codigo"]) if z.estado in (200, 201) else z; est = estado(i); t = time.time(); est = c.esperar(f"SELECT estado FROM publicidad.compra_a_aliado WHERE id='{i}'", lambda z: z == "LIBERADA", 400) or estado(i); time.sleep(3); q.append(f"vencida: entregar {v(x)}; queda {est} {estado(i)} a los {time.time() - t:.0f} s, saldo {a0} -> {saldo('ana')}, reservado {r0} -> {reservado(p)}")
    if x.estado < 400 or est != "LIBERADA" or saldo("ana") != a0 or reservado(p) != r0: m.append("el vencimiento no devuelve todo")
    publicar_kafka("aportaya.nucleo_financiero.retencion_liberada", ret, {"retencionId": ret, "motivo": "COMPRA_A_ALIADO", "referenciaTipo": "COMPRA_A_ALIADO", "referenciaId": i, "monto": "80.00"}); time.sleep(5); q.append(f"aviso repetido: reservado {reservado(p)}")
    if reservado(p) != r0: m.append("el aviso repetido devolvio stock dos veces")
    cuadre("cancelar y vencer"); return exigir(m, q)

def reembolso():
    """Un pago ya cobrado por el negocio se devuelve con dos firmas; se ve en las tres pantallas."""
    d = r10(); i = c.uno("SELECT id FROM publicidad.compra_a_aliado WHERE pago_revertido_en IS NOT NULL ORDER BY pago_revertido_en DESC LIMIT 1"); m = []
    if not i: raise Corte("la compra no queda marcada como revertida || " + d)
    vn = [x for x in ok(http("GET", f"/socios/{S_()}/ventas", tok("dueno")), "ventas")["items"] if x["compraId"] == i]; mc = [x for x in ok(http("GET", "/publicidad/compras/mias", tok("ana")), "mias")["items"] if x["compraId"] == i]; av = c.uno(f"SELECT string_agg(payload->>'hecho', ',' ORDER BY (payload->>'version')::int) FROM publicidad.evento_dominio WHERE tipo='publicidad.compra_actualizada' AND agregado_id='{i}'")
    if not vn or not vn[0].get("pagoRevertidoEn") or not mc or not mc[0].get("pagoRevertidoEn"): m.append("no se ve revertida de los dos lados")
    if not av or not av.endswith("PAGO_REVERTIDO"): m.append(f"avisos {av}")
    cuadre("reembolso"); return exigir(m, [d[:420], f"avisos {av}"])

def catalogo():
    """M9: buscar, ordenar por cercania, guardar, entradas raras."""
    from urllib.parse import quote
    m, q = [], []; t = tok("ana"); g = lambda s: http("GET", "/publicidad/catalogo?" + s, t); p = E["prod"]
    for texto in ("lampara", "Lámpara", "LÁMPARA"):
        r = g("q=" + quote(texto)); hay = r.estado == 200 and any(x["publicacionId"] == p for x in r["items"]); q.append(f"{texto} {r.estado} {hay}")
        if not hay: m.append(f"no encuentra con {texto}")
    for nom, s in (("emoji", "q=" + quote("🛋️🛋️")), ("%", "q=" + quote("%%")), ("_", "q=" + quote("__")), ("500 letras", "q=" + "a" * 500), ("comilla", "q=" + quote("' OR 1=1 --")), ("orden raro", "orden=precio;drop"), ("precio negativo", "precioMin=-1.00"), ("rango al reves", "precioMin=50.00&precioMax=10.00"), ("cursor roto", "cursor=xxx"), ("limite 51", "limite=51"), ("nulo", "q=a%00b")):
        r = g(s); q.append(f"{nom} {v(r)}{'' if r.estado != 200 else ' n=' + str(len(r['items']))}")
        if r.estado >= 500: m.append(f"{nom} da {r.estado}")
        if nom in ("%", "_") and r.estado == 200 and r["items"]: m.append(f"{nom} se toma como comodin")
    r = g("lat=-17.78&lon=-63.18&radioKm=5&orden=CERCANIA"); q.append(f"cerca {v(r)} n={len(r['items']) if r.estado == 200 else 0} {(r['items'][0].get('cercania') if r.estado == 200 and r['items'] else None)}"); r = g("lat=-17.783&lon=-63.18"); q.append(f"tres decimales {v(r)}")
    if r.estado != 400: m.append("acepta una ubicacion precisa")
    a = http("PUT", f"/publicidad/catalogo/{p}/guardado", t, {}, idem=True); b = http("PUT", f"/publicidad/catalogo/{p}/guardado", t, {}, idem=True); gs = ok(http("GET", "/publicidad/guardados", t), "guardados"); q.append(f"guardar {a.estado} {b.estado}, en la lista {sum(p in json.dumps(x) for x in gs['items'])}")
    if sum(p in json.dumps(x) for x in gs["items"]) != 1: m.append("guardado repetido o ausente")
    otro = http("GET", "/publicidad/guardados", tok("beto")); q.append(f"la otra persona ve {len(otro['items'])}")
    return exigir(m, q)

def locales():
    """M10: cerrar con compras pendientes, horario que cruza medianoche, textos en el tope, galeria de 10 + 1, foto ajena y archivo que no es foto."""
    m, q = [], []; s = S_(); td = tok("dueno"); B_ = E["socio"]["suc"][1]; listo_para("ana", 170); i = ok(compra_de("ana", E["prod"], "80.00", suc=B_), "comprar en B")["compraId"]
    cu = lambda **k: {"nombre": "Sucursal B", "direccion": "Avenida B", "ciudad": "Santa Cruz", "latitud": "-17.783300", "longitud": "-63.182100", "horario": [{"dia": 1, "abre": "09:00", "cierra": "18:00"}], "estado": "ACTIVA", **k}; ed = lambda **k: http("PUT", f"/socios/{s}/sucursales/{B_}", tok("dueno"), cu(**k), idem=True)
    x = ed(estado="INACTIVA"); f = entregar(i, codigo("ana", i)); mc = [z for z in ok(http("GET", "/publicidad/compras/mias", tok("ana")), "mias")["items"] if z["compraId"] == i][0]; y = compra_de("ana", E["prod"], "80.00", suc=B_) if x.estado == 200 else x; q.append(f"cerrar B con una compra pendiente {v(x)}; se entrega igual {v(f)}, la persona ve {(mc.get('sucursal') or {}).get('nombre')}; comprar en B cerrada {v(y)}")
    if f.estado != 200: m.append("la compra pendiente quedo sin lugar de retiro")
    if x.estado == 200 and y.estado < 400: m.append("se compra en una sucursal cerrada")
    ed(); n200 = ed(nombre="N" * 200); med = ed(horario=[{"dia": 5, "abre": "20:00", "cierra": "02:00"}]); pis = ed(horario=[{"dia": 1, "abre": "09:00", "cierra": "13:00"}, {"dia": 1, "abre": "12:00", "cierra": "18:00"}]); rep = ed(nombre="Sucursal A"); lat = ed(latitud="91.0"); ed(); q.append(f"nombre de 200 {v(n200)}, cruza medianoche {v(med)}, tramos que se pisan {v(pis)}, nombre repetido {v(rep)}, latitud 91 {v(lat)}")
    if n200.estado != 400 or lat.estado != 400 or pis.estado < 400 or rep.estado < 400: m.append("sucursal: se acepta algo invalido")
    p = producto("cambia", "20.00", 5); ft = lambda n, b=None, t="image/png", quien="dueno": http("POST", f"/socios/{s}/productos/{p}/fotos", tok(quien), idem=True, multipart=({}, ("f.png", b or c.png_sintetico(n), t))); hay = len(ok(http("GET", f"/socios/{s}/productos/{p}/fotos", td), "fotos").cuerpo.get("fotos", ok(http("GET", f"/socios/{s}/productos/{p}/fotos", td), "fotos").cuerpo.get("items", []))); rs = [v(ft(100 + n)) for n in range(11)]; no = ft(0, b"<html>no soy una foto</html>"); aj = ft(1, quien="ana"); caj = ft(1, quien="cajero"); q.append(f"habia {hay}; once fotos {rs[-3:]}; html {v(no)}; de otra persona {v(aj)}; del cajero {v(caj)}")
    if not rs[-1].startswith(("409", "422")): m.append("la foto de mas no se rechaza")
    if no.estado < 400 or aj.estado not in (403, 404) or caj.estado not in (403, 404): m.append("foto invalida o ajena aceptada")
    return exigir(m, q)

def chat():
    """M8: vacio, tope, tope + 1, repetido, ajeno, denuncia y bloqueo."""
    m, q = [], []; s = S_(); persona("beto"); ch = ok(http("POST", "/conversaciones", tok("ana"), {"socioId": s, "publicacionId": E["prod"]}), "abrir chat")["conversacionId"]; ms = lambda t, quien="ana", idc=None: http("POST", f"/conversaciones/{ch}/mensajes", tok(quien), {"idCliente": idc or str(uuid.uuid4()), "tipo": "TEXTO", "texto": t}); idc = str(uuid.uuid4())
    a, b, d, e_ = ms(""), ms("x" * 2000), ms("x" * 4000), ms("x" * 4001); r1, r2 = ms("Hola 🛋️ ¿hay?", idc=idc), ms("Hola 🛋️ ¿hay?", idc=idc); aj = http("GET", f"/conversaciones/{ch}/mensajes", tok("beto")); aw = ms("intruso", "beto"); q.append(f"vacio {v(a)}, 2000 {v(b)}, 4000 {v(d)}, 4001 {v(e_)}; repetido mismo={r1.get('mensajeId') == r2.get('mensajeId')} {r1.estado}/{r2.estado}; otra persona lee {v(aj)}, escribe {v(aw)}")
    if a.estado != 400 or e_.estado not in (400, 422) or max(z.estado for z in (a, b, d, e_)) >= 500: m.append("limites del mensaje")
    if r1.get("mensajeId") != r2.get("mensajeId"): m.append("mensaje duplicado")
    if aj.estado not in (403, 404) or aw.estado not in (403, 404): m.append("GRAVE: chat ajeno abierto")
    if __import__("os").environ.get("DOBLE_MIEMBROS"):  # doble declarado de la difusion de E7
        base(f"INSERT INTO conversaciones.miembro_socio_chat (socio_comercial_id, usuario_id, rol, activo, version_origen, actualizado_en) SELECT socio_comercial_id, usuario_id, CASE WHEN rol = 'A_MEDIDA' THEN 'VENTAS' ELSE rol END, estado = 'ACTIVO', 0, now() FROM publicidad.representante_socio_comercial WHERE socio_comercial_id = '{s}' AND rol IS NOT NULL ON CONFLICT DO NOTHING")
    bj = None
    for _ in range(12):
        bj = http("GET", f"/conversaciones/socios/{s}/bandeja", tok("dueno"))
        if bj.estado == 200: break
        time.sleep(5)
    q.append(f"bandeja del negocio {v(bj)}")
    if bj.estado == 200:
        re_ = ms("Si, pasa cuando quieras", "dueno"); q.append(f"responde {v(re_)}"); bl = http("PUT", f"/conversaciones/{ch}/bloqueo", tok("ana"), {}, idem=True); tr = ms("sigo escribiendo", "dueno"); http("DELETE", f"/conversaciones/{ch}/bloqueo", tok("ana"), idem=True); q.append(f"bloquear {v(bl)}, el negocio escribe {v(tr)}")
        if re_.estado not in (200, 201): m.append("el negocio no puede responder")
        if bl.estado < 300 and tr.estado < 400: m.append("escribe estando bloqueado")
    else: m.append("el negocio no ve su chat")
    return exigir(m, q)

def planilla():
    """CU-144: la plantilla tal como la da el servidor, coma y punto y coma, contra el paquete vigente."""
    import io, zipfile, tempfile, os
    m, q = [], []; s = S_(); td = tok("dueno"); b = c.BASE_URL
    curl = lambda *a: subprocess.run(["curl", "-s", "-H", f"Authorization: Bearer {td}", *a], capture_output=True).stdout
    pl = curl(f"{b}/socios/plantilla-de-catalogo?formato=CSV").decode("utf-8-sig"); cab = pl.splitlines()[0]; xl = curl(f"{b}/socios/plantilla-de-catalogo?formato=XLSX")
    q.append(f"plantilla csv [{cab}], xlsx {xl[:2]}")
    z = io.BytesIO(); zz = zipfile.ZipFile(z, "w"); [zz.writestr(f"{i}.png", c.png_sintetico(60 + i)) for i in range(3)]; zz.close(); d = tempfile.mkdtemp(); open(d + "/f.zip", "wb").write(z.getvalue())
    marca = uuid.uuid4().hex[:6]
    def subir(sep, n=3):
        cols = cab.split(","); filas = [dict(titulo=f"Planilla {marca} {ord(sep)} {i}", texto="Con, coma" if sep == ";" else "", precio="12.50", stock="4", entregaEstimadaDias="2", categoria="HOGAR", imagen=f"{i}.png", vigenteHasta="") for i in range(n)]
        t = "\r\n".join([sep.join(cols)] + [sep.join(f[k] for k in cols) for f in filas]) + "\r\n"; open(d + "/p.csv", "wb").write(t.encode("utf-8-sig"))
        return json.loads(curl("-X", "POST", "-H", f"Idempotency-Key: {uuid.uuid4()}", "-F", f"planilla=@{d}/p.csv;type=text/csv", "-F", f"imagenes=@{d}/f.zip;type=application/zip", f"{b}/socios/{s}/importaciones"))
    vivos = lambda: int(c.uno(f"SELECT count(*) FROM publicidad.publicacion_comercial WHERE socio_comercial_id='{s}' AND estado <> 'RETIRADA'"))
    paq = c.uno(f"SELECT paquete_socio_id FROM publicidad.paquete_asignado_socio WHERE socio_comercial_id='{s}' AND vigente_hasta IS NULL")
    r = subir(","); q.append(f"sin importacion en el paquete: {r.get('codigo')} {r.get('detalle')}"); m += [] if r.get("codigo") == "AP-CU175-06" else ["06"]
    base(f"UPDATE publicidad.paquete_socio SET incluye_importacion = true WHERE id='{paq}'")
    n0 = vivos(); r = subir(","); q.append(f"sin lugar ({n0} vivos): {r.get('codigo')} {r.get('detalle')}, vivos {vivos()}"); m += [] if r.get("codigo") == "AP-CU175-05" else ["05"]
    t = http("POST", f"/socios/{s}/productos", td, {"titulo": "De mas", "texto": "x", "precio": "1.00", "stock": 1, "entregaEstimadaDias": 2, "categoria": "HOGAR"}, idem=True); q.append(f"alta de a uno sin lugar: {v(t)} {t.get('detalle')}")
    base(f"UPDATE publicidad.paquete_socio SET max_productos = {n0 + 6} WHERE id='{paq}'")
    for sep in ",;":
        r = subir(sep); i = r.get("importacionId"); q.append(f"con '{sep}': {r.get('estado') or r}"); f = http("POST", f"/socios/{s}/importaciones/{i}/confirmacion", td, {}, idem=True); f2 = http("POST", f"/socios/{s}/importaciones/{i}/confirmacion", td, {}, idem=True); q.append(f"confirmar {v(f)}, otra vez {v(f2)}, vivos {vivos()}")
    if vivos() != n0 + 6: m.append("no quedaron seis productos nuevos")
    return exigir(m, q)

def levantar_viejos():
    l = [x[0] for x in c.sql("SELECT id FROM nucleo_financiero.bloqueo_saldo WHERE levantado_en IS NULL")]
    return str([v(http('POST', f'/billetera/bloqueos/{i}/levantamiento', op('supcum'), idem=True)) for i in l])
def congelado():
    """Negocio con la billetera bloqueada por orden: no retira; que pasa con comprarle y con entregar."""
    m, q = [], []; s = S_(); listo_para("ana", 260); i = ok(compra_de("ana", E["prod"], "80.00"), "comprar")["compraId"]; cta = c.uno(f"SELECT id FROM nucleo_financiero.cuenta_billetera WHERE socio_comercial_id='{s}'"); n0 = neg(); cu = {"cuentaBilleteraId": cta, "autoridad": "JUZGADO", "tipoOrden": "CONGELAMIENTO", "numeroOficio": f"SINT-{secrets.randbelow(10**6)}", "alcance": "TOTAL", "documentoUrl": "https://ejemplo.invalid/oficio.pdf", "hashDocumento": "a" * 64}
    b = http("POST", "/billetera/bloqueos", op("cumplimiento"), cu, idem=True); q.append(f"bloquear {v(b)}")
    if b.estado not in (200, 201): raise Corte(" · ".join(q))
    try:
        n1 = neg(); mismo = http("POST", f"/billetera/bloqueos/{b['bloqueoId']}/levantamiento", op("cumplimiento"), idem=True); q.append(f"quien bloqueo levanta {v(mismo)}"); x = http("POST", f"/billeteras-de-socio/{s}/retiros", tok("dueno"), {"monto": bob("1.00"), "evidenciaMfa": evidencia_suelta("dueno")}, idem=True); a0 = saldo("ana"); k = compra_de("ana", E["prod"], "80.00"); f = entregar(i, codigo("ana", i)); est = c.esperar(f"SELECT estado FROM publicidad.compra_a_aliado WHERE id='{i}'", lambda z: z == "PAGADA", 45) or estado(i); q.append(f"negocio {n0} -> {n1}; retirar {v(x)}; comprarle {v(k)}; entregar una anterior {v(f)} -> {estado(i)}; negocio {neg()}"); w = http("POST", f"/billeteras-de-socio/{s}/retiros", tok("dueno"), {"monto": bob("1.00"), "evidenciaMfa": evidencia_suelta("dueno")}, idem=True); q.append(f"retirar lo que entro despues del bloqueo {v(w)}")
        if x.estado < 400: m.append("GRAVE: un negocio congelado retiro")
        if max(z.estado for z in (x, k, f)) >= 500: m.append("un paso da 5xx con el negocio congelado")
        cuadre("negocio congelado")
    finally:
        l = http("POST", f"/billetera/bloqueos/{b['bloqueoId']}/levantamiento", op("supcum"), idem=True); q.append(f"levantar {v(l)}, negocio {neg()}")
    cuadre("levantar el bloqueo"); return exigir(m, q)
'''
cola=src[corte:].replace("F = {",'F = {"planilla": planilla, "lev": levantar_viejos, "compra": compra, "entrega": entrega, "cancelar": cancelar, "reembolso": reembolso, "catalogo": catalogo, "locales": locales, "chat": chat, "congelado": congelado, ',1)
exec(compile(src[:corte]+N+cola,str(O),"exec"),{"__file__":str(O),"__name__":"__main__"})
