# Plan — Un teléfono distinto por fixtura en las pruebas de identidad

- Fecha: 2026-12-25 · Repos afectados: pasanakubackend (solo `servicios/identidad/src/test`) · Predecesor: hallazgo P3 de R3 en #986
- Resultado observable: la suite de identidad deja de dar un rojo falso cuando dos pruebas eligen el mismo teléfono.
- Kill-test: forzar que `BaseDeGobiernoCU08.operador()` saque el número fijo de `CU09RechazosTest`; si la suite puede dar rojo, no está hecho.

## Causa
Unas 30 fixturas arman el teléfono al azar dentro de `+5917…`, el mismo rango donde otras pruebas usan números fijos. Todas
comparten la base de la corrida y `uq_usuario_telefono_e164` no admite dos iguales. No es de tiempo ni de entorno: `TEST_BUG`.

## Alcance
- IN: un generador en secuencia con prefijo reservado (`+5916`) y su uso en toda fixtura de identidad que elegía al azar.
- OUT: código de producción, reintentos, otros servicios, los números fijos que ya son únicos.
- Ambigüedades registradas: ninguna.

## H1 — La suite no puede repetir un teléfono
**CA:** Dadas todas las pruebas de identidad en una misma base, cuando cada una crea sus personas, entonces ningún teléfono
generado coincide con otro generado ni con uno fijo.
**DoD:** choque forzado en rojo antes y imposible después; unidad e integración de identidad en verde.
**Estado:** HECHO

### H1.S1 — Generador y uso
**CA:** ninguna fixtura elige el teléfono al azar. **DoD:** la tabla. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Reproducir el choque forzando el número | la base rechaza el segundo teléfono | `integracion --tests CU136* --tests CU09RechazosTest` con el azar fijado → rojo por `uq_usuario_telefono_e164` | HECHO |
| H1.S1.M2 | Generador `TelefonosDePrueba` | 12 hilos no repiten; ningún fijo usa el prefijo | `test --tests TelefonosDePruebaTest` → verde | HECHO |
| H1.S1.M3 | Reemplazar todos los teléfonos al azar | la búsqueda de teléfonos al azar da 0 | `grep` del reporte → 0 | HECHO |
| H1.S1.M4 | Regresión de identidad | 0 fallos | `test` e `integracion` completos → verde | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Choque de líneas con #993 | conflicto al integrar | comprobar con `git merge-tree` contra `-h2` |
