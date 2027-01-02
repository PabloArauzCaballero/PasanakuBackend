#!/usr/bin/env python3
"""
Lista los topicos de Kafka que los servicios publican: `aportaya.<tipo>` por cada tipo de evento del outbox.

    python3 scripts/listar_topicos.py                 # un topico por linea
    python3 scripts/listar_topicos.py --particiones   # `topico<TAB>particiones` (formato de despliegue/ensayos)

Por que existe (carril G, defecto hallado al levantar el stack real): el broker de TEST (despliegue/compose/base.yml) y el
del ensayo (despliegue/ensayos/arranque/infra.yml) arrancan con `KAFKA_AUTO_CREATE_TOPICS_ENABLE=false`, y nadie creaba los
topicos. Con el relevo del outbox funcionando, publicar a un topico inexistente bloquea el envio hasta su timeout y el evento
termina FALLIDO. Los topicos se provisionan EXPLICITOS: el relevo publica en `"aportaya." + tipo`
(`plataforma/comun-mensajeria/.../EnvelopeDeEvento.java`), y el tipo es `<esquema>.<hecho>`.

Se lee del codigo (literales con el esquema de un servicio como prefijo) y no de una tabla a mano: una tabla se olvida el
dia que alguien emite un evento nuevo. El resultado es un SUPERCONJUNTO inofensivo: crear un topico de mas no publica nada.

R12-01 (REV-12): ademas, por cada topico que algun `@KafkaListener` CONSUME (literal, arreglo o `topicPattern`, tambien por
constante), su cola muerta `<topico>.DLT`. Con `auto.create=false` y sin la DLT, el primer mensaje que falla DETIENE la
particion (la plataforma lo manda a la DLT al agotar los reintentos). `--sin-dlt` omite las DLT; `--consumidos` lista solo
los consumidos. Un oyente que no se sabe leer corta con error (salida 2). `scripts/test_listar_topicos.py` falla si aparece un `@KafkaListener` que este parser no sabe leer.
"""
import argparse
import pathlib
import re
import sys

R = pathlib.Path(__file__).resolve().parent.parent
SERVICIOS = R / "servicios"
sys.path.insert(0, str(R / "scripts"))
import registrar_esquemas  # noqa: E402


def esquemas() -> list[str]:
    return sorted(p.name.replace("-", "_") for p in SERVICIOS.iterdir() if p.is_dir())


def tipos_de_evento() -> set[str]:
    prefijos = "|".join(re.escape(e) for e in esquemas())
    # Un literal que termina en «_» es un prefijo para comparar (`startsWith`), no un tipo de evento.
    literal = re.compile(r'"((?:%s)\.[a-z](?:[a-z0-9_]*[a-z0-9])?)"' % prefijos)
    encontrados: set[str] = set()
    for servicio in SERVICIOS.iterdir():
        main = servicio / "src" / "main" / "java"
        if not main.is_dir():
            continue
        for archivo in main.rglob("*.java"):
            texto = archivo.read_text(encoding="utf-8", errors="replace")
            if "EventoDominio" not in texto and "Outbox" not in texto and "evento" not in texto.lower():
                continue
            encontrados.update(literal.findall(texto))
        # Tableros (CU-98): `PublicacionDeIndicadores` publica en `<esquema>.indicador_calculado` y en
        # `<esquema>.indicador_sin_valor`, tipos que se arman en
        # tiempo de ejecucion y NO aparece como literal. Todo servicio que declara un calculador lo publica.
        if any("implements CalculadorDeIndicadores" in a.read_text(encoding="utf-8", errors="replace")
               for a in main.rglob("*.java")):
            encontrados.add(servicio.name.replace("-", "_") + ".indicador_calculado")
            encontrados.add(servicio.name.replace("-", "_") + ".indicador_sin_valor")
    # Una columna o una tabla tambien es `esquema.nombre` entre comillas (p. ej. "aportes.obligacion_aporte" en SQL):
    # se descartan los que solo aparecen como identificador de tabla del esquema del propio servicio.
    # R12-16 (REV-12): tampoco son eventos los NOMBRES DE CONSUMIDOR y las MARCAS de `evento_consumido`
    # (`Consumidos.registrar(dsl, id, "<nombre>")`); si el mismo literal ademas se emite, se conserva.
    # Lo que de verdad se emite, resuelto sitio por sitio: hay eventos cuyo prefijo no es un servicio (cumplimiento emite
    # `seguridad.*`, `riesgo.*` y `plan.*`) y no los encuentra la busqueda por esquema.
    emitidos = {tipo for sitio in registrar_esquemas.sitios()[0] for tipo, _ in sitio["tipos"]}
    return (encontrados - (nombres_de_consumidor() - emitidos_literal())) | emitidos


_CONSTANTE_CONSUMIDOR = re.compile(r'\b(?:CONSUMIDOR|MARCA)[A-Z0-9_]*\s*=\s*"([a-z][a-z0-9_-]*\.[a-z][a-z0-9_-]*)"')
_REGISTRO_LITERAL = re.compile(r'\b(?:registrar|pagoVisto)\(\s*[^,()]+,\s*[^,()]+,\s*"([a-z][a-z0-9_-]*\.[a-z][a-z0-9_-]*)"\s*\)')
_EMITIDO_LITERAL = re.compile(r'new EventoDominio\(\s*"([a-z_]+\.[a-z_]+)"')


def _fuentes_main():
    for servicio in SERVICIOS.iterdir():
        main = servicio / "src" / "main" / "java"
        if main.is_dir():
            for archivo in main.rglob("*.java"):
                yield archivo.read_text(encoding="utf-8", errors="replace")


def nombres_de_consumidor() -> set[str]:
    """Literales que nombran a un consumidor o una marca de `evento_consumido`: no son tipos de evento."""
    nombres: set[str] = set()
    for texto in _fuentes_main():
        nombres.update(_CONSTANTE_CONSUMIDOR.findall(texto))
        nombres.update(_REGISTRO_LITERAL.findall(texto))
    return nombres


def emitidos_literal() -> set[str]:
    return {t for texto in _fuentes_main() for t in _EMITIDO_LITERAL.findall(texto)}


SUFIJO_DLT = ".DLT"
_OYENTE = re.compile(r"@KafkaListener\s*\((.*?)\)\s*(?:public|void|protected|private|static|\w+\s+\w+\s*\()", re.S)


def _java(texto: str) -> str:
    r"""Desescapa un literal de Java lo justo para un nombre de topico o una regex ("\\." -> "\.")."""
    return texto.encode("utf-8").decode("unicode_escape")


_CONSTANTE = re.compile(r"\bString\s+([A-Z_][A-Z0-9_]*)\s*=\s*([^;]+);", re.S)
_PIEZA = re.compile(r'\s*(?:"((?:[^"\\]|\\.)*)"|(?:([A-Za-z_]\w*)\.)?([A-Z_][A-Z0-9_]*))\s*')


def constantes() -> dict[str, dict[str, str]]:
    """Clase -> nombre -> expresion, de cada `String X = ...;` de src/main."""
    todas: dict[str, dict[str, str]] = {}
    for raiz in (SERVICIOS, R / "plataforma"):
        for archivo in raiz.rglob("*.java"):
            if "/src/main/" in archivo.as_posix():
                texto = archivo.read_text(encoding="utf-8", errors="replace")
                todas.setdefault(archivo.stem, {}).update(_CONSTANTE.findall(texto))
    return todas


def resolver(expresion: str, clase: str, todas: dict[str, dict[str, str]], saltos: int = 0) -> str | None:
    """El texto de `"literal"`, `CONSTANTE`, `Clase.CONSTANTE` o su suma con `+`. None si no se puede leer entero."""
    if saltos > 5:
        return None
    partes, i = [], 0
    while True:
        m = _PIEZA.match(expresion, i)
        if not m:
            return None
        if m.group(1) is not None:
            partes.append(_java(m.group(1)))
        else:
            duena = m.group(2) or clase
            valor = todas.get(duena, {}).get(m.group(3))
            texto = resolver(valor, duena, todas, saltos + 1) if valor is not None else None
            if texto is None:
                return None
            partes.append(texto)
        i = m.end()
        if i == len(expresion):
            return "".join(partes)
        if expresion[i] != "+":
            return None
        i += 1


def leer_atributo(cuerpo: str, nombre: str) -> list[str]:
    """Las expresiones de `nombre = x` o `nombre = {x, y}` en el cuerpo de la anotacion. Vacio si no esta."""
    m = re.search(r"\b%s\s*=\s*" % nombre, cuerpo)
    if not m:
        return []
    expresiones, actual, comillas, i = [], "", False, m.end()
    arreglo = cuerpo[i:i + 1] == "{"
    i += arreglo
    while i < len(cuerpo):
        c = cuerpo[i]
        if c == "\\" and comillas:
            actual, i = actual + cuerpo[i:i + 2], i + 2
            continue
        if c == '"':
            comillas = not comillas
        if not comillas and (c == "," or (arreglo and c == "}")):
            expresiones.append(actual.strip())
            actual = ""
            if c == "}" or not arreglo:
                break
        else:
            actual += c
        i += 1
    if actual.strip():
        expresiones.append(actual.strip())
    return [e for e in expresiones if e]


def oyentes() -> list[dict]:
    """Cada @KafkaListener de src/main: archivo, topicos, patrones y lo que no se pudo leer (`ilegibles`)."""
    hallados = []
    todas = constantes()
    for raiz in (SERVICIOS, R / "plataforma"):
        for archivo in raiz.rglob("*.java"):
            if "/src/main/" not in archivo.as_posix():
                continue
            texto = archivo.read_text(encoding="utf-8", errors="replace")
            if "@KafkaListener(" not in texto:
                continue
            sin_comentarios = re.sub(r"//[^\n]*", "", texto)
            for m in _OYENTE.finditer(sin_comentarios):
                leido = {"archivo": archivo.relative_to(R).as_posix(), "topicos": [], "patrones": [], "ilegibles": [],
                         "cuerpo": m.group(1)}
                for atributo, destino in (("topics", "topicos"), ("topicPattern", "patrones")):
                    for expresion in leer_atributo(m.group(1), atributo):
                        valor = resolver(expresion, archivo.stem, todas)
                        leido["ilegibles" if valor is None else destino].append(expresion if valor is None else valor)
                if not (leido["topicos"] or leido["patrones"] or leido["ilegibles"]):
                    leido["ilegibles"].append("sin topics ni topicPattern")
                hallados.append(leido)
    return hallados


_DESDE_DONDE = re.compile(r"auto\.offset\.reset\s*[=:]\s*(\w+)")


def _del_yml(texto: str) -> str | None:
    """`spring.kafka.consumer.auto-offset-reset` de un application.yml, por sangria (sin dependencias: corre con `-I`)."""
    camino: list[tuple[int, str]] = []
    for linea in texto.splitlines():
        m = re.match(r"^( *)([\w.-]+):\s*([^#]*)", linea)
        if not m:
            continue
        sangria = len(m.group(1))
        camino = [(n, c) for n, c in camino if n < sangria] + [(sangria, m.group(2))]
        if ".".join(c for _, c in camino) == "spring.kafka.consumer.auto-offset-reset":
            return m.group(3).strip().strip("\"'") or None
    return None


def sin_punto_de_partida() -> list[str]:
    """Los @KafkaListener que no declaran desde donde lee un grupo nuevo: ni en `properties` ni en su application.yml.

    Sin declararlo vale el `latest` de Kafka: la primera vez que se enciende, el servicio pierde lo ya publicado.
    """
    faltan = []
    for o in oyentes():
        if _DESDE_DONDE.search(o["cuerpo"]):
            continue
        servicio = (R / o["archivo"]).parents
        main = next((p for p in servicio if p.name == "main"), None)
        yml = main / "resources" / "application.yml" if main else None
        valor = _del_yml(yml.read_text(encoding="utf-8")) if yml and yml.is_file() else None
        if valor != "earliest":
            faltan.append(f"{o['archivo']}: lee {o['topicos'] or o['patrones']} y su application.yml dice "
                          f"{valor or 'nada'} (se espera spring.kafka.consumer.auto-offset-reset: earliest)")
    return faltan


def consumidos(publicados: set[str]) -> set[str]:
    resultado: set[str] = set()
    for o in oyentes():
        resultado.update(o["topicos"])
        for patron in o["patrones"]:
            resultado.update(t for t in publicados if re.fullmatch(patron, t))
    return {t for t in resultado if not t.endswith(SUFIJO_DLT)}


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--particiones", action="store_true", help="agrega la cantidad de particiones (1)")
    ap.add_argument("--sin-dlt", action="store_true", help="omite las colas muertas <topico>.DLT")
    ap.add_argument("--consumidos", action="store_true", help="lista solo los topicos que algun @KafkaListener consume")
    args = ap.parse_args()
    publicados = {"aportaya." + t for t in tipos_de_evento()}
    if not publicados:
        print("listar_topicos: no encontre ningun tipo de evento", file=sys.stderr)
        return 1
    # Un oyente que no se sabe leer es una cola muerta que no se crea: se corta aca, no se omite.
    ilegibles = [f"{o['archivo']}: {x}" for o in oyentes() for x in o["ilegibles"]]
    if ilegibles:
        print("listar_topicos: no se que topico escucha:\n  " + "\n  ".join(ilegibles), file=sys.stderr)
        return 2
    escuchados = consumidos(publicados)
    if args.consumidos:
        topicos = sorted(escuchados)
    else:
        topicos = sorted(publicados | escuchados)
        if not args.sin_dlt:
            topicos += sorted(t + SUFIJO_DLT for t in escuchados)
    for t in topicos:
        print(f"{t}\t1" if args.particiones else t)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
