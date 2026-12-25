#!/usr/bin/env python3
"""
Ensayo de caos sobre el stack YA ARRIBA (arriba.sh): cada caida se ejecuta de verdad (docker stop/start/restart, kill -9
del proceso) y se mide antes, durante y despues. No arregla nada a mano: "recupero solo" = llego al estado sano sin que
el guion hiciera otra cosa que devolver la dependencia que habia quitado.

    python3 caos.py base
    python3 caos.py kafka-5min kafka-ausente postgres pgbouncer redis identidad consumidor todo
    python3 caos.py carga 30
    python3 caos.py tabla            # arma la tabla markdown con los resultados guardados

Dinero: SINTETICO. Cada caso arma un grupo propio y paga aportes por HTTP (tokens reales, por el gateway): uno antes,
uno durante y uno despues de la caida, y repite cada pago con LA MISMA Idempotency-Key. Perdido = el aporte respondio 2xx
y el dinero no llego al mayor; duplicado = mas de una transaccion o mas de un pago para la misma obligacion.
"""
from __future__ import annotations

import json
import os
import pathlib
import re
import subprocess
import sys
import time
import uuid

AQUI = pathlib.Path(__file__).resolve().parent
RAIZ = AQUI.parents[2]
sys.path.insert(0, str(AQUI.parent / "integracion"))

import lib  # noqa: E402
import mundo  # noqa: E402
import totp  # noqa: E402
from acciones import obligaciones  # noqa: E402
from mundo import armar_elenco, con_billeteras, sembrar_grupo  # noqa: E402

PROYECTO = "aportaya-d3"
INFRA = "aportaya-d3-infra"
totp.instalar(lib, mundo)

ETIQUETA = os.environ.get("CAOS_ETIQUETA", "dev")
SALIDA = pathlib.Path(os.environ.get("CAOS_SALIDA", RAIZ / "docs/trabajo/2026-12-24-caos/evidencia" / ETIQUETA))
TOPE_RECUPERACION = int(os.environ.get("CAOS_TOPE_S", "600"))
CAIDA_KAFKA_S = int(os.environ.get("CAOS_KAFKA_S", "300"))
CAIDA_CORTA_S = int(os.environ.get("CAOS_CORTA_S", "90"))


def docker(*args: str, comprobar: bool = False) -> str:
    p = subprocess.run(["docker", *args], capture_output=True, text=True)
    if comprobar and p.returncode != 0:
        raise RuntimeError(f"docker {' '.join(args)}: {p.stderr.strip()[:300]}")
    return p.stdout


def log(texto: str) -> None:
    print(f"[caos {time.strftime('%H:%M:%S')}] {texto}", flush=True)


def apps() -> list[str]:
    nombres = docker("ps", "-a", "--filter", f"label=com.docker.compose.project={PROYECTO}", "--format", "{{.Names}}").split()
    return sorted(n for n in nombres if "-esquema-" not in n)


def infra(servicio: str) -> str:
    return f"{INFRA}-{servicio}-1"


def app(servicio: str) -> str:
    return f"{PROYECTO}-{servicio}-1"


def corto(nombre: str) -> str:
    return re.sub(rf"^{PROYECTO}(-infra)?-|-1$", "", nombre)


def estados() -> dict[str, dict]:
    fmt = "{{.Name}};{{.State.Status}};{{if .State.Health}}{{.State.Health.Status}}{{else}}-{{end}};{{.RestartCount}};{{.State.StartedAt}}"
    res = {}
    for linea in docker("inspect", "-f", fmt, *apps()).split():
        n, estado, salud, reinicios, desde = linea.split(";")
        res[corto(n.lstrip("/"))] = {"estado": estado, "salud": salud, "reinicios": int(reinicios), "desde": desde}
    return res


def sanos(e: dict) -> int:
    return sum(1 for v in e.values() if v["estado"] == "running" and v["salud"] in ("healthy", "-"))


def outbox() -> dict[str, int]:
    """Eventos por estado, sumando todos los `<esquema>.evento_dominio`. {} si la base no contesta."""
    try:
        esquemas = [f[0] for f in lib.psql("SELECT table_schema FROM information_schema.tables WHERE table_name = 'evento_dominio'")]
        union = " UNION ALL ".join(f"SELECT estado, count(*) n FROM {s}.evento_dominio GROUP BY estado" for s in esquemas)
        return {f[0]: int(f[1]) for f in lib.psql(f"SELECT estado, sum(n) FROM ({union}) t GROUP BY estado")}
    except Exception as ex:  # la base esta caida: es un dato, no un error del guion
        return {"error": str(ex)[:80]}


def kafka(*args: str, tope: int = 60) -> str | None:
    try:
        p = subprocess.run(["docker", "exec", "-e", "KAFKA_HEAP_OPTS=-Xmx96m", infra("kafka"), *args],
                           capture_output=True, text=True, timeout=tope)
    except subprocess.TimeoutExpired:
        return None
    return p.stdout if p.returncode == 0 else None


def grupos_de_kafka() -> dict[str, dict] | None:
    """{grupo: {atraso, miembros}}; None si el broker no contesta."""
    salida = kafka("kafka-consumer-groups", "--bootstrap-server", "kafka:9092", "--describe", "--all-groups")
    if salida is None:
        return None
    res: dict[str, dict] = {}
    for linea in salida.splitlines():
        c = linea.split()
        if len(c) < 7 or c[0] == "GROUP":
            continue
        g = res.setdefault(c[0], {"atraso": 0, "miembros": set()})
        if c[5].isdigit():
            g["atraso"] += int(c[5])
        if c[6] != "-":
            g["miembros"].add(c[6])
    return {k: {"atraso": v["atraso"], "miembros": len(v["miembros"])} for k, v in res.items()}


def mensajes_en_dlt() -> int | None:
    salida = kafka("kafka-get-offsets", "--bootstrap-server", "kafka:9092", "--topic", r".*\.DLT")
    if salida is None:
        return None
    return sum(int(l.rsplit(":", 1)[1]) for l in salida.split() if l.count(":") == 2)


def libro() -> dict:
    """Invariantes del mayor: nada descuadrado, nada aplicado dos veces."""
    try:
        return {
            "asientos": int(lib.uno("SELECT count(*) FROM nucleo_financiero.asiento_contable")),
            "asientos_descuadrados": int(lib.uno("SELECT count(*) FROM (SELECT asiento_id FROM nucleo_financiero.movimiento_contable "
                                                 "GROUP BY asiento_id HAVING sum(debe) <> sum(haber)) t")),
            "transacciones_descuadradas": len(lib.transacciones_descuadradas()),
            "aplicados_dos_veces": int(lib.uno("SELECT count(*) FROM (SELECT origen_id FROM nucleo_financiero.transaccion_billetera "
                                               "WHERE tipo = 'APORTE_A_GRUPO' GROUP BY origen_id HAVING count(*) > 1) t")),
        }
    except Exception as ex:
        return {"error": str(ex)[:80]}


def foto(momento: str) -> dict:
    e = estados()
    g = grupos_de_kafka()
    return {
        "momento": momento, "hora": time.strftime("%H:%M:%S"), "sanos": sanos(e), "total": len(e),
        "no_sanos": {k: f"{v['estado']}/{v['salud']}" for k, v in e.items() if not (v["estado"] == "running" and v["salud"] in ("healthy", "-"))},
        "reinicios": {k: v["reinicios"] for k, v in e.items() if v["reinicios"]},
        "outbox": outbox(),
        "atraso": None if g is None else {k: v["atraso"] for k, v in g.items() if v["atraso"]},
        "grupos": None if g is None else len(g),
        "sin_consumidor": None if g is None else sorted(k for k, v in g.items() if v["miembros"] == 0),
        "dlt": mensajes_en_dlt(),
        "libro": libro(),
    }


# --------------------------------------------------------------------------------------------------- dinero
class Operacion:
    """Un grupo sintetico con cuatro obligaciones; cada `pagar` usa su clave y la repite."""

    def __init__(self) -> None:
        # No `acciones.preparar`: siembra garantia.capacidad_respaldo, una tabla que ya no existe en dev.
        self.e = armar_elenco(3)
        con_billeteras(self.e, "1500.00")
        self.g = sembrar_grupo(self.e, "1500.00", 1, 1)
        self.obligaciones = obligaciones(self.g, 1, self.e)
        self.pagadores = [*self.e.participantes, self.e.comprador]
        self.intentos: dict[str, dict] = {}
        for c in self.pagadores:  # token ANTES de la caida: una persona con sesion abierta sigue operando
            c.token()

    def pagar(self, i: int, momento: str) -> None:
        c = self.pagadores[i]
        ob = self.obligaciones[c.codigo]
        reg = self.intentos.setdefault(ob, {"i": i, "momento": momento, "clave": str(uuid.uuid4()), "respuestas": []})
        for _ in range(2):  # dos veces la MISMA clave, seguidas
            try:
                # La ruta vigente del cobro (D28: la de `acciones.pagar` responde 410).
                r = c.post(f"/aportes/obligaciones/{ob}/pago-con-saldo", {}, reg["clave"])
                reg["respuestas"].append(r.estado)
            except Exception as ex:  # no pudo ni autenticar: cuenta como sin respuesta
                reg["respuestas"].append(f"error:{type(ex).__name__}")
        log(f"  pago {momento}: respuestas {reg['respuestas']}")

    def reintentar_fallidos(self) -> None:
        for ob, reg in self.intentos.items():
            if not any(isinstance(s, int) and 200 <= s < 300 for s in reg["respuestas"]):
                log(f"  reintento del pago '{reg['momento']}' con la misma clave (lo haria la persona)")
                self.pagar(reg["i"], reg["momento"])

    def aplicadas(self) -> dict[str, int]:
        return {ob: int(lib.uno("SELECT count(*) FROM nucleo_financiero.transaccion_billetera "
                                "WHERE tipo = 'APORTE_A_GRUPO' AND origen_id = %s", ob)) for ob in self.intentos}

    def veredicto(self) -> dict:
        aplicadas = self.aplicadas()
        pagos = {ob: int(lib.uno("SELECT count(*) FROM aportes.pago WHERE obligacion_id = %s", ob)) for ob in self.intentos}
        aceptados = [ob for ob, r in self.intentos.items() if any(isinstance(s, int) and 200 <= s < 300 for s in r["respuestas"])]
        return {
            "intentados": len(self.intentos), "aceptados": len(aceptados),
            "rechazados": len(self.intentos) - len(aceptados),
            "perdidos": sum(1 for ob in aceptados if aplicadas[ob] == 0),
            "duplicados": sum(1 for ob in self.intentos if aplicadas[ob] > 1 or pagos[ob] > 1),
            "respuestas": {r["momento"]: r["respuestas"] for r in self.intentos.values()},
        }


# ------------------------------------------------------------------------------------------------ medicion
def recuperado(f: dict, base: dict) -> list[str]:
    """Lo que TODAVIA falta para estar como antes. [] = recuperado."""
    falta = []
    if f["sanos"] < f["total"]:
        falta.append("servicios " + ",".join(f["no_sanos"]))
    o = f["outbox"]
    if "error" in o or o.get("PENDIENTE", 0) or o.get("TOMADO", 0) or o.get("FALLIDO", 0) > base["outbox"].get("FALLIDO", 0):
        falta.append(f"outbox {o}")
    if f["atraso"] is None or f["atraso"]:
        falta.append(f"atraso {f['atraso']}")
    if f["sin_consumidor"] is None or set(f["sin_consumidor"]) - set(base["sin_consumidor"] or []) or f["grupos"] < base["grupos"]:
        falta.append(f"grupos sin consumidor {f['sin_consumidor']} ({f['grupos']}/{base['grupos']})")
    return falta


def esperar_recuperacion(base: dict, desde: float) -> tuple[int | None, int | None, list[str], list[dict]]:
    """(segundos hasta todos sanos, segundos hasta outbox/kafka drenados, lo que falta, fotos)."""
    t_sanos = None
    fotos: list[dict] = []
    falta = ["sin medir"]
    while time.time() - desde < TOPE_RECUPERACION:
        e = estados()
        if sanos(e) == len(e):
            t_sanos = t_sanos or int(time.time() - desde)
            f = foto("recuperando")
            fotos.append(f)
            falta = recuperado(f, base)
            if not falta:
                return t_sanos, int(time.time() - desde), [], fotos
        else:
            t_sanos = None
            falta = [f"servicios no sanos: {sorted(k for k, v in e.items() if v['salud'] != 'healthy')}"]
        time.sleep(5)
    return t_sanos, None, falta, fotos


def esperar_aplicados(op: Operacion, tope: int = 180) -> None:
    fin = time.time() + tope
    while time.time() < fin:
        v = op.veredicto()
        if v["perdidos"] == 0:
            return
        time.sleep(5)


def correr_caso(nombre: str, romper, reponer, espera_s: int, durante=None) -> dict:
    log(f"=== CASO {nombre}")
    base = foto("antes")
    pendiente = recuperado(base, base)
    log(f"antes: {base['sanos']}/{base['total']} sanos, outbox {base['outbox']}, dlt {base['dlt']}, falta {pendiente}")
    op = Operacion()
    op.pagar(0, "antes")
    reinicios_antes = {k: v["reinicios"] for k, v in estados().items()}
    fotos = [base]
    t0 = time.time()
    ctx = romper(op) or {}
    log("caida ejecutada")
    if durante:
        durante(op, ctx)
    else:
        time.sleep(min(20, espera_s))
        op.pagar(1, "durante")
    fotos.append(foto("durante-inicio"))
    while time.time() - t0 < espera_s:
        time.sleep(min(60, max(1, espera_s - (time.time() - t0))))
        fotos.append(foto("durante"))
        log(f"durante {int(time.time() - t0)}s: {fotos[-1]['sanos']}/{fotos[-1]['total']} sanos, outbox {fotos[-1]['outbox']}")
    fotos.append(foto("durante-fin"))
    reponer(ctx)
    t1 = time.time()
    log("dependencia devuelta; espero recuperacion SIN intervenir")
    op.pagar(2, "despues-inmediato")
    t_sanos, t_drenado, falta, rec = esperar_recuperacion(base, t1)
    fotos += rec[-3:]
    op.reintentar_fallidos()
    esperar_aplicados(op)
    op.pagar(3, "despues-estable")
    esperar_aplicados(op)
    time.sleep(5)
    final = foto("despues")
    fotos.append(final)
    ahora = estados()
    res = {
        "caso": nombre, "recupero_solo": t_drenado is not None, "segundos_sanos": t_sanos, "segundos_drenado": t_drenado,
        "falta": falta if t_drenado is None else [],
        "reinicios": {k: v["reinicios"] - reinicios_antes.get(k, 0) for k, v in ahora.items()
                      if v["reinicios"] - reinicios_antes.get(k, 0) > 0},
        "sanos_minimo_durante": min(f["sanos"] for f in fotos[1:]), "total": base["total"],
        "outbox_pendiente_max": max(f["outbox"].get("PENDIENTE", 0) for f in fotos),
        "outbox_fallido_final": final["outbox"].get("FALLIDO", 0),
        "dlt_nuevos": None if final["dlt"] is None or base["dlt"] is None else final["dlt"] - base["dlt"],
        "libro_final": final["libro"], "dinero": op.veredicto(), "extra": {k: v for k, v in ctx.items() if k.startswith("nota")},
        "fotos": fotos,
    }
    SALIDA.mkdir(parents=True, exist_ok=True)
    (SALIDA / f"{nombre}.json").write_text(json.dumps(res, indent=1, ensure_ascii=False))
    log(f"RESULTADO {nombre}: solo={res['recupero_solo']} sanos={t_sanos}s drenado={t_drenado}s reinicios={res['reinicios']} "
        f"perdidos={res['dinero']['perdidos']} duplicados={res['dinero']['duplicados']} dlt+={res['dlt_nuevos']} falta={res['falta']}")
    return res


# ---------------------------------------------------------------------------------------------------- casos
def parar(cont: str):
    return lambda op: docker("stop", cont, comprobar=True) and None


def arrancar(cont: str):
    return lambda ctx: docker("start", cont, comprobar=True) and None


def reiniciar(cont: str):
    return lambda op: docker("restart", cont, comprobar=True) and None


def en_paralelo(verbo: list[str], nombres: list[str]) -> None:
    procesos = [subprocess.Popen(["docker", *verbo, n], stdout=subprocess.DEVNULL) for n in nombres]
    for p in procesos:
        p.wait()


def romper_kafka_ausente(op: Operacion) -> dict:
    """Kafka no esta CUANDO arrancan: se paran broker y servicios, y los servicios arrancan sin el."""
    docker("stop", infra("kafka"), comprobar=True)
    en_paralelo(["stop", "-t", "20"], apps())
    en_paralelo(["start"], apps())
    return {}


def durante_kafka_ausente(op: Operacion, ctx: dict) -> None:
    inicio = time.time()
    while time.time() - inicio < CAIDA_KAFKA_S:
        e = estados()
        if sanos(e) == len(e):
            ctx["nota_arranque_sin_kafka"] = f"los {len(e)} quedaron healthy a los {int(time.time() - inicio)}s sin Kafka"
            break
        time.sleep(10)
    else:
        e = estados()
        ctx["nota_arranque_sin_kafka"] = f"a los {CAIDA_KAFKA_S}s sin Kafka: {sanos(e)}/{len(e)} sanos"
    log("  " + ctx["nota_arranque_sin_kafka"])
    op.pagar(1, "durante")


def romper_consumidor(op: Operacion) -> dict:
    """nucleo-financiero muere a mitad del mensaje: un candado en la base lo deja DENTRO de la transaccion del consumo,
    se mata el proceso con kill -9 (para Docker es una caida: aplica `restart: unless-stopped`) y se suelta el candado."""
    clave = lib.E["BD_CLAVE_ADMIN"]
    candado = subprocess.Popen(["docker", "exec", "-e", "PGPASSWORD=" + clave, infra("postgres"), "psql", "-U", "pasanaku", "-d",
                                "pasanaku", "-c", "SET application_name='caos-candado'; BEGIN; "
                                "LOCK TABLE nucleo_financiero.transaccion_billetera IN EXCLUSIVE MODE; SELECT pg_sleep(120); COMMIT;"],
                               stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    time.sleep(2)
    op.pagar(1, "durante")
    lib.esperar(lambda: int(lib.uno("SELECT count(*) FROM pg_stat_activity WHERE usename = 'svc_nucleo_financiero' "
                                    "AND wait_event_type = 'Lock'")) > 0, 60, 1, "el consumidor de nucleo bloqueado a mitad de mensaje")
    pid = docker("inspect", "-f", "{{.State.Pid}}", app("nucleo-financiero"), comprobar=True).strip()
    os.kill(int(pid), 9)
    lib.psql("SELECT pg_terminate_backend(pid) FROM pg_stat_activity WHERE application_name = 'caos-candado'")
    candado.wait(timeout=30)
    return {"nota_kill": "kill -9 con el consumidor bloqueado dentro de la transaccion del aporte"}


def romper_todo(op: Operacion) -> dict:
    nombres = [infra(s) for s in ("postgres", "pgbouncer", "redis", "kafka", "minio")] + apps()
    en_paralelo(["restart", "-t", "20"], nombres)
    return {}


CASOS = {
    "kafka-5min": (parar(infra("kafka")), arrancar(infra("kafka")), CAIDA_KAFKA_S, None),
    "kafka-ausente": (romper_kafka_ausente, arrancar(infra("kafka")), 0, durante_kafka_ausente),
    "postgres": (reiniciar(infra("postgres")), lambda ctx: None, 30, None),
    "pgbouncer": (reiniciar(infra("pgbouncer")), lambda ctx: None, 30, None),
    "redis": (parar(infra("redis")), arrancar(infra("redis")), CAIDA_CORTA_S, None),
    "identidad": (parar(app("identidad")), arrancar(app("identidad")), CAIDA_CORTA_S, None),
    "consumidor": (romper_consumidor, lambda ctx: None, 0, lambda op, ctx: None),
    "todo": (romper_todo, lambda ctx: None, 0, lambda op, ctx: None),
}


def carga(minutos: int) -> None:
    """Carga ligera sostenida: un pago cada ~15 s y lecturas; cada 2 min una foto. Un servicio colgado se ve como no
    sano, como outbox que no drena o como grupo sin consumidor."""
    base = foto("antes")
    fin = time.time() + minutos * 60
    fotos, ops, i, proxima = [base], [], 0, time.time() + 120
    lecturas: dict[str, int] = {}
    reinicios_antes = {k: v["reinicios"] for k, v in estados().items()}
    while time.time() < fin:
        if i % 4 == 0:
            ops.append(Operacion())
        ops[-1].pagar(i % 4, f"carga-{i}")
        r = ops[-1].e.admin.get(f"/aportes/obligaciones/{next(iter(ops[-1].obligaciones.values()))}")
        lecturas[str(r.estado)] = lecturas.get(str(r.estado), 0) + 1
        i += 1
        if time.time() >= proxima:
            proxima = time.time() + 120
            f = foto("carga")
            fotos.append(f)
            log(f"carga {int((minutos * 60 - (fin - time.time())) / 60)} min: {f['sanos']}/{f['total']} sanos, outbox {f['outbox']}, "
                f"atraso {f['atraso']}, dlt {f['dlt']}")
        time.sleep(12)
    t_sanos, t_drenado, falta, _ = esperar_recuperacion(base, time.time())
    for op in ops:
        esperar_aplicados(op, 30)
    ver = [op.veredicto() for op in ops]
    final = foto("despues")
    fotos.append(final)
    res = {
        "caso": f"carga-{minutos}min", "minutos": minutos, "recupero_solo": t_drenado is not None, "segundos_sanos": t_sanos,
        "segundos_drenado": t_drenado, "falta": falta, "lecturas": lecturas,
        "reinicios": {k: v["reinicios"] - reinicios_antes.get(k, 0) for k, v in estados().items()
                      if v["reinicios"] - reinicios_antes.get(k, 0) > 0},
        "sanos_minimo_durante": min(f["sanos"] for f in fotos), "total": base["total"],
        "outbox_pendiente_max": max(f["outbox"].get("PENDIENTE", 0) for f in fotos),
        "outbox_fallido_final": final["outbox"].get("FALLIDO", 0),
        "dlt_nuevos": None if final["dlt"] is None or base["dlt"] is None else final["dlt"] - base["dlt"],
        "libro_final": final["libro"],
        "dinero": {k: sum(v[k] for v in ver) for k in ("intentados", "aceptados", "rechazados", "perdidos", "duplicados")},
        "fotos": fotos,
    }
    SALIDA.mkdir(parents=True, exist_ok=True)
    (SALIDA / "carga.json").write_text(json.dumps(res, indent=1, ensure_ascii=False))
    log(f"RESULTADO carga: {res['dinero']} sanos_min={res['sanos_minimo_durante']}/{res['total']} reinicios={res['reinicios']}")


def tabla() -> None:
    print("| Caso | Recuperó solo | s hasta sanos | s hasta drenado | Reinicios | Perdidos | Duplicados | DLT nuevos | FALLIDO |")
    print("|---|---|---|---|---|---|---|---|---|")
    for a in sorted(SALIDA.glob("*.json"), key=lambda p: p.stat().st_mtime):
        r = json.loads(a.read_text())
        print(f"| {r['caso']} | {'sí' if r['recupero_solo'] else 'NO'} | {r['segundos_sanos']} | {r['segundos_drenado']} | "
              f"{sum(r['reinicios'].values())} | {r['dinero']['perdidos']} | {r['dinero']['duplicados']} | {r['dlt_nuevos']} | "
              f"{r['outbox_fallido_final']} |")


def main() -> int:
    args = sys.argv[1:]
    if not args:
        print(__doc__)
        return 2
    if args[0] == "base":
        print(json.dumps(foto("base"), indent=1, ensure_ascii=False))
    elif args[0] == "carga":
        carga(int(args[1]) if len(args) > 1 else 30)
    elif args[0] == "tabla":
        tabla()
    else:
        for nombre in args:
            romper, reponer, espera, durante = CASOS[nombre]
            try:
                correr_caso(nombre, romper, reponer, espera, durante)
            except Exception as ex:  # un caso que se rompe no oculta a los demas, pero queda dicho
                log(f"CASO {nombre} INTERRUMPIDO: {type(ex).__name__}: {str(ex)[:300]}")
                docker("start", infra("postgres"), infra("pgbouncer"), infra("redis"), infra("kafka"))
                docker("start", *apps())
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
