"""Saca de la guia los comandos marcados con <!-- pase: etapas | criterio --> y los deja en una carpeta, uno por archivo.

    python3 extraer.py GUIA-DEL-PASE.md <carpeta>

Asi la guia es la unica copia de cada comando. Falla si una marca no tiene su bloque o si un bloque no es bash valido.
"""
import pathlib, re, subprocess, sys

lineas = pathlib.Path(sys.argv[1]).read_text().split("\n")
destino = pathlib.Path(sys.argv[2])
destino.mkdir(parents=True, exist_ok=True)
titulo, negrita, marca, n = "", "", None, 0
indice, funciones = [], []


def valido(texto):
    return subprocess.run(["bash", "-n"], input=texto, text=True, capture_output=True)


def sacar_funciones(cuerpo):
    """Toda funcion definida al principio de una linea: desde su nombre hasta la primera linea en que ya es bash valido."""
    i = 0
    while i < len(cuerpo):
        if re.match(r"[a-z_0-9]+\(\) *[({]", cuerpo[i]):
            for j in range(i, len(cuerpo)):
                trozo = "\n".join(cuerpo[i : j + 1])
                r = valido(trozo)
                if r.returncode == 0 and "here-document" not in r.stderr:
                    # Una funcion de una sola linea puede tener algo detras: ahi se corta en su cierre.
                    funciones.append(trozo)
                    i = j
                    break
            else:
                sys.exit(f"no se pudo leer la funcion: {cuerpo[i][:60]}")
        i += 1


i = 0
while i < len(lineas):
    l = lineas[i]
    if m := re.match(r"#{2,3} (.*)", l):
        titulo, negrita = m[1], ""
    elif m := re.match(r"\s*(?:[-*]|\d+\.)?\s*(?:\[ \] )?\*\*(.+?)\*\*", l):
        negrita = m[1].rstrip(".:")
    if m := re.match(r"\s*<!-- pase: (.*) -->$", l):
        marca = [p.strip() for p in m[1].split(" | ")]
        if not re.match(r"\s*```bash$", lineas[i + 1]):
            sys.exit(f"linea {i + 1}: la marca no tiene su bloque")
    if m := re.match(r"(\s*)```bash$", l):
        sangria, inicio, cuerpo = m[1], i + 1, []
        i += 1
        while lineas[i].strip() != "```":
            cuerpo.append(lineas[i].removeprefix(sangria))
            i += 1
        if (r := valido("\n".join(cuerpo))).returncode:
            sys.exit(f"linea {inicio}: no es bash valido\n{r.stderr}")
        sacar_funciones(cuerpo)
        if marca:
            n += 1
            (destino / f"{n:03}.sh").write_text("\n".join(cuerpo) + "\n")
            que = next((x for x in marca[1:] if x.startswith("que=")), "")[4:] or " · ".join(x for x in (titulo.split(" · ")[0], negrita or titulo.split(" · ")[-1]) if x)
            reglas = [x for x in marca[1:] if not x.startswith("que=")]
            indice.append("\t".join([f"{n:03}", marca[0], " | ".join(reglas), que.replace("`", ""), str(inicio)]))
            marca = None
    i += 1
(destino / "indice.tsv").write_text("\n".join(indice) + "\n")
(destino / "funciones.sh").write_text("\n".join(funciones) + "\n")
if (r := valido((destino / "funciones.sh").read_text())).returncode:
    sys.exit(f"funciones.sh no es valido\n{r.stderr}")
print(f"{n} comandos y {len(funciones)} funciones")
