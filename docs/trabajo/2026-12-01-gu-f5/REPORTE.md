> **AVANCE: 4 / 4 — 100,0 %.**

# Reporte — GU-F5: H3.M8 contra el backend real

- Fecha: 2026-12-01 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/gu-f5-runtime-real-m8`
- Peldaño: `VERIFIED` para el gobierno de roles y la revocación de cuentas contra identidad+Postgres reales. No `REGRESSION_VERIFIED` (la prueba real no corre en CI).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H3.M8.1 | Rol de riesgo bajo creado, editado y retirado | `yarn playwright test -c playwright.real.config.ts gobierno-completo` | PASS; BD: `ROL_F5_B…` con `retirado_en` no nulo |
| H3.M8.2 | A propone `CATALOGO_EDITAR` (ALTO) → pendiente; A no aprueba (422); B (otra sesión, otro TOTP) aprueba | misma corrida | PASS; BD: solicitud `CREAR`/`APROBADA` y rol `ROL_F5_A…` vigente |
| H3.M8.3 | Cuenta registrada y revocada | misma corrida | PASS; BD: `cuenta_servicio.estado = REVOCADA` |
| H3.M8.4 | 12 capturas en [evidencia/capturas](./evidencia/capturas), miradas (pendiente en móvil oscuro; revocada en escritorio claro) | — | legibles, estados correctos |

Resultado literal: [e2e-real-resultado.txt](./evidencia/e2e-real-resultado.txt) (`1 passed`).

## A medias
ninguna

## Pendiente
ninguna

## No cubierto
- Gateway (proxy directo a identidad:8081) y Kafka (lector de revocaciones apagado; el outbox no se publicó, así que los eventos `identidad.rol_*`/`cuenta_servicio_*` no se observaron en el broker).
- Rechazo/«Rechazar» de una solicitud, rotación tras revocar, límites de vigencia, desborde de paginación.
- La única respuesta 4xx de las pantallas fue el 422 esperado de la auto-aprobación (AP-CU135-12); el 401 de restaurar sesión, el 422 del primer paso de ingreso y los 404 del tablero son ruido ajeno, declarado en F4.
- Datos: operadores y cuenta insertados por SQL en una base local descartable (sintéticos); capturas con datos sintéticos.

## Desvíos del plan
Ninguno. No hubo cambios de código de producción.

## Riesgos residuales y deuda
La prueba real depende de un entorno manual (operadores con TOTP sembrado); sigue fuera del CI.

## Decisiones y ambigüedades
Ninguna nueva. Pendiente aparte (parent): mismo patrón de contexto en `RecuperacionesDeAcceso.aprobar`.

## Conciliación 2026-12-01 (orquestadora, sesión session_01979NUjuGtxGjtpR6w8PLXu)

Los IDs del PLAN.md pasaron de `H<n>.M<n>` a `H<n>.S1.M<n>` (y `H3.M8.<n>` a `H3.S8.M<n>`) para que `plan_status.py` los cuente (regla 20: tres capas). Mismo contenido, mismo orden.
