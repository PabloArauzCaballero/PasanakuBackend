# Ensayo local contra el backend real (EJEC-4)

Reproduce `apps/backoffice/e2e-real/{mesa-de-entrega,recorrido-del-ciclo}.real.ts`. Necesita Docker (daemon corriendo),
Java 21, Python 3 con `argon2-cffi` y `cryptography`, Node 22 y yarn 4 con `yarn install` hecho. Escribe datos
SINTÉTICOS en una base **local descartable**. Ningún secreto vive en el repo: claves y semillas TOTP se generan en
`$ENSAYO_DIR` (por defecto `/tmp/ensayo-ejec4`).

Desde la raíz del repo:

```bash
export ENSAYO_DIR=/tmp/ensayo-ejec4
E=docs/trabajo/2026-12-01-ejec4-portal-ciclo/ensayo

# 1 · Postgres + esquema + semillas, Kafka PUBLICADO en 127.0.0.1:9092 con aportaya.identidad.revocacion,
#     cuentas sintéticas, los 8 servicios (bootJar si falta), los ARTEFACTOS GENERADOS que el portal necesita para
#     compilar (`yarn workspace @aportaya/tokens build` y `./gradlew :servicios:<svc>:generarClienteAngular` de los 15
#     servicios → clientes/angular/; sin ellos `ng serve` falla con ~180 errores TS) y el proxy por prefijo. Idempotente.
bash $E/levantar.sh

# 2 · Portal (en otra terminal o en segundo plano) con ese proxy, sin gateway ni NGINX.
yarn workspace @aportaya/backoffice ng serve --port 4300 --host 127.0.0.1 --proxy-config $ENSAYO_DIR/proxy.json &

# 3 · Turno del grupo demo (GRP-DEMO-01): fondeo de los periodos 2 y 3 y verificación de la cuenta del beneficiario.
(cd $E && python3 preparar_turno.py)

# 4 · Variables OP_* y MESA_* (ids derivados de la base por claves naturales) y pruebas.
eval "$(cd $E && python3 entorno.py)"
cd apps/backoffice
yarn playwright test -c playwright.real.config.ts mesa-de-entrega --trace off      # A → B → C → D, en serie
yarn playwright test -c playwright.real.config.ts recorrido-del-ciclo --trace off
```

**Sobre una base que ya pasó por A y B** (la entrega del periodo 2 ya está autorizada y con su orden), solo C y D se
repiten. Si la base es nueva y querés correr solo C y D, primero `python3 preparar_turno.py --para-reejecutar`: deja la
entrega AUTORIZADA y con su orden, que es el estado que esperan D08 y C.

```bash
yarn playwright test -c playwright.real.config.ts mesa-de-entrega -g "C ·|D ·" --trace off
```

Si algo da 401 en todas las pantallas, Kafka no está publicado en el host o falta el tema de revocaciones: el validador
de revocaciones de cada servicio falla cerrado. `levantar.sh` los crea; revisar `docker ps` y los logs de
`$ENSAYO_DIR/logs/`.
