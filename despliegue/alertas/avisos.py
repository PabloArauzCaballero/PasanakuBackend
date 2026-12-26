"""El modo continuo del evaluador de alarmas (E6): evalua cada tantos segundos y avisa por la campana del backoffice.

Canal: POST /notificaciones/avisos-internos, el que ya usan los operadores. Entra como cuenta de servicio SERVICIO_ALARMAS
(telefono + clave + TOTP en identidad, igual que los servicios), cuyo unico permiso es ALARMA_EMITIR.

Las CRITICA salen ademas por correo a los superusuarios de Sistemas (ALARMAS_CORREO_HABILITADO=true), por la operacion de identidad
que ya sabe quienes son: aca no hay una segunda lista. Solo viaja el codigo de la alarma y su situacion, y las de una misma vuelta
van juntas en un solo correo. Sale al dispararse, a las 24 horas si sigue y al resolverse; los demas recordatorios, solo a la campana.

Garantias:
  * un aviso por alarma y por rol: la clave de idempotencia sale de la regla y de cuando empezo; reintentar no duplica;
  * lo que no se pudo entregar se reintenta en la vuelta siguiente, y mientras tanto el contenedor NO figura sano;
  * una regla que no se pudo evaluar no se da por resuelta;
  * si la regla cuenta casos (`cuenta_casos`), los que aparecen con la alarma ya encendida tambien se avisan;
  * si miro todas las reglas y entrego la campana le deja una senal a notificaciones, que avisa si deja de llegar (condicion 173);
    que falle solo el correo se informa aparte y no la corta;
  * ni el aviso ni el log llevan importes, nombres ni identificadores de personas;
  * una alarma `reservada` (las de Cumplimiento) se cuenta entera solo a los roles de Cumplimiento. Si pasan `recordatorio_horas` y
    sigue sonando, a ADMIN_PLATAFORMA y al correo de superusuarios les llega que hay alguna, sin cual ni
    cuantas. Es uno solo para todas las reservadas, y se recuerda como cualquier otra alarma.
    Tampoco el log dice cual es. La regla que no declara `reservada` se trata como reservada.

Limite declarado: si `identidad` o `notificaciones` estan caidos, la alarma no llega a la campana hasta que vuelvan. Si solo cae este
proceso o identidad, lo avisa notificaciones; si cae notificaciones, quedan el correo de las CRITICA y el estado no sano de este contenedor.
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
# Un destinatario mas de las CRITICA, con las mismas garantias que un rol: se reintenta, no se duplica y se le avisa si se resolvio.
SUPERUSUARIOS = "correo a los superusuarios"
# Lo que ven los demas cuando hay una o varias reservadas sin atender: siempre lo mismo. ALR-00 no es ninguna alarma: es ese aviso.
RESERVADA = {"id": "ALR-00", "nombre": "alarma_reservada_de_cumplimiento", "severidad": "CRITICA", "reservada": False,
             "responsable_rol": "ADMIN_PLATAFORMA", "escalamiento_rol": "ADMIN_PLATAFORMA", "enlace": "/cumplimiento",
             "textos": {"titulo": "Hay una alarma reservada de Cumplimiento sin atender",
                        "mensaje": "Avisale a Cumplimiento: el detalle lo ven ellos.",
                        "titulo_al_resolver": "Ya no hay alarmas reservadas de Cumplimiento sin atender",
                        "mensaje_al_resolver": "No hace falta hacer nada más."}}
CORREO_MAXIMO = 20  # el tope de alarmas por pedido que acepta identidad
# Tras un ingreso rechazado se espera: insistir cada vuelta con una clave mala bloquearia la cuenta en identidad.
ESPERA_TRAS_RECHAZO = 300


class NoEntregado(Exception):
    pass


class ProblemaDeCorreo(str):
    """Las reglas se miraron y la campana recibio todo; lo que no salio es el correo. No es «las alarmas dejaron de revisarse»."""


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
            return r.status, {} if r.status == 204 else json.load(r)
    except urllib.error.HTTPError as e:
        try:
            return e.code, {"codigo": str(json.load(e)["codigo"])[:20]}  # solo el codigo: el mensaje no va al log
        except (ValueError, KeyError, TypeError, OSError):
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

    def senal(self):
        """Le dice a notificaciones que esta vuelta termino bien. Si falta 10 minutos, es ese servicio el que avisa."""
        self._ingresar()
        estado, _ = _post(self.notificaciones + "/notificaciones/alarmas/senal", {}, {"Authorization": "Bearer " + self.token})
        if estado == 401:
            self.token = None
        if estado != 204:
            raise NoEntregado(f"notificaciones respondio {estado} a la senal de vida")

    def correo(self, alarmas, clave):
        """Un solo correo con todas las criticas de la vuelta. Sin superusuarios (422) no cuenta como entregado."""
        self._ingresar()
        estado, salida = _post(self.identidad + "/identidad/avisos/superusuarios",
                          {"alarmas": alarmas},
                          {"Authorization": "Bearer " + self.token, "Idempotency-Key": str(clave)})
        if estado == 401:
            self.token = None
        if salida.get("codigo") == "AP-CU08-19":
            raise NoEntregado("no hay ningun superusuario de Sistemas a quien mandarle el correo")
        if estado not in (200, 202):
            raise NoEntregado(f"identidad respondio {estado} {salida.get('codigo', '')}".rstrip())


VERSION_DEL_ESTADO = 2


def leer(ruta):
    """El estado guardado. Si esta dañado o es de otra version se empieza de cero: repetir un aviso es mejor que quedar mudo."""
    try:
        guardado = json.loads(ruta.read_text(encoding="utf-8"))
        if guardado["version"] == VERSION_DEL_ESTADO:
            return guardado["alarmas"]
    except FileNotFoundError:
        return {}
    except (ValueError, KeyError, TypeError):
        pass
    print("estado anterior ilegible o de otra version: se empieza de cero", file=sys.stderr, flush=True)
    return {}


def guardar(ruta, estado):
    """Se escribe al lado y se renombra: un corte a mitad no deja el archivo por la mitad."""
    nuevo = ruta.with_suffix(".nuevo")
    nuevo.write_text(json.dumps({"version": VERSION_DEL_ESTADO, "alarmas": estado}, ensure_ascii=False, indent=1), encoding="utf-8")
    nuevo.replace(ruta)


def es_reservada(regla):
    """Solo un `reservada: false` escrito la hace publica: ante la duda, se calla."""
    return regla.get("reservada") is not False


def nombre_en_el_log(regla):
    return "[reservada]" if es_reservada(regla) else f"[{regla['id']}] {regla['nombre']}"


def destinos(regla, correo):
    roles = list(dict.fromkeys([regla["responsable_rol"], regla["escalamiento_rol"]]))
    if es_reservada(regla):
        return [r for r in roles if r in ev.CUMPLIMIENTO]
    return roles + ([SUPERUSUARIOS] if correo and regla["severidad"] == "CRITICA" else [])


def sin_atender(regla, estado, horas, t):
    """Una reservada que sigue sonando pasado el plazo. No depende de que el aviso a Cumplimiento se haya podido entregar."""
    a = estado.get(regla["id"], {})
    return es_reservada(regla) and not regla.get("apagada") and a.get("tipo") == "disparada" \
        and t - datetime.datetime.fromisoformat(a["desde"]) >= datetime.timedelta(hours=horas)


def textos(regla, actual, apto):
    if "textos" in regla:
        cual = "_al_resolver" if actual["tipo"] == "resuelta" else ""
        return regla["textos"]["titulo" + cual], regla["textos"]["mensaje" + cual]
    nombre = regla["nombre"].replace("_", " ")
    if actual["tipo"] == "resuelta":
        if regla.get("al_resolver"):  # dejo de sonar, pero no porque alguien lo haya arreglado
            return f"Dejó de sonar: {nombre}", regla["al_resolver"]
        return f"Resuelta: {nombre}", f"La alarma {regla['id']} ({nombre}) volvió a la normalidad."
    mensaje = f"{regla['aviso']} Severidad: {regla['severidad'].lower()}. Procedimiento: {regla['id']}."
    if not apto:
        mensaje += " El límite que la dispara es provisorio."
    if "son" in actual:
        mensaje += f" Ahora son {actual['son']}."
        if not actual["recordatorios"]:
            return f"Hay casos nuevos: {nombre}", mensaje
    if actual["recordatorios"]:
        return f"Sigue sin resolverse: {nombre}", mensaje
    return f"{'Volvió' if actual['volvio'] else 'Alarma'}: {nombre}", mensaje


def campana_al_dia(a):
    """Si todos los roles recibieron lo ultimo. El correo no cuenta: que no salga no puede callar los recordatorios de la campana."""
    return set(a["para"]) - {SUPERUSUARIOS} <= set(a["avisados"])


def casos_nuevos(a, conteo, limites, hace):
    """Anota cuantos casos se conocen; `True` si hay que avisar que aparecieron mas.

    Los que se cierran bajan lo conocido: cerrar uno y que aparezca otro tambien es un caso nuevo. Con un aviso cada
    `casos_nuevos_minutos` como mucho: los que aparezcan mientras tanto salen juntos en el siguiente.
    """
    if not conteo:
        return False
    a["vistos"] = min(a.get("vistos", conteo), conteo)
    if conteo == a["vistos"] or not campana_al_dia(a) \
            or hace("ultimo") < datetime.timedelta(minutes=limites["casos_nuevos_minutos"]):
        return False
    a |= {"vistos": conteo, "son": conteo, "tandas": a.get("tandas", 0) + 1}
    return True


def transicion(actual, conteo, limites, t, cuenta_casos=False):
    """La nueva situacion de una alarma tras una lectura (`None`: no se pudo leer, no cuenta para ningun lado). Pura."""
    a = dict(actual or {"tipo": "en calma", "ventana": [], "ceros": 0})
    if conteo is not None:
        a["ventana"] = (a["ventana"] + [1 if conteo else 0])[-limites["de_las_ultimas"]:]
        a["ceros"] = 0 if conteo else a["ceros"] + 1
    hace = lambda campo: t - datetime.datetime.fromisoformat(a[campo])  # noqa: E731
    if a["tipo"] == "disparada":
        if a["ceros"] >= limites["calma_tras_reapertura" if a["volvio"] else "vueltas_en_calma"]:
            # Solo se avisa que se resolvio a quien supo que estaba disparada.
            return a | {"tipo": "resuelta", "resuelta_en": t.isoformat(), "ventana": [], "para": a["supieron"], "avisados": []}
        if cuenta_casos and casos_nuevos(a, conteo, limites, hace):
            return a | {"recordatorios": 0, "avisados": [], "ultimo": t.isoformat()}
        if (campana_al_dia(a) and a["recordatorios"] < limites["recordatorios_maximo"]
                and hace("ultimo") >= datetime.timedelta(hours=limites["recordatorio_horas"])):
            return a | {"recordatorios": a["recordatorios"] + 1, "avisados": [], "ultimo": t.isoformat()}
        return a
    if conteo and sum(a["ventana"]) >= limites["vueltas_positivas"]:
        # Empieza de nuevo aunque quede una «resuelta» sin entregar: importa lo que pasa ahora.
        return {"tipo": "disparada", "desde": t.isoformat(), "ultimo": t.isoformat(), "ventana": a["ventana"], "ceros": 0,
                "volvio": a["tipo"] == "resuelta", "recordatorios": 0, "avisados": [], "supieron": [], "vistos": conteo}
    if a["tipo"] == "resuelta" and hace("resuelta_en") >= datetime.timedelta(minutes=limites["reapertura_minutos"]) \
            and set(a["para"]) <= set(a["avisados"]):
        return {"tipo": "en calma", "ventana": a["ventana"], "ceros": a["ceros"]}
    return a


def vuelta(config, estado, contar, campana, ahora=ev.ahora, correo=False):
    """Una pasada por todas las reglas. Cambia `estado` y devuelve lo que salio mal (vacio: todo en orden)."""
    problemas, por_correo = [], []
    # La generica va ultima: mira como quedaron las reservadas en esta misma vuelta.
    hay_reservadas = RESERVADA["id"] in estado or any(es_reservada(r) for r in config["reglas"])
    for regla in config["reglas"] + ([RESERVADA] if hay_reservadas else []):
        rid = regla["id"]
        if regla.get("apagada"):
            estado.pop(rid, None)  # al encenderla empieza de cero: no recuerda ni «resuelve» lo de antes
            continue
        try:
            conteo = contar(regla) if regla is not RESERVADA else int(any(
                sin_atender(r, estado, config["avisos"]["recordatorio_horas"], ahora()) for r in config["reglas"]))
        except ev.ErrorDeEjecucion as e:
            # El mensaje de la base nombra tablas y funciones: de una reservada, ni eso.
            problemas.append("[reservada]: no se pudo evaluar" if es_reservada(regla)
                             else f"{rid}: no se pudo evaluar ({str(e).splitlines()[0][:160]})")
            conteo = None
        antes = estado.get(rid)
        actual = estado[rid] = transicion(antes, conteo, config["avisos"] | regla.get("avisos", {}), ahora(),
                                          regla.get("cuenta_casos", False))
        if actual["tipo"] == "en calma":
            continue
        if actual["tipo"] == "disparada":
            actual.setdefault("para", destinos(regla, correo))
        if es_reservada(regla):  # un estado guardado antes de marcarla puede nombrar a otros
            actual["para"] = [r for r in actual["para"] if r in ev.CUMPLIMIENTO]
        if antes is None or antes["tipo"] != actual["tipo"]:
            print(f"{nombre_en_el_log(regla)}: {actual['tipo'].upper()}"
                  + (f" ({conteo})" if conteo and not es_reservada(regla) else ""), flush=True)
        titulo, mensaje = textos(regla, actual, config["apto_produccion"])
        for rol in actual["para"]:
            if rol in actual["avisados"]:
                continue
            tanda = (f"tanda {actual['tandas']}",) if actual.get("tandas") else ()
            clave = uuid.uuid5(ESPACIO, "|".join((rid, actual["tipo"], actual["desde"], str(actual["recordatorios"]), rol, *tanda)))
            try:
                if rol == SUPERUSUARIOS:
                    situacion = "RESUELTA" if actual["tipo"] == "resuelta" else "SIGUE" if rol in actual["supieron"] else "DISPARADA"
                    if situacion == "DISPARADA":  # el primero que no salio se sigue intentando igual, aunque la campana ya recordo
                        clave = uuid.uuid5(ESPACIO, "|".join((rid, "disparada", actual["desde"], "0", rol)))
                    if situacion == "SIGUE" and actual["recordatorios"] != config["avisos"]["recordatorios_maximo"]:
                        entregado(actual, rol)  # entre medio solo a la campana: el tope de correos es para lo nuevo
                        continue
                    alarma = {"codigo": rid, "situacion": situacion} | ({"prueba": True} if regla.get("fuente") == "prueba" else {})
                    por_correo.append((alarma, clave, actual))
                    continue
                campana.avisar(rol, titulo, mensaje, regla["enlace"], clave)
                entregado(actual, rol)
            except NoEntregado as e:
                problemas.append(f"{'[reservada]' if es_reservada(regla) else rid}: aviso a {rol} sin entregar ({e})")
    return problemas + mandar_por_correo(por_correo, campana)


def entregado(actual, rol):
    actual["avisados"].append(rol)
    if rol not in actual["supieron"]:
        actual["supieron"].append(rol)


def mandar_por_correo(pendientes, campana):
    """Las criticas de la vuelta van juntas, de a CORREO_MAXIMO. La clave sale de cuales son: reintentar las mismas no manda otro."""
    problemas = []
    for i in range(0, len(pendientes), CORREO_MAXIMO):
        tanda = pendientes[i:i + CORREO_MAXIMO]
        clave = uuid.uuid5(ESPACIO, "|".join(str(p[1]) for p in tanda))
        try:
            campana.correo([alarma for alarma, _, _ in tanda], clave)
            for _, _, actual in tanda:
                entregado(actual, SUPERUSUARIOS)
        except NoEntregado as e:
            problemas.append(ProblemaDeCorreo(f"{', '.join(p[0]['codigo'] for p in tanda)}: aviso a {SUPERUSUARIOS} sin entregar ({e})"))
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
    correo = os.environ.get("ALARMAS_CORREO_HABILITADO", "false").strip().lower() == "true"
    print(f"alarmas: {len(config['reglas'])} reglas cada {cada} s; las criticas {'tambien' if correo else 'NO'} salen por correo", flush=True)
    for regla in config["reglas"]:
        if regla.get("apagada"):
            print(f"{nombre_en_el_log(regla)}: APAGADA" + ("" if es_reservada(regla) else f": {regla['apagada']}"), flush=True)
    os.environ.setdefault("ALARMAS_ESTADO", str(carpeta))
    while True:
        inicio = time.monotonic()
        estado = leer(archivo)
        problemas = vuelta(config, estado, lambda r: ev.contar(psql, prometheus, r, config, parametros), campana, correo=correo)
        guardar(archivo, estado)
        if all(isinstance(p, ProblemaDeCorreo) for p in problemas):
            try:
                campana.senal()
            except NoEntregado as e:
                problemas.append(f"senal de vida sin entregar ({e})")
        for p in problemas:
            print("PROBLEMA " + p, file=sys.stderr, flush=True)
        if not problemas:
            latido.write_text(datetime.datetime.now(datetime.timezone.utc).isoformat(), encoding="utf-8")
        time.sleep(max(1, cada - (time.monotonic() - inicio)))
