#!/usr/bin/env python3
"""
Contra que commit compara el CI: en un push, el ultimo que YA paso entero; en un PR, la punta de su rama destino.

    GITHUB_EVENT_NAME=push GH_TOKEN=... GITHUB_REPOSITORY=dueno/repo GITHUB_REF_NAME=dev GITHUB_SHA=<commit> \\
      python3 -I scripts/ci/base_del_ci.py
    GITHUB_EVENT_NAME=pull_request GITHUB_BASE_REF=dev GITHUB_SHA=<fusion de prueba> python3 -I scripts/ci/base_del_ci.py

Imprime el commit, o nada si no lo puede averiguar: sin base, el CI corre todo. Nunca menos.

En un PR no es `pull_request.base.sha`: queda congelado cuando dev avanza, y la fusion de prueba si trae lo nuevo de dev.
#1007 conto 507 archivos y los propios eran 82. La base es merge-base(fusion de prueba, origin/<destino>), en la corrida.

En un push, por que: con `cancel-in-progress` cada fusion corta la corrida anterior. Comparando contra `github.event.before`, la
nueva solo mira su propio cambio, y lo que la cancelada no llego a probar no lo prueba nadie.

Una corrida verde sirve de base si se puede confiar en que cubrio todo hasta su commit:
  * la lanzada a mano (`workflow_dispatch`), porque corre todo. Vale para dev; main tiene un job que solo corre en su push;
  * la de un push a esta rama cuyo ci.yml ya usaba este guion: comparo a su vez contra una de confianza, o corrio todo.
    Una verde anterior a esto pudo ser parcial, y no sirve.
Ademas su commit tiene que estar en la historia del que se prueba. Entre las que sirven, la mas cercana.
"""
import json
import os
import subprocess
import sys
import urllib.request

GUION = "scripts/ci/base_del_ci.py"
FLUJO = ".github/workflows/ci.yml"


def git(*orden: str) -> subprocess.CompletedProcess:
    return subprocess.run(["git", *orden], capture_output=True, text=True)


def ya_usaba_este_guion(sha: str) -> bool:
    return GUION in git("show", f"{sha}:{FLUJO}").stdout


def elegir(corridas: list[dict], rama: str, actual: str) -> str:
    """El commit base, o '' si ninguna corrida sirve."""
    mejor, distancia = "", None
    for c in corridas:
        sha = c.get("head_sha") or ""
        if c.get("conclusion") != "success" or git("merge-base", "--is-ancestor", sha, actual).returncode != 0:
            continue
        a_mano = c.get("event") == "workflow_dispatch" and rama == "dev"
        encadenada = c.get("event") == "push" and c.get("head_branch") == rama and ya_usaba_este_guion(sha)
        if not (a_mano or encadenada):
            continue
        lejos = int(git("rev-list", "--count", f"{sha}..{actual}").stdout)
        if distancia is None or lejos < distancia:
            mejor, distancia = sha, lejos
    return mejor


def base_del_pr(actual: str, destino: str) -> str:
    """La punta de la rama destino que ya esta adentro de la fusion de prueba, o '' si no se puede calcular."""
    return git("merge-base", actual, f"refs/remotes/origin/{destino}").stdout.strip() if destino else ""


def corridas_verdes(rama: str) -> list[dict]:
    base = f"{os.environ.get('GITHUB_API_URL', 'https://api.github.com')}/repos/{os.environ['GITHUB_REPOSITORY']}"
    todas = []
    for filtro in (f"branch={rama}&event=push", "event=workflow_dispatch"):
        pedido = urllib.request.Request(
            f"{base}/actions/workflows/ci.yml/runs?status=success&per_page=100&{filtro}",
            headers={"Authorization": f"Bearer {os.environ['GH_TOKEN']}", "Accept": "application/vnd.github+json"})
        with urllib.request.urlopen(pedido, timeout=20) as respuesta:
            todas += json.load(respuesta)["workflow_runs"]
    return todas


def main() -> int:
    evento, actual = os.environ.get("GITHUB_EVENT_NAME", ""), os.environ["GITHUB_SHA"]
    base, motivo = "", "lanzada a mano"
    try:
        if evento == "pull_request":
            destino = os.environ.get("GITHUB_BASE_REF", "")
            base, motivo = base_del_pr(actual, destino), f"no hay base comun con origin/{destino}"
        elif evento == "push":
            rama = os.environ["GITHUB_REF_NAME"]
            base = elegir(corridas_verdes(rama), rama, actual)
            motivo = f"ninguna corrida verde de confianza en la historia de {rama}"
    except Exception as error:  # cualquier duda termina en correr todo, nunca en correr menos
        base, motivo = "", f"no se pudo averiguar ({type(error).__name__}: {error})"
    if base:
        cuantos = git("rev-list", "--count", f"{base}..{actual}").stdout.strip()
        print(f"Base: {base} ({cuantos} commit(s) atras).", file=sys.stderr)
    else:
        print(f"::notice title=El CI corre todo::{motivo}.", file=sys.stderr)
    print(base)
    return 0


if __name__ == "__main__":
    sys.exit(main())
