#!/usr/bin/env python3
"""
Verifica que el codigo cubra la especificacion, caso de uso por caso de uso.

    python3 scripts/verificar_criterios.py            (desde la raiz)
    python3 scripts/verificar_criterios.py --servicio tarifas

Convierte en mecanica la definicion que hasta ahora era prosa: "un CU cuenta como
implementado cuando todos sus criterios de aceptacion tienen su prueba con el mismo
nombre". Deja de ser una afirmacion de quien escribe el informe.

Compara, para cada caso de uso YA IMPLEMENTADO (existe su clase en servicios/):

  1. cada bloque `gherkin` de la boveda        -> una prueba con el mismo nombre
  2. cada R-XXX-nn citado por el caso de uso   -> una prueba de RECHAZO
  3. cada codigo AP-CU<NN>-<nn> del caso       -> declarado en el OpenAPI del servicio

Un caso de uso sin clase en servicios/ se reporta como PENDIENTE y no falla: el
gate es sobre lo que se declara terminado, no sobre lo que falta por hacer.

Devuelve 1 si algo falla, para usarlo como paso del CI.
"""
import argparse
import pathlib
import re
import sys

sys.path.insert(0, str(pathlib.Path(__file__).parent))
import codigos_de_error  # noqa: E402
from modelo import escenarios_gherkin  # noqa: E402  — UNA sola definicion

# Estos informes se imprimen con acentos, flechas y el punto medio. En Windows la
# consola entrega stdout en cp1252 y el gate muere con UnicodeEncodeError antes de
# decir si algo falla — en tres de las cinco maquinas del parque.
if hasattr(sys.stdout, "reconfigure"):
    sys.stdout.reconfigure(encoding="utf-8")


R = pathlib.Path(__file__).resolve().parent.parent
CU_DIR = R / "docs/CasosDeUso"
SERVICIOS = R / "servicios"

# Un caso de uso vive en el servicio que lo expone. El mapa es el mismo que usa
# la cabecera "## Contrato · `openapi/<servicio>.yaml`" de cada CU, asi que se
# LEE de ahi en vez de duplicarlo: si el CU cambia de servicio, esto lo sigue.
RE_CONTRATO = re.compile(r"^## Contrato · `openapi/([\w-]+)\.yaml`", re.M)


def cu_num(p):
    return re.match(r"CU-(\d+)", p.stem).group(1)





def normalizar(s):
    """Compara nombres ignorando lo que no cambia el significado."""
    s = s.lower().strip()
    s = re.sub(r"[^\w\s]", " ", s)
    return re.sub(r"\s+", " ", s)


def es_del_cu(archivo, nn):
    """True si el archivo es del CU `nn` y no de otro que empieza igual (CU14 vs CU148)."""
    return re.match(rf"CU{nn}(?!\d)", archivo.name) is not None


def pruebas_de(servicio, nn):
    """Nombres declarados en @DisplayName dentro de las pruebas del CU."""
    d = SERVICIOS / servicio / "src/test/java"
    if not d.exists():
        return None, [], ""
    # `CU14*` tambien encuentra CU140…CU149: el numero se compara entero.
    archivos = [f for f in d.rglob(f"CU{nn}*Test.java") if es_del_cu(f, nn)]
    if not archivos:
        return None, [], ""
    texto = "\n".join(f.read_text(encoding="utf-8") for f in archivos)
    return archivos, nombres_de_display(texto), texto


# El formateador parte `@DisplayName("texto muy largo")` en varias lineas y a veces
# concatena literales. Sin tolerarlo, el gate de formato y el de criterios se
# contradicen: nuevo_cu.py genera la prueba, spotless la reformatea, y este
# verificador la da por ausente. Le habria pasado a los cinco carriles el primer dia.
RE_DISPLAY = re.compile(r'@DisplayName\(\s*((?:"(?:[^"\\]|\\.)*"\s*\+?\s*)+)\)')
RE_LITERAL = re.compile(r'"((?:[^"\\]|\\.)*)"')


def nombres_de_display(texto):
    """Los @DisplayName del archivo, ya rearmados si venian partidos."""
    return ["".join(RE_LITERAL.findall(bloque)) for bloque in RE_DISPLAY.findall(texto)]


def clase_de_aplicacion(servicio, nn):
    d = SERVICIOS / servicio / "src/main/java"
    if not d.exists():
        return None
    hits = [f for f in d.rglob(f"CU{nn}*.java") if es_del_cu(f, nn)]
    return hits[0] if hits else None


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--servicio", help="verificar solo este servicio")
    args = ap.parse_args()

    fallas, pendientes, verificados = [], [], 0

    for p in sorted(CU_DIR.glob("CU-*.md")):
        texto = p.read_text(encoding="utf-8")
        # H4.S3.M4: un caso de uso puede cruzar servicios (CU-01: el alta en identidad, el
        # expediente en kyc). Cada servicio que expone una parte declara su propia cabecera
        # "## Contrato"; el primero es el dueno del caso (el que decide si esta implementado)
        # y las pruebas y los codigos de error se buscan en todos. Con una sola cabecera,
        # el comportamiento es el de siempre.
        contratos = RE_CONTRATO.findall(texto)
        if not contratos:
            fallas.append(f"{p.stem}: sin cabecera '## Contrato · `openapi/<servicio>.yaml`'")
            continue
        servicio, nn = contratos[0], cu_num(p)
        if args.servicio and args.servicio not in contratos:
            continue
        if clase_de_aplicacion(servicio, nn) is None:
            pendientes.append(f"CU-{nn} ({servicio})")
            continue
        verificados += 1
        etiqueta = f"CU-{nn} · {servicio}"
        archivos, nombres, cuerpo = [], [], ""
        for s_ in contratos:
            a_, n_, c_ = pruebas_de(s_, nn)
            if a_:
                archivos += a_
                nombres += n_
                cuerpo += "\n" + c_
        if not archivos:
            fallas.append(f"{etiqueta}: implementado, sin archivo CU{nn}*Test.java")
            continue
        vistos = {normalizar(n) for n in nombres}
        # 1 · un criterio de aceptacion, una prueba con el mismo nombre
        for esc in escenarios_gherkin(texto):
            if normalizar(esc) not in vistos:
                fallas.append(f"{etiqueta}: criterio sin prueba — «{esc}»")
        # ... y ninguna prueba que no corresponda a un criterio: o sobra, o el
        # criterio se cambio en el codigo y no en la boveda, que es peor.
        esperados = {normalizar(e) for e in escenarios_gherkin(texto)}
        for n in nombres:
            if normalizar(n) not in esperados and not n.lower().startswith(
                    ("rechaza", "reintento", "concurrencia", "cuadre", "compensa",
                     "evento duplicado", "fuera de orden", "rls")):
                fallas.append(f"{etiqueta}: prueba sin criterio en la boveda — «{n}»")
        # 2 · cada restriccion citada, con su prueba de rechazo
        for r in sorted(set(re.findall(r"(?<![A-Za-z])R-[A-Z]{2,4}-\d{2}", texto))):
            if r not in cuerpo:
                fallas.append(f"{etiqueta}: {r} citado sin prueba de rechazo")
        # 3 · cada codigo de error, declarado en el contrato (en el de alguno de sus servicios)
        specs = [SERVICIOS / s_ / f"src/main/resources/openapi/{s_}.yaml" for s_ in contratos]
        specs = [y.read_text(encoding="utf-8") for y in specs if y.exists()]
        if specs:
            for c in sorted(set(re.findall(rf"AP-CU{int(nn)}-\d+", texto))):
                if not any(c in spec for spec in specs):
                    fallas.append(f"{etiqueta}: {c} no declarado en openapi/{'.yaml ni openapi/'.join(contratos)}.yaml")
    # 4 · un codigo publicado no cambia de significado (los contratos y las fichas, todos juntos)
    if not args.servicio:
        fallas += codigos_de_error.fallas()
    print(f"casos de uso implementados y verificados: {verificados}")
    if pendientes:
        print(f"pendientes de implementar ({len(pendientes)}): "
              + ", ".join(pendientes[:8]) + (" …" if len(pendientes) > 8 else ""))
    if fallas:
        print(f"\n{len(fallas)} FALLAS:")
        for f in fallas:
            print(f"  - {f}")
        return 1
    print("Sin divergencias entre la boveda y el codigo.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
