# Plan — Correcciones restantes, segunda ronda de decisiones (D21–D32)

- Fecha: 2026-12-09 · Repo: monorepo · Predecesor: `docs/trabajo/2026-11-21-plan-correcciones/PLAN.md`
- Resultado observable: filas abiertas de los planes de correcciones cerradas con su DoD cuando el entorno lo permite; las demás con su estado real.
- Kill-test: `POST /aportes/obligaciones/{id}/pagos` sigue cobrando.

## Alcance
- IN: filas abiertas de plan-correcciones, recarga-simulada-hexagonal, ejec15-portal-stepup-v2, cierre-tanda2. Esta sesión tomó las que se podían cerrar con Gradle y Docker locales.
- OUT: H2.S1.M6 y organizador (dec2-organizador), H3.S8.M6 (dec2-produccion-beta), H3.S3.M8 (Cumplimiento).
- Entorno: sin Flutter ni Dart; `quay.io` inalcanzable.

## H1 — Cierres de esta sesión
**CA:** Cada fila tocada tiene su estado real y su evidencia.
**DoD:** `plan_status.py` de cada plan.
**Estado:** A MEDIAS

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | H2.S1.M7 (D28): `cobrarAporte` responde 410 AP-CU21-11 sin efecto | Ningún cobro por ese camino | `./gradlew :servicios:aportes:webTest :servicios:aportes:test` | HECHO (evidencia/M7-cobrarAporte-410-D28.txt) |
| H1.S1.M2 | recarga H4.S1.M1: contrato de recarga compila y genera | `generarServidorOpenApi compileJava` exit 0 | idem | HECHO (evidencia/h4s1m1-contrato.txt) |
| H1.S1.M3 | ejec15: 4 filas H7 contadas como TODO por formato | `plan_status.py` 33/33 | `python3 .claude/hooks/plan_status.py --path ...` | HECHO |
| H1.S1.M4 | H0.S1.M2: stack local con healthchecks | Todos los servicios sanos | `docker compose ps` + `/actuator/health` 2026-12-10 (dec6-corr-h12): no se intentó la construcción de las 17 imágenes: cada una compila con Gradle dentro de `docker build`, que no hereda el proxy de este contenedor, y MinIO sale de `quay.io` (401). Sí quedó probado que Postgres 16 del espejo (`mirror.gcr.io/library/postgres:16` etiquetado como `postgres:16`) levanta sano con `docker compose -f despliegue/compose/base.yml --profile base up -d --wait postgres` y que `sql/aplicar.sql` aplica completo (rc=0): sirvió para correr las pruebas de este trabajo. Sigue siendo una corrida para una máquina con acceso a `quay.io`. | A MEDIAS — 2026-12-09 (dec3): Qué anda: los 17 servicios de negocio corren con sus JAR y responden `/actuator/health/readiness` UP, con Postgres 16 del compose, Kafka y un almacén S3 real (`bitnamilegacy/minio` del espejo; la causa original, `quay.io` 401, se destrabó así) — `evidencia/h0s1m2-stack-local-jars-2026-12-09-dec3.txt`; sobre ese stack pasaron 7 E2E del portal y el recorrido de 56 rutas del backoffice. Qué no anda: la fila pide `docker compose ps`: las 17 imágenes de servicio no se construyeron y el compose de TEST usa `quay.io/minio/minio`, inalcanzable desde este contenedor. Qué falta exactamente: `docker compose -f despliegue/compose/base.yml -f despliegue/compose/servicios.yml --profile todo up -d --build --wait` en una máquina con acceso a `quay.io` (o con un override local de la imagen de MinIO) y 15+ GB de RAM libres, y pegar `docker compose ps`. Dónde quedó: solo evidencia; sin cambios de código. |
