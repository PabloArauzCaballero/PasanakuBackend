"""Mutantes de H3.S2.M6 (inventario de construcciones). Cada uno se aplica sobre el worktree, corre el test y
se revierte. Esperado: FAIL (el mutante muere)."""
import pathlib, subprocess, sys
WT = pathlib.Path(sys.argv[1])
PROD_COMPOSE = "despliegue/compose/produccion-mutante.yml"
def compose(cuerpo):
    return {PROD_COMPOSE: "services:\n  gateway:\n" + cuerpo}
MUT = {
 # --- REV-B5 §5 (sobrevivientes de la ronda 5)
 "R5-1 compose prod :1.4.0 + CONFIG test, dockerfile entre context y args": compose(
  "    build:\n      context: ../kong\n      dockerfile: Dockerfile\n      args:\n        CONFIG: kong.test.yml\n    image: aportaya/kong:1.4.0\n"),
 "R5-2 compose prod con args en lista": compose(
  "    build:\n      context: ../kong\n      dockerfile: Dockerfile\n      args: [\"CONFIG=kong.test.yml\"]\n    image: aportaya/kong:1.4.0\n"),
 "R5-3 docker build --build-arg=CONFIG=kong.test.yml -t :1.4.0": {"despliegue/kong/publicar-mutante.sh":
  "#!/bin/sh\ndocker build -f despliegue/kong/Dockerfile --build-arg=CONFIG=kong.test.yml -t aportaya/kong:1.4.0 despliegue/kong\n"},
 "R5-4 base.yml con args vacio": {"@sub:despliegue/compose/base.yml": ("      args:\n        CONFIG: kong.yml\n", "      args:\n")},
 # --- propios (EJEC-B8)
 "B8-1 --build-arg CONFIG sin valor (del entorno) con etiqueta de produccion": {"scripts/publicar-mutante.sh":
  "#!/bin/sh\nCONFIG=kong.test.yml docker buildx build --build-arg CONFIG --tag=aportaya/kong:1.4.0 despliegue/kong\n"},
 "B8-2 compose prod con args lista `- CONFIG` (del entorno)": compose(
  "    image: aportaya/kong:1.4.0\n    build:\n      args:\n        - CONFIG\n      context: ../kong\n"),
 "B8-3 context . + dockerfile de Kong + CONFIG test, image de produccion": compose(
  "    build:\n      context: ../..\n      dockerfile: despliegue/kong/Dockerfile\n      args: {CONFIG: kong.test.yml}\n    image: aportaya/kong:1.4.0\n"),
 "B8-4 compose que no parsea con una build de Kong": compose(
  "    build:\n      context: ../kong\n      args:\n        CONFIG: kong.yml\n    image: aportaya/kong:local\n  roto: [\n"),
}
def correr():
    r = subprocess.run([sys.executable, "-I", "scripts/test_generar_gateway.py", "-k", "construye_kong"], cwd=WT,
                       capture_output=True, text=True)
    return r.returncode, r.stderr.strip().splitlines()[-1]
rc, ult = correr(); print(f"control sin mutar: exit {rc} {ult}")
vivos = 0
for nombre, cambios in MUT.items():
    respaldo = {}
    for ruta, cont in cambios.items():
        if ruta.startswith("@sub:"):
            p = WT / ruta[5:]; respaldo[p] = p.read_text(); viejo, nuevo = cont
            assert viejo in respaldo[p], nombre; p.write_text(respaldo[p].replace(viejo, nuevo, 1))
        else:
            p = WT / ruta; respaldo[p] = None; p.write_text(cont)
    rc, ult = correr()
    for p, v in respaldo.items():
        p.unlink() if v is None else p.write_text(v)
    estado = "MUERE" if rc != 0 else "SOBREVIVE"; vivos += rc == 0
    print(f"{estado:9} exit {rc} {ult:22} {nombre}")
print(f"sobrevivientes: {vivos}/{len(MUT)}")
