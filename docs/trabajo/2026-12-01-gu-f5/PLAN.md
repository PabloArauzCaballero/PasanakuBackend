# Plan — GU-F5: H3.M8 contra identidad + Postgres reales

- Fecha: 2026-12-01 · Predecesor: `2026-11-30-gu-f4` (quedó H3.M8 TODO)
- Resultado observable: dos operadores reales editan/retiran roles, aprueban a cuatro ojos y se revoca una cuenta de servicio, todo contra el servicio real.
- Kill-test: la auto-aprobación del proponente debe rechazarse con 422 y el segundo operador debe poder aprobar.
- IN: `apps/backoffice/e2e-real/{apoyo,gobierno-completo}.real.ts`, capturas. OUT: gateway, Kafka, código de producción (no hizo falta tocarlo).

## H3.M8 — Gobierno completo contra el real
**CA:** Dado identidad+Postgres reales y dos operadores sintéticos con TOTP, cuando se edita/retira un rol, se propone y aprueba uno de riesgo alto y se revoca una cuenta, entonces cada efecto persiste y la consola/red de las pantallas queda limpia.
**DoD:** `yarn playwright test -c playwright.real.config.ts gobierno-completo` PASS + consultas a la base + capturas miradas.
| ID | Microtarea | Estado |
|---|---|---|
| H3.S8.M1 | Editar y retirar un rol de riesgo bajo | HECHO |
| H3.S8.M2 | Cuatro ojos: A propone (ALTO), A no puede aprobar (422), B aprueba con su TOTP | HECHO |
| H3.S8.M3 | Registrar y revocar una cuenta de servicio | HECHO |
| H3.S8.M4 | 12 capturas 390/834/1440 × claro/oscuro (pendiente y revocada) | HECHO |
