#!/usr/bin/env python3
"""La base del CI, con una historia de verdad: varios commits seguidos y sus corridas canceladas.

    python3 -I scripts/ci/test_base_del_ci.py
"""
import os
import pathlib
import shutil
import subprocess
import sys
import tempfile

AQUI = pathlib.Path(__file__).resolve().parent
sys.path.insert(0, str(AQUI))
import base_del_ci  # noqa: E402

RAIZ = AQUI.parent.parent
CLASIFICADOR = ("scripts/auditoria/detectar_cambios.py", "docs/Arquitectura/dependency-impact.yaml")
IDENTIDAD = ("-c", "user.name=prueba", "-c", "user.email=prueba@example.invalid", "-c", "commit.gpgsign=false")


def git(*orden: str) -> str:
    return subprocess.run(["git", *IDENTIDAD, *orden], check=True, capture_output=True, text=True).stdout.strip()


def commit(archivo: str, texto: str = "x") -> str:
    ruta = pathlib.Path(archivo)
    ruta.parent.mkdir(parents=True, exist_ok=True)
    ruta.write_text(texto, encoding="utf-8")
    git("add", "-A")
    git("commit", "-q", "-m", archivo)
    return git("rev-parse", "HEAD")


def corrida(sha: str, conclusion: str = "success", event: str = "push", rama: str = "dev") -> dict:
    return {"head_sha": sha, "conclusion": conclusion, "event": event, "head_branch": rama}


def dispara_ios(base: str, actual: str) -> bool:
    """Lo que decide el clasificador de verdad, con el mapa de verdad."""
    r = subprocess.run([sys.executable, CLASIFICADOR[0], "--base", base, "--head", actual], capture_output=True, text=True)
    return "mobile=true" in r.stdout.split() if r.returncode == 0 else True


def casos_de_un_pr() -> list[tuple[bool, str]]:
    git("init", "-q", "-b", "dev")
    for archivo in CLASIFICADOR:
        pathlib.Path(archivo).parent.mkdir(parents=True, exist_ok=True)
        shutil.copy(RAIZ / archivo, archivo)
    al_abrir = commit("README.md")

    def fusion_de_prueba(rama: str, propio: str) -> tuple[str, str]:
        git("checkout", "-q", "-b", rama, al_abrir)
        commit(propio)
        git("checkout", "-q", "--detach", "dev")
        git("merge", "-q", "--no-ff", "-m", "fusion de prueba", rama)
        fusion = git("rev-parse", "HEAD")
        return fusion, base_del_ci.base_del_pr(fusion, "dev")

    avance = commit("apps/movil/lib/ajeno.dart")  # dev avanzo despues de abrir el PR, y toco la app
    git("update-ref", "refs/remotes/origin/dev", avance)
    servidor, base_servidor = fusion_de_prueba("servidor", "servicios/propio.java")
    app, base_app = fusion_de_prueba("app", "apps/movil/lib/propio.dart")
    git("checkout", "-q", "dev")
    git("update-ref", "refs/remotes/origin/dev", commit("apps/movil/lib/posterior.dart"))  # y volvio a avanzar
    return [
        (dispara_ios(al_abrir, servidor), "el defecto: con la base congelada, un PR de servidor dispara iOS por lo de dev"),
        (base_servidor == avance and not dispara_ios(base_servidor, servidor), "PR: lo que ya esta en dev no cuenta como propio"),
        (base_del_ci.base_del_pr(servidor, "dev") == avance, "PR: tampoco si dev avanzo despues de armar la fusion"),
        (dispara_ios(base_app, app), "PR: un cambio propio en la app si dispara iOS"),
        (base_del_ci.base_del_pr(servidor, "no-existe") == "" and base_del_ci.base_del_pr(servidor, "") == "",
         "PR: sin base calculable, corre todo"),
    ]


def main() -> int:
    casos = []
    with tempfile.TemporaryDirectory() as carpeta:
        os.chdir(carpeta)
        casos += casos_de_un_pr()
        os.chdir("/")
    with tempfile.TemporaryDirectory() as carpeta:
        os.chdir(carpeta)
        git("init", "-q", "-b", "dev")
        vieja = commit(base_del_ci.FLUJO, "antes: comparaba contra event.before")
        completa = commit("servicios/a.java")
        nueva = commit(base_del_ci.FLUJO, f"run: python3 -I {base_del_ci.GUION}")
        contrato = commit("contratos/pacto.json")
        app = commit("apps/movil/lib/pantalla.dart")
        docs = commit("docs/nota.md")
        git("checkout", "-q", "-b", "otra", completa)
        ajena = commit("servicios/ajena.java")
        git("checkout", "-q", "dev")

        def base(*corridas: dict, rama: str = "dev", actual: str = docs) -> str:
            return base_del_ci.elegir(list(corridas), rama, actual)

        canceladas = (corrida(contrato, "cancelled"), corrida(app, "cancelled"))
        elegida = base(*canceladas, corrida(nueva))
        cambiado = git("diff", "--name-only", f"{elegida}...{docs}").split()
        casos += [
            (elegida == nueva, "tras dos corridas canceladas, la base es la ultima verde"),
            ({"contratos/pacto.json", "apps/movil/lib/pantalla.dart", "docs/nota.md"} == set(cambiado),
             "y el ultimo push, que solo toca docs, prueba tambien lo que las canceladas no probaron"),
            (base(corrida(vieja)) == "", "una verde de antes pudo ser parcial: no sirve, corre todo"),
            (base(corrida(completa, event="workflow_dispatch", rama="claude/x")) == completa,
             "una completa lanzada a mano sirve, desde la rama que sea"),
            (base(corrida(completa, event="workflow_dispatch"), rama="main") == "",
             "para main no: su job propio solo corre en su push"),
            (base(corrida(completa, event="workflow_dispatch"), corrida(app), corrida(nueva)) == app,
             "entre varias, la mas cercana"),
            (base(corrida(ajena, event="workflow_dispatch")) == "", "un commit fuera de la historia no sirve"),
            (base(corrida("0" * 40)) == "", "un commit que no existe no sirve"),
            (base(corrida(app, event="pull_request")) == "", "la de un PR no sirve"),
            (base(corrida(app, rama="main")) == "", "la de otra rama no sirve"),
            (base(corrida(app, "failure"), corrida(contrato, "timed_out")) == "", "una roja no sirve"),
            (base() == "", "sin corridas, corre todo"),
        ]
        entorno = {**os.environ, "GITHUB_API_URL": "http://127.0.0.1:9", "GITHUB_REPOSITORY": "a/b", "GH_TOKEN": "x",
                   "GITHUB_EVENT_NAME": "push", "GITHUB_REF_NAME": "dev", "GITHUB_SHA": docs}
        r = subprocess.run([sys.executable, "-I", str(AQUI / "base_del_ci.py")], env=entorno, capture_output=True, text=True)
        casos.append((r.returncode == 0 and r.stdout.strip() == "" and "corre todo" in r.stderr,
                      "con la API caida no falla ni inventa: corre todo"))
        os.chdir("/")
    for ok, nombre in casos:
        print(("PASS " if ok else "FAIL ") + nombre)
    return 0 if all(ok for ok, _ in casos) else 1


if __name__ == "__main__":
    sys.exit(main())
