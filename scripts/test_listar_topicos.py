#!/usr/bin/env python3
"""R12-01 (REV-12) · cada topico que un @KafkaListener consume sale de `listar_topicos.py` con su `<topico>.DLT`.

    python3 -I scripts/test_listar_topicos.py

Falla (exit 1) si:
  * aparece un `@KafkaListener` en src/main del que el parser no puede sacar ni un topico ni un patron (forma nueva que
    `listar_topicos.oyentes()` no sabe leer: hay que ensenarle, no ignorarlo);
  * un `topicPattern` no coincide con ningun topico publicado (el patron o la lista estan mal);
  * un topico consumido no tiene su DLT en la salida por omision, o `--sin-dlt` deja alguna;
  * un `@KafkaListener` no declara desde donde lee un grupo nuevo (`auto-offset-reset`): con el `latest` de Kafka, encender el
    servicio por primera vez pierde lo publicado antes. Se admite otro valor solo escrito en el propio oyente (`properties`);
  * R12-16: sale un topico que es en realidad un nombre de consumidor o una marca de `evento_consumido`
    (p. ej. `aportaya.notificaciones.pago_cobrado_visto`), o se pierde un evento real del mismo servicio.
Con el broker de TEST (`auto.create=false`), una DLT que falta detiene la particion al primer mensaje fallido.
"""
import pathlib
import re
import subprocess
import sys

R = pathlib.Path(__file__).resolve().parent.parent
sys.path.insert(0, str(R / "scripts"))
import listar_topicos as lt  # noqa: E402


def salida(*args: str) -> list[str]:
    r = subprocess.run([sys.executable, "-I", str(R / "scripts/listar_topicos.py"), *args],
                       capture_output=True, text=True, check=True)
    return r.stdout.split()


def main() -> int:
    fallas = []
    anotaciones = 0
    for raiz in (R / "servicios", R / "plataforma"):
        for a in raiz.rglob("*.java"):
            if "/src/main/" in a.as_posix():
                texto = re.sub(r"//[^\n]*", "", a.read_text(encoding="utf-8", errors="replace"))
                anotaciones += len(re.findall(r"@KafkaListener\s*\(", texto))
    oyentes = lt.oyentes()
    if len(oyentes) != anotaciones:
        fallas.append(f"hay {anotaciones} @KafkaListener y el parser leyo {len(oyentes)}")
    for o in oyentes:
        for x in o["ilegibles"]:
            fallas.append(f"{o['archivo']}: @KafkaListener con un topico que no se puede leer: {x}")
    if fallas:  # el guion corta ante lo mismo: no hay lista que revisar
        print("\n".join("FALLA · " + f for f in fallas))
        return 1
    fallas += lt.sin_punto_de_partida()
    for texto, esperado in (("spring:\n  kafka:\n    consumer:\n      auto-offset-reset: earliest  # nota\n", "earliest"),
                            ("spring:\n  kafka:\n    consumer:\n      group-id: x\n", None),
                            ("otro:\n  kafka:\n    consumer:\n      auto-offset-reset: earliest\n", None),
                            ("spring:\n  kafka:\n    # auto-offset-reset: earliest\n", None)):
        if lt._del_yml(texto) != esperado:
            fallas.append(f"_del_yml leyo {lt._del_yml(texto)!r} y se esperaba {esperado!r}")
    publicados = {"aportaya." + t for t in lt.tipos_de_evento()}
    for o in oyentes:
        for p in o["patrones"]:
            if not any(re.fullmatch(p, t) for t in publicados):
                fallas.append(f"{o['archivo']}: el patron {p!r} no coincide con ningun topico publicado")
    todos = set(salida())
    consumidos = set(salida("--consumidos"))
    if not consumidos:
        fallas.append("ningun topico consumido")
    for t in sorted(consumidos):
        if t + lt.SUFIJO_DLT not in todos:
            fallas.append(f"{t}: consumido y sin {t}{lt.SUFIJO_DLT}")
        if t not in todos:
            fallas.append(f"{t}: consumido y no se crea")
    if any(t.endswith(lt.SUFIJO_DLT) for t in salida("--sin-dlt")):
        fallas.append("--sin-dlt deja colas muertas")
    # El lector, forma por forma: correcto, limite (referencia a otra clase, arreglo mixto) e invalido (no adivina).
    k = {"A": {"TEMA": '"aportaya." + TIPO', "TIPO": '"x.uno"', "CICLO": "CICLO"}, "B": {"T": '"aportaya." + A.TIPO'}}
    for expresion, esperado in (('"aportaya.x.uno"', "aportaya.x.uno"), ("TEMA", "aportaya.x.uno"), ("B.T", "aportaya.x.uno"),
                                ("NO_ESTA", None), ("CICLO", None), ("tema()", None), ('"a" + tema()', None)):
        if lt.resolver(expresion, "A", k) != esperado:
            fallas.append(f"resolver({expresion!r}) dio {lt.resolver(expresion, 'A', k)!r}, se esperaba {esperado!r}")
    for cuerpo, esperado in (('topics = {TEMA, "a,b"}, groupId = "g"', ["TEMA", '"a,b"']), ('groupId = "g", topics = TEMA', ["TEMA"]),
                             ('groupId = "topics"', [])):
        if lt.leer_atributo(cuerpo, "topics") != esperado:
            fallas.append(f"leer_atributo({cuerpo!r}) dio {lt.leer_atributo(cuerpo, 'topics')!r}")
    # Casos conocidos (uno literal, uno de arreglo, uno de patron por constante, uno de patron literal) y los tres que
    # escuchan por constante: sin su DLT, un mensaje que falla detiene el chat en vivo y los avisos.
    for esperado in ("aportaya.aportes.aporte_cobrado.DLT", "aportaya.entregas.desembolso_acreditado.DLT",
                     "aportaya.identidad.rol_asignado.DLT", "aportaya.grupos.indicador_calculado.DLT",
                     "aportaya.grupos.indicador_sin_valor.DLT",
                     # por constante del mismo archivo, por suma y por constante de otra clase
                     "aportaya.conversaciones.evento_publicado.DLT", "aportaya.conversaciones.mensaje_recibido.DLT",
                     "aportaya.identidad.aviso_de_acceso_solicitado.DLT"):
        if esperado not in todos:
            fallas.append(f"falta {esperado}")
    # Todo lo que se emite tiene topico, aunque su prefijo no sea un servicio: sin el, el relevo reintenta para siempre.
    for sitio in lt.registrar_esquemas.sitios()[0]:
        for tipo, _ in sitio["tipos"]:
            if "aportaya." + tipo not in todos:
                fallas.append(f"{sitio['cita']}: emite {tipo} y su topico no se crea")
    # Un prefijo que alguien compara con `startsWith` no es un evento: no se crea su topico.
    for t in sorted(todos):
        if t.removesuffix(lt.SUFIJO_DLT).endswith("_"):
            fallas.append(f"{t}: es un prefijo, no un topico")
    # R12-16: nombres de consumidor y marcas no son topicos; los eventos reales de notificaciones siguen.
    nombres = lt.nombres_de_consumidor()
    for n in ("notificaciones.aporte_cobrado", "notificaciones.aporte_aplicado",
              "notificaciones.aporte_no_aplicado", "notificaciones.pago_cobrado_visto"):
        if n not in nombres:
            fallas.append(f"{n}: no se reconoce como nombre de consumidor/marca")
    for n in sorted(nombres - lt.emitidos_literal()):
        if "aportaya." + n in todos:
            fallas.append(f"aportaya.{n}: es un nombre de consumidor/marca y sale como topico")
    for real in ("aportaya.notificaciones.notificacion_encolada", "aportaya.notificaciones.notificacion_reprogramada",
                 "aportaya.notificaciones.notificacion_suprimida"):
        if real not in todos:
            fallas.append(f"falta el evento real {real}")
    print(f"@KafkaListener: {anotaciones} · consumidos: {len(consumidos)} · DLT: "
          f"{sum(t.endswith(lt.SUFIJO_DLT) for t in todos)} · total: {len(todos)}")
    for f in fallas:
        print("FALLA ·", f)
    print("OK" if not fallas else f"{len(fallas)} FALLAS")
    return 1 if fallas else 0


if __name__ == "__main__":
    raise SystemExit(main())
