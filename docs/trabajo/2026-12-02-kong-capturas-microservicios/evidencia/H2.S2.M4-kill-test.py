#!/usr/bin/env python3
"""Kill-test ampliado de H2.S2.M4: ninguna referencia viva a una ruta vieja de la raíz.

Uso (desde la raíz del repo):
    python3 docs/trabajo/2026-12-02-kong-capturas-microservicios/evidencia/H2.S2.M4-kill-test.py
    python3 .../H2.S2.M4-kill-test.py --simular-infra   # F2 como si despliegue/ ya estuviera en infra/

Hoy (antes de H2.S2) TIENE que fallar (exit 1) y nombrar cada caso testigo. Despues de H2.S2 tiene que
dar exit 0: cero lineas en la parte A fuera de docs historicos y de las excepciones de contenedor, y
todas las lineas de la parte B resolviendo a la raiz.

Parte A: rutas que NOMBRAN una carpeta que se mueve (con barra, sin barra, desde variable, relativas,
         ancladas, COPY, `cd`/`working-directory`/`-f` y lineas propias).
Parte B (F2): lineas DENTRO de una carpeta que se mueve que calculan la raiz subiendo niveles
         (`../..`, `.parent.parent`). No se pueden contar por grep: se comprueba que los niveles que
         suben sean iguales a la profundidad del directorio del archivo.
Solo lectura.
"""
import re
import subprocess
import sys

N = "(planes|entregables|evidencia|despliegue|bd|sql|seeders|carga|tools)"
P = r"(^|[^/[:alnum:]_.-])"
PATRONES_A = {
    "con barra": P + N + "/",
    "PROGRESO/PENDIENTES": r"(^|[^/[:alnum:]_.-])(PROGRESO|PENDIENTES)\.md",
    "Gradle :bd": r"(:bd([^[:alnum:]_-]|$)|(^|[^[:alnum:]_/.:-])bd:[[:alpha:]])",
    "nombre suelto": r"""(resolve\(|Path\(|Path\.of\(|Paths\.get\(|/ *)["']""" + N + r"""["']""",
    "desde variable": r"(\$[{]?[[:alnum:]_]+[}]?|[{][[:alnum:]_]+[}]|\))/" + N + r"([^[:alnum:]_-]|$)",
    "relativa ../": r"\.\./" + N + r"([^[:alnum:]_-]|$)",
    "anclada /x/": r"""(^|[[:space:]"'`(])/""" + N + r"(/|[[:space:]]|$)",
    "COPY/ADD": r"(COPY|ADD)[[:space:]](.*[[:space:]])?" + N + r"([[:space:]]|$)",
    "cd/working-directory/-f": r"""(cd|pushd|working-directory:|-f|--file|-C)[[:space:]]+["']?(\./)?""" + N + r"""([[:space:]"'&;)]|$)""",
    "linea propia": r"^[[:space:]]*!?/?" + N + r"/?[[:space:]]*$",
}
# Lo que no se reescribe nunca: docs historicos y evidencia de la raiz (que se mueve a docs/).
HISTORICO = ("docs/trabajo/", "evidencia/", "docs/evidencia/")
# Rutas DENTRO de un contenedor o claves de JSON: no son rutas del repo.
CONTENEDOR = re.compile(r'(-f /sql/|"/sql/aplicar|[[:space:]]/sql$|COPY \S+ /sql\b|:/repo/sql|"/carga)'
                        .replace("[[:space:]]", r"\s"))

# Casos testigo: cada uno TIENE que aparecer hoy. Si uno no aparece, el kill-test esta ciego.
TESTIGOS = [
    ("F1 cd sql en ci.yml", ".github/workflows/ci.yml", r"cd sql &&"),
    ("F2 compose ../..", "despliegue/compose/base.yml", r"\.\./\.\."),
    ("F2 crear-topicos ../..", "despliegue/host/crear-topicos.sh", r"/\.\./\.\."),
    ("resolve(\"sql\") raiz por carpeta", "plataforma/comun-pruebas/src/main/java/bo/aportaya/plataforma/pruebas/BaseDePrueba.java", r'resolve\("sql"\)'),
    ("Path.of(\"seeders\")", "servicios/identidad/src/test/java/bo/aportaya/identidad/SegregacionDeFuncionesTest.java", r'Path\.of\("seeders"'),
    ("COPY bd bd", "despliegue/Dockerfile", r"COPY bd bd"),
    ("CODEOWNERS /sql/", ".github/CODEOWNERS", r"^/sql/"),
    ("$RAIZ/evidencia", "despliegue/ensayos/arranque/lib.sh", r"\$RAIZ/evidencia"),
]

MOVIDAS = ["despliegue", "bd", "sql", "seeders", "carga", "tools", "planes", "entregables",
           # destinos, para que la parte B siga viendo estos archivos despues de H2.S2
           "infra", "docs/planes", "docs/entregables", "herramientas"]
SUBE = re.compile(r"((?:\.\./)+\.\.|(?:\.\./)+|(?:\.parent){2,}|\.\./\.\.)")


def py(regex):
    """Traduce las clases POSIX del ERE de git grep a la sintaxis de `re`."""
    for a, b in (("[:alnum:]", "A-Za-z0-9"), ("[:alpha:]", "A-Za-z"), ("[:space:]", "\\s")):
        regex = regex.replace(a, b)
    return regex


def git(*args):
    return subprocess.run(["git", *args], capture_output=True, text=True).stdout.splitlines()


def parte_a():
    vivas, historicas, contenedor = [], 0, []
    vistas = set()
    for nombre, regex in PATRONES_A.items():
        for linea in git("grep", "-n", "-I", "-E", regex, "--", ".", ":!docs/trabajo/2026-12-02-kong-capturas-microservicios"):
            ruta, nro, texto = linea.split(":", 2)
            if (ruta, nro) in vistas:
                continue
            vistas.add((ruta, nro))
            if ruta.startswith(HISTORICO):
                historicas += 1
            elif CONTENEDOR.search(texto) and not re.search(py(regex), CONTENEDOR.sub(" ", texto)):
                # Solo se excluye si, quitando el fragmento de contenedor, ya no queda ruta del repo
                # (p. ej. `-v "$REPO/sql:/repo/sql:ro"` sigue contando por `$REPO/sql`).
                contenedor.append(f"{ruta}:{nro}")
            else:
                vivas.append((nombre, ruta, nro, texto.strip()))
    return vivas, historicas, contenedor


def niveles(texto):
    """Niveles que sube la expresion, desde el directorio del archivo."""
    m = re.search(r"((?:\.parent)+)", texto)
    if m and "__file__" in texto:
        return m.group(1).count(".parent") - 1  # el primer .parent es el directorio del archivo
    m = re.search(r"((?:\.\./)*\.\.)(?=[/\"':\s]|$)", texto)
    return m.group(1).count("..") if m else None


def parte_b(prefijo):
    filas = []
    for linea in git("grep", "-n", "-I", "-E", r"(\.\./\.\.|parent\.parent|parents\[[0-9]\])", "--", *[m for m in MOVIDAS if __import__("os").path.exists(m)]):
        ruta, nro, texto = linea.split(":", 2)
        if ruta.endswith(".md"):
            continue
        nueva = (prefijo + ruta) if prefijo and ruta.split("/")[0] in ("despliegue", "bd", "sql", "seeders", "carga") else ruta
        profundidad = nueva.count("/")  # componentes del directorio del archivo
        sube = niveles(texto)
        ok = sube == profundidad
        filas.append((ok, ruta, nro, sube, profundidad, texto.strip()[:90]))
    return filas


def main():
    prefijo = "infra/" if "--simular-infra" in sys.argv else ""
    vivas, historicas, contenedor = parte_a()
    print(f"== Parte A: referencias vivas a rutas viejas = {len(vivas)} "
          f"(historicas excluidas: {historicas}; rutas de contenedor excluidas: {len(contenedor)})")
    por = {}
    for nombre, *_ in vivas:
        por[nombre] = por.get(nombre, 0) + 1
    for k, v in sorted(por.items()):
        print(f"   {k}: {v}")
    print("   contenedor (no se reescriben): " + ", ".join(contenedor))

    filas = parte_b(prefijo)
    malas = [f for f in filas if not f[0]]
    print(f"\n== Parte B (F2){' simulando infra/' if prefijo else ''}: {len(filas)} lineas suben niveles, "
          f"{len(malas)} NO llegan a la raiz")
    for ok, ruta, nro, sube, prof, texto in filas:
        print(f"   {'OK ' if ok else 'MAL'} {ruta}:{nro} sube={sube} profundidad={prof}  {texto}")

    print("\n== Casos testigo (tienen que aparecer hoy)")
    textos = {(r, n): t for _, r, n, t in vivas}
    textos.update({(r, n): t for _, r, n, _, _, t in filas})
    ciegos = 0
    for nombre, ruta, regex in TESTIGOS:
        hits = [f"{r}:{n}" for (r, n), t in textos.items() if r == ruta and re.search(regex, t)]
        en_b = [f"{r}:{n}" for _, r, n, *_ in filas if r == ruta]
        encontrado = hits or (en_b if nombre.startswith("F2") else [])
        ciegos += not encontrado
        print(f"   {'ENCONTRADO' if encontrado else 'CIEGO     '} {nombre}: {', '.join(encontrado)}")

    print(f"\nRESULTADO: parteA={len(vivas)} parteB_mal={len(malas)} testigos_ciegos={ciegos}")
    sys.exit(0 if not vivas and not malas else 1)


if __name__ == "__main__":
    main()
