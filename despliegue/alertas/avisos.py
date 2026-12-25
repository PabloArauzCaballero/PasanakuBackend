"""El modo continuo del evaluador de alarmas (E6): evalua cada tantos segundos y avisa por la campana del backoffice.

Canal: POST /notificaciones/avisos-internos, el que ya usan los operadores. Entra como cuenta de servicio SERVICIO_ALARMAS
(telefono + clave + TOTP en identidad, igual que los servicios), cuyo unico permiso es ALARMA_EMITIR.

Garantias:
  * un aviso por alarma y por rol: la clave de idempotencia sale de la regla y de cuando empezo; reintentar no duplica;
  * lo que no se pudo entregar se reintenta en la vuelta siguiente, y mientras tanto el contenedor NO figura sano;
  * una regla que no se pudo evaluar no se da por resuelta;
  * ni el aviso ni el log llevan importes, nombres ni identificadores de personas.

Limite declarado: si `identidad` o `notificaciones` estan caidos, la alarma no llega a la campana hasta que vuelvan. Lo unico
que lo dice mientras tanto es el estado no sano de este contenedor y su log.
"""
import base64
import datetime
import hashlib
import hmac
import json
import os
import struct
import sys
import time
import urllib.error
import urllib.request
import uuid

import yaml

import evaluar_alarmas as ev

ESPACIO = uuid.UUID("6f1f3a52-0e6b-5d0c-9b8e-a1a7e0000006")
VARIABLES = ("ALARMAS_SERVICIO_TELEFONO", "ALARMAS_SERVICIO_CLAVE", "ALARMAS_SERVICIO_TOTP_SEMILLA", "PGPASSWORD")
# Tras un ingreso rechazado se espera: insistir cada vuelta con una clave mala bloquearia la cuenta en identidad.
ESPERA_TRAS_RECHAZO = 300


class NoEntregado(Exception):
    pass


def totp(semilla, ahora):
    """RFC 6238 con SHA-1, 30 s y seis digitos: lo que valida identidad."""
    limpia = semilla.replace(" ", "").replace("=", "").upper()
    clave = base64.b32decode(limpia + "=" * (-len(limpia) % 8))
    h = hmac.new(clave, struct.pack(">Q", int(ahora) // 30), hashlib.sha1).digest()
    desde = h[-1] & 0x0F
    return f"{(struct.unpack('>I', h[desde:desde + 4])[0] & 0x7FFFFFFF) % 1_000_000:06d}"


def _post(url, cuerpo, cabeceras):
    pedido = urllib.request.Request(url, data=json.dumps(cuerpo).encode(), method="POST",
                                    headers={"Content-Type": "application/json", "Accept": "application/json", **cabeceras})
    try:
        with urllib.request.urlopen(pedido, timeout=10) as r:
            return r.status, json.load(r)
    except urllib.error.HTTPError as e:
        return e.code, {}
    except (urllib.error.URLError, OSError, ValueError) as e:
        raise NoEntregado(f"sin respuesta ({type(e).__name__})") from e


class Campana:
    """Deja avisos en la campana. El token se renueva solo y nunca se imprime."""

    def __init__(self, identidad, notificaciones, telefono, clave, semilla, reloj=time.time):
        self.identidad, self.notificaciones = identidad.rstrip("/"), notificaciones.rstrip("/")
        self.telefono, self.clave, self.semilla, self.reloj = telefono, clave, semilla, reloj
        self.token, self.vence, self.no_antes_de = None, 0, 0

    def _ingresar(self):
        ahora = self.reloj()
        if self.token and ahora < self.vence - 90:
            return
        if ahora < self.no_antes_de:
            raise NoEntregado("identidad rechazo el ingreso hace poco; se espera antes de insistir")
        self.token = None
        estado, salida = _post(self.identidad + "/sesiones", {
            "telefonoE164": self.telefono, "credencial": self.clave, "huellaDispositivo": "servicio-alarmas",
            "plataforma": "WEB", "factor": {"tipo": "TOTP", "valor": totp(self.semilla, ahora)}}, {})
        if estado != 200 or not salida.get("tokenAcceso"):
            self.no_antes_de = ahora + ESPERA_TRAS_RECHAZO
            raise NoEntregado(f"identidad no abrio sesion (HTTP {estado})")
        self.token = salida["tokenAcceso"]
        carga = self.token.split(".")[1]
        self.vence = json.loads(base64.urlsafe_b64decode(carga + "=" * (-len(carga) % 4))).get("exp", ahora + 300)

    def avisar(self, rol, titulo, mensaje, enlace, clave):
        self._ingresar()
        estado, _ = _post(self.notificaciones + "/notificaciones/avisos-internos",
                          {"rolDestinatario": rol, "titulo": titulo, "mensaje": mensaje, "tipo": "ALERTA", "enlace": enlace},
                          {"Authorization": "Bearer " + self.token, "Idempotency-Key": str(clave)})
        if estado == 401:
            self.token = None
        if estado not in (200, 201):
            raise NoEntregado(f"notificaciones respondio {estado}")


def leer(ruta):
    try:
        return json.loads(ruta.read_text(encoding="utf-8"))
    except FileNotFoundError:
        return {}


def guardar(ruta, estado):
    """Se escribe al lado y se renombra: un corte a mitad no deja el archivo por la mitad."""
    nuevo = ruta.with_suffix(".nuevo")
    nuevo.write_text(json.dumps(estado, ensure_ascii=False, indent=1), encoding="utf-8")
    nuevo.replace(ruta)


def textos(regla, tipo, apto):
    nombre = regla["nombre"].replace("_", " ")
    if tipo == "resuelta":
        return f"Resuelta: {nombre}", f"La alarma {regla['id']} ({nombre}) volvió a la normalidad."
    mensaje = f"{regla['aviso']} Severidad: {regla['severidad'].lower()}. Procedimiento: {regla['id']}."
    if not apto:
        mensaje += " El límite que la dispara es provisorio."
    return f"Alarma: {nombre}", mensaje


def vuelta(config, estado, contar, campana, ahora=ev.ahora):
    """Una pasada por todas las reglas. Cambia `estado` y devuelve lo que salio mal (vacio: todo en orden)."""
    problemas = []
    for regla in config["reglas"]:
        rid = regla["id"]
        try:
            conteo = contar(regla)
        except ev.ErrorDeEjecucion as e:
            problemas.append(f"{rid}: no se pudo evaluar ({str(e).splitlines()[0][:160]})")
            conteo = None
        actual = estado.get(rid)
        if conteo and (actual is None or actual["tipo"] == "resuelta"):
            # Empieza de nuevo aunque quede una «resuelta» sin entregar: importa lo que pasa ahora.
            estado[rid] = actual = {"tipo": "disparada", "desde": ahora().isoformat(), "avisados": []}
            print(f"[{rid}] {regla['nombre']}: DISPARADA ({conteo})", flush=True)
        elif conteo == 0 and actual and actual["tipo"] == "disparada":
            # Solo se avisa que se resolvio a quien se le habia avisado.
            estado[rid] = actual = {"tipo": "resuelta", "desde": actual["desde"], "avisados": [],
                                    "para": actual["avisados"]}
            print(f"[{rid}] {regla['nombre']}: RESUELTA", flush=True)
        if actual is None:
            continue
        roles = actual.get("para", [regla["responsable_rol"], regla["escalamiento_rol"]])
        titulo, mensaje = textos(regla, actual["tipo"], config["apto_produccion"])
        for rol in roles:
            if rol in actual["avisados"]:
                continue
            clave = uuid.uuid5(ESPACIO, "|".join((rid, actual["tipo"], actual["desde"], rol)))
            try:
                campana.avisar(rol, titulo, mensaje, regla["enlace"], clave)
                actual["avisados"].append(rol)
            except NoEntregado as e:
                problemas.append(f"{rid}: aviso a {rol} sin entregar ({e})")
        if actual["tipo"] == "resuelta" and set(actual["avisados"]) == set(roles):
            del estado[rid]
    return problemas


def correr(psql, prometheus, cada, carpeta):
    faltan = [v for v in VARIABLES if not os.environ.get(v)] + ([] if prometheus else ["PROMETHEUS_URL"])
    if faltan:
        # No se arranca a medias ni se tumba el despliegue: queda NO SANO y dice que falta (regla 90.3.4).
        print("ALARMAS APAGADAS: faltan " + ", ".join(faltan) + ". Nadie va a recibir avisos.", file=sys.stderr, flush=True)
        while True:
            time.sleep(3600)
    config = yaml.safe_load(ev.REGLAS.read_text(encoding="utf-8"))
    parametros = {k: str(v) for k, v in config["parametros"].items()}
    campana = Campana(os.environ.get("IDENTIDAD_URL", "http://identidad:8080"),
                      os.environ.get("NOTIFICACIONES_URL", "http://notificaciones:8080"),
                      *(os.environ[v] for v in VARIABLES[:3]))
    archivo, latido = carpeta / "alarmas.json", carpeta / "latido"
    print(f"alarmas: {len(config['reglas'])} reglas cada {cada} s", flush=True)
    while True:
        inicio = time.monotonic()
        estado = leer(archivo)
        problemas = vuelta(config, estado, lambda r: ev.contar(psql, prometheus, r, config, parametros), campana)
        guardar(archivo, estado)
        for p in problemas:
            print("PROBLEMA " + p, file=sys.stderr, flush=True)
        if not problemas:
            latido.write_text(datetime.datetime.now(datetime.timezone.utc).isoformat(), encoding="utf-8")
        time.sleep(max(1, cada - (time.monotonic() - inicio)))
