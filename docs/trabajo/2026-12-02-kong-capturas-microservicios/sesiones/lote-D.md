# Lote D — Observabilidad y decisiones registradas (H5.S2 y H5.S3)

Rama: `claude/kong-d-observabilidad` desde `origin/dev`. Rol: `sesiones/EJECUTOR.md`.

## Archivos tuyos (exclusivos)
`despliegue/observabilidad/**` (nuevo: Grafana, Tempo, Loki y sus datasources provisionados), la config del
OTel Collector (localizala; solo exporters y pipelines), `despliegue/infra.yml` (**solo** para agregar el
include o los servicios de observabilidad), ADRs nuevos en `docs/Arquitectura/` (Debezium, Vault y
mTLS/autenticación entre servicios) y `evidencia/H5.*`.

## NO se toca
`plataforma/comun-mensajeria/**` (EJEC-12 está trabajando ahí: PR #565), `despliegue/compose/base.yml` y
`docker-compose.coolify.yml` (lote B: si hace falta, va a `sesiones/pedidos/D.md`), código de los servicios.

## Microtareas
H5.S2.M1 → H5.S3.M3 del `PLAN.md`.
- Versiones de imágenes fijadas (nada de `latest`) y verificadas contra la doc oficial de Grafana.
- H5.S2.M2: si Kong todavía no está (depende del lote B), la traza de punta a punta se demuestra con los
  servicios y el span de Kong queda `A MEDIAS` con el comando para repetirlo cuando B mergee.
- H5.S2.M3: definí los patrones de PII a buscar (documento, cuenta bancaria, payload QR, email, teléfono) y
  pegá el grep en 0.
- H5.S3.M1: la evidencia es `plataforma/comun-mensajeria/src/main/java/bo/aportaya/plataforma/mensajeria/Outbox.java` y `OutboxE2ETest.java`.
- H5.S3.M3: buscá cómo se autentican hoy las llamadas entre servicios (p. ej.
  `servicios/garantia/.../EfectoDeReclamosPorHttp.java`, `servicios/grupos/.../clientes/`). Probá una llamada
  sin credencial de servicio. Si pasa (no da 401), el CA falla: lo reportás y agregás al PLAN, vía
  `sesiones/pedidos/D.md`, la microtarea de token de servicio. No lo implementás vos.

## Ampliación del orquestador tras REV-D (2026-12-03 05:15 UTC)
- Se suman al alcance `docs/Arquitectura/_Arquitectura.md` y `planes/00 Plan maestro.md`, solo en las líneas que exige el gate de la bóveda para los ADR del lote.
- Números de ADR: el lote B tiene el 059. Los ADR del lote D siguen sin chocar, y el contador queda en 060 al final.
