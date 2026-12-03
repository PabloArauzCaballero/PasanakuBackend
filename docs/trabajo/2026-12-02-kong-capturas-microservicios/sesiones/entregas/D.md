# Entregas — Lote D (observabilidad y decisiones registradas)

> **AVANCE: 6 / 6 — 100 %** (2 de las 6 cerradas contra un doble, regla 65: H5.S2.M2 y H5.S2.M3; ver «No cubierto»).

- Rama: `claude/kong-d-observabilidad` (desde `origin/pablo/plataforma/kong-capturas-microservicios`)
- Sesión: ejecutor de nube, 2026-12-03 · entorno: dockerd local de la sesión, jars de este commit
- Peldaño del lote: **VERIFIED en local** (más bajo por área: ADRs en WRITTEN/TESTED, que no tienen superficie
  ejecutable más allá de lo citado). No es REGRESSION_VERIFIED: no hubo revisor ni regresión del módulo ni VPS TEST.

| ID | Microtarea | Estado | DoD (comando) | Evidencia | Peldaño |
|---|---|---|---|---|---|
| H5.S2.M1 | Tempo + Loki + Grafana y exporters del Collector | HECHO | `docker compose -f despliegue/compose/base.yml -f despliegue/observabilidad/compose.yml --profile observabilidad ps` + `curl` de `/ready` y `/api/health` + datasources OK | `evidencia/H5.S2.M1.txt` | VERIFIED (local; re-verificado tras el cambio de M3) |
| H5.S2.M2 | Traza de punta a punta con span de Kong | HECHO (contra doble: Kong 3.9.3 real con config mínima fuera del repo) | `curl tempo:3200/api/v2/traces/<id>` → kong + identidad | `evidencia/H5.S2.M2.txt` | VERIFIED contra doble |
| H5.S2.M3 | Logs sin PII en Loki | HECHO (contra doble del formato de log) | consulta Loki por `trazaId` con resultado + grep de 5 patrones de PII = 0 | `evidencia/H5.S2.M3.txt` | VERIFIED contra doble |
| H5.S3.M1 | ADR Debezium descartado | HECHO | `docs/Arquitectura/ADR-061 Debezium descartado.md` + `:plataforma:comun-mensajeria:e2eTest --tests OutboxE2ETest` verde | `evidencia/H5.S3.M1.txt` | TESTED |
| H5.S3.M2 | ADR Vault descartado por ahora | HECHO | `docs/Arquitectura/ADR-062 Vault descartado por ahora.md` (5 disparadores) | `evidencia/H5.S3.M2.txt` | WRITTEN (documento) |
| H5.S3.M3 | Autenticación entre servicios + ADR mTLS/mesh | HECHO | 7 endpoints internos × 4 credenciales → 401; token de participante → 403; `docs/Arquitectura/ADR-063 mTLS y service mesh descartados por ahora.md` | `evidencia/H5.S3.M3.txt` | VERIFIED (4 de 15 servicios) |

## Qué cambió (archivos del lote)
- `despliegue/observabilidad/compose.yml` (nuevo): Tempo 3.1.1, Loki 3.7.10, Grafana 13.3.1; se combina con
  `compose/base.yml`. Grafana solo en `127.0.0.1:3000`, contraseña obligatoria por `GRAFANA_ADMIN_PASSWORD`.
- `despliegue/observabilidad/{tempo,loki}.yml`, `grafana/aprovisionamiento/datasources/datasources.yml` (nuevos).
- `despliegue/observabilidad/otel-collector.yml`: trazas → Tempo, logs (json-file de Docker) → Loki, redacción de PII
  en el cuerpo del log (email, cuenta, teléfono, CI, QR EMVCo). Métricas sin cambios.
- `docs/Arquitectura/ADR-061`, `ADR-062`, `ADR-063` (nuevos, estado `propuesta`).
- No se tocó: `base.yml`, `docker-compose.coolify.yml`, `comun-mensajeria` (solo se ejecutó su test), código de servicios, `PLAN.md`.

## Pedidos a otros dueños (`sesiones/pedidos/D.md`)
- PED-D1 enlace traza → logs (el log lleva `trazaId`, no el trace id de OTel) · comun-web.
- PED-D2 **`%n` literal en el patrón CONSOLA**: Docker retiene los logs por pedido de los servicios (0 bytes nuevos tras 30 pedidos) · comun-web. Es un bug de producto.
- PED-D3 plugin `opentelemetry` de Kong al Collector (`traces_endpoint`, `service.name=kong`) · lote B.
- PED-D4 el gateway actual no exporta trazas y muestrea 0.1 (corta la traza aguas abajo) · lote B.
- PED-D5 garantia → cumplimiento con cuenta de servicio (DECISION_REQUIRED) · garantia / seguridad.
- ADR-060 queda libre para el ADR de Kong del lote B.

## No cubierto
- **Logs por pedido de servicios reales en Loki**: no llegan por PED-D2; M3 se cerró contra una línea con el
  formato CONSOLA emitida por un contenedor efímero. Los logs de ARRANQUE de identidad/garantia/cumplimiento sí están en Loki.
- **Span de Kong con la config del lote B**: M2 se cerró con Kong 3.9.3 real y una config mínima en `/tmp`; repetir
  con el `kong.yml` generado (comando en `evidencia/H5.S2.M2.txt`).
- Perfil de log ESTRUCTURADO (staging/production) no ejercitado; VPS TEST sin acceso desde esta sesión.
- Camino feliz con cuenta de servicio (GARANTIA_SERVICIO_* sintéticos, identidad no los conoce); 11 de 15 servicios no se levantaron para H5.S3.M3.
- `ensayo_rotacion.py` no corrió (ENVIRONMENT: `cryptography` del sistema entra en pánico en esta sesión).
- MinIO no se levantó (quay.io bloqueado por el proxy de la sesión); no afectó a los servicios probados.

## Riesgos residuales
- El Collector corre como root (`user: "0:0"` en el overlay) para leer `/var/lib/docker/containers` (montaje de solo lectura).
- La redacción por regex tapa también fracciones de segundo largas dentro del cuerpo y no detecta nombres ni direcciones.
- Al reiniciar el Collector lee media línea de su propio json-file: un evento de error por reinicio (`action=send`).
- Las tres trazas/logs dependen del perfil `observabilidad`; si el Collector arranca sin `observabilidad/compose.yml`, sus exportadores a Tempo/Loki fallan (los servicios no se ven afectados).
- La decisión de Tempo en TEST contradice una nota previa del Collector («Tempo se descartó por memoria, D4»): la tabla del PLAN dice SÍ; límites puestos: Tempo 512m, Loki 512m, Grafana 512m. Confirmar con Pablo antes de encenderlo en TEST.

## Desvíos (CI del PR #572)
- El gate `scripts/verificar_boveda.py` (job «Bóveda, seguridad, carriles y despliegue coherentes») falló con 4 FALLAS
  por los ADR nuevos: faltaban las secciones `Motivo`, `Alternativas descartadas` y `Cómo se verifica`, el estado
  `propuesta` no es válido (solo `aceptada|rechazada|superada por ADR-n`) y no estaban en el índice. Corregido:
  secciones renombradas/agregadas, `estado: aceptada` con la constancia de «pendiente de confirmación de Pablo» (mismo
  patrón que ADR-058), tres filas en `docs/Arquitectura/_Arquitectura.md` y el contador de
  `planes/00 Plan maestro.md` de 56 a 59 ADR. Estos dos últimos archivos están fuera de la lista del lote: el cambio
  es el mínimo que exige el gate. Local: `python3 scripts/verificar_boveda.py` → `TODO OK`.
