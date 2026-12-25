#!/usr/bin/env python3
"""
Rafaga de ingresos simultaneos contra identidad (stack arriba). Cada ingreso verifica Argon2id (64 MB): mide cuantos a la
vez aguanta el contenedor con su limite de TEST antes de que el kernel lo mate.

    python3 rafaga.py 2 4 8 16        # tamanos de rafaga
"""
import pathlib
import subprocess
import sys
import threading
import time

AQUI = pathlib.Path(__file__).resolve().parent
sys.path.insert(0, str(AQUI))
import caos  # noqa: E402  (instala el TOTP sintetico en la biblioteca de integracion)
import lib  # noqa: E402
import mundo  # noqa: E402

C = caos.app("identidad")


def reinicios() -> int:
    return int(caos.docker("inspect", "-f", "{{.RestartCount}}", C).strip())


def pico_mb() -> int:
    p = subprocess.run(["docker", "exec", C, "cat", "/sys/fs/cgroup/memory/memory.usage_in_bytes"], capture_output=True, text=True)
    return int(p.stdout) // 2**20 if p.returncode == 0 else 0


def main() -> None:
    tamanos = [int(a) for a in sys.argv[1:]] or [2, 4, 8, 16]
    cuentas = [mundo.persona("IRF", "PARTICIPANTE", f"Rafaga{i}") for i in range(max(tamanos))]
    mundo.sembrar_usuarios(cuentas)
    for n in tamanos:
        lib.esperar(lambda: caos.estados()["identidad"]["salud"] == "healthy", 300, 5, "identidad sana")
        time.sleep(35)  # un codigo TOTP sirve una vez: paso nuevo
        antes, pico, sigue = reinicios(), [pico_mb()], [True]

        def muestrear() -> None:
            while sigue[0]:
                pico[0] = max(pico[0], pico_mb())

        hilo = threading.Thread(target=muestrear)
        hilo.start()

        def entrar(c):
            def f():
                try:
                    c.token(forzar=True)
                    return 200
                except Exception as ex:
                    return str(ex).split("(")[1].split(")")[0] if "(" in str(ex) else type(ex).__name__
            return f

        resultados = lib.en_paralelo([entrar(c) for c in cuentas[:n]])
        sigue[0] = False
        hilo.join()
        time.sleep(3)
        print(f"rafaga de {n:>2}: respuestas={sorted(map(str, resultados))} memoria_max_vista={pico[0]}MB "
              f"reinicios={reinicios() - antes}", flush=True)


if __name__ == "__main__":
    main()
