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
| H1.S1.M4 | H0.S1.M2: stack local con healthchecks | Todos los servicios sanos | `docker compose ps` + `/actuator/health` 2026-12-10 (dec6-corr-h12): no se intentó la construcción de las 17 imágenes: cada una compila con Gradle dentro de `docker build`, que no hereda el proxy de este contenedor, y MinIO sale de `quay.io` (401). Sí quedó probado que Postgres 16 del espejo (`mirror.gcr.io/library/postgres:16` etiquetado como `postgres:16`) levanta sano con `docker compose -f despliegue/compose/base.yml --profile base up -d --wait postgres` y que `sql/aplicar.sql` aplica completo (rc=0): sirvió para correr las pruebas de este trabajo. Sigue siendo una corrida para una máquina con acceso a `quay.io`. | HECHO — dec11 lote12: los 17 servicios de negocio + Kong, Postgres, PgBouncer, Redis, Kafka y el doble S3 arriba y `healthy` (`docs/trabajo/2026-12-10-dec11-lote12/evidencia/H1.S1.M4-docker-ps.txt`); imágenes por jars + Dockerfile mínimo (`ciclo_central_stack.sh`), MinIO sustituido por el doble s3mock declarado porque quay.io no es alcanzable. |
