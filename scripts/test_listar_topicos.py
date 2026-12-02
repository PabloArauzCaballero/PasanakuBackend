#!/usr/bin/env python3
"""R12-01 (REV-12) · cada topico que un @KafkaListener consume sale de `listar_topicos.py` con su `<topico>.DLT`.

    python3 -I scripts/test_listar_topicos.py

Falla (exit 1) si:
  * aparece un `@KafkaListener` en src/main del que el parser no puede sacar ni un topico ni un patron (forma nueva que
    `listar_topicos.oyentes()` no sabe leer: hay que ensenarle, no ignorarlo);
  * un `topicPattern` no coincide con ningun topico publicado (el patron o la lista estan mal);
  * un topico consumido no tiene su DLT en la salida por omision, o `--sin-dlt` deja alguna.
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
        if not o["topicos"] and not o["patrones"]:
            fallas.append(f"{o['archivo']}: @KafkaListener sin topico ni patron legible")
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
    # Casos conocidos (uno literal, uno de arreglo, uno de patron por constante, uno de patron literal).
    for esperado in ("aportaya.aportes.aporte_cobrado.DLT", "aportaya.entregas.desembolso_acreditado.DLT",
                     "aportaya.identidad.rol_asignado.DLT", "aportaya.grupos.indicador_calculado.DLT"):
        if esperado not in todos:
            fallas.append(f"falta {esperado}")
    print(f"@KafkaListener: {anotaciones} · consumidos: {len(consumidos)} · DLT: "
          f"{sum(t.endswith(lt.SUFIJO_DLT) for t in todos)} · total: {len(todos)}")
    for f in fallas:
        print("FALLA ·", f)
    print("OK" if not fallas else f"{len(fallas)} FALLAS")
    return 1 if fallas else 0


if __name__ == "__main__":
    raise SystemExit(main())
