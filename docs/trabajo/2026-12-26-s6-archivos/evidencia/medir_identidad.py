"""Condicion 127 (identidad): ingresos, descargas y subidas de foto de perfil a la vez. Uso: medir_identidad.py <imagen> 1024m <opciones de Java>.
Base sobre medir_subidas.py: 40 subidas de 10 MB contra la imagen real de un servicio, con los limites de docker-compose.coolify.yml.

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
SERVICIO = "identidad"
PERMISO = "PARTICIPANTE"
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
n = random.randrange(10**6, 10**7)
PERSONAS = [YO] + [str(uuid.uuid4()) for _ in range(9)]
for i, p in enumerate(PERSONAS):
    sql(f"INSERT INTO identidad.usuario (id,codigo_publico,nombres,apellidos,telefono_e164,estado,nivel_kyc,idioma,zona_horaria,fecha_registro,fecha_nacimiento)"
        f" VALUES ('{p}','M{n}{i}','Persona','Sintetica','+5917{(n + i) % 10**7:07d}','ACTIVO','BASICO','es','America/La_Paz',now(),'1990-01-01');")

subprocess.run(["docker", "rm", "-f", NOMBRE], capture_output=True)
local = {"SEGURIDAD_PIMIENTA": "pimienta-de-ensayo-no-es-la-real", "MFA_LLAVES": "1:llave-de-ensayo-mfa-0000000000000001", "MFA_LLAVE_VIGENTE": "1",
         "INVITACIONES_CLAVE": "invitaciones-de-ensayo-000000000001", "CONTACTO_LLAVES": "1:contacto-de-ensayo-000000000000001", "CONTACTO_LLAVE_VIGENTE": "1",
         "NOTIFICATION_EMAIL_PROVIDER": "local", "IDENTIDAD_STEP_UP_V1_HASTA": "2026-12-15T00:00:00Z", "URL_BACKOFFICE": "http://localhost:4200",
         "URL_KYC": "http://kyc:8080", "JWT_CLAVE_FIRMA": "", "IDENTIDAD_INGRESOS_A_LA_VEZ": "4", "IDENTIDAD_INGRESOS_DE_SERVICIOS": "1",
         "SPRING_DATASOURCE_HIKARI_MAXIMUM_POOL_SIZE": "5", "SPRING_DATASOURCE_HIKARI_MINIMUM_IDLE": "0"}
ambiente = {"ARCHIVOS_BUCKET": "aportaya-archivos", "ARCHIVOS_CLAVE": "clave-de-ensayo-1234", "ARCHIVOS_URL": "http://minio:9000",
            "ARCHIVOS_USUARIO": "usuario-de-ensayo", "BD_CLAVE": "ensayo", "BD_URL": "jdbc:postgresql://postgres:5432/pasanaku",
            "JWKS_URI": "http://172.18.0.1:18099/jwks.json", "KAFKA_URL": "kafka:9092", "METRICAS_OTLP_HABILITADAS": "false",
            "SPRING_PROFILES_ACTIVE": "local", "APORTAYA_ENTORNO_DESCARTABLE": "true", "JDK_JAVA_OPTIONS": JAVA} | local
corre("docker", "run", "-d", "--name", NOMBRE, "--network", "s6net", "-p", "127.0.0.1:18080:8080", "--cpus", "2", "--memory", LIMITE,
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


def usado():
    orden = ("cat /sys/fs/cgroup/memory.current 2>/dev/null || cat /sys/fs/cgroup/memory/memory.usage_in_bytes; "
             "cat /sys/fs/cgroup/memory.stat 2>/dev/null || cat /sys/fs/cgroup/memory/memory.stat")
    lineas = corre("docker", "exec", NOMBRE, "sh", "-c", orden).splitlines()
    filas = dict(x.split() for x in lineas[1:])
    disco = sum(int(filas.get("total_" + k, filas.get(k, 0))) for k in ("inactive_file", "active_file"))
    return (int(lineas[0]) - disco) // MB


def estado():
    d = json.loads(corre("docker", "inspect", NOMBRE))[0]["State"]
    return f"vivo={d['Running']} OOMKilled={d['OOMKilled']}" + (f" no recuperables ahora {usado()} MB" if d["Running"] else "")


def pedir(metodo, ruta, salida, quien=None, **k):
    desde = time.time()
    cab = {"Authorization": "Bearer " + token(quien=quien)} if quien else {}
    try:
        r = requests.request(metodo, BASE + ruta, timeout=60, headers=cab | k.pop("cabeceras", {}), **k)
        salida.append((f"{metodo} {r.status_code}", time.time() - desde, "" if metodo == "GET" else r.text[:70]))
    except requests.RequestException as corte:
        salida.append((f"{metodo} {type(corte).__name__}", time.time() - desde, ""))


def ingreso(salida):
    pedir("POST", "/sesiones", salida, json={"telefonoE164": f"+5916{random.randrange(10**7):07d}", "credencial": "credencial-de-ensayo",
                                           "huellaDispositivo": str(uuid.uuid4()), "plataforma": "ANDROID"})


def bajada(i, salida):
    pedir("GET", "/usuarios/yo/foto-de-perfil", salida, quien=PERSONAS[i % 10])


def subida(i, salida):
    pedir("PUT", "/usuarios/yo/foto-de-perfil", salida, quien=PERSONAS[i % 10], files={"archivo": ("f.jpg", foto, "image/jpeg")})


def tanda(titulo, trabajos):
    salida, pico, fin = [], [0], threading.Event()

    def vigia():
        while not fin.is_set():
            pico[0] = max(pico[0], usado())

    v = threading.Thread(target=vigia); v.start()
    hilos = [threading.Thread(target=t[0], args=(*t[1:], salida)) for t in trabajos]
    random.shuffle(hilos)
    [h.start() for h in hilos]; [h.join() for h in hilos]
    fin.set(); v.join()
    cuenta = {}
    for s in salida:
        cuenta.setdefault(s[0], [0, s[2]])[0] += 1
    print(f"\n== {titulo}\n   " + " · ".join(f"{k}: {c[0]}" for k, c in sorted(cuenta.items())))
    print(f"   pico no recuperable {pico[0]} MB · {estado()}", flush=True)


from PIL import Image
b = io.BytesIO()
Image.frombytes("RGB", (2200, 2200), random.randbytes(2200 * 2200 * 3)).save(b, "JPEG", quality=93)
foto = b.getvalue()
print(f"imagen {IMAGEN} · {LIMITE}, 2 cpu, /tmp en memoria, solo lectura · Java: {JAVA} · foto {len(foto) / MB:.1f} MB")
print("   reposo: " + estado())
tanda("una subida por persona", [(subida, i) for i in range(10)])
tanda("20 ingresos", [(ingreso,)] * 20)
tanda("10 descargas", [(bajada, i) for i in range(10)])
for v in range(5):
    tanda(f"20 ingresos y 10 descargas, vuelta {v + 1}", [(ingreso,)] * 20 + [(bajada, i) for i in range(10)])
for v in range(5):
    tanda(f"40 descargas, 8 subidas y 20 ingresos, vuelta {v + 1}", [(bajada, i) for i in range(40)] + [(subida, i) for i in range(8)] + [(ingreso,)] * 20)
claves = sql("SELECT substring(url_avatar from 6) FROM identidad.usuario WHERE url_avatar IS NOT NULL AND id IN ('" + "','".join(PERSONAS) + "')").split()
open("/tmp/s6-viejo.jpg", "wb").write(foto)
corre("docker", "cp", "/tmp/s6-viejo.jpg", "s6-minio:/tmp/viejo.jpg")
for c in claves:  # como se guardaban antes: sin la marca de limpio, se limpian al entregarlas
    corre("docker", "exec", "s6-minio", "sh", "-c", "export MC_CONFIG_DIR=/tmp/mc; mc alias set l http://127.0.0.1:9000 $MINIO_ROOT_USER $MINIO_ROOT_PASSWORD >/dev/null; "
          f"mc cp --quiet /tmp/viejo.jpg l/aportaya-archivos/{c} >/dev/null")
print(f"\n{len(claves)} fotos reescritas sin la marca")
for v in range(10):
    tanda(f"con fotos de antes: 40 descargas, 8 subidas de otros y 20 ingresos, vuelta {v + 1}", [(bajada, i) for i in range(40)] + [(ingreso,)] * 20)
tanda("al final, reposo tras 10 descargas", [(bajada, i) for i in range(10)])
