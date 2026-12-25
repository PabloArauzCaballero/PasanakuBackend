# Plan — Tesorería ve los retiros que todavía no salieron (condición 133)

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: la ruta `listarRetirosPendientes` de E1 (#1125)
- Resultado observable: en Operación, Tesorería ve la lista de retiros sin terminar, del que más espera al más nuevo, y distingue los que pasaron las 24 horas.
- Kill-test: con un retiro de 30 horas en la respuesta, la pantalla no dice con palabras que está demorado.

## Alcance
- IN: la pantalla, su ruta, su lugar en el menú, su explicación y sus pruebas.
- OUT: la ruta del servidor (E1), aprobar o despachar retiros, la app.
- Ambigüedades registradas: ninguna.

## H1 — Los retiros que esperan están a la vista
**CA:** Dado un retiro pedido hace 24 horas o más, cuando Tesorería abre la pantalla, entonces lo ve primero y marcado con texto.
**DoD:** pruebas, accesibilidad, lint, tipos y prueba visual en tres anchos y dos temas.
**Estado:** TODO

### H1.S1 — Pantalla de solo lectura
**CA:** cuatro estados resueltos, sin nombres, cuentas ni acciones.
**DoD:** los comandos de la tabla.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Pedido por cursor ascendente | la segunda página manda `despuesDe` y `despuesDeId` | `ng test` de `rutas/operacion/retiros` → verde | TODO |
| H1.S1.M2 | Lista con antigüedad, marca de demora y estados | 23 h no se marca y 24 h sí, con texto | mismo comando → verde | TODO |
| H1.S1.M3 | Ruta, menú y explicación con AUDITORIA_LEER | sin el permiso no monta; Operación no pasa de ocho pestañas | `ng test` de menú y rutas → verde | TODO |
| H1.S1.M4 | Accesible | sin violaciones de axe con datos y con error | `yarn test:a11y` → verde | TODO |
| H1.S1.M5 | Se ve bien en tres anchos y dos temas | capturas miradas, consola limpia | `playwright test visual-retiros-pendientes` → verde | TODO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| E1 todavía no separó la ruta en su PR | no se puede subir completa | se trabaja contra el contrato de `f2caaa97b` y se une su rama antes de pedir CI |
