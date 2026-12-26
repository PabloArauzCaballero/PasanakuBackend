# Plan — CU-58: la bitácora muestra a cada uno lo que su permiso alcanza

- Fecha: 2026-12-26 · Repos afectados: PasanakuBackend (`auditoria`, `nucleo-financiero`, esquema) · Predecesor: ninguno
- Base: c801b368c · Rama: `claude/e16-bitacora-reservada-20261226` · Destino: PRODUCCIÓN
- Resultado observable: hay filas de la bitácora que solo ve quien tiene un permiso propio; para los demás no están, tampoco al filtrar, contar, paginar o descargar.
- Kill-test: pedir la bitácora con `AUDITORIA_LEER` a secas y recibir una fila reservada.

## Alcance
- IN: la marca `reservada` en `comun.bitacora_evento`; la lectura de la bitácora; el historial de reportes; el texto fijo en la pantalla.
- OUT: la semilla de roles y permisos (la mantiene otra rama); la fórmula de la cadena de hashes, que no cambia.
- Ambigüedades: qué cargos tienen el permiso nuevo. Quedaron los tres de Cumplimiento; auditoría interna, a confirmar con Cumplimiento. Mientras no exista en la semilla, nadie ve lo reservado.
- Decisión: la fila no se muestra, en vez de mostrarse vacía. Vacía dejaría contar cuántas hay y cuándo. Por lo mismo, sin el permiso no viajan el número de secuencia ni los hash de la cadena. La pantalla lo explica siempre, haya o no.

## H1 — Lo reservado se ve solo con su permiso
**CA:** Dada una fila reservada, cuando consulta alguien sin el permiso, entonces no aparece por ningún camino; y con el permiso, aparece completa.
**DoD:** suites de `auditoria` y `nucleo-financiero`, y controles en verde.
**Estado:** HECHO

### H1.S1 — Marca, lectura y pantalla
**CA:** una fila nueva nace marcada sin depender de quien la escribe.
**DoD:** las microtareas de abajo.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Prueba negativa en rojo | falla antes del cambio | `CU58BitacoraReservadaTest` → rojo | HECHO |
| H1.S1.M2 | La base marca lo que escribe `cumplimiento` (R-AUD-18) | una fila suya nace reservada aunque no lo diga | misma prueba → verde | HECHO |
| H1.S1.M3 | Sin el permiso no llega: lista, filtros, páginas, cuenta y por id | 404 igual que una inexistente | misma prueba → verde | HECHO |
| H1.S1.M4 | Lo escrito antes de la marca también se cubre | misma respuesta | misma prueba → verde | HECHO |
| H1.S1.M5 | El historial de reportes no muestra las corridas reservadas | solo con su permiso | misma prueba → verde | HECHO |
| H1.S1.M6 | La pantalla dice siempre que hay registros que piden otro permiso | texto fijo, no depende del contenido | prueba de portal y captura | HECHO |
| H1.S1.M7 | Esquema sobre base existente, derivados y regresión | 0 fallas | suites y scripts del CI | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| El permiso no llega a la semilla | nadie ve lo reservado | falla cerrado; se publica junto |
