#!/usr/bin/env python3
"""CU-162 de punta a punta contra servicios REALES (PostgreSQL, Kafka, Kong, identidad, publicidad, conversaciones y
nucleo-financiero). Todo SINTETICO y descartable; la base tiene que ser app.entorno = 'dev'.

Uso: CICLO_SECRETOS=<carpeta fuera del repo> CICLO_PYLIB=<pylib> python3 recorrido_reclamo.py [--app <guion de flutter>]

La pila se levanta con despliegue/ensayos/ciclo_central_stack.sh recortado a identidad, nucleo-financiero, publicidad,
conversaciones, tarifas y notificaciones, y con PUBLICIDAD_RECLAMOS_HABILITADOS=true SOLO en esa pila local."""
import base64, hashlib, os, pathlib, secrets, subprocess, sys, time, uuid

RAIZ = pathlib.Path(__file__).resolve().parents[5]
sys.path.insert(0, str(RAIZ / "scripts"))
import ciclo_central_recorrido as c  # noqa: E402

c.OPERADORES = {"soporte": ("OPCICLOSOP", "+59100009111", "SOPORTE"),
                "tesoreria": ("OPCICLOTES", "+59100009104", "TESORERIA")}
fallas, total = [], 0


class Bit:
    def linea(self, t=""):
        if "-v" in sys.argv:
            print(t[:500])


c.B = Bit()


def cierto(que, ok, dato=""):
    global total
    total += 1
    print(f"{'OK    ' if ok else 'FALLA '}{que} {dato}")
    if not ok:
        fallas.append(que)
    return ok


def ver(que, r, estado, codigo=None):
    cod = r.get("codigo") if isinstance(r.cuerpo, dict) else None
    ok = r.estado == estado and (codigo is None or cod == codigo)
    cierto(que, ok, f"-> {r.estado} {cod or ''}" + ("" if ok else f" {str(c.enmascarar(r.cuerpo))[:400]}"))
    return r


prep = c.preparar()
from argon2 import PasswordHasher  # noqa: E402
from cryptography.hazmat.primitives.ciphers.aead import AESGCM  # noqa: E402

import clave_dev  # noqa: E402

clave_dev.CUENTAS = ["SINT-SOC-ADM"]
c.sql(clave_dev.sentencias(clave_dev.hashear(prep["clave"], c.PIMIENTA_LOCAL), prep["huella"]))


def env(k):
    return subprocess.run(["docker", "exec", "aportaya-identidad", "printenv", k], capture_output=True, text=True).stdout.strip()


VERSION = env("MFA_LLAVE_VIGENTE")
LLAVE = dict(x.split(":", 1) for x in env("MFA_LLAVES").split(","))[VERSION]


def factor(codigo, archivo):
    semilla = c.leer_o_crear(archivo, lambda: base64.b32encode(secrets.token_bytes(20)).decode().rstrip("="))
    iv = secrets.token_bytes(12)
    cifrado = "enc:v1:" + base64.urlsafe_b64encode(
        iv + AESGCM(hashlib.sha256(LLAVE.encode()).digest()).encrypt(iv, semilla.encode(), None)).decode().rstrip("=")
    c.sql(f"""UPDATE identidad.factor_mfa SET activo=FALSE, es_principal=FALSE
 WHERE usuario_id=(SELECT id FROM identidad.usuario WHERE codigo_publico='{codigo}') AND activo;
INSERT INTO identidad.factor_mfa (usuario_id,tipo,secreto_cifrado,version_llave,activo,es_principal,confirmado_en)
SELECT u.id,'TOTP','{cifrado}',{VERSION},TRUE,TRUE,now() FROM identidad.usuario u WHERE u.codigo_publico='{codigo}';""")
    return semilla


def codigo_totp(semilla):
    """Un TOTP no se acepta dos veces: espera el paso siguiente si ya se uso."""
    marca = c.SECRETOS / ("paso-" + hashlib.sha256(semilla.encode()).hexdigest()[:12])
    ultimo = int(marca.read_text()) if marca.exists() else 0
    while int(time.time() // 30) <= ultimo:
        time.sleep(0.5)
    paso = int(time.time() // 30)
    marca.write_text(str(paso))
    return c.totp(semilla, paso)


def evidencia(token, semilla, cuerpo):
    d = c.http("POST", "/sesiones/desafios", token, cuerpo, idem=True)
    if d.estado != 201:
        raise RuntimeError(f"desafio: {d.estado} {d.cuerpo}")
    e = c.http("POST", f"/sesiones/desafios/{d['desafioId']}/verificacion", token,
               {"factor": {"tipo": "TOTP", "valor": codigo_totp(semilla)}}, idem=True)
    if e.estado != 200:
        raise RuntimeError(f"verificacion: {e.estado} {e.cuerpo}")
    return e["evidencia"]


c.sql("""INSERT INTO identidad.asignacion_rol (usuario_id,rol_id,ambito,ambito_id,otorgada_por,otorgada_en)
SELECT u.id,x.id,'GLOBAL',NULL,o.id,now() FROM identidad.usuario u, identidad.rol x, identidad.usuario o
 WHERE u.codigo_publico='SINT-SOC-ADM' AND x.codigo='ANUNCIANTE' AND o.codigo_publico='SVCAPROVISIO'
   AND NOT EXISTS (SELECT 1 FROM identidad.asignacion_rol a WHERE a.usuario_id=u.id AND a.rol_id=x.id AND a.revocada_en IS NULL)""")
sem_negocio = factor("SINT-SOC-ADM", "negocio-totp")
sem_persona = factor("USR000002", "persona-totp")
PERSONA, persona_id = c.ingresar("+59171000002", prep["clave"], prep["huella"], etiqueta="persona")
NEGOCIO, _ = c.ingresar("+59170009200", prep["clave"], prep["huella"], semilla=sem_negocio, etiqueta="negocio")
tel, sem = prep["ops"]["soporte"]
SOPORTE, _ = c.ingresar(tel, prep["clave"], prep["huella"], semilla=sem, etiqueta="soporte")
tel, sem_tes = prep["ops"]["tesoreria"]
TESORERIA, _ = c.ingresar(tel, prep["clave"], prep["huella"], semilla=sem_tes, etiqueta="tesoreria")

SOCIO = "5a5d0000-0000-4000-8000-0000000000a1"
OFERTA = "5a5d0000-0000-4000-8000-000000000081"
CUENTA = c.uno("SELECT id FROM nucleo_financiero.cuenta_billetera cb WHERE usuario_id=(SELECT id FROM identidad.usuario WHERE codigo_publico='USR000002')")


def saldo():
    r = c.http("GET", f"/billetera/{CUENTA}/saldo", PERSONA)
    if r.estado != 200:
        raise RuntimeError(f"saldo: {r.estado} {r.cuerpo}")
    return (r["disponible"]["monto"], r["retenido"]["monto"])


def mia(compra):
    r = c.http("GET", "/publicidad/compras/mias?limite=50", PERSONA)
    return next(x for x in r["items"] if x["compraId"] == compra)


def comprar():
    clave = str(uuid.uuid4())
    destino = c.http("POST", "/billetera/compras/destino", PERSONA, {"publicacionId": OFERTA, "socioComercialId": SOCIO},
                     idem=True)["destinoDeConfirmacion"]
    ev = evidencia(PERSONA, sem_persona, {"proposito": "COMPRA", "ligadura": {
        "cuentaBilleteraId": CUENTA, "instrumentoDestinoId": destino, "monto": "45.00", "moneda": "BOB",
        "claveIdempotencia": clave}})
    r = ver("comprar", c.http("POST", "/publicidad/compras", PERSONA, {
        "publicacionId": OFERTA, "cuentaBilleteraId": CUENTA, "montoEsperado": {"monto": "45.00", "moneda": "BOB"},
        "evidenciaMfa": ev}, idem=clave), 201)
    return r["compraId"]


def reclamar(compra):
    return ver("el negocio reclama", c.http("POST", f"/socios/{SOCIO}/ventas/{compra}/reclamo-de-entrega", NEGOCIO,
                                           {"motivo": "Entregado en mostrador sin codigo (sintetico)."}, idem=True), 200)


def responder(compra, texto, token=None, clave=True):
    return c.http("POST", f"/publicidad/compras/{compra}/reclamo/respuesta", token or PERSONA, {"motivo": texto}, idem=clave)


def ticket_de(compra):
    t = c.esperar(f"SELECT ticket_atencion_id FROM conversaciones.reclamo_entrega WHERE compra_id='{compra}'", tope_s=90)
    if not t:
        raise RuntimeError("el reclamo no llego a conversaciones")
    return t


def resolver(compra, a_favor_de):
    t = ticket_de(compra)
    base = f"/conversaciones/soporte/atencion/tickets/{t}"
    bandeja = c.http("GET", "/conversaciones/soporte/atencion/tickets?limite=50", SOPORTE)
    cierto("soporte lo ve en su bandeja", bandeja.estado == 200 and any(x["ticketId"] == t for x in bandeja["elementos"]))
    ver("soporte lo toma", c.http("POST", f"{base}/toma", SOPORTE, idem=True), 200)
    ver("soporte propone " + a_favor_de, c.http("POST", f"{base}/reclamo-de-entrega/resolucion", SOPORTE,
                                               {"resolucion": a_favor_de, "motivo": "Revisado lo que contaron las dos partes."}, idem=True), 200)
    ver("quien propuso no confirma", c.http("POST", f"{base}/reclamo-de-entrega/confirmacion", SOPORTE,
                                            {"decision": "CONFIRMAR", "resolucion": a_favor_de}, idem=True), 403)
    ver("tesoreria sin segundo factor no confirma", c.http("POST", f"{base}/reclamo-de-entrega/confirmacion", TESORERIA,
                                                           {"decision": "CONFIRMAR", "resolucion": a_favor_de}, idem=True), 422, "AP-CU162-10")
    reclamo = c.uno(f"SELECT id FROM conversaciones.reclamo_entrega WHERE compra_id='{compra}'")
    ev = evidencia(TESORERIA, sem_tes, {"proposito": "ADMIN", "audiencia": "aportaya-conversaciones",
                                        "acto": "CONFIRMAR_RECLAMO_DE_ENTREGA", "recurso": reclamo,
                                        "monto": "45.00", "moneda": "BOB"})
    ver("tesoreria confirma", c.http("POST", f"{base}/reclamo-de-entrega/confirmacion", TESORERIA,
                                     {"decision": "CONFIRMAR", "resolucion": a_favor_de, "evidenciaMfa": ev}, idem=True), 200)
    return t


def libro(compra):
    """Las lineas del asiento del pago al negocio: cuenta, debe y haber."""
    return c.sql(f"""SELECT cc.codigo, m.debe, m.haber, m.moneda FROM publicidad.compra_a_aliado p
  JOIN nucleo_financiero.asiento_contable a ON a.origen_id = p.transaccion_pago_id AND a.origen_tipo = 'BILLETERA'
  JOIN nucleo_financiero.movimiento_contable m ON m.asiento_id = a.id
  JOIN nucleo_financiero.cuenta_contable cc ON cc.id = m.cuenta_id
 WHERE p.id='{compra}' ORDER BY m.debe DESC""")


app = sys.argv[sys.argv.index("--app") + 1] if "--app" in sys.argv else None

print("--- 1. a favor de quien compro")
antes = saldo()
print("saldo antes (disponible, retenido):", antes)
uno_ = comprar()
cierto("la compra no tiene reclamo", mia(uno_).get("reclamo") is None)
ver("responder sin reclamo", responder(uno_, "No la recibi."), 404)
reclamar(uno_)
m = mia(uno_)
cierto("mis compras muestra el reclamo ABIERTO con plazo", m["reclamo"]["estado"] == "ABIERTO" and m["reclamo"]["venceEn"], m["reclamo"]["venceEn"])
cierto("el codigo se sigue ofreciendo", m["puedeRetirar"] is True)
ver("no puede cancelar", c.http("POST", f"/publicidad/compras/{uno_}/cancelacion", PERSONA, idem=True), 422, "AP-CU139-06")
ver("el negocio (sin rol de participante) no responde", responder(uno_, "No soy yo.", token=NEGOCIO), 403)
OTRA, _ = c.ingresar("+59171000003", prep["clave"], prep["huella"], etiqueta="otra persona")
ver("otra participante no responde", responder(uno_, "No soy yo.", token=OTRA), 404)
ticket_de(uno_)
if app:
    pathlib.Path(c.SECRETOS / "token").write_text(PERSONA)
    p = subprocess.run(["bash", app, uno_], capture_output=True, text=True)
    print("\n".join(l for l in p.stdout.splitlines() if "· app" in l))
    cierto("la app lee el reclamo y responde con sus proveedores", p.returncode == 0, "" if p.returncode == 0 else p.stdout[-1500:])
else:
    ver("contesta desde su compra", responder(uno_, "Fui y estaba cerrado."), 200)
texto = c.uno(f"SELECT reclamo_respuesta FROM publicidad.compra_a_aliado WHERE id='{uno_}'")
ver("repetir lo mismo no publica otra vez", responder(uno_, texto), 200)
ver("otra version no entra", responder(uno_, "Otra cosa."), 409, "AP-CU162-11")
cierto("queda EN_REVISION", mia(uno_)["reclamo"]["estado"] == "EN_REVISION")
estado = c.esperar(f"SELECT estado FROM conversaciones.reclamo_entrega WHERE compra_id='{uno_}'", lambda v: v == "EN_REVISION", 90)
cierto("la respuesta llega a soporte", estado == "EN_REVISION", estado)
mensajes = c.uno(f"""SELECT count(*) FROM conversaciones.mensaje_ticket WHERE ticket_atencion_id='{ticket_de(uno_)}'""")
cierto("y queda un solo mensaje suyo en el hilo", mensajes == "1", mensajes)
cierto("la plata sigue apartada", mia(uno_)["estado"] == "RETENIDA", str(saldo()))
resolver(uno_, "CLIENTE")
final = c.esperar(f"SELECT estado FROM publicidad.compra_a_aliado WHERE id='{uno_}'", lambda v: v == "LIBERADA", 120)
cierto("la compra queda LIBERADA", final == "LIBERADA", final)
m = mia(uno_)
cierto("mis compras dice A_FAVOR_DEL_CLIENTE", m["reclamo"]["resultado"] == "A_FAVOR_DEL_CLIENTE" and m["reclamo"]["estado"] == "RESUELTO")
cierto("el saldo volvio entero", saldo() == antes, str(saldo()))
ver("ya no se responde", responder(uno_, texto + " y mas"), 409, "AP-CU162-11")

print("--- 2. a favor del negocio, con conversaciones caido al responder")
antes = saldo()
dos = comprar()
reclamar(dos)
ticket_de(dos)
subprocess.run(["docker", "stop", "aportaya-conversaciones"], capture_output=True)
ver("contesta con soporte caido", responder(dos, "No me la entregaron."), 200)
subprocess.run(["docker", "start", "aportaya-conversaciones"], capture_output=True)
estado = c.esperar(f"SELECT estado FROM conversaciones.reclamo_entrega WHERE compra_id='{dos}'", lambda v: v == "EN_REVISION", 180)
cierto("al volver soporte, la respuesta llega sola (outbox)", estado == "EN_REVISION", estado)
for _ in range(90):
    if c.http("GET", "/conversaciones/soporte/atencion/tickets?limite=1", SOPORTE).estado == 200:
        break
    time.sleep(2)
resolver(dos, "NEGOCIO")
final = c.esperar(f"SELECT estado FROM publicidad.compra_a_aliado WHERE id='{dos}'", lambda v: v == "PAGADA", 120)
cierto("la compra queda PAGADA", final == "PAGADA", final)
despues = saldo()
from decimal import Decimal  # noqa: E402
cierto("salieron 45.00 del saldo y nada quedo retenido",
       Decimal(antes[0]) - Decimal(despues[0]) == Decimal("45.00") and despues[1] == antes[1], f"{antes} -> {despues}")
# El asiento lo escribe nucleo despues del movimiento: se espera por condicion, no por tiempo.
for _ in range(120):
    filas = libro(dos)
    if filas:
        break
    time.sleep(1)
for f in filas:
    print(f"      {f[0]:<20} debe {f[1]:>8}  haber {f[2]:>8}  {f[3]}")
cierto("el mayor del pago cuadra", bool(filas) and sum(Decimal(f[1]) for f in filas) == sum(Decimal(f[2]) for f in filas),
       f"debe {sum(Decimal(f[1]) for f in filas)} = haber {sum(Decimal(f[2]) for f in filas)}")
cierto("mis compras dice A_FAVOR_DEL_NEGOCIO", mia(dos)["reclamo"]["resultado"] == "A_FAVOR_DEL_NEGOCIO")
cierto("un solo evento de respuesta por reclamo",
       c.uno("SELECT coalesce(max(n),0) FROM (SELECT count(*) n FROM publicidad.evento_dominio WHERE tipo='publicidad.reclamo_de_entrega_respondido' GROUP BY agregado_id) x") == "1")

print(f"{total - len(fallas)}/{total}", "TODO OK" if not fallas else f"FALLAS: {fallas}")
sys.exit(1 if fallas else 0)
