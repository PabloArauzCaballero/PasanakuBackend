# Ensayo local contra el backend real (EJEC-4)

Reproduce las pruebas `apps/backoffice/e2e-real/{mesa-de-entrega,recorrido-del-ciclo}.real.ts` en una máquina con Docker,
Java 21, Python 3 (`pip install argon2-cffi cryptography`) y Node 22 + yarn 4. **Base local descartable**: los scripts
escriben datos sintéticos en ella. Ningún secreto vive en el repo: claves y semillas TOTP se generan en `$ENSAYO_DIR`
(por defecto `/tmp/ensayo-ejec4`).

```bash
export ENSAYO_DIR=/tmp/ensayo-ejec4
# 1 · Infraestructura (Docker Hub puede dar 429: usar mirror.gcr.io/library/postgres:16 y mirror.gcr.io/confluentinc/cp-kafka:7.7.1)
docker compose -f despliegue/compose/base.yml up -d --wait postgres
docker exec -i aportaya-postgres psql -U pasanaku -d pasanaku -v ON_ERROR_STOP=1 -q -f /repo/sql/aplicar.sql
python3 scripts/generar_semillas.py
docker exec -i aportaya-postgres psql -U pasanaku -d pasanaku -v ON_ERROR_STOP=1 -q -f /repo/sql/60_semillas/sembrar.sql
docker exec -i aportaya-postgres psql -U pasanaku -d pasanaku -v ON_ERROR_STOP=1 -q -f /repo/sql/61_dev/sembrar_dev.sql
#   Kafka en 127.0.0.1:9092 (KRaft, un nodo, auto-creación de temas) y el tema aportaya.identidad.revocacion creado.
python3 scripts/generar_compose.py   # entorno local de cada servicio (despliegue/compose/servicios.yml)

# 2 · Cuentas sintéticas (idempotente): 4 operadores con TOTP nuevo y la cuenta de servicio de entregas
cd docs/trabajo/2026-12-01-ejec4-portal-ciclo/ensayo
python3 operadores.py && python3 cuenta_servicio.py

# 3 · Servicios (./gradlew :servicios:<svc>:bootJar antes)
for s in identidad aportes cumplimiento organizador grupos nucleo-financiero auditoria; do python3 lanzar.py $s; done
S=$ENSAYO_DIR/servicio.json; python3 lanzar.py entregas APORTAYA_CUENTAS_ENFRIAMIENTO=PT4M \
  ENTREGAS_SERVICIO_TELEFONO=$(jq -r .telefono $S) ENTREGAS_SERVICIO_CLAVE=$(jq -r .clave $S) ENTREGAS_SERVICIO_TOTP_SEMILLA=$(jq -r .semilla $S)

# 4 · Portal con proxy por prefijo (sin gateway) y turno preparado (idempotente)
python3 generar_proxy.py
(cd ../../../../apps/backoffice && yarn ng serve --port 4300 --host 127.0.0.1 --proxy-config $ENSAYO_DIR/proxy.json) &
python3 preparar_turno.py

# 5 · Pruebas reales
eval "$(python3 entorno.py)"
cd ../../../../apps/backoffice
yarn playwright test -c playwright.real.config.ts mesa-de-entrega -g "C ·|D ·" --trace off
yarn playwright test -c playwright.real.config.ts recorrido-del-ciclo --trace off
```

`A ·` y `B ·` necesitan un turno **sin autorizar** con obligaciones y pagos (no hay otro en las semillas): ver REPORTE,
«A medias». Los ids salen de la base por claves naturales (`GRP-DEMO-01`, número de periodo, `USR000002`,
`ACH_INTERBANCARIA`), porque las semillas los generan al sembrar.
