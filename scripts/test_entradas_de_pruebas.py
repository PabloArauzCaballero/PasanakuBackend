#!/usr/bin/env python3
"""Una prueba que lee el repositorio vuelve a correr cuando cambia lo que lee.

    python3 -I scripts/test_entradas_de_pruebas.py

Gradle no mira los archivos que una prueba abre: si la tarea no los declara, contesta UP-TO-DATE con el verde de antes.
Aca se cambia un archivo de cada clase y se exige que la tarea vuelva a correr, en todos los modulos.

No se corren las pruebas: un guion de inicio reemplaza su accion por una vacia, porque lo que se comprueba es la decision
de Gradle y no el resultado. Cada archivo se restaura byte por byte, tambien si algo falla en el medio.
Necesita lo mismo que `./gradlew compileJava`: la base con el esquema, para jOOQ.
"""
import pathlib
import re
import subprocess
import sys
import tempfile

R = pathlib.Path(__file__).resolve().parent.parent
CORREDORES = ("test", "webTest", "integrationTest", "contractTest", "sagaTest", "testBarrido")
COMUN = ":plataforma:comun-pruebas:"
DE_COMUN = {COMUN + c for c in ("test", "contractTest", "testBarrido")}

# Archivo que cambia, texto inocuo que se le agrega, y que tareas tienen que volver a correr (None = todas).
CASOS = (
    ("infra/seeders/minimos/10-roles-y-permisos.json", "\n", None),
    ("sql/40_reglas/restricciones.sql", "\n-- cambio de prueba\n", None),
    ("contratos/pactos/grupos-entregas-participaciones.json", "\n", None),
    ("servicios/tarifas/src/main/resources/openapi/tarifas.yaml", "\n# cambio de prueba\n", None),
    ("servicios/grupos/src/test/resources/fixtures/calendario-de-aportes.json", "\n", None),
    ("servicios/grupos/src/main/java/bo/aportaya/grupos/aplicacion/CU20CrearGrupo.java", "\n// cambio de prueba\n",
     # nucleo-financiero nombra ese archivo desde una prueba suya; testBarrido de grupos lee su propio texto.
     DE_COMUN | {":servicios:grupos:testBarrido", ":servicios:nucleo-financiero:test"}),
    ("servicios/grupos/README.md", "\n", DE_COMUN),
    ("despliegue/alertas/reglas.yml", "\n# cambio de prueba\n", DE_COMUN),
    ("docs/operacion/rotacion-de-secretos-ensayada.md", "\n", DE_COMUN),
    ("scripts/generar_compose.py", "\n# cambio de prueba\n", DE_COMUN),
    ("buildSrc/plantillas-openapi/spring/pojo.mustache", "\n", DE_COMUN),
)

SIN_CORRER = """
gradle.taskGraph.whenReady {
    allTasks.filterIsInstance<Test>().forEach {
        it.setActions(emptyList())
        it.doLast { }
    }
}
"""


def corrida(inicio: str) -> dict[str, str]:
    """Que hizo Gradle con cada tarea de prueba: '' si corrio, o UP-TO-DATE, FROM-CACHE."""
    orden = [str(R / "gradlew"), "--console=plain", "--no-build-cache", "-I", inicio, *CORREDORES]
    r = subprocess.run(orden, cwd=R, capture_output=True, text=True)
    if r.returncode:
        raise SystemExit(f"Gradle fallo ({r.returncode}):\n{r.stdout[-3000:]}\n{r.stderr[-3000:]}")
    hechas = re.findall(rf"^> Task (:\S+:(?:{'|'.join(CORREDORES)}))(?: ([A-Z-]+))?\s*$", r.stdout, re.M)
    return {tarea: estado for tarea, estado in hechas if estado != "NO-SOURCE"}


def main() -> int:
    fallas = []
    with tempfile.TemporaryDirectory() as carpeta:
        inicio = pathlib.Path(carpeta, "sin-correr.init.gradle.kts")
        inicio.write_text(SIN_CORRER, encoding="utf-8")
        todas = set(corrida(str(inicio)))
        if not DE_COMUN <= todas:
            raise SystemExit(f"No aparecen las tareas de comun-pruebas: {sorted(DE_COMUN - todas)}")
        # Sin cambios tienen que quedar al dia: si no, «volvio a correr» no demostraria nada.
        volatiles = sorted(t for t, e in corrida(str(inicio)).items() if e != "UP-TO-DATE")
        if volatiles:
            fallas.append(f"corren aunque nada cambie: {volatiles}")
        # Los cambios se acumulan: entre una corrida y la siguiente difiere un solo archivo, y no hace falta otra corrida
        # en el medio para volver al punto de partida.
        originales = {ruta: (R / ruta).read_bytes() for ruta, _, _ in CASOS}
        try:
            for ruta, agregado, esperadas in CASOS:
                (R / ruta).write_bytes(originales[ruta] + agregado.encode())
                estados = corrida(str(inicio))
                deben = esperadas or todas
                quietas = sorted(t for t in deben if estados.get(t) != "")
                print(f"{'MAL' if quietas else 'ok '} {ruta}: {len(deben) - len(quietas)}/{len(deben)} tareas"
                      " volvieron a correr", flush=True)
                if quietas:
                    fallas.append(f"{ruta} cambio y no corrieron: {quietas}")
        finally:
            for ruta, contenido in originales.items():
                (R / ruta).write_bytes(contenido)
    for f in fallas:
        print(f"::error::{f}")
    if not fallas:
        print(f"OK · {len(todas)} tareas de prueba; cada una vuelve a correr cuando cambia lo que lee.")
    return 1 if fallas else 0


if __name__ == "__main__":
    raise SystemExit(main())
