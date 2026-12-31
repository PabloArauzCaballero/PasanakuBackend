# Plan — El gateway fuera de la red compartida y dos pruebas de pantalla

- Fecha: 2026-12-30 · Predecesor: `2026-12-25-d1-pases`
- Resultado observable: en TEST la puerta de entrada le habla a nuestro `erp`, y las pruebas de pantalla del backoffice pasan en `dev`.
- Kill-test: `getent ahostsv4 erp` dentro del gateway devuelve una dirección fuera de `aportaya-interna`.

## Alcance
- IN: compose desplegado, servidor simulado, una prueba de pantalla. OUT: otras aplicaciones del servidor; los fronts siguen en las dos redes.

## H1 — Puerta y pruebas
**CA:** Dado el stack desplegado, cuando el gateway busca un servicio por nombre, entonces encuentra el nuestro.
**DoD:** pruebas del compose, del simulado y de pantalla en verde.
**Estado:** HECHO

### H1.S1 — Correcciones
**CA:** igual al del hito. **DoD:** los comandos de la tabla. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | El gateway no entra en la red `coolify` | Ningún servicio del stack está en la red compartida | `python3 scripts/test_generar_compose.py` → OK | HECHO |
| H1.S1.M2 | El simulado resuelve primero la ruta literal | `fichas-pendientes` no responde 422 | `yarn vitest run pruebas/orden-de-rutas.spec.ts` y las dos pruebas de accesos | HECHO |
| H1.S1.M3 | La prueba de devoluciones sigue el paso de ver antes de firmar | Sin ver el importe no hay botón de firma | `playwright test visual-firmas-de-un-negocio` → 12 passed | HECHO |
