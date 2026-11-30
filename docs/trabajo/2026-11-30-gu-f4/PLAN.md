# Plan — GU-F4: pantallas de roles y cuentas de servicio contra el backend REAL

- Fecha: 2026-11-30 · Repos: PasanakuBackend · Predecesor: `2026-11-26-gu-f2` (H3 quedó A MEDIAS: solo `page.route`)
- Resultado observable: un operador entra con TOTP real y, desde el backoffice, crea un rol, registra y rota una cuenta de servicio contra `identidad` + Postgres reales.
- Kill-test: el alta de un rol con step-up real devuelve 201 y la fila existe en `identidad.rol`.

## Alcance
- IN: prueba E2E real (`apps/backoffice/e2e-real`, config aparte, fuera de CI), recaptura 390/834/1440 × claro/oscuro, correcciones mínimas que la corrida real exigió.
- OUT: gateway real, Kafka, otras pantallas.
- Ambigüedad: ¿el step-up debe abrirse a operadores `BACKOFFICE`? Supuesto: sí (la pantalla de lote D lo exige para todos los actos). Confirmar con Pablo / dueño de lote B.

## H3 — Las dos pantallas ejercitadas contra el backend real
**CA:** Dado identidad+Postgres reales y un operador sintético con TOTP, cuando crea un rol y registra/rota una cuenta de servicio, entonces persisten y la consola/red de las pantallas quedan limpias.
**DoD:** `yarn playwright test -c playwright.real.config.ts` PASS; capturas inspeccionadas.
| ID | Microtarea | Estado |
|---|---|---|
| H3.M1 | Operador sintético (Argon2id+pimienta, TOTP cifrado `enc:v1:`) en BD local descartable | HECHO |
| H3.M2 | Login real con TOTP desde la pantalla de ingreso | HECHO |
| H3.M3 | Defecto: step-up devolvía 403 a `BACKOFFICE` → `@PermisoAlternativo("BACKOFFICE")` + 2 tests (`webTest` 6/6) | HECHO |
| H3.M4 | Defecto: `exigirStepUp` consumía antes de fijar contexto → 42501 por RLS con rol real; contexto primero (CU135/CU136) | A MEDIAS (verificado en runtime real; tests `EvidenciaStepUpConsumidaRepositorioTest` ×2 escritos, corren solo en CI: sin Docker aquí) |
| H3.M5 | Alta de rol con step-up real, rol persistido | HECHO |
| H3.M6 | Registrar y rotar cuenta de servicio real (credencial una sola vez) | HECHO |
| H3.M7 | 13 capturas reales 3 viewports × 2 temas | HECHO |
| H3.M8 | Revocar cuenta y editar/retirar rol, y flujo cuatro ojos, contra el real | TODO |
