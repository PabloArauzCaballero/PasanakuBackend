#!/usr/bin/env python3
"""Evalua las reglas de alerta de despliegue/alertas/reglas.yml contra una PostgreSQL.

    python despliegue/alertas/evaluar_alarmas.py --psql "psql -h 127.0.0.1 -p 5439 -U pasanaku -d pasanaku" \
        --registro alarmas.jsonl
    python despliegue/alertas/evaluar_alarmas.py --psql "docker exec -i aportaya-pg-s2 psql -U pasanaku -d pasanaku"

Que hace, por regla:
  1. corre el detector (SQL de solo lectura) con los parametros de reglas.yml;
  2. si cuenta > 0, la alarma esta DISPARADA: junta la evidencia (identificadores acortados, nunca
     datos de personas), resuelve al responsable por ROL en el catalogo sembrado
     (identidad.asignacion_rol), escala al rol de escalamiento si nadie tiene el primero, y arma
     el cuerpo de la notificacion tal como lo espera POST /notificaciones (EntradaNotificacion);
  3. deja constancia en el registro (JSON por linea): alarma_disparada al abrirse y
     alarma_resuelta cuando el detector vuelve a cero, con la duracion. Una alarma que sigue
     abierta no se repite en el registro: se informa como vigente.

Codigos de salida: 0 nada disparado - 3 hay alarmas - 4 hay alarmas SIN destinatario (nadie a
quien avisar es un fallo de la propia alarma) - 2 error de ejecucion.

Modo continuo (E6, 2026-12-25), el que corre en el despliegue:
    python3 evaluar_alarmas.py --psql psql --continuo 60 --estado /estado
Cada 60 segundos evalua todo y AVISA solo: deja una alerta en la campana del backoffice (avisos internos) para el rol
responsable y el de escalamiento, con la cuenta de servicio SERVICIO_ALARMAS. Un aviso por alarma: si no se pudo entregar, lo
reintenta en la vuelta siguiente con la misma clave. Ver avisos.py y despliegue/TEST.md.

Las reglas con `fuente: prometheus` se evaluan solo con --prometheus (o PROMETHEUS_URL). Los umbrales de reglas.yml son
sinteticos (apto_produccion: false) y el script lo repite en cada salida mientras sea asi.
"""
import argparse
import datetime
import json
import os
import pathlib
import re
import shlex
import subprocess
import sys
import urllib.error
import urllib.parse
import urllib.request
import uuid

import yaml

RAIZ = pathlib.Path(__file__).resolve().parent.parent.parent
REGLAS = pathlib.Path(__file__).resolve().parent / "reglas.yml"
CUMPLIMIENTO = {"OFICIAL_CUMPLIMIENTO", "COMPLIANCE_MANAGER"}  # los unicos que reciben entera una alarma reservada

if hasattr(sys.stdout, "reconfigure"):
    sys.stdout.reconfigure(encoding="utf-8")


def ahora():
    return datetime.datetime.now(datetime.timezone.utc)


class ErrorDeEjecucion(Exception):
    pass


def consultar(psql, sql, variables):
    """Corre SQL por stdin (psql no interpola variables en -c) y devuelve las filas como listas."""
    orden = shlex.split(psql) + ["-v", "ON_ERROR_STOP=1", "-q", "-tA", "-F", "|"]
    for clave, valor in variables.items():
        orden += ["-v", f"{clave}={valor}"]
    try:
        resultado = subprocess.run(orden, input=sql, capture_output=True, text=True, encoding="utf-8", timeout=60)
    except subprocess.TimeoutExpired as e:
        raise ErrorDeEjecucion("la base no contesto en 60 s") from e
    if resultado.returncode != 0:
        raise ErrorDeEjecucion(resultado.stderr.strip() or "psql fallo")
    return [linea.split("|") for linea in resultado.stdout.splitlines() if linea.strip()]


def sql_del_outbox(config, solo_conteo):
    partes = []
    for esquema in config["outbox"]["esquemas"]:
        condicion = " ".join(config["outbox"]["condicion"].split())
        if solo_conteo:
            partes.append(f"SELECT count(*) AS n FROM {esquema}.evento_dominio WHERE {condicion}")
        else:
            partes.append(
                f"SELECT '{esquema}' AS esquema, count(*) AS detenidos, min(ocurrido_en) AS el_mas_viejo "
                f"FROM {esquema}.evento_dominio WHERE {condicion}"
            )
    union = " UNION ALL ".join(partes)
    if solo_conteo:
        return f"SELECT coalesce(sum(n), 0) FROM ({union}) t"
    return f"SELECT * FROM ({union}) t WHERE detenidos > 0 ORDER BY detenidos DESC LIMIT 5"


def sql_de_casos_retenidos(config, solo_conteo):
    """166: casos con un aviso que falla y otros posteriores del mismo caso esperandolo, sumados o por esquema."""
    condicion = " ".join(config["outbox"]["retiene"].split())
    partes = [
        f"SELECT '{esquema}' AS esquema, count(DISTINCT r.agregado_id) AS casos, min(r.ocurrido_en) AS el_mas_viejo "
        f"FROM {esquema}.evento_dominio r WHERE {condicion.replace('{esquema}', esquema)}"
        for esquema in config["outbox"]["esquemas"]
    ]
    union = " UNION ALL ".join(partes)
    if solo_conteo:
        return f"SELECT coalesce(sum(casos), 0) FROM ({union}) t"
    return f"SELECT * FROM ({union}) t WHERE casos > 0 ORDER BY casos DESC LIMIT 5"


def sql_de(regla, clave, config):
    texto = regla[clave]
    if texto == "@outbox_detenido":
        return sql_del_outbox(config, True)
    if texto == "@outbox_detenido_por_esquema":
        return sql_del_outbox(config, False)
    if texto == "@casos_retenidos":
        return sql_de_casos_retenidos(config, True)
    if texto == "@casos_retenidos_por_esquema":
        return sql_de_casos_retenidos(config, False)
    return texto


def consultar_prometheus(url, promql, parametros):
    """Cuantos casos devuelve la regla. Sin resultado es cero; sin respuesta es ErrorDeEjecucion, nunca cero."""
    for clave, valor in parametros.items():
        promql = re.sub(rf":{clave}\b", valor, promql)
    pedido = f"{url.rstrip('/')}/api/v1/query?" + urllib.parse.urlencode({"query": promql})
    try:
        with urllib.request.urlopen(pedido, timeout=5) as r:
            cuerpo = json.load(r)
    except (urllib.error.URLError, OSError, ValueError) as e:
        raise ErrorDeEjecucion(f"Prometheus no responde: {type(e).__name__}") from e
    if cuerpo.get("status") != "success":
        raise ErrorDeEjecucion("Prometheus rechazo la consulta")
    series = cuerpo["data"]["result"]
    return max((int(float(s["value"][1])) for s in series), default=0)


def promql_de(regla, config):
    """La consulta de la regla. `@servicios_esperados` es una serie por servicio que tiene que existir, este o no en Prometheus."""
    if "@servicios_esperados" not in regla["detector"]:
        return regla["detector"]
    series = [f'label_replace(vector(1), "service_name", "{e.replace("_", "-")}", "", "")' for e in config["outbox"]["esquemas"]]
    return regla["detector"].replace("@servicios_esperados", " or ".join(series))


def prueba_vigente(archivo):
    """1 mientras alguien haya pedido la alarma de prueba (`--prueba`) hace menos de 5 minutos: despues se apaga sola."""
    try:
        return 1 if ahora().timestamp() - archivo.stat().st_mtime < 300 else 0
    except FileNotFoundError:
        return 0


def contar(psql, prometheus, regla, config, parametros):
    """El conteo del detector, contra la fuente de la regla. `None`: hoy no hay medida, asi que no se decide nada (`requiere`)."""
    if regla.get("fuente") == "prueba":
        return prueba_vigente(pathlib.Path(os.environ.get("ALARMAS_ESTADO", "/estado")) / "prueba")
    if regla.get("fuente") != "prometheus":
        return int(float(consultar(psql, sql_de(regla, "detector", config), parametros)[0][0]))
    try:
        if "requiere" in regla and not consultar_prometheus(prometheus, regla["requiere"], parametros):
            return None
        return consultar_prometheus(prometheus, promql_de(regla, config), parametros)
    except ErrorDeEjecucion:
        if regla.get("sin_fuente_dispara"):
            return 1
        raise


def destinatarios(psql, rol):
    filas = consultar(
        psql,
        "SELECT ar.usuario_id FROM identidad.asignacion_rol ar JOIN identidad.rol r ON r.id = ar.rol_id "
        "WHERE r.codigo = :'rol' AND ar.revocada_en IS NULL "
        "AND (ar.vigente_hasta IS NULL OR ar.vigente_hasta > now()) ORDER BY ar.otorgada_en",
        {"rol": rol},
    )
    return [f[0] for f in filas]


def leer_registro(ruta):
    if not ruta or not pathlib.Path(ruta).exists():
        return {}
    ultimo = {}
    for linea in pathlib.Path(ruta).read_text(encoding="utf-8").splitlines():
        if linea.strip():
            evento = json.loads(linea)
            ultimo[evento["regla"]] = evento
    return ultimo


def anotar(ruta, evento):
    if ruta:
        with open(ruta, "a", encoding="utf-8") as f:
            f.write(json.dumps(evento, ensure_ascii=False) + "\n")


def evaluar(psql, ruta_registro, prometheus=None):
    config = yaml.safe_load(REGLAS.read_text(encoding="utf-8"))
    parametros = {k: str(v) for k, v in config["parametros"].items()}
    previo = leer_registro(ruta_registro)
    disparadas = []
    sin_destinatario = 0
    for regla in config["reglas"]:
        if regla.get("apagada"):
            print(f"[{regla['id']}] {regla['nombre']}: APAGADA: {regla['apagada']}")
            continue
        if regla.get("fuente") == "prometheus" and not prometheus:
            print(f"[{regla['id']}] {regla['nombre']}: sin evaluar (falta --prometheus)")
            continue
        conteo = contar(psql, prometheus, regla, config, parametros)
        abierta = previo.get(regla["id"], {}).get("tipo") == "alarma_disparada"
        if conteo is None:
            print(f"[{regla['id']}] {regla['nombre']}: sin medida; queda como estaba ({'disparada' if abierta else 'en orden'})")
            continue
        if conteo == 0:
            if abierta:
                inicio = datetime.datetime.fromisoformat(previo[regla["id"]]["detectada_en"])
                anotar(ruta_registro, {
                    "tipo": "alarma_resuelta", "regla": regla["id"], "resuelta_en": ahora().isoformat(),
                    "duracion_s": round((ahora() - inicio).total_seconds(), 1),
                })
                print(f"[{regla['id']}] {regla['nombre']}: RESUELTA tras {round((ahora() - inicio).total_seconds(), 1)} s")
            else:
                print(f"[{regla['id']}] {regla['nombre']}: en orden")
            continue

        evidencia = consultar(psql, sql_de(regla, "evidencia", config), parametros) if "evidencia" in regla else []
        nivel, quienes = "responsable", destinatarios(psql, regla["responsable_rol"])
        # Una reservada no sale de Cumplimiento aunque nadie tenga el primer rol: queda sin destinatario, y eso se informa.
        if not quienes and (regla.get("reservada") is False or regla["escalamiento_rol"] in CUMPLIMIENTO):
            nivel, quienes = "escalamiento", destinatarios(psql, regla["escalamiento_rol"])
        if not quienes:
            nivel = "ninguno"
            sin_destinatario += 1
        alerta = {
            "tipo": "alarma_disparada", "regla": regla["id"], "nombre": regla["nombre"],
            "severidad": regla["severidad"], "detectada_en": ahora().isoformat(), "conteo": conteo,
            "evidencia": evidencia, "avisado_a_rol": regla["responsable_rol"] if nivel == "responsable"
            else regla["escalamiento_rol"] if nivel == "escalamiento" else None,
            "nivel": nivel, "destinatarios": quienes, "runbook": regla["runbook"],
            "apto_produccion": config["apto_produccion"],
            "notificaciones": [
                {"destinatarioId": q, "evento": regla["evento_notificable"],
                 "datos": {"regla": regla["id"], "severidad": regla["severidad"], "conteo": str(conteo),
                           "procedimiento": regla["runbook"]}}
                for q in quienes
            ],
        }
        disparadas.append(alerta)
        if abierta:
            print(f"[{regla['id']}] {regla['nombre']}: VIGENTE ({conteo}) desde {previo[regla['id']]['detectada_en']}")
        else:
            anotar(ruta_registro, alerta | {"alerta_id": str(uuid.uuid4())})
            print(f"[{regla['id']}] {regla['nombre']}: DISPARADA ({conteo}) -> {nivel}"
                  f" ({len(quienes)} destinatario/s) · procedimiento {regla['runbook']}")
    return config, disparadas, sin_destinatario


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--prueba", action="store_true", help="pide la alarma de prueba (ALR-43) al evaluador que esta corriendo")
    ap.add_argument("--psql", help="comando psql completo, p. ej. 'docker exec -i CT psql -U u -d d'")
    ap.add_argument("--registro", help="archivo JSON-por-linea donde queda constancia de cada alarma")
    ap.add_argument("--json", action="store_true", help="ademas, imprime las alarmas disparadas como JSON")
    ap.add_argument("--prometheus", default=os.environ.get("PROMETHEUS_URL"), help="URL de Prometheus para las reglas por metricas")
    ap.add_argument("--continuo", type=int, metavar="SEGUNDOS", help="evalua y avisa cada tantos segundos, sin terminar")
    ap.add_argument("--estado", default="/estado", help="carpeta donde el modo continuo guarda que ya aviso")
    args = ap.parse_args()
    if args.prueba:
        (pathlib.Path(args.estado) / "prueba").touch()
        print("Pedida. En un minuto suena ALR-43 en la campana de Sistemas. Procedimiento: ALR-43.")
        return 0
    if not args.psql:
        ap.error("falta --psql")
    if args.continuo:
        import avisos
        try:
            return avisos.correr(args.psql, args.prometheus, args.continuo, pathlib.Path(args.estado))
        except KeyboardInterrupt:  # la imagen base (postgres) para sus contenedores con SIGINT
            return 0
    try:
        config, disparadas, sin_destinatario = evaluar(args.psql, args.registro, args.prometheus)
    except ErrorDeEjecucion as e:
        print(f"ERROR: {e}", file=sys.stderr)
        return 2
    if not config["apto_produccion"]:
        print("AVISO: umbrales sinteticos (apto_produccion=false); fijarlos es decision de operaciones y tesoreria.")
    if args.json:
        print(json.dumps(disparadas, ensure_ascii=False, indent=2))
    if sin_destinatario:
        return 4
    return 3 if disparadas else 0


if __name__ == "__main__":
    sys.exit(main())
