"""Condicion 127: 40 subidas de 10 MB contra la imagen real de un servicio, con los limites de docker-compose.coolify.yml.

Uso: medir_subidas.py <imagen> <memoria> <opciones de Java> [sin-catalogo] [servicio=kyc|conversaciones] [descargas]. Sin servicio, publicidad. Espera la red `s6net` con `postgres` (esquema aplicado), `kafka` y
`minio` de ensayo. Todos los datos son sinteticos. No es una prueba del CI: es como se hizo la medicion.
"""
import io, json, random, subprocess, sys, threading, time, uuid, zipfile
from http.server import BaseHTTPRequestHandler, HTTPServer

import jwt, requests
from cryptography.hazmat.primitives.asymmetric import rsa

IMAGEN, LIMITE, JAVA = sys.argv[1], sys.argv[2], sys.argv[3]
MB = 1024 * 1024
YO = str(uuid.uuid4())
SERVICIO = next((x[9:] for x in sys.argv[4:] if x.startswith("servicio=")), "publicidad")
PERMISO = "PUBLICIDAD_ANUNCIANTES" if SERVICIO == "publicidad" else "PARTICIPANTE"
CON_CATALOGO = SERVICIO == "publicidad" and "sin-catalogo" not in sys.argv
NOMBRE = "s6-medida"
BASE = "http://127.0.0.1:18080"
clave = rsa.generate_private_key(public_exponent=65537, key_size=2048)
jwk = json.loads(jwt.algorithms.RSAAlgorithm.to_jwk(clave.public_key())) | {"kid": "ensayo", "alg": "RS256", "use": "sig"}


class Claves(BaseHTTPRequestHandler):
    def do_GET(self):
        cuerpo = json.dumps({"keys": [jwk]}).encode()
        self.send_response(200); self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(cuerpo))); self.end_headers(); self.wfile.write(cuerpo)

    def log_message(self, *_):
        pass


def corre(*a, entrada=None):
    r = subprocess.run(a, input=entrada, text=True, capture_output=True)
    if r.returncode:
        sys.exit(r.stderr[-1500:])
    return r.stdout.strip()


def sql(texto):
    return corre("docker", "exec", "-i", "s6-jooq", "psql", "-qAt", "-v", "ON_ERROR_STOP=1", "-U", "pasanaku", "pasanaku", entrada=texto)


def token(permiso=PERMISO, quien=None):
    ahora = int(time.time())
    return jwt.encode({"iss": "aportaya-identidad", "aud": "aportaya-" + SERVICIO, "sub": quien or YO, "rol": "BACKOFFICE" if SERVICIO == "publicidad" else "PARTICIPANTE",
                       "permisos": [permiso], "dispositivo": "ensayo", "iat": ahora, "exp": ahora + 900}, clave, "RS256", {"kid": "ensayo"})


def multiparte(campos, archivos):
    r = requests.Request("POST", BASE, data=campos, files=archivos).prepare()
    return r.body, r.headers["Content-Type"]


HECHAS = []


def subir(ruta, cuerpo, tipo, salida, declarado=True, permiso=PERMISO, quien=None):
    desde = time.time()
    datos = cuerpo if declarado else (cuerpo[i:i + 65536] for i in range(0, len(cuerpo), 65536))
    try:
        r = requests.post(BASE + ruta, data=datos, timeout=60, headers={
            "Authorization": "Bearer " + token(permiso, quien), "Content-Type": tipo, "Idempotency-Key": str(uuid.uuid4())})
        salida.append((r.status_code, time.time() - desde, r.text[:75]))
        if r.status_code == 201:
            HECHAS.append((ruta, r.json()))
    except requests.RequestException as corte:
        salida.append((type(corte).__name__, time.time() - desde, ""))


def comun(fin, salida):
    while not fin.is_set():
        for ruta in ("/actuator/health/liveness", COMUN):
            desde = time.time()
            try:
                e = requests.get(BASE + ruta, timeout=10, headers={"Authorization": "Bearer " + token()}).status_code
            except requests.RequestException as corte:
                e = type(corte).__name__
            salida.append((e, time.time() - desde))
        time.sleep(0.1)


def estado():
    d = json.loads(corre("docker", "inspect", NOMBRE))[0]["State"]
    memoria = "-"
    if d["Running"]:
        pico, ahora = (int(corre("docker", "exec", NOMBRE, "sh", "-c",
                           f"cat /sys/fs/cgroup/memory.{nuevo} 2>/dev/null || cat /sys/fs/cgroup/memory/memory.{viejo}")) // MB
                       for nuevo, viejo in (("peak", "max_usage_in_bytes"), ("current", "usage_in_bytes")))
        # La cache de disco cuenta en el contenedor pero el sistema la recupera sola: se informa aparte.
        cache = corre("docker", "exec", NOMBRE, "sh", "-c", "cat /sys/fs/cgroup/memory.stat 2>/dev/null || cat /sys/fs/cgroup/memory/memory.stat")
        filas = dict(x.split() for x in cache.splitlines())
        disco = (int(filas.get("inactive_file", 0)) + int(filas.get("active_file", 0))) // MB
        memoria = f"pico {pico} MB, ahora {ahora} MB ({disco} de cache de disco, recuperable), de {LIMITE}"
    return f"vivo={d['Running']} OOMKilled={d['OOMKilled']} salida={d['ExitCode']} · contenedor: {memoria}"


def tanda(titulo, pedidos):
    salida, comunes, fin = [], [], threading.Event()
    vigia = threading.Thread(target=comun, args=(fin, comunes)); vigia.start()
    hilos = [threading.Thread(target=subir, args=(*p[0], salida), kwargs=p[1]) for p in pedidos]
    desde = time.time()
    [h.start() for h in hilos]; [h.join() for h in hilos]
    total = time.time() - desde
    fin.set(); vigia.join()
    print(f"\n== {titulo} · {len(pedidos)} pedidos en {total:.1f} s")
    for e in sorted({str(s[0]) for s in salida}):
        t = [s[1] for s in salida if str(s[0]) == e]
        print(f"   {e}: {len(t)}  (el mas lento {max(t):.1f} s)  {next(s[2] for s in salida if str(s[0]) == e)[:110]}")
    print(f"   pedidos comunes mientras tanto: {len(comunes)}, estados {sorted({str(c[0]) for c in comunes})}, el mas lento {max(c[1] for c in comunes):.2f} s")
    print("   " + estado(), flush=True)


servidor = HTTPServer(("172.18.0.1", 18099), Claves)
threading.Thread(target=servidor.serve_forever, daemon=True).start()
SOCIOS = [str(uuid.uuid4()) for _ in range(40)]
n = random.randrange(10**6, 10**7)
sql(f"INSERT INTO identidad.usuario (id,codigo_publico,nombres,apellidos,telefono_e164,estado,nivel_kyc,idioma,zona_horaria,fecha_registro,fecha_nacimiento)"
    f" VALUES ('{YO}','E{n}','Persona','Sintetica','+591{n}','ACTIVO','BASICO','es','America/La_Paz',now(),'1990-01-01');"
    "INSERT INTO publicidad.categoria_comercial (codigo,nombre,orden,icono_clave,activa) VALUES ('HOGAR','Hogar',30,'hogar',TRUE) ON CONFLICT (codigo) DO NOTHING;")
for s in SOCIOS:
    sql(f"INSERT INTO publicidad.socio_comercial (id,razon_social,numero_documento,email_contacto,estado) VALUES ('{s}','Negocio sintetico','{s[:28]}','ensayo@example.com','POSTULADO');"
        f"INSERT INTO publicidad.expediente_kyb_socio (socio_comercial_id,estado,abierto_por,clave_idempotencia,actualizado_en) VALUES ('{s}','BORRADOR','{YO}','{s}',now());")

COMUN = {"publicidad": f"/socios/expedientes/{SOCIOS[0]}", "kyc": f"/usuarios/{YO}/verificacion", "conversaciones": f"/conversaciones/{SOCIOS[0]}/mensajes"}[SERVICIO]
if SERVICIO == "kyc":
    sql(f"INSERT INTO kyc.documento_identidad (usuario_id,tipo,numero_cifrado,version_llave,hash_numero,pais_emision,estado) VALUES ('{YO}','CI','sintetico',1,'{uuid.uuid4().hex * 2}','BO','PENDIENTE');"
        f"INSERT INTO kyc.verificacion_kyc (usuario_id,nivel_solicitado,estado,iniciada_en) VALUES ('{YO}','BASICO','PENDIENTE',now());")
if SERVICIO == "conversaciones":
    for s in SOCIOS:
        sql(f"INSERT INTO conversaciones.conversacion (id,cliente_id,socio_comercial_id,nombre_socio,estado,ultima_secuencia,ultima_version) VALUES ('{s}','{YO}','{s}','Negocio sintetico','ACTIVA',0,0);"
            f"INSERT INTO conversaciones.participante_conversacion (conversacion_id,usuario_id,lado,ultima_secuencia_entregada,ultima_secuencia_leida,actualizado_en) VALUES ('{s}','{YO}','CLIENTE',0,0,now());")

subprocess.run(["docker", "rm", "-f", NOMBRE], capture_output=True)
ambiente = {"ARCHIVOS_BUCKET": "aportaya-archivos", "ARCHIVOS_CLAVE": "clave-de-ensayo-1234", "ARCHIVOS_URL": "http://minio:9000",
            "ARCHIVOS_USUARIO": "usuario-de-ensayo", "BD_CLAVE": "ensayo", "BD_URL": "jdbc:postgresql://postgres:5432/pasanaku",
            "JWKS_URI": "http://172.18.0.1:18099/jwks.json", "KAFKA_URL": "kafka:9092", "PUBLICIDAD_ENTREGA_PEPPER": "",
            f"{SERVICIO.upper()}_SERVICIO_TELEFONO": "+59170000001", f"{SERVICIO.upper()}_SERVICIO_CLAVE": "clave-de-ensayo",
            f"{SERVICIO.upper()}_SERVICIO_TOTP_SEMILLA": "JBSWY3DPEHPK3PXP", "METRICAS_OTLP_HABILITADAS": "false",
            "SEGURIDAD_PIMIENTA": "pimienta-de-ensayo", "SPRING_PROFILES_ACTIVE": "staging"}
if JAVA:
    ambiente["JDK_JAVA_OPTIONS"] = JAVA
ambiente |= dict(x.split("=", 1) for x in sys.argv[4:] if "=" in x and not x.startswith(("servicio=", "vueltas=")))
corre("docker", "run", "-d", "--name", NOMBRE, "--network", "s6net", "-p", "127.0.0.1:18080:8080", "--cpus", "1", "--memory", LIMITE,
      "--read-only", "--tmpfs", "/tmp", *[x for k, v in ambiente.items() for x in ("-e", f"{k}={v}")], IMAGEN)
for _ in range(120):
    try:
        if requests.get(BASE + "/actuator/health/liveness", timeout=2).status_code == 200:
            break
    except requests.RequestException:
        pass
    time.sleep(1)
else:
    sys.exit(corre("docker", "logs", "--tail", "40", NOMBRE))
print(f"imagen {IMAGEN} · {LIMITE}, 1 cpu, /tmp en memoria, solo lectura · Java: {JAVA}")
print("   recien arrancado: " + estado())

pdf = b"%PDF-1.4\n" + random.randbytes(10 * MB - 9 - 6) + b"%%EOF\n"
doc, tipo = multiparte({"tipo": "NIT"}, {"archivo": ("nit.pdf", pdf, "application/pdf")})
documentos = [((f"/socios/expedientes/{s}/documentos", doc, tipo), {}) for s in SOCIOS]
if SERVICIO != "publicidad":
    from PIL import Image
    foto = io.BytesIO()
    Image.frombytes("RGB", (LADO := 3180 if "descargas" in sys.argv else 2400, LADO), random.randbytes(LADO * LADO * 3)).save(foto, "JPEG", quality=93)
    foto = foto.getvalue()
    print(f"   foto sintetica de {len(foto) / MB:.1f} MB")
    doc, tipo = multiparte({"cara": "ANVERSO"} if SERVICIO == "kyc" else {}, {"archivo": ("f.jpg", foto, "image/jpeg")})
    ruta = "/usuarios/" + YO + "/documentos" if SERVICIO == "kyc" else "/conversaciones/{}/adjuntos"
    documentos = [((ruta.format(s), doc, tipo), {}) for s in SOCIOS]
tanda("una sola, para saber que entra", documentos[:1])
tanda(f"40 archivos de {len(doc) / MB:.1f} MB a la vez", documentos)
tanda("los mismos 40, otra vez", documentos)
tanda("40 sin declarar el peso", [(a, {"declarado": False}) for a, _ in documentos])
tanda("40 de quien no tiene permiso", [(a, {"permiso": "OTRO", "quien": str(uuid.uuid4())}) for a, _ in documentos])


def catalogo(entradas):
    datos = io.BytesIO()
    with zipfile.ZipFile(datos, "w", zipfile.ZIP_DEFLATED) as z:
        for nombre, contenido in entradas:
            z.writestr(nombre, contenido)
    csv = "titulo,texto,precio,stock,entregaEstimadaDias,categoria,imagen,vigenteHasta\nTaza de prueba,,45.00,,3,HOGAR,a.png,\n"
    return multiparte({}, {"planilla": ("c.csv", csv, "text/csv"), "imagenes": ("i.zip", datos.getvalue(), "application/zip")})


if CON_CATALOGO:
    import base64
    # PNG de ensayo con sus medidas y relleno que no comprime: 9 de 4,9 MB
    import struct, zlib
    def trozo(t, d): return struct.pack(">I", len(d)) + t + d + struct.pack(">I", zlib.crc32(t + d))
    def png(): return b"\x89PNG\r\n\x1a\n" + trozo(b"IHDR", struct.pack(">IIBBBBB", 800, 800, 8, 2, 0, 0, 0)) + trozo(b"IDAT", random.randbytes(int(4.9 * MB))) + trozo(b"IEND", b"")
    pesado, t1 = catalogo([(f"{x}.png", png()) for x in "abcdefghi"])
    chico, t2 = catalogo([(f"{x}.jpg", bytes(int(4.9 * MB))) for x in range(12)])
    print(f"\ncatalogos: uno de {len(pesado) // MB} MB que casi no crece y uno de {len(chico) // 1024} KB que crece a 58 MB")
    tanda("un catalogo de 44 MB solo", [((f"/socios/{SOCIOS[0]}/importaciones", pesado, t1), {})])
    tanda("6 pesados y 6 chicos a la vez", [((f"/socios/{s}/importaciones", c, t), {}) for s in SOCIOS[:6] for c, t in ((pesado, t1), (chico, t2))])
    tanda("40 documentos y 4 catalogos a la vez", documentos + [((f"/socios/{s}/importaciones", pesado, t1), {}) for s in SOCIOS[:4]])
mezcla = documentos + ([] if not CON_CATALOGO else [
    ((f"/socios/{s}/importaciones", c, t), {}) for s in SOCIOS[:4] for c, t in ((pesado, t1), (chico, t2))])
for vuelta in range(12):
    random.shuffle(mezcla)
    tanda(f"insistiendo, vuelta {vuelta + 1} de 12", mezcla)
tanda("al final, una sola", documentos[:1])


def bajar(ruta, salida):
    desde = time.time()
    try:
        with requests.get(BASE + ruta, stream=True, timeout=60, headers={"Authorization": "Bearer " + token()}) as r:
            largo = sum(len(x) for x in r.iter_content(65536))
            entero = r.status_code != 200 or largo == int(r.headers["Content-Length"])
            salida.append((r.status_code if entero else "CORTADA", time.time() - desde, f"{largo / MB:.1f} MB"))
    except requests.RequestException as corte:
        salida.append((type(corte).__name__, time.time() - desde, ""))


def mezclada(titulo, bajadas, subidas):
    salida, comunes, fin = [], [], threading.Event()
    vigia = threading.Thread(target=comun, args=(fin, comunes)); vigia.start()
    hilos = [threading.Thread(target=bajar, args=(b, salida)) for b in bajadas]
    otras = []
    hilos += [threading.Thread(target=subir, args=(*p[0], otras), kwargs=p[1]) for p in subidas]
    random.shuffle(hilos)
    desde = time.time()
    [h.start() for h in hilos]; [h.join() for h in hilos]
    total = time.time() - desde
    fin.set(); vigia.join()
    print(f"\n== {titulo} · {len(bajadas)} descargas y {len(subidas)} subidas en {total:.1f} s")
    for nombre, lista in (("descargas", salida), ("subidas", otras)):
        for e in sorted({str(x[0]) for x in lista}):
            t = [x[1] for x in lista if str(x[0]) == e]
            print(f"   {nombre} {e}: {len(t)}  (la mas lenta {max(t):.1f} s)  {next(x[2] for x in lista if str(x[0]) == e)[:60]}")
    print(f"   pedidos comunes mientras tanto: {len(comunes)}, estados {sorted({str(c[0]) for c in comunes})}, el mas lento {max(c[1] for c in comunes):.2f} s")
    print("   " + estado(), flush=True)


if "descargas" in sys.argv:
    for _ in range(40):  # hasta tener con que probar
        if len(HECHAS) >= 24:
            break
        tanda("subidas para despues bajar", documentos[:8])
    if SERVICIO == "conversaciones":
        rutas = [f"{ruta}/{r['adjuntoId']}/contenido" for ruta, r in HECHAS]
    else:
        rutas = [f"{ruta}/{r['documentoId']}/contenido" for ruta, r in HECHAS if ruta.endswith("/documentos")]
    print(f"\n{len(rutas)} archivos para bajar")
    for vuelta in range(4):
        mezclada(f"mezcla {vuelta + 1}: lo guardado limpio", (rutas * 4)[:40], documentos[:20])
    if SERVICIO == "conversaciones":
        claves = sql("SELECT clave_objeto FROM conversaciones.adjunto_chat ORDER BY creado_en DESC LIMIT 24").split()
        open("/tmp/s6-viejo.jpg", "wb").write(foto)
        corre("docker", "cp", "/tmp/s6-viejo.jpg", "s6-minio:/tmp/viejo.jpg")
        for c in claves:  # como los guardaba el servicio antes: sin la marca de limpio
            corre("docker", "exec", "s6-minio", "sh", "-c",
                  "export MC_CONFIG_DIR=/tmp/mc; mc alias set l http://127.0.0.1:9000 $MINIO_ROOT_USER $MINIO_ROOT_PASSWORD >/dev/null; "
                  f"mc cp --quiet /tmp/viejo.jpg l/aportaya-archivos/{c.split('://')[1]} >/dev/null")
        print(f"\n{len(claves)} objetos reescritos sin la marca")
        for vuelta in range(next((int(x[8:]) for x in sys.argv if x.startswith("vueltas=")), 8)):
            mezclada(f"mezcla {vuelta + 1}: con lo de antes, que se limpia al entregar", (rutas * 4)[:40], documentos[:20])
