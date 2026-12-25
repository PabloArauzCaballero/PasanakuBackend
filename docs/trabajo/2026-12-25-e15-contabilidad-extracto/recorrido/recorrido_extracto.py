#!/usr/bin/env python3
"""E15 · el extracto de punta a punta, por HTTP y contra los servicios reales: cargar, cuota, transferir, retirar, bajar y comprobar.

    recorrido_extracto.py --raiz <repo> --tmp <carpeta>              local: crea las personas con el ciclo central (17 servicios)
    recorrido_extracto.py --tmp <carpeta> --personas <archivo.json>  TEST: solo HTTP, con dos personas sinteticas que ya existen

`--url` o $CICLO_URL dicen a donde (por omision http://127.0.0.1). El archivo de personas, fuera del repo y con modo 600:
    {"p1": {"tel", "clave", "huella", "sem", "cta", "nombre", "doc", "destino"}, "p2": {..., "alias"}}
`sem` es la semilla de su autenticador; `destino`, su cuenta de cobro ya verificada; `alias`, como la ve p1 en su grupo.

En local escribe en la base solo dos precondiciones sinteticas: el alias de p2 y las operadoras del ciclo central.
Tambien propone y aprueba, por la API, una espera casi cero para la cuenta de cobro nueva.
Mueve plata de prueba: necesita el proveedor de cobro y el de desembolso simulados. Termina con RC 1 si algo no cierra.
No imprime nombres, telefonos, tokens ni codigos. Deja el archivo y su codigo en <tmp> para `pagina_publica.js`.
"""
import argparse, base64, hashlib, hmac, importlib.util, json, os, pathlib, secrets, struct, subprocess, sys, time, urllib.error, urllib.request, uuid
from decimal import Decimal as D

ap = argparse.ArgumentParser(description=__doc__.splitlines()[0])
ap.add_argument("--raiz", type=pathlib.Path)
ap.add_argument("--tmp", type=pathlib.Path, required=True)
ap.add_argument("--personas", type=pathlib.Path)
ap.add_argument("--url", default=os.environ.get("CICLO_URL", "http://127.0.0.1"))
A = ap.parse_args()
if bool(A.raiz) == bool(A.personas):
    ap.error("elegi una: --raiz (local) o --personas (TEST)")
API = A.url.rstrip("/") + "/api/v1"
A.tmp.mkdir(parents=True, exist_ok=True)
os.chmod(A.tmp, 0o700)
ULTIMO, TOKENS = {}, {}


class Corte(Exception):
    pass


def exigir(cierra, que):
    if not cierra:
        raise Corte(que)


def pedir(metodo, ruta, cuerpo=None, token=None, idem=None):
    r = urllib.request.Request(API + ruta, data=None if cuerpo is None else json.dumps(cuerpo).encode(), method=metodo)
    r.add_header("Content-Type", "application/json")
    if token:
        r.add_header("Authorization", "Bearer " + token)
    if idem:
        r.add_header("Idempotency-Key", idem)
    try:
        with urllib.request.urlopen(r, timeout=60) as x:
            return x.status, x.read()
    except urllib.error.HTTPError as e:
        return e.code, e.read()


def llamar(que, metodo, ruta, cuerpo=None, token=None, idem=None):
    estado, crudo = pedir(metodo, ruta, cuerpo, token, idem)
    d = json.loads(crudo or b"{}")
    # Solo el codigo: el cuerpo de un rechazo puede traer datos de la persona.
    exigir(estado in (200, 201), f"{que}: HTTP {estado} {d.get('codigo', '')} traza {d.get('trazaId', '')}")
    return d


def codigo_del_autenticador(semilla):
    """Cada codigo sirve una sola vez: si el de estos 30 segundos ya se uso, espera el siguiente."""
    while int(time.time() // 30) <= ULTIMO.get(semilla, 0):
        time.sleep(0.3)
    paso = ULTIMO[semilla] = int(time.time() // 30)
    h = hmac.new(base64.b32decode(semilla + "=" * (-len(semilla) % 8)), struct.pack(">Q", paso), hashlib.sha1).digest()
    i = h[-1] & 15
    return str((struct.unpack(">I", h[i : i + 4])[0] & 0x7FFFFFFF) % 1_000_000).zfill(6)


def tok(n):
    if n not in TOKENS or time.time() - TOKENS[n][1] > 600:
        p = P[n]
        s = {"telefonoE164": p["tel"], "credencial": p["clave"], "huellaDispositivo": p["huella"], "plataforma": "WEB"}
        s["factor"] = {"tipo": "TOTP", "valor": codigo_del_autenticador(p["sem"])}
        TOKENS[n] = (llamar("entrar", "POST", "/sesiones", s)["tokenAcceso"], time.time())
    return TOKENS[n][0]


def bob(m):
    return {"monto": m, "moneda": "BOB"}


def nueva():
    return str(uuid.uuid4())


def confirmar(n, proposito, ligadura):
    d = llamar("pedir confirmacion", "POST", "/sesiones/desafios", {"proposito": proposito, "ligadura": ligadura}, tok(n), nueva())
    f = {"factor": {"tipo": "TOTP", "valor": codigo_del_autenticador(P[n]["sem"])}}
    return llamar("confirmar", "POST", f"/sesiones/desafios/{d['desafioId']}/verificacion", f, tok(n))["evidencia"]


def confirmar_monto(n, proposito, destino, monto, clave):
    return confirmar(n, proposito, {"cuentaBilleteraId": P[n]["cta"], "instrumentoDestinoId": destino, "monto": monto, "moneda": "BOB", "claveIdempotencia": clave})


def saldo(n):
    s = llamar("saldo", "GET", f"/billetera/{P[n]['cta']}/saldo", token=tok(n))
    return D(s["disponible"]["monto"]), D(s["retenido"]["monto"])


# ------------------------------------------------------------------------------------------- las dos personas ---
def modulo_del_ciclo():
    s = importlib.util.spec_from_file_location("ciclo", A.raiz / "scripts/ciclo_central_recorrido.py")
    m = importlib.util.module_from_spec(s)
    s.loader.exec_module(m)
    m.PYLIB, m.SECRETOS = A.tmp / "pylib", A.tmp / "secretos-extracto"

    class Bitacora:
        def linea(self, *_):
            pass

        def veredicto(self, paso, estado, detalle, firma=None):
            print(f"  ciclo central {paso}: {estado}")
            exigir(estado == "PASS", f"ciclo central {paso}")

    m.B = Bitacora()
    return m


def personas_locales():
    guardadas = A.tmp / "personas-extracto.json"
    if guardadas.exists():
        return json.loads(guardadas.read_text())
    m = modulo_del_ciclo()
    m.OPERADORES["admin2"] = ("OPCICLOAD2", "+59100009109", "ADMIN_PLATAFORMA")
    prep = m.preparar()
    espera_de_la_cuenta(m, prep)
    for _, paso in m.PASOS[:5]:  # alta con KYC, grupo, ingreso, inicio y pago de la primera cuota
        paso(prep)
    r = {}
    for i, (_, t, uid) in enumerate(x for x in m.CTX["miembros"] if x[0].startswith("participante")):
        f = llamar("enrolar autenticador", "POST", "/sesion/factores/totp", token=t)
        llamar("confirmar autenticador", "POST", f"/sesion/factores/totp/{f['factorId']}/confirmacion", {"codigo": codigo_del_autenticador(f["semilla"])}, t)
        q = m.CTX["personas"][uid]
        cta = llamar("billetera propia", "GET", "/billetera/cuentas/propia?moneda=BOB", token=t)["cuentaId"]
        r[f"p{i + 1}"] = {"tel": q["tel"], "nombre": q["nombre"], "doc": q["doc"], "sem": f["semilla"], "cta": cta, "clave": prep["clave"], "huella": prep["huella"]}
    r["p2"]["alias"] = "Sint Dos E15"
    m.sql(f"UPDATE grupos.participante SET alias = 'Sint Dos E15' WHERE usuario_id = (SELECT usuario_id FROM nucleo_financiero.cuenta_billetera WHERE id = '{r['p2']['cta']}')")
    global P
    P = r
    r["p1"]["destino"] = cuenta_de_cobro("p1")
    guardadas.touch(mode=0o600)
    guardadas.write_text(json.dumps(r))
    return r


def espera_de_la_cuenta(m, prep):
    """Sin valor cargado no se retira. Se propone y aprueba uno SINTETICO, casi cero, por la API y con dos personas."""
    t = {}
    for quien in ("admin", "admin2"):
        tel, semilla = prep["ops"][quien]
        t[quien] = m.ingresar(tel, prep["clave"], prep["huella"], semilla)[0]
    v = {"valor": "0.00001", "vigenteDesde": time.strftime("%Y-%m-%dT%H:%M:%SZ", time.gmtime(time.time() - 300))}
    v["procedencia"] = {"fuente": "SINTETICO: ensayo local de E15", "referencia": "recorrido_extracto.py", "fecha": time.strftime("%Y-%m-%d")}
    r = llamar("proponer espera", "POST", "/tarifas/parametros/ENFRIAMIENTO_DE_CUENTA_DESTINO/versiones", v, t["admin"], nueva())
    llamar("aprobar espera", "POST", f"/tarifas/parametros/versiones/{r.get('versionId') or r.get('id')}/aprobacion", token=t["admin2"], idem=nueva())


def cuenta_de_cobro(n):
    p, t = P[n], tok(n)
    c = {"tipoCuenta": "AHORRO", "entidadFinanciera": "Banco Sintetico", "numeroCuenta": str(10**9 + secrets.randbelow(10**8)), "titularNombre": p["nombre"], "titularDocumento": p["doc"], "moneda": "BOB"}
    pre = llamar("mirar la cuenta", "POST", "/cuentas-bancarias/confirmacion", c, t)
    if pre["hayQueConfirmar"]:
        c["evidenciaMfa"] = confirmar(n, pre["proposito"], pre["ligadura"])
    i = llamar("guardar la cuenta", "POST", "/cuentas-bancarias", c, t, nueva())["cuentaId"]
    llamar("verificar la cuenta", "POST", f"/cuentas-bancarias/{i}/verificacion-de-prueba", token=t, idem=nueva())
    return i


# ------------------------------------------------------------------------------------------------- los pasos ---
def cargar(monto):
    a, k = saldo("p1")[0], nueva()
    o = llamar("pedir recarga", "POST", "/billetera/recargas", {"cuentaBilleteraId": P["p1"]["cta"], "monto": bob(monto), "medio": "QR"}, tok("p1"), k)["ordenRecargaId"]
    uno, dos = (llamar("pagar recarga", "POST", f"/recargas-de-prueba/{o}/pago", token=tok("p1"), idem=k)["transaccionId"] for _ in range(2))
    b = saldo("p1")[0]
    exigir(uno == dos and b - a == D(monto), f"cargar: {a} -> {b}")
    print(f"1 cargar {monto}, pagada dos veces: {a} -> {b}")


def transferir(monto):
    a, b, k = saldo("p1")[0], saldo("p2")[0], nueva()
    destino = {"tipo": "ALIAS", "valor": P["p2"]["alias"]}
    d = llamar("destino", "POST", "/billetera/transferencias/destino", destino, tok("p1"))["destinoDeConfirmacion"]
    c = {"cuentaOrigenId": P["p1"]["cta"], "destino": destino, "monto": bob(monto), "concepto": "Devolución del almuerzo", "evidenciaMfa": confirmar_monto("p1", "TRANSFERENCIA", d, monto, k)}
    for _ in range(2):
        llamar("transferir", "POST", "/billetera/transferencias", c, tok("p1"), k)
    a2, b2 = saldo("p1")[0], saldo("p2")[0]
    exigir(a - a2 == b2 - b == D(monto), f"transferir: {a} -> {a2}, {b} -> {b2}")
    print(f"2 transferir {monto}, pedida dos veces: {a} -> {a2}; la otra persona {b} -> {b2}")


def retirar(monto, pagarlo):
    a, p, k = saldo("p1"), P["p1"], nueva()
    q = llamar("cotizar retiro", "POST", "/billetera/cotizaciones", {"operacion": "RETIRO", "cuentaBilleteraId": p["cta"], "monto": bob(monto)}, tok("p1"), k)
    c = {"cuentaBilleteraId": p["cta"], "monto": bob(monto), "instrumentoDestinoId": p["destino"], "evidenciaMfa": confirmar_monto("p1", "RETIRO", p["destino"], monto, k)}
    if q.get("cotizacionId"):
        c["cotizacionId"] = q["cotizacionId"]
    o = llamar("retirar", "POST", "/billetera/retiros", c, tok("p1"), k)["ordenRetiroId"]
    m = saldo("p1")
    exigir(sum(m) == sum(a) and m[1] > a[1], f"retirar aparta: {a} -> {m}")
    if pagarlo:
        llamar("desembolso", "POST", f"/pagos-de-prueba/retiros/{o}/desembolso", {"resultado": "PAGADO"}, tok("p1"), nueva())
        exigir(saldo("p1")[1] == a[1], "el retiro pagado sigue apartado")
    print(f"3 retirar {monto} ({'pagado' if pagarlo else 'queda en curso'}): " + " -> ".join(f"{x[0]} + {x[1]}" for x in (a, m, saldo("p1"))))


def bajar(n, formato, cuenta=None):
    hoy = time.strftime("%Y-%m-%d", time.gmtime(time.time() - 4 * 3600))
    return pedir("POST", "/extractos", {"cuentaBilleteraId": cuenta or P[n]["cta"], "desde": hoy[:8] + "01", "hasta": hoy, "formato": formato}, tok(n))


def comprobar(codigo):
    return llamar("comprobar", "POST", "/extractos/comprobacion", {"codigo": codigo})


def extracto():
    s, csv = bajar("p1", "CSV")
    exigir(s == 200, f"planilla: HTTP {s}")
    s, pdf = bajar("p1", "PDF")
    exigir(s == 200 and pdf.startswith(b"%PDF-"), f"PDF: HTTP {s}")
    filas = [f.split(";") for f in csv.decode("utf-8-sig").split("\r\n")]
    dato = {f[0]: f[1] for f in filas if len(f) == 2}
    numero = lambda t: D(t.replace(",", "."))
    tabla = [f for f in filas if len(f) == 6 and f[0] != "Fecha"]
    corrido = numero(tabla[0][5])
    for f in tabla[1:]:
        corrido += (numero(f[4]) if f[4] else 0) - (numero(f[3]) if f[3] else 0)
        exigir(corrido == numero(f[5]), f"el saldo corrido no cierra en {f[0]}")
    en_la_app = sum(saldo("p1"))
    exigir(corrido == numero(dato["Saldo final"]) == en_la_app, f"saldo final {dato['Saldo final']}, renglones {corrido}, app {en_la_app}")
    exigir(dato["Titular"] == P["p1"]["nombre"], "el titular no es el de identidad")
    print(f"4 extracto: {len(tabla) - 1} movimientos cierran renglon por renglon; saldo final {corrido}, igual al de la app; con el nombre de identidad")
    codigo = dato["Código de verificación"]
    r = comprobar(codigo)
    exigir(r["autentico"] and r["huellaDelArchivo"] == hashlib.sha256(csv).hexdigest(), "la huella publica no es la del archivo")
    exigir(set(r) == {"autentico", "emitidoEn", "desde", "hasta", "huellaDelArchivo"}, f"la comprobacion dice de mas: {sorted(r)}")
    exigir(comprobar("00000-00000-00000-00000")["autentico"] is False, "acepto un codigo inventado")
    print("5 comprobacion publica: autentico, con la huella del archivo y sin decir de quien es ni cuanto; uno inventado, no")
    s, cuerpo = bajar("p2", "CSV", P["p1"]["cta"])
    exigir(s == 422 and json.loads(cuerpo)["codigo"] == "AP-CU15-03", f"otra persona: HTTP {s}")
    print("6 otra persona del mismo grupo no puede bajarlo")
    for nombre, contenido in (("extracto.csv", csv), ("extracto.pdf", pdf), ("codigo.txt", codigo.encode())):
        (A.tmp / nombre).write_bytes(contenido)
    if A.raiz:
        q = f"SELECT sum(CASE sentido WHEN 'CREDITO' THEN monto ELSE -monto END) FROM nucleo_financiero.movimiento_billetera WHERE cuenta_billetera_id = '{P['p1']['cta']}'"
        libro = subprocess.run(["docker", "exec", "aportaya-postgres", "psql", "-U", "pasanaku", "-d", "pasanaku", "-Atc", q], capture_output=True, text=True).stdout.strip()
        exigir(D(libro) == corrido, f"libro {libro}")
        print(f"7 el libro, sumado en la base: {libro}")


try:
    P = json.loads(A.personas.read_text()) if A.personas else {}
    P = P or personas_locales()
    cargar("500.00")
    transferir("120.50")
    retirar("100.00", True)
    retirar("30.00", False)
    extracto()
    print("RESULTADO: PASS")
except Corte as e:
    print(f"RESULTADO: FAIL · {e}")
    sys.exit(1)
