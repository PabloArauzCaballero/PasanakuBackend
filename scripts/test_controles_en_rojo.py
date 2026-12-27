#!/usr/bin/env python3
"""Un control que da verde sin haber mirado nada es peor que no tenerlo. Aca cada uno tiene que dar ROJO.

    python3 scripts/test_controles_en_rojo.py            todos
    python3 scripts/test_controles_en_rojo.py boveda     los que tengan ese texto en el nombre

Arma una copia de HEAD en una carpeta temporal (git worktree), le pone una falla a proposito y corre el control de verdad. La
copia de trabajo no se toca; lo que no este en un commit no se prueba. Son dos clases de falla:
  · la que el control busca: tiene que verla;
  · la carpeta que mira esta vacia (se movio, cambio de nombre): tiene que decirlo, no contar cero problemas.
Un control nuevo entra con su falla en FALLAS. Sale 1 si alguno da verde.
"""

from __future__ import annotations

import pathlib
import re
import shutil
import subprocess
import sys
import tempfile

RAIZ = pathlib.Path(__file__).resolve().parents[1]
GARANTIA = "servicios/garantia/src/main/java/bo/aportaya/garantia"


def cambiar(archivo: str, patron: str, nuevo: str, veces: int = 1):
    """Reemplaza `patron` en `archivo`. Si no esta, la falla no se puso y la prueba no vale."""
    def poner(copia: pathlib.Path) -> None:
        ruta = copia / archivo
        texto, n = re.subn(patron, nuevo, ruta.read_text(encoding="utf-8"), count=veces, flags=re.M)
        if not n:
            raise AssertionError(f"no se pudo poner la falla: {archivo} no tiene {patron!r}")
        ruta.write_text(texto, encoding="utf-8")
    return poner


def escribir(archivo: str, texto: str):
    def poner(copia: pathlib.Path) -> None:
        (copia / archivo).parent.mkdir(parents=True, exist_ok=True)
        (copia / archivo).write_text(texto, encoding="utf-8")
    return poner


def en_todos(patron_de_archivos: str, patron: str, nuevo: str):
    def poner(copia: pathlib.Path) -> None:
        tocados = 0
        for ruta in copia.glob(patron_de_archivos):
            texto, n = re.subn(patron, nuevo, ruta.read_text(encoding="utf-8"))
            if n:
                ruta.write_text(texto, encoding="utf-8")
                tocados += 1
        if not tocados:
            raise AssertionError(f"no se pudo poner la falla: ningun {patron_de_archivos} tiene {patron!r}")
    return poner


def vaciar(*carpetas: str):
    """La carpeta existe y no tiene nada: es como se ve un cambio de nombre desde un control que la recorre."""
    def poner(copia: pathlib.Path) -> None:
        for carpeta in carpetas:
            shutil.rmtree(copia / carpeta)
            (copia / carpeta).mkdir()
    return poner


def captura(copia: pathlib.Path) -> None:
    (copia / "docs/zz.png").write_text("x")
    git(copia, "add", "docs/zz.png")
    git(copia, "-c", "user.name=prueba", "-c", "user.email=prueba@example.test", "commit", "-qm", "prueba")


JAVA_SQL = 'class Zz {{ void a(org.jooq.DSLContext d, String x) {{ d.execute({}); }} }}\n'
SIN_BASE = "1" * 40

# nombre, falla, comando
FALLAS = [
    ("boveda · enlace roto", escribir("docs/zz.md", "# zz\n\n[[NOTA-QUE-NO-EXISTE]]\n"), "python3 scripts/verificar_boveda.py"),
    ("carriles · skill sin carril", escribir(".claude/skills/zz/SKILL.md", "---\nname: zz\ndescription: x\n---\n"),
     "python3 scripts/verificar_carriles.py"),
    ("maqueta · pieza sin mundo ni plan", cambiar("docs/planes/22 Mapa de la maqueta · pantalla, carril y mundo.md", r"/billetera", "/zz", 0),
     "python3 scripts/verificar_maqueta.py"),
    ("narrativas · tabla sin ficha", cambiar("docs/entidades/08_garantia_incumplimiento.md", "Qué es", "zz"),
     "python3 scripts/verificar_narrativas.py"),
    ("criterios · prueba que no es de ningun criterio", en_todos("servicios/garantia/src/test/**/CU2*Test.java", r'@DisplayName\("', '@DisplayName("zz '),
     "python3 scripts/verificar_criterios.py"),
    ("limites · contrato de aportes sin limites",
     cambiar("servicios/aportes/src/main/resources/openapi/aportes.yaml", r"^ *additionalProperties: false\n", "", 0),
     "python3 scripts/verificar_contratos_limites.py"),
    ("limites · uno nuevo en otro servicio",
     cambiar("servicios/garantia/src/main/resources/openapi/garantia.yaml", r"^ *additionalProperties: false\n", "", 0),
     "python3 scripts/verificar_contratos_limites.py"),
    ("matriz negativa · se pierde el acceso denegado",
     en_todos("servicios/garantia/src/test/**/*.java", r"isForbidden|isUnauthorized|isNotFound", "isOk"),
     "python3 scripts/verificar_matriz_negativa.py"),
    ("rol real · la prueba pasa a correr como el dueño",
     en_todos("servicios/garantia/src/test/**/*.java", r'conRol\("svc_garantia"\)', "dueno()"), "python3 scripts/verificar_rol_real.py"),
    ("pruebas web · permiso que nadie sembro", en_todos(f"{GARANTIA}/web/CobranzaController.java", r'@Permiso\("[A-Z_]+"', '@Permiso("ZZ_NO_EXISTE"'),
     "python3 scripts/verificar_pruebas_web.py"),
    ("inventario · ruta a mano",
     cambiar(f"{GARANTIA}/web/CobranzaController.java", r"^public class .*\{$", r'\g<0>\n    @GetMapping("/zz")\n    public String zz() { return ""; }'),
     "python3 scripts/inventario_endpoints.py --check"),
    ("inventario · ruta a mano con el nombre completo",
     cambiar(f"{GARANTIA}/web/CobranzaController.java", r"^public class .*\{$",
             r'\g<0>\n    @org.springframework.web.bind.annotation.GetMapping("/zz")\n    public String zz() { return ""; }'),
     "python3 scripts/inventario_endpoints.py --check"),
    ("inventario · controlador fuera de web/",
     escribir(f"{GARANTIA}/aplicacion/ZzController.java", '@RestController\npublic class ZzController {\n    @PostMapping("/zz")\n    public String zz() { return ""; }\n}\n'),
     "python3 scripts/inventario_endpoints.py --check"),
    ("inventario · operacion sin metodo",
     cambiar("servicios/garantia/src/main/resources/openapi/garantia.yaml", r"operationId: \w+", "operationId: zzNoExiste"),
     "python3 scripts/inventario_endpoints.py --check"),
    ("seguridad · SQL concatenado", escribir(f"{GARANTIA}/Zz.java", JAVA_SQL.format('"SELECT 1 FROM t WHERE a = " + x')),
     "python3 scripts/verificar_seguridad.py"),
    ("identidad local · fuera de la transaccion", escribir(f"{GARANTIA}/Zz.java", JAVA_SQL.format("\"select set_config('app.rol', 'x', false)\"")),
     "python3 scripts/verificar_identidad_local.py"),
    ("eventos · emisor nuevo sin declarar", en_todos(f"{GARANTIA}/**/*.java", r'"garantia\.fondo_en_alerta"', '"garantia.zz_nuevo"'),
     "python3 scripts/verificar_eventos_sin_oyente.py"),
    ("esquemas de eventos · el codigo manda un dato nuevo",
     cambiar("servicios/grupos/src/main/java/bo/aportaya/grupos/aplicacion/CierreDelCicloDelGrupo.java", r'"cerradoEn",', '"zzNuevo", "x", "cerradoEn",'),
     "python3 scripts/registrar_esquemas.py extraer --verificar"),
    ("esquemas de eventos · un aviso que se vuelve a publicar suma un dato",
     cambiar("servicios/garantia/src/main/java/bo/aportaya/garantia/aplicacion/EventosDelExpediente.java", r'carga\.put\("accesoDesde",', 'carga.put("zzNuevo",'),
     "python3 scripts/registrar_esquemas.py extraer --verificar"),
    ("esquemas de eventos · el codigo deja de decir el tipo de un dato",
     cambiar("servicios/grupos/src/main/java/bo/aportaya/grupos/aplicacion/CU69Invitar.java",
             r'"grupoId", entrada\.grupoId\(\)\.toString\(\)', '"grupoId", entrada.numero()'),
     "python3 scripts/registrar_esquemas.py extraer --verificar"),
    ("esquemas de eventos · uno escrito a mano que ya no cumple",
     cambiar("contratos/esquemas-eventos/conversaciones.evento_publicado.json", r'"clienteId": \{\n      "type": "string"\n    \},\n    ', ""),
     "python3 scripts/registrar_esquemas.py extraer --verificar"),
    ("tarifas · una operacion que se cotiza queda sin su concepto",
     cambiar("servicios/nucleo-financiero/src/main/java/bo/aportaya/nucleofinanciero/aplicacion/CotizarOperacion.java", "RETIRO_EJECUTADO", "ZZ_NUEVO"),
     "python3 scripts/verificar_tarifas.py"),
    ("flujos · operacion que no existe", en_todos("docs/catalogo-de-flujos/onboarding-kyc-cuenta.yaml", r"operacion: \w+", "operacion: zzNoExiste"),
     "python3 scripts/validar_flujos.py"),
    ("compose · servicio sin limite de memoria", cambiar("docker-compose.coolify.yml", r"^( *)mem_limit:.*$", r"\1x-zz: 1"),
     "python3 scripts/auditoria/verificar_limites_compose.py"),
    ("rutas del frontend · llamada sin contrato", escribir("apps/backoffice/src/app/zz.ts", "export const zz = (gateway: string) => `${gateway}/zz/no-existe`;\n"),
     "python3 scripts/verificar_rutas_frontend.py"),
    ("rutas del portal · llamada sin contrato", escribir("apps/portal-socios/src/zz.ts", "export const zz = (gateway: string) => `${gateway}/zz/no-existe`;\n"),
     "python3 scripts/verificar_rutas_frontend.py --app portal-socios"),
    ("gateway · config tocada a mano", cambiar("despliegue/kong/kong.desplegado.yml", r"_format_version", "_format_versionZ"),
     "python3 scripts/generar_gateway.py --verificar"),
    ("catalogo de servicios · desactualizado",
     cambiar("servicios/auditoria/src/main/resources/catalogo/catalogo-servicios.json", "garantia", "garantiaZ"),
     "python3 scripts/catalogo_de_servicios.py --verificar"),
    ("capturas · imagen nueva", captura, "bash scripts/ci/sin_capturas.sh HEAD~1"),
    ("capturas · patron roto", cambiar("scripts/ci/sin_capturas.sh", r"^EXTENSIONES=.*$", "EXTENSIONES='('"), "bash scripts/ci/sin_capturas.sh HEAD"),
    ("impacto del cambio · commit que no existe", lambda copia: None,
     f"python3 scripts/auditoria/detectar_cambios.py --base {SIN_BASE} --head HEAD"),
    ("portal · commit que no existe", lambda copia: None, "portal"),
] + [
    (f"{control} · sin nada que mirar", vaciar(*carpetas), f"python3 scripts/{control}.py{opcion}")
    for control, opcion, carpetas in (
        ("verificar_contratos_limites", "", ["servicios"]),
        ("verificar_criterios", "", ["servicios"]),
        ("verificar_matriz_negativa", "", ["servicios"]),
        ("verificar_rol_real", "", ["servicios"]),
        ("verificar_pruebas_web", "", ["servicios"]),
        ("inventario_endpoints", " --check", ["servicios"]),
        ("verificar_eventos_sin_oyente", "", ["servicios"]),
        ("verificar_identidad_local", "", ["servicios"]),
        ("verificar_tarifas", "", ["servicios"]),
        ("registrar_esquemas", " extraer --verificar", ["servicios"]),
        ("validar_flujos", "", ["servicios"]),
        ("verificar_rutas_frontend", "", ["apps"]),
        ("verificar_rutas_frontend", " --app portal-socios", ["apps"]),
        ("verificar_estados_frontend", "", ["apps"]),
    )
]


def git(copia: pathlib.Path, *orden: str) -> None:
    subprocess.run(["git", "-C", str(copia), *orden], check=True, capture_output=True)


def paso_del_portal(copia: pathlib.Path) -> str:
    """El paso de ci.yml que decide si el portal se prueba, tal como lo corre GitHub (`bash -e`)."""
    import yaml
    pasos = yaml.safe_load((copia / ".github/workflows/ci.yml").read_text(encoding="utf-8"))["jobs"]["portal-socios"]["steps"]
    guion = next(p["run"] for p in pasos if p.get("id") == "impacto")
    (copia / "_paso.sh").write_text(guion, encoding="utf-8")
    return f"BASE_SHA={SIN_BASE} GITHUB_SHA=HEAD GITHUB_OUTPUT=/dev/null bash -e _paso.sh"


def main() -> int:
    filtro = sys.argv[1] if len(sys.argv) > 1 else ""
    elegidas = [f for f in FALLAS if filtro in f[0]]
    if not elegidas:
        print(f"FALLA ninguna falla se llama «{filtro}»")
        return 1
    verdes = 0
    with tempfile.TemporaryDirectory() as tmp:
        copia = pathlib.Path(tmp) / "copia"
        git(RAIZ, "worktree", "add", "-q", "--detach", str(copia), "HEAD")
        punta = subprocess.run(["git", "-C", str(copia), "rev-parse", "HEAD"], check=True, capture_output=True, text=True).stdout.strip()
        try:
            for nombre, falla, comando in elegidas:
                falla(copia)
                orden = paso_del_portal(copia) if comando == "portal" else comando
                r = subprocess.run(["bash", "-c", orden], cwd=copia, capture_output=True, text=True, timeout=300)
                # Un control que se cae por otra cosa tambien sale distinto de 0: eso no es haber visto la falla.
                caido = "Traceback" in r.stderr and "CalledProcessError" not in r.stderr
                bien = r.returncode != 0 and not caido
                verdes += not bien
                print(("PASS " if bien else "FAIL ") + nombre + ("" if bien else f" → sale {r.returncode}{', se cayo' if caido else ''}: {orden}"))
                git(copia, "reset", "-q", "--hard", punta)
                git(copia, "clean", "-fdq")
        finally:
            git(RAIZ, "worktree", "remove", "--force", str(copia))
    print(f"{len(elegidas)} fallas puestas, {verdes} sin ver")
    return 1 if verdes else 0


if __name__ == "__main__":
    sys.exit(main())
