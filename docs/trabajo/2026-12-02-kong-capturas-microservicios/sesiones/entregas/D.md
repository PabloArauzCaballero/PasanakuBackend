# Entregas — Lote D (observabilidad y decisiones registradas)

> **AVANCE: 5 / 6 — 83,3 %.**

- Rama: `claude/kong-d-observabilidad` (desde `origin/pablo/plataforma/kong-capturas-microservicios`)
- Sesión: ejecutor de nube, 2026-12-03

| ID | Microtarea | Estado | DoD (comando) | Evidencia | Peldaño |
|---|---|---|---|---|---|
| H5.S2.M1 | Tempo + Loki + Grafana y exporters del Collector | HECHO | `docker compose ... ps` + `curl` de los ready | `evidencia/H5.S2.M1.txt` | VERIFIED (local) |
| H5.S2.M2 | Traza de punta a punta con span de Kong | A MEDIAS | `curl tempo/api/traces/<id>` | `evidencia/H5.S2.M2.txt` | VERIFIED sin Kong (gateway → identidad) |
| H5.S2.M3 | Logs sin PII en Loki | HECHO (contra doble del formato de log, regla 65) | consulta Loki por `correlationId` + grep PII = 0 | `evidencia/H5.S2.M3.txt` | VERIFIED contra doble |
| H5.S3.M1 | ADR Debezium descartado | HECHO | archivo (`docs/Arquitectura/ADR-061 Debezium descartado.md`) + `OutboxE2ETest` en verde | `evidencia/H5.S3.M1.txt` | TESTED |
| H5.S3.M2 | ADR Vault descartado por ahora | HECHO | archivo (`docs/Arquitectura/ADR-062 Vault descartado por ahora.md`) | `evidencia/H5.S3.M2.txt` | WRITTEN (documento; sin superficie ejecutable) |
| H5.S3.M3 | Autenticación entre servicios + ADR mTLS/mesh | HECHO | matriz de 7 endpoints internos × 4 credenciales → 401 (+ token de participante → 403) y `docs/Arquitectura/ADR-063 mTLS y service mesh descartados por ahora.md` | `evidencia/H5.S3.M3.txt` | VERIFIED (servicios reales, 4 de 15) |

## No cubierto
(se completa al cerrar)
