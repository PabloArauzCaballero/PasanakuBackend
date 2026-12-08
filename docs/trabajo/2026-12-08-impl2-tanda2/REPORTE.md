> **AVANCE: 1 / 2 — 50,0 %.**

# Reporte — Implementación tanda 2 (segunda pasada)

- Fecha: 2026-12-08 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/impl2-tanda2-20261208`
- Peldaño de evidencia: M1 `TESTED` (unitarias dirigidas, 4/0); M2 `RUNS` (compila, predicado probado en PG16 real; test de integración sin correr).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 (L4L6 H1.S3.M4) | R-SEG-04: aprobar un reporte con `generado_por` NULL o aprobador nulo se rechaza (antes `equals(null)` lo dejaba pasar) | `./gradlew :servicios:cumplimiento:spotlessCheck :servicios:cumplimiento:test --tests '*SegregacionDelReporteTest'` | BUILD SUCCESSFUL, 4 tests / 0 fallas (`evidencia/F1.L4.M07-segregacion.txt`) |

## A medias
### H1.S1.M2 (L4L6 H1.S3.M6) — Titularidad contra KYC aprobado vigente
- Qué anda: `RegistroRepositorio.hashDelDocumento` (servicios/kyc) solo devuelve documento `APROBADA` y no vencido; compila y pasa spotless; el predicado da el resultado esperado en PG16 real para 6 casos (`evidencia/F1.L4.M18-predicado-psql.txt`).
- Qué no anda: nada conocido; el caso nuevo de `CUVerificarTitularidadTest` no se corrió.
- Qué falta exactamente: `./gradlew :servicios:kyc:integrationTest --tests '*CUVerificarTitularidadTest'`; falta solo la corrida en TEST/dispositivo (Mac de Pablo) — aquí no hay Docker.
- Dónde quedó: rama `claude/impl2-tanda2-20261208`, compila.

## Pendiente (no se abrieron en esta sesión; quedan como en sus planes de origen)
| ID | Estado | Nota de triage de esta sesión |
|---|---|---|
| L4L6 H1.S3.M5 (F1.L4.M12, OTP consumido) | TODO | Causa confirmada en `VerificacionCorreoRepositorio.confirmarEnDsl` (rama CONSUMIDO sin contador y devuelve borrador). Cambia contrato de respuesta (borrador una sola vez); su DoD es de integración con Docker. |
| L3L5 H1.S1.M4 (traspaso, caída → 503) | A MEDIAS | El puerto `nivelDeKyc` degrada a NINGUNO por diseño declarado (`HechosCaidaTest`) y lo usan alta y postulación; pasar a 503 exige cambiar el puerto: decisión de diseño, no tocada. |
| L1 H2.S1.M4 (canales solo QR y billetera) | TODO | Cascada: fuente `docs/entidades/03_aportes_pagos_qr.puml`, openapi de aportes, y semillas `sql/62_volumen`/`61_dev` con los canales viejos. No tocado. |
| Resto de los 6 planes | sin cambio | No re-triageados. |

## Evidencia
- `evidencia/F1.L4.M07-segregacion.txt`, `evidencia/F1.L4.M18-predicado-psql.txt`.

## No cubierto
- Integración con PostgreSQL de `CU43RechazosTest` y de `CUVerificarTitularidadTest` (sin Docker). Jobs de CI no consultados.

## Desvíos del plan
- La rama se creó en un worktree (`/home/user/wt-tanda2`) porque el checkout principal tenía un cambio local de fin de línea en `gradlew.bat` y el descarte fue denegado.
- Se levantó un PG16 local en 5433 (fuera del repo) solo para jOOQ y la prueba del predicado.

## Riesgos residuales
- La sesión cubrió 2 de decenas de microtareas abiertas: el resto sigue como estaba.

## Decisiones y ambigüedades
- «Generador desconocido» se trata como rechazo (falla cerrado). Confirmar con Pablo que no hay reportes generados por el sistema sin actor que luego deban aprobarse.
